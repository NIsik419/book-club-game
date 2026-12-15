import { Assets, Texture } from 'pixi.js'
import type { RigData, RigMode } from './types'

/**
 * 라이브 리그가 있는 부원. 여기 없는 부원은 지금처럼 스탠딩 그림으로 나옴.
 * 새 부원을 넣으려면 tools/rig/export_rig.py 로 rig 폴더를 만들고 여기에 한 줄 추가.
 */
export const RIGGED: Record<string, { url: string; poseLines?: Record<string, string> }> = {
  chaerin: {
    url: `${import.meta.env.BASE_URL}assets/heroines/chaerin/rig/rig.json`,
    // 크게 볼 때 그녀를 누르면 포즈가 바뀌면서 나오는 대사 (임시 대사, 대본 나오면 교체)
    poseLines: {
      chin: '흐음… 오늘은 무슨 책 들고 왔어?',
      point: '범인은… 바로 너! 책 읽다 말고 딴생각했지?',
    },
  },
}

export function hasRig(code: string): boolean {
  return code in RIGGED
}

const dataCache = new Map<string, Promise<RigData>>()

export function loadRigData(code: string): Promise<RigData> {
  const entry = RIGGED[code]
  if (!entry) return Promise.reject(new Error(`no rig for ${code}`))
  let p = dataCache.get(code)
  if (!p) {
    p = fetch(entry.url).then((r) => {
      if (!r.ok) throw new Error(`rig.json ${r.status}`)
      return r.json() as Promise<RigData>
    })
    dataCache.set(code, p)
  }
  return p
}

/** 리그 데이터 + 그 모드의 텍스처 (파트 id → Texture) */
export async function loadRig(code: string, mode: RigMode): Promise<{ rig: RigData; textures: Map<string, Texture> }> {
  const rig = await loadRigData(code)
  const base = RIGGED[code].url.replace(/rig\.json$/, '')
  const parts = mode === 'full' ? rig.full : rig.lite
  const urls = parts.map((p) => base + p.file)
  const loaded = await Assets.load<Texture>(urls)
  const textures = new Map<string, Texture>()
  parts.forEach((p, i) => textures.set(p.id, loaded[urls[i]]))
  return { rig, textures }
}
