import { useCallback, useSyncExternalStore } from 'react'
import type { CSSProperties } from 'react'
import saved from './layout.json'

/**
 * 화면 요소 배치. 값은 전부 layout.json 에 있고, 개발 중에는 ?edit=1 편집기로 고쳐서 저장함.
 *
 * 새 화면에 붙이는 법:
 *   1. layout.json 의 phone / desktop / portrait 에 같은 id 로 값을 추가 (예: "reveal.card")
 *   2. const place = usePlacement() 후 요소에 {...place('reveal.card')}
 * 편집기는 [data-place] 를 알아서 찾으므로 따로 등록할 게 없음.
 */
export type Profile = 'phone' | 'desktop' | 'portrait'

export interface Box {
  /** 기준점의 위치 (부모 기준, % 또는 px) */
  left: string
  top: string
  /** 요소의 어느 점을 left/top 에 맞출지. [0,0] 왼쪽 위, [0.5,1] 아래 가운데, [1,0] 오른쪽 위 */
  anchor: [number, number]
  width?: string
  /** width 없이 height 만 있으면 가로는 CSS aspect-ratio 를 따름 */
  height?: string
  /** 글 길이에 따라 줄어드는 요소(말풍선)용. 높이는 내용에 맞춤 */
  maxWidth?: string
  /** 앞뒤 겹침 순서 (뒷줄 20대 < 중줄 40대 < 앞줄 60대) */
  zIndex?: number
}

export type Layouts = Record<Profile, Record<string, Box>>

let layouts = saved as unknown as Layouts
const listeners = new Set<() => void>()

export const getLayouts = () => layouts

/** 편집기 전용: 저장 전 미리보기 */
export function setLayouts(next: Layouts) {
  layouts = next
  listeners.forEach((l) => l())
}

function subscribe(l: () => void) {
  listeners.add(l)
  return () => { listeners.delete(l) }
}

const landscape = window.matchMedia('(orientation: landscape)')
const short = window.matchMedia('(max-height: 500px)')

export function currentProfile(): Profile {
  if (!landscape.matches) return 'portrait'
  return short.matches ? 'phone' : 'desktop'
}

function subscribeProfile(l: () => void) {
  landscape.addEventListener('change', l)
  short.addEventListener('change', l)
  return () => {
    landscape.removeEventListener('change', l)
    short.removeEventListener('change', l)
  }
}

function styleFor(b: Box): CSSProperties {
  return {
    position: 'absolute',
    left: b.left, top: b.top, right: 'auto', bottom: 'auto', margin: 0,
    // transform 대신 translate: 말풍선 둥실거림 같은 transform 애니메이션과 겹치지 않음
    translate: `${-b.anchor[0] * 100}% ${-b.anchor[1] * 100}%`,
    ...(b.width && { width: b.width }),
    ...(b.height && { height: b.height }),
    // absolute 요소는 오른쪽 끝에 가까우면 줄어들기 때문에 max-content 로 고정
    ...(b.maxWidth && { width: 'max-content', maxWidth: b.maxWidth }),
    ...(b.zIndex !== undefined && { zIndex: b.zIndex }),
  }
}

export function usePlacement() {
  const all = useSyncExternalStore(subscribe, getLayouts)
  const profile = useSyncExternalStore(subscribeProfile, currentProfile)
  return useCallback((id: string) => {
    const box = all[profile][id]
    return box ? { 'data-place': id, style: styleFor(box) } : {}
  }, [all, profile])
}
