import { Assets, Texture } from 'pixi.js'
import { RIGGED, hasRig } from './meta'
import type { RigData, RigMode } from './types'

export { RIGGED, hasRig }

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
