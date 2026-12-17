import { useEffect, useMemo, useState } from 'react'
import type { Expr } from '../api/types'

/** sitting 전용 그림이 실제로 준비된 부원 코드 (없으면 곧바로 standing 으로 내려가 불필요한 프로브 방지) */
export const SITTING_ART_CODES = new Set<string>()

/** 지원하는 표정 이름. normal 또는 미지정이면 standing, 나머지는 standing_<expr> 시도 후 standing 폴백 */
export const EXPRESSION_NAMES: ReadonlySet<string> = new Set<Expr>([
  'normal',
  'smile',
  'shy',
  'serious',
  'surprised',
  'excited',
  'tired',
])

/** 표정 → 스탠딩 그림 이름 (smile/shy/serious/surprised/excited/tired → standing_<expr>, normal/없음 → standing) */
export function poseForExpression(expr?: string | null): string {
  const normalized = expr?.trim().toLowerCase()
  if (!normalized || normalized === 'normal') return 'standing'
  if (EXPRESSION_NAMES.has(normalized)) return `standing_${normalized}`
  return `standing_${normalized}`
}

/** `${code}/${effectivePose}` → 최종 성공한 이미지 URL (HeroineImage · StoryPlayer 공유) */
export const resolvedArtCache = new Map<string, string>()

/** 로드에 실패한 이미지 URL (중복 네트워크 요청·콘솔 스팸 방지) */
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

function nextAvailableCandidate(cacheKey: string, candidates: string[]): string | null {
  const cached = resolvedArtCache.get(cacheKey)
  if (cached && !failedArtUrls.has(cached)) return cached
  return candidates.find((u) => !failedArtUrls.has(u)) ?? null
}

/**
 * 표정·포즈 그림 주소를 오프스크린으로 미리 확인해서 돌려줌.
 * - standing_<expr>.* 이 없으면 standing.* 으로 조용히 폴백 (콘솔 스팸·재시도 없음)
 * - 같은 부원의 표정이 바뀔 때는 새 그림이 준비될 때까지 직전 그림을 유지해 깜빡임을 방지
 * - resolvedArtCache / failedArtUrls 를 전역 공유
 */
export function useHeroineArt(code: string, pose = 'standing'): string | null {
  const cacheKey = artCacheKey(code, pose)
  const candidates = useMemo(() => heroineArtCandidates(code, pose), [code, pose])
  const standingKey = artCacheKey(code, 'standing')

  const [state, setState] = useState<{ code: string; src: string | null }>(() => ({
    code,
    src: resolvedArtCache.get(cacheKey) ?? resolvedArtCache.get(standingKey) ?? null,
  }))

  useEffect(() => {
    const hit = resolvedArtCache.get(cacheKey)
    if (hit && !failedArtUrls.has(hit)) {
      setState({ code, src: hit })
      return
    }

    let alive = true
    const tryAt = (startIdx: number) => {
      let idx = startIdx
      while (idx < candidates.length && failedArtUrls.has(candidates[idx])) idx++
      if (idx >= candidates.length) return
      const url = candidates[idx]
      const img = new Image()
      img.onload = () => {
        resolvedArtCache.set(cacheKey, url)
        if (alive) setState({ code, src: url })
      }
      img.onerror = () => {
        failedArtUrls.add(url)
        if (resolvedArtCache.get(cacheKey) === url) resolvedArtCache.delete(cacheKey)
        tryAt(idx + 1)
      }
      img.src = url
    }
    tryAt(0)
    return () => {
      alive = false
    }
  }, [cacheKey, candidates, code])

  const cachedNow = resolvedArtCache.get(cacheKey)
  if (cachedNow && !failedArtUrls.has(cachedNow)) return cachedNow
  if (state.code === code && state.src) return state.src
  return resolvedArtCache.get(standingKey) ?? null
}

/** 배경 키 → 로드 성공한 .webp 주소 (StoryPlayer 공용 캐시) */
const resolvedBgCache = new Map<string, string>()

/**
 * 스토리 배경 그림 주소(`/assets/backgrounds/<name>.webp`)를 오프스크린으로 확인.
 * 파일이 없으면 null 을 유지해 기존 CSS 그라디언트 배경을 그대로 폴백으로 쓴다 (재시도·콘솔 스팸 없음).
 */
export function useBackgroundArt(name?: string | null): string | null {
  const key = name && name !== 'default' ? name : null
  const url = key ? `${import.meta.env.BASE_URL}assets/backgrounds/${key}.webp` : null
  const [src, setSrc] = useState<string | null>(() => (key ? resolvedBgCache.get(key) ?? null : null))

  useEffect(() => {
    if (!key || !url) {
      setSrc(null)
      return
    }
    const cached = resolvedBgCache.get(key)
    if (cached) {
      setSrc(cached)
      return
    }
    if (failedArtUrls.has(url)) {
      setSrc(null)
      return
    }
    setSrc(null)
    let alive = true
    const img = new Image()
    img.onload = () => {
      resolvedBgCache.set(key, url)
      if (alive) setSrc(url)
    }
    img.onerror = () => {
      failedArtUrls.add(url)
    }
    img.src = url
    return () => {
      alive = false
    }
  }, [key, url])

  if (!key) return null
  return resolvedBgCache.get(key) ?? src
}

interface Props {
  code: string
  pose?: string
  /** 표정 이름 (pose 가 없을 때 poseForExpression(expr) 으로 변환, 없으면 standing 폴백) */
  expr?: string | null
  locked?: boolean
  className?: string
  alt?: string
}

export default function HeroineImage({ code, pose, expr, locked = false, className = '', alt = '' }: Props) {
  const resolvedPose = pose ?? poseForExpression(expr)
  const cacheKey = artCacheKey(code, resolvedPose)
  const candidates = useMemo(() => heroineArtCandidates(code, resolvedPose), [code, resolvedPose])
  const preloaded = useHeroineArt(code, resolvedPose)
  const fallbackSrc = nextAvailableCandidate(cacheKey, candidates) ?? candidates[candidates.length - 1]
  // 기본 standing 은 첫 페인트 지연을 막기 위해 곧바로 src 지정, 표정 전환은 프리로드 결과를 우선 표시
  const src = preloaded ?? (resolvedPose === 'standing' ? fallbackSrc : resolvedArtCache.get(artCacheKey(code, 'standing')) ?? fallbackSrc)

  return (
    <img
      className={`heroine-img ${locked ? 'silhouette' : ''} ${className}`}
      src={src}
      alt={alt}
      draggable={false}
      decoding="async"
      onLoad={() => {
        if (src && !failedArtUrls.has(src)) {
          resolvedArtCache.set(cacheKey, src)
        }
      }}
      onError={() => {
        if (src) {
          failedArtUrls.add(src)
          if (resolvedArtCache.get(cacheKey) === src) resolvedArtCache.delete(cacheKey)
        }
      }}
    />
  )
}
