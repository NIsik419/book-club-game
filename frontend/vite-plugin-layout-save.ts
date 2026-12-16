import { writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import type { Plugin } from 'vite'

/** 배치 편집기(?edit=1)의 저장 버튼용. dev 서버에만 있고, 쓰는 파일은 src/layout/layout.json 하나로 고정. */
export default function layoutSave(): Plugin {
  return {
    name: 'layout-save',
    apply: 'serve',
    configureServer(server) {
      const file = resolve(server.config.root, 'src/layout/layout.json')
      server.middlewares.use('/__layout-editor/save', (req, res) => {
        const reply = (status: number, text: string) => {
          res.statusCode = status
          res.end(text)
        }
        if (req.method !== 'POST') return reply(405, 'POST only')
        // application/json 은 다른 사이트에서 preflight 없이 못 보냄
        if (!req.headers['content-type']?.startsWith('application/json')) return reply(415, 'JSON only')
        const chunks: Buffer[] = []
        let size = 0
        req.on('data', (c: Buffer) => {
          size += c.length
          if (size <= 256 * 1024) chunks.push(c)
        })
        req.on('end', async () => {
          if (size > 256 * 1024) return reply(413, 'too large')
          let data: Record<string, unknown>
          try {
            data = JSON.parse(Buffer.concat(chunks).toString('utf8'))
          } catch {
            return reply(400, 'invalid JSON')
          }
          if (!data || !['phone', 'desktop', 'portrait'].every((p) => typeof data[p] === 'object' && data[p] !== null)) {
            return reply(400, 'phone / desktop / portrait required')
          }
          try {
            // 한 요소 = 한 줄. diff 읽기 좋게
            const body = Object.entries(data).map(([profile, items]) =>
              `  ${JSON.stringify(profile)}: {\n` +
              Object.entries(items as object).map(([id, box]) =>
                `    ${JSON.stringify(id)}: { ${Object.entries(box as object)
                  .map(([k, v]) => `${JSON.stringify(k)}: ${Array.isArray(v) ? `[${v.map((n) => JSON.stringify(n)).join(', ')}]` : JSON.stringify(v)}`)
                  .join(', ')} }`).join(',\n') +
              '\n  }').join(',\n')
            await writeFile(file, `{\n${body}\n}\n`, 'utf8')
            reply(200, 'ok')
          } catch {
            reply(500, 'write failed')
          }
        })
      })
    },
  }
}
