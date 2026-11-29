import { openAsBlob } from 'node:fs'
import { createHash } from 'node:crypto'
import { basename } from 'node:path'
import { fileHash, hashStream, makeTarget, safeName, saveDownload, skillOutput, statIfPresent, withPullState } from './local-files.mjs'

function knowledgeBasePath(namespace, name) {
  return `/api/v1/knowledge/bases/${encodeURIComponent(namespace)}/${encodeURIComponent(name)}`
}

async function resolveFolder(client, path, options) {
  if (options['folder-id']) return options['folder-id']
  if (options.folder === undefined) return null
  const segments = options.folder.split('/')
  if (segments.some(segment => !segment || segment === '.' || segment === '..')) {
    throw new Error('--folder must be a relative folder path, for example Projects/2026.')
  }
  const folders = await client.json(path + '/folders')
  let parent = null
  for (const segment of segments) {
    const folder = folders.find(entry => (entry.parentId ?? null) === parent && entry.name === segment)
    if (!folder) throw new Error(`Remote folder not found: ${JSON.stringify(options.folder)}`)
    if (!Number.isSafeInteger(folder.id) || folder.id <= 0) throw new Error('Invalid folder ID from SkillHive.')
    parent = folder.id
  }
  return String(parent)
}

function result(items) {
  return { ok: items.every(item => item.status !== 'failed' && item.status !== 'conflict'), items }
}

export async function pullSkill(client, { namespace, name, options }) {
  const selection = options.version ? '?' + new URLSearchParams({ version: options.version }) : ''
  const skill = await client.json(`/api/v1/skills/${encodeURIComponent(namespace)}/${encodeURIComponent(name)}/resolve${selection}`)
  const path = await skillOutput(options.output, `${name}@${skill.version}.zip`)
  const { size } = await saveDownload(client, skill.downloadUrl, path)
  return result([{ status: 'downloaded', path, version: skill.version, size }])
}

async function* manifest(client, path, folderId) {
  const query = new URLSearchParams({ size: '100' })
  if (folderId != null) query.set('folderId', folderId)
  let cursor = 0
  do {
    query.set('afterId', String(cursor))
    const { items, nextAfterId } = await client.json(path + '/download-manifest?' + query)
    if (!Array.isArray(items) || (nextAfterId != null && (!Number.isSafeInteger(nextAfterId) || nextAfterId <= cursor))) {
      throw new Error('Invalid download manifest from SkillHive.')
    }
    yield* items
    cursor = nextAfterId
  } while (cursor != null)
}

function claimPath(used, segments) {
  for (let length = 1; length <= segments.length; length++) {
    const path = segments.slice(0, length).join('/')
    const folded = path.normalize('NFC').toLowerCase()
    const isFile = length === segments.length
    const previous = used.get(folded)
    if (previous && (previous.path !== path || previous.isFile || isFile)) {
      throw new Error('Multiple remote entries would use the same local path.')
    }
    if (!previous) used.set(folded, { path, isFile })
  }
}

export async function pullKnowledge(client, { namespace, name, options }) {
  const base = knowledgeBasePath(namespace, name)
  const folderId = await resolveFolder(client, base, options)
  const source = JSON.stringify([client.origin, namespace, name, folderId])
  return withPullState(options.output, source, async ({ root, files, record }) => {
    const items = []
    const used = new Map()
    for await (const entry of manifest(client, base, folderId)) {
      const { documentId, fileName, folderPath, version, downloadUrl, sizeBytes } = entry
      let path = fileName
      try {
        if (!Array.isArray(folderPath) || !Number.isSafeInteger(sizeBytes) || sizeBytes < 0
            || !Number.isSafeInteger(documentId) || documentId < 1 || !Number.isSafeInteger(version) || version < 1) {
          throw new Error('Invalid file in download manifest.')
        }
        const segments = [...folderPath, fileName].map(safeName)
        path = segments.join('/')
        claimPath(used, segments)
        const target = await makeTarget(root, folderPath, fileName)
        const previous = files.get(path)
        const currentHash = await fileHash(target)
        if (currentHash != null && (previous?.documentId !== documentId || previous.sha256 !== currentHash)) {
          items.push({ status: 'conflict', path, version, error: 'A local file already exists or has changed.' })
          continue
        }
        if (currentHash != null && previous.version === version) {
          items.push({ status: 'unchanged', path, version })
          continue
        }
        const { sha256, size } = await saveDownload(client, downloadUrl, target, {
          expectedSize: sizeBytes, previousHash: currentHash,
        })
        await record(path, { documentId, version, sha256 })
        items.push({ status: 'downloaded', path, version, size })
      } catch (error) {
        items.push({ status: 'failed', path, version, error: error.message })
      }
    }
    return result(items)
  })
}

export async function pushKnowledge(client, { namespace, name, files, options }) {
  const folderId = await resolveFolder(client, knowledgeBasePath(namespace, name), options)
  const target = `/api/v1/mcp/knowledge/${encodeURIComponent(namespace)}/${encodeURIComponent(name)}/uploads/file`
  const items = []
  const names = new Set()
  for (const path of files) {
    const fileName = safeName(basename(path))
    const key = fileName.normalize('NFC').toLowerCase()
    if (names.has(key)) throw new Error(`Duplicate upload filename: ${fileName}`)
    names.add(key)
  }
  for (const path of files) {
    try {
      if (!(await statIfPresent(path))?.isFile()) throw new Error('Select a regular local file.')
      const fileName = basename(path)
      const blob = await openAsBlob(path)
      const digest = await hashStream(blob.stream())
      const requestKey = createHash('sha256').update(JSON.stringify([target, folderId, fileName, digest])).digest('hex')
      const form = new FormData()
      form.set('file', blob, fileName)
      form.set('idempotencyKey', requestKey)
      if (folderId != null) form.set('folderId', folderId)
      const uploaded = await client.json(target, { method: 'POST', body: form })
      items.push({ status: 'uploaded', path, documentId: uploaded.id, version: uploaded.currentVersion })
    } catch (error) {
      items.push({ status: 'failed', path, error: error.message })
    }
  }
  return result(items)
}
