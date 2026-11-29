import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { mkdtemp, mkdir, readFile, rm, symlink, writeFile } from 'node:fs/promises'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Readable } from 'node:stream'
import { fileURLToPath } from 'node:url'
import { promisify } from 'node:util'
import { test } from 'node:test'

const entryPoint = fileURLToPath(new URL('../bin/skillhive.mjs', import.meta.url))
const exec = promisify(execFile)
const token = 'test-token'

function ok(response, data) {
  response.setHeader('content-type', 'application/json')
  response.end(JSON.stringify({ code: 0, data }))
}

async function fixture(t, responder) {
  const directory = await mkdtemp(join(tmpdir(), 'skillhive-cli-test-'))
  const calls = []
  const server = createServer(async (request, response) => {
    try {
      assert.equal(request.headers.authorization, 'Bearer ' + token)
      const url = new URL(request.url, 'http://localhost')
      calls.push({ method: request.method, url })
      await responder(url, response, request)
    } catch (error) {
      response.statusCode = 500
      response.end(error.message)
    }
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  t.after(async () => {
    server.closeAllConnections()
    await new Promise(resolve => server.close(resolve))
    await rm(directory, { recursive: true, force: true })
  })
  const origin = `http://127.0.0.1:${server.address().port}`
  async function run(args, exitCode = 0) {
    const env = { ...process.env, SKILLHIVE_URL: origin, SKILLHIVE_TOKEN: token }
    const { stdout } = await exec(process.execPath, [entryPoint, ...args, '--json'], { env }).then(
      result => {
        assert.equal(exitCode, 0)
        return result
      },
      error => {
        assert.equal(error.code, exitCode, error.stderr)
        return error
      },
    )
    return JSON.parse(stdout)
  }
  return { calls, directory, run }
}

function manifestEntry(documentId, version, fileName, folderPath = ['子目录']) {
  return {
    documentId, version, fileName, folderPath, sizeBytes: 3,
    downloadUrl: `/api/v1/knowledge/documents/${documentId}/content?version=${version}`,
  }
}

test('paginates and pins versions, then pulls only changed files and preserves edits', async t => {
  let version = 1
  const first = (v = version) => manifestEntry(10, v, '原件.txt')
  const second = manifestEntry(14, 1, 'guide.txt', [])
  const { calls, directory, run } = await fixture(t, (url, response) => {
    if (url.pathname.endsWith('/download-manifest')) {
      assert.match(url.pathname, /%E5%9B%A2%E9%98%9F/)
      assert.equal(url.searchParams.get('folderId'), '2')
      return url.searchParams.get('afterId') === '0'
        ? ok(response, { items: [first()], nextAfterId: 10 })
        : ok(response, { items: [second], nextAfterId: null })
    }
    if (url.pathname.endsWith('/10/content') && url.searchParams.get('version') === String(version)) {
      return response.end(version === 1 ? 'one' : 'two')
    }
    assert.equal(url.pathname + url.search, second.downloadUrl)
    response.end('ref')
  })
  const command = ['knowledge', 'pull', '团队/books', '--folder-id', '2', '--output', directory]
  assert.deepEqual((await run(command)).items.map(item => item.status), ['downloaded', 'downloaded'])
  assert.equal(await readFile(join(directory, '子目录', '原件.txt'), 'utf8'), 'one')
  assert.deepEqual((await run(command)).items.map(item => item.status), ['unchanged', 'unchanged'])
  assert.equal(calls.filter(call => call.url.pathname.endsWith('/content')).length, 2)

  version = 2
  assert.deepEqual((await run(command)).items.map(item => item.status), ['downloaded', 'unchanged'])
  assert.equal(await readFile(join(directory, '子目录', '原件.txt'), 'utf8'), 'two')
  assert.equal(calls.filter(call => call.url.pathname.endsWith('/content')).length, 3)

  await writeFile(join(directory, '子目录', '原件.txt'), 'local edit')
  assert.deepEqual((await run(command, 1)).items.map(item => item.status), ['conflict', 'unchanged'])
  assert.equal(await readFile(join(directory, '子目录', '原件.txt'), 'utf8'), 'local edit')
  assert.equal(calls.filter(call => call.url.pathname.endsWith('/content')).length, 3)
})

test('rejects an existing untracked file, directory symlinks, bad sizes and off-origin downloads', async t => {
  const entries = [
    manifestEntry(1, 1, 'existing.txt', []),
    manifestEntry(2, 1, 'link.txt', ['link']),
    manifestEntry(3, 1, 'incomplete.txt', []),
    { ...manifestEntry(4, 1, 'off-origin.txt', []), downloadUrl: 'https://example.invalid/file' },
  ]
  const { calls, directory, run } = await fixture(t, (url, response) => {
    if (url.pathname.endsWith('/download-manifest')) return ok(response, { items: entries, nextAfterId: null })
    assert.equal(url.pathname, '/api/v1/knowledge/documents/3/content')
    response.end('x')
  })
  const target = join(directory, 'target')
  await mkdir(target)
  await symlink(directory, join(target, 'link'), 'junction')
  await writeFile(join(target, 'existing.txt'), 'untouched')
  const outcome = await run(['knowledge', 'pull', 'team/handbook', '--output', target], 1)
  assert.deepEqual(outcome.items.map(item => item.status), ['conflict', 'failed', 'failed', 'failed'])
  assert.equal(calls.filter(call => call.url.pathname.endsWith('/content')).length, 1)
  assert.equal(await readFile(join(target, 'existing.txt'), 'utf8'), 'untouched')
  for (const path of [join(directory, 'link.txt'), join(target, 'incomplete.txt'), join(target, 'off-origin.txt')]) {
    await assert.rejects(readFile(path), { code: 'ENOENT' })
  }
})

test('uploads only selected originals and retains the idempotency key across retries', async t => {
  const uploads = []
  const { directory, run } = await fixture(t, async (url, response, request) => {
    if (url.pathname.endsWith('/folders')) return ok(response, [{ id: 3, name: '选定目录' }])
    assert.equal(url.pathname, '/api/v1/mcp/knowledge/team/handbook/uploads/file')
    const form = await new Response(Readable.toWeb(request), {
      headers: { 'content-type': request.headers['content-type'] },
    }).formData()
    const file = form.get('file')
    uploads.push([file.name, await file.text(), form.get('folderId'), form.get('idempotencyKey')])
    if (uploads.length === 1) {
      response.writeHead(429, { 'Retry-After': '0' })
      return response.end()
    }
    ok(response, { id: 7, currentVersion: 1 })
  })
  const chosen = join(directory, 'one.md')
  await writeFile(chosen, '# chosen')
  await writeFile(join(directory, 'two.md'), '# excluded')
  const args = ['knowledge', 'push', 'team/handbook', '--folder', '选定目录', chosen]
  assert.equal((await run(args)).items[0].documentId, 7)
  assert.equal((await run(args)).items[0].documentId, 7)
  assert.equal(uploads.length, 3)
  assert.deepEqual(uploads[0].slice(0, 3), ['one.md', '# chosen', '3'])
  assert.match(uploads[0][3], /^[0-9a-f]{64}$/)
  assert.deepEqual(uploads[0], uploads[1])
  assert.deepEqual(uploads[0], uploads[2])
})

test('fetches exactly the skill version returned by resolve and refuses to replace the ZIP', async t => {
  const archive = Buffer.from('PK archive')
  const downloadUrl = '/api/v1/skills/team/demo/versions/1.2.3/download'
  const { calls, directory, run } = await fixture(t, (url, response) => {
    if (url.pathname.endsWith('/resolve')) {
      assert.equal(url.searchParams.get('version'), '1.2.3')
      return ok(response, { version: '1.2.3', downloadUrl })
    }
    assert.equal(url.pathname, downloadUrl)
    response.end(archive)
  })
  const target = join(directory, 'demo.zip')
  const command = ['skill', 'pull', '@team/demo', '--version', '1.2.3', '--output', target]
  assert.equal((await run(command)).items[0].version, '1.2.3')
  assert.deepEqual(await readFile(target), archive)
  assert.match((await run(command, 1)).error, /already exists/)
  assert.equal(calls.filter(call => call.url.pathname === downloadUrl).length, 1)
})
