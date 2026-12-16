import type { CardRarity } from '../api/types'
import { DEFAULT_UNLOCK_ART, UNLOCK_ART } from './unlockData'

/** 장르색 (해금 연출과 같은 색) */
export function genreColor(heroineCode: string): string {
  return (UNLOCK_ART[heroineCode] ?? DEFAULT_UNLOCK_ART).color
}

export const RARITY_LABEL: Record<CardRarity, string> = {
  R: '레어',
  SR: '슈퍼 레어',
  SAR: '스페셜 아트 레어',
}

/** 서버가 주는 "/assets/..." 경로를 빌드 base 에 맞춤 (시험 페이지는 상대 경로). 히로인 .png 경로는 .webp 로 변환 */
export function assetUrl(path: string): string {
  const normalized = path.replace(/^\//, '').replace(/^(assets\/heroines\/.+)\.png$/i, '$1.webp')
  return `${import.meta.env.BASE_URL}${normalized}`
}

/**
 * 카드 그림 자르기. object-position 과 확대 배율.
 * 서 있는 그림(투명 배경)은 장르색 배경 위에 올리고, CG 는 꽉 채움.
 * 전용 그림이 오면 여기 한 줄만 고치면 됨.
 */
export interface ArtFrame { pos: string; scale: number; cutout: boolean }

const ART_FRAMES: Record<string, ArtFrame> = {
  'chaerin-1': { pos: '50% 4%', scale: 1.55, cutout: true },
  'chaerin-2': { pos: '50% 18%', scale: 1.05, cutout: true },
  'chaerin-5': { pos: '43% 50%', scale: 1, cutout: false },
}

export function artFrame(code: string, art: string | null): ArtFrame {
  if (ART_FRAMES[code]) return ART_FRAMES[code]
  if (art && /unlock\.(png|webp)$/i.test(art)) return { pos: '45% 50%', scale: 1, cutout: false }
  return { pos: '50% 6%', scale: 1.2, cutout: true }
}
