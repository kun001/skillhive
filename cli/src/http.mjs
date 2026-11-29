import { setTimeout as delay } from 'node:timers/promises'

export function createClient(base = 'https://skillhive.team', token) {
  if (!token?.trim()) throw new Error('Set SKILLHIVE_TOKEN to a SkillHive API token.')
  const url = new URL(base)
  const loopback = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
  if ((url.protocol !== 'https:' && !(url.protocol === 'http:' && loopback))
      || url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
    throw new Error('SKILLHIVE_URL must be an HTTPS origin or a loopback HTTP origin.')
  }

  async function request(path, options = {}) {
    const endpoint = new URL(path, url.origin)
    if (!path.startsWith('/api/v1/') || !endpoint.pathname.startsWith('/api/v1/') || endpoint.origin !== url.origin) {
      throw new Error('The server returned an unexpected API URL.')
    }
    for (let attempt = 0; ; attempt++) {
      const response = await fetch(endpoint, {
        ...options,
        headers: { Authorization: `Bearer ${token.trim()}` },
        redirect: 'error',
        signal: AbortSignal.timeout(10 * 60 * 1000),
      })
      if (response.ok) return response

      const retry = response.headers.get('retry-after')
      const seconds = retry == null ? NaN : Number(retry)
      if (response.status === 429 && attempt < 2 && seconds >= 0 && seconds <= 60) {
        await response.body?.cancel()
        await delay(Math.max(seconds, 1) * 1000)
        continue
      }
      const data = await response.json().catch(() => null)
      const reason = data?.msg ?? data?.message ?? response.statusText
      throw new Error(`HTTP ${response.status}${reason ? ` ${reason}` : ''}${retry ? ` (Retry-After: ${retry})` : ''}`)
    }
  }

  async function json(path, options) {
    const response = await request(path, options)
    const body = await response.json()
    if (body?.code !== 0 || body.data == null) {
      throw new Error('Unexpected response from SkillHive.')
    }
    return body.data
  }

  return { origin: url.origin, request, json }
}
