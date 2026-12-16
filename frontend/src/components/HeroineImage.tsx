import { useEffect, useMemo, useState } from 'react'

/** sitting 전용 그림이 실제로 준비된 부원 코드 (없으면 곧바로 standing 으로 내려가 불필요한 프로브 방지) */
export const SITTING_ART_CODES = new Set<string>()

/** `${code}/${effectivePose}` → 최종 성공한 이미지 URL (HeroineImage · StoryPlayer 공유) */
export const resolvedArtCache = new Map<string, string>()

/** 로드에 실패한 이미지 URL (중복 네트워크 요청 방지) */
export const failedArtUrls = new Set<string>()

export function artCacheKey(code: string, pose = 'standing'): string {
  const effectivePose = pose === 'sitting' && !SITTING_ART_CODES.has(code) ? 'standing' : pose
  return `${code}/${effectivePose}`
}

/**
 * 히로인 스탠딩 이미지 후보.
 * public/assets/heroines/{code}/{pose}.webp → .png → .svg 순서로 찾고,
 * 다른 포즈였다면 standing.webp → standing.png → standing.svg 순서로 내려감.
 */
export function heroineArtCandidates(code: string, pose = 'standing'): string[] {
  const base = `${import.meta.env.BASE_URL}assets/heroines/${code}`
  const effectivePose = pose === 'sitting' && !SITTING_ART_CODES.has(code) ? 'standing' : pose
  const list = [`${base}/${effectivePose}.webp`, `${base}/${effectivePose}.png`, `${base}/${effectivePose}.svg`]
  if (effectivePose !== 'standing') {
    list.push(`${base}/standing.webp`, `${base}/standing.png`, `${base}/standing.svg`)
  }
  return list
}

function initialIndex(cacheKey: string, candidates: string[]): number {
  const cached = resolvedArtCache.get(cacheKey)
  if (cached) {
    const hit = candidates.indexOf(cached)
    if (hit >= 0) return hit
  }
  const first = candidates.findIndex((u) => !failedArtUrls.has(u))
  return first >= 0 ? first : candidates.length - 1
}

interface Props {
  code: string
  pose?: string
  locked?: boolean
  className?: string
  alt?: string
}

export default function HeroineImage({ code, pose = 'standing', locked = false, className = '', alt = '' }: Props) {
  const cacheKey = artCacheKey(code, pose)
  const candidates = useMemo(() => heroineArtCandidates(code, pose), [code, pose])
  const [state, setState] = useState(() => ({ key: cacheKey, idx: initialIndex(cacheKey, candidates) }))

  useEffect(() => {
    if (state.key !== cacheKey) {
      setState({ key: cacheKey, idx: initialIndex(cacheKey, candidates) })
    }
  }, [cacheKey, candidates, state.key])

  const idx = state.key === cacheKey ? state.idx : initialIndex(cacheKey, candidates)
  const src = resolvedArtCache.get(cacheKey) ?? candidates[Math.min(idx, candidates.length - 1)]

  return (
    <img
      key={cacheKey}
      className={`heroine-img ${locked ? 'silhouette' : ''} ${className}`}
      src={src}
      alt={alt}
      draggable={false}
      decoding="async"
      onLoad={() => {
        resolvedArtCache.set(cacheKey, src)
      }}
      onError={() => {
        failedArtUrls.add(src)
        if (resolvedArtCache.get(cacheKey) === src) resolvedArtCache.delete(cacheKey)
        setState((prev) => {
          const cur = prev.key === cacheKey ? prev.idx : initialIndex(cacheKey, candidates)
          let next = cur + 1
          while (next < candidates.length - 1 && failedArtUrls.has(candidates[next])) next++
          return { key: cacheKey, idx: Math.min(next, candidates.length - 1) }
        })
      }}
    />
  )
}
