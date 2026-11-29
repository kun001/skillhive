#!/usr/bin/env node
import { parseArgs } from 'node:util'
import { createClient } from '../src/http.mjs'
import { pullKnowledge, pullSkill, pushKnowledge } from '../src/transfer.mjs'

const help = `Usage:
  skillhive skill pull [@]namespace/skill [--version VERSION] [--output FILE]
  skillhive knowledge pull [@]namespace/base --output DIR [--folder PATH | --folder-id ID]
  skillhive knowledge push [@]namespace/base [--folder PATH | --folder-id ID] FILE...

Options:
  --json   Write one JSON result to stdout
  --help   Show usage

Set SKILLHIVE_URL (default https://skillhive.team) and SKILLHIVE_TOKEN in the environment.
Use -- before positional paths beginning with a dash.
`

const commands = {
  'skill pull': {
    run: pullSkill,
    options: { version: { type: 'string' }, output: { type: 'string' } },
  },
  'knowledge pull': {
    run: pullKnowledge,
    options: { output: { type: 'string' }, folder: { type: 'string' }, 'folder-id': { type: 'string' } },
  },
  'knowledge push': {
    run: pushKnowledge,
    options: { folder: { type: 'string' }, 'folder-id': { type: 'string' } },
  },
}

async function main([resource, action, ...args]) {
  if (!resource || resource === '--help') {
    process.stdout.write(help)
    return
  }
  const command = commands[`${resource} ${action}`]
  if (!command) throw new Error('Unknown command. See skillhive --help.')
  const { values, positionals } = parseArgs({
    args,
    allowPositionals: true,
    options: { ...command.options, json: { type: 'boolean' }, help: { type: 'boolean' } },
  })
  if (values.help) {
    process.stdout.write(help)
    return
  }
  const [coordinate, ...files] = positionals
  const match = /^@?([\p{L}\p{N}\p{So}][\p{L}\p{N}\p{So}-]*)\/([\p{L}\p{N}\p{So}][\p{L}\p{N}\p{So}-]*)$/u.exec(coordinate ?? '')
  if (!match) throw new Error('Specify a namespace/name, for example team/handbook.')
  if (action === 'push' ? files.length === 0 : files.length > 0) {
    throw new Error(action === 'push' ? 'Specify at least one local file.' : 'Unexpected positional argument.')
  }
  if (resource === 'knowledge' && action === 'pull' && !values.output) {
    throw new Error('Specify the local directory with --output.')
  }
  if (values.folder !== undefined && values['folder-id'] !== undefined) {
    throw new Error('Use either --folder or --folder-id.')
  }
  if (values['folder-id'] !== undefined && !/^[1-9][0-9]*$/.test(values['folder-id'])) {
    throw new Error('--folder-id must be a positive integer.')
  }

  let result
  try {
    const client = createClient(process.env.SKILLHIVE_URL, process.env.SKILLHIVE_TOKEN)
    result = await command.run(client, { namespace: match[1], name: match[2], files, options: values })
  } catch (error) {
    if (!values.json) throw error
    result = { ok: false, items: [], error: error.message }
  }
  if (values.json) {
    process.stdout.write(JSON.stringify(result, null, 2) + '\n')
  } else {
    for (const { status, path, version, error } of result.items) {
      process.stdout.write(`${status}\t${JSON.stringify(path)}${version ? `\t${version}` : ''}${error ? `\t${error}` : ''}\n`)
    }
    if (result.items.length === 0) process.stdout.write('No files found.\n')
  }
  if (!result.ok) process.exitCode = 1
}

try {
  await main(process.argv.slice(2))
} catch (error) {
  process.stderr.write(`skillhive: ${error.message}\n`)
  process.exitCode = 1
}
