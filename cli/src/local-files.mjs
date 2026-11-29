import { createReadStream, createWriteStream } from 'node:fs'
import { link, lstat, mkdir, open, readFile, realpath, rename, rm, writeFile } from 'node:fs/promises'
import { createHash, randomUUID } from 'node:crypto'
import { basename, dirname, join, resolve } from 'node:path'
import { Readable, Transform } from 'node:stream'
import { pipeline } from 'node:stream/promises'

const stateName = '.skillhive-transfer.json'
const lockName = '.skillhive-transfer.lock'

export function safeName(value) {
  if (typeof value !== 'string' || !value || value === '.' || value === '..'
      || /[<>:"/\\|?*\u0000-\u001f\u007f]/u.test(value) || /[ .]$/.test(value)
      || /^(con|prn|aux|nul|com[1-9¹²³]|lpt[1-9¹²³])(?:\.|$)/i.test(value)
      || [stateName, lockName].includes(value.toLowerCase())) {
    throw new Error(`Unsupported file or folder name ${JSON.stringify(value)}`)
  }
  return value
}

export async function statIfPresent(path) {
  try {
    return await lstat(path)
  } catch (error) {
    if (error.code !== 'ENOENT') throw error
    return null
  }
}

export async function hashStream(stream) {
  const hash = createHash('sha256')
  for await (const chunk of stream) hash.update(chunk)
  return hash.digest('hex')
}

export async function fileHash(path) {
  const stat = await statIfPresent(path)
  if (stat && !stat.isFile()) throw new Error('Local path is not a regular file.')
  return stat ? hashStream(createReadStream(path)) : null
}

export async function makeTarget(root, folders, name) {
  let directory = root
  for (const folder of folders) {
    directory = join(directory, safeName(folder))
    try {
      await mkdir(directory, { mode: 0o700 })
    } catch (error) {
      if (error.code !== 'EEXIST') throw error
    }
    if (!(await lstat(directory)).isDirectory()) throw new Error('Local folder path is not a real directory.')
  }
  return join(directory, safeName(name))
}

export async function saveDownload(client, url, target, { expectedSize, previousHash = null } = {}) {
  const temporary = join(dirname(target), `.skillhive-${randomUUID()}.part`)
  const hash = createHash('sha256')
  let size = 0
  const track = new Transform({
    transform(chunk, _encoding, callback) {
      size += chunk.length
      hash.update(chunk)
      callback(null, chunk)
    },
  })
  try {
    const response = await client.request(url)
    if (!response.body) throw new Error('Download response was empty.')
    await pipeline(Readable.fromWeb(response.body), track, createWriteStream(temporary, { flags: 'wx', mode: 0o600 }))
    if (expectedSize != null && size !== expectedSize) {
      throw new Error(`Downloaded ${size} bytes, expected ${expectedSize}.`)
    }
    if (previousHash == null) {
      await link(temporary, target)
    } else {
      if (await fileHash(target) !== previousHash) throw new Error('Local file changed while downloading.')
      await rename(temporary, target)
    }
    return { sha256: hash.digest('hex'), size }
  } finally {
    await rm(temporary, { force: true })
  }
}

export async function withPullState(directory, source, action) {
  await mkdir(directory, { recursive: true, mode: 0o700 })
  if (!(await lstat(directory)).isDirectory()) throw new Error('The output path must be a real directory.')
  const root = await realpath(directory)
  const statePath = join(root, stateName)
  const lockPath = join(root, lockName)
  let lock
  try {
    lock = await open(lockPath, 'wx', 0o600)
  } catch (error) {
    if (error.code !== 'EEXIST') throw error
    throw new Error(`The output directory is locked by another pull (${lockName}).`)
  }
  try {
    await lock.writeFile(String(process.pid) + '\n')
    const stat = await statIfPresent(statePath)
    if (stat && !stat.isFile()) throw new Error(`${stateName} must be a regular file.`)
    const state = stat
      ? JSON.parse(await readFile(statePath, 'utf8'))
      : { format: 1, source, files: {} }
    if (state?.format !== 1 || state.source !== source || !state.files || Array.isArray(state.files)
        || typeof state.files !== 'object') {
      throw new Error('This directory has a transfer state for a different source or format.')
    }
    const files = new Map(Object.entries(state.files))
    async function record(relative, metadata) {
      files.set(relative, metadata)
      const temporary = join(root, `.skillhive-${randomUUID()}.part`)
      try {
        await writeFile(temporary, JSON.stringify({ ...state, files: Object.fromEntries(files) }, null, 2) + '\n',
          { flag: 'wx', mode: 0o600 })
        await rename(temporary, statePath)
      } finally {
        await rm(temporary, { force: true })
      }
    }
    return await action({ root, files, record })
  } finally {
    await lock.close()
    await rm(lockPath, { force: true })
  }
}

export async function skillOutput(path, fallback) {
  const target = resolve(path ?? safeName(fallback))
  if (await statIfPresent(target)) throw new Error(`Output already exists: ${basename(target)}`)
  await mkdir(dirname(target), { recursive: true, mode: 0o700 })
  return target
}
