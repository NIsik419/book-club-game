import { useState } from 'react'

/**
 * 히로인 스탠딩 이미지.
 * public/assets/heroines/{code}/{pose}.png 를 먼저 찾고, 없으면 같은 이름 .svg(임시 이미지),
 * 그것도 없으면 standing.png → standing.svg 순서로 내려감.
 * → NovelAI 이미지를 standing.png 로 넣기만 하면 바로 교체됨.
 */
export function heroineArtCandidates(code: string, pose = 'standing'): string[] {
  const base = `${import.meta.env.BASE_URL}assets/heroines/${code}`
  const list = [`${base}/${pose}.png`, `${base}/${pose}.svg`]
  if (pose !== 'standing') list.push(`${base}/standing.png`, `${base}/standing.svg`)
  return list
}

interface Props {
  code: string
  pose?: string
  locked?: boolean
  className?: string
  alt?: string
}

export default function HeroineImage({ code, pose = 'standing', locked = false, className = '', alt = '' }: Props) {
  const candidates = heroineArtCandidates(code, pose)
  const [idx, setIdx] = useState(0)
  return (
    <img
      key={`${code}-${pose}`}
      className={`heroine-img ${locked ? 'silhouette' : ''} ${className}`}
      src={candidates[Math.min(idx, candidates.length - 1)]}
      alt={alt}
      draggable={false}
      onError={() => setIdx((i) => (i < candidates.length - 1 ? i + 1 : i))}
    />
  )
}
