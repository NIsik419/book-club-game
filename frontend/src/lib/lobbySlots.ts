/**
 * 로비 자리 배치. 값은 방 크기 대비 % (x = 가운데 기준 가로 위치, bottom = 바닥에서 띄운 높이, h = 그림 높이).
 * 가로(웹, 폰 가로)와 세로 배치를 따로 두고 CSS 미디어쿼리가 고른다.
 * 자리를 늘리거나 옮기려면 이 파일만 고치면 됨. 뒤쪽(bottom 큰) 자리일수록 작고 뒤에 그려짐.
 */
export interface Slot {
  x: number
  bottom: number
  h: number
}

/** 메인 히로인: 방 한가운데 서서 말풍선 */
export const MAIN_SLOT = {
  landscape: { x: 50, bottom: 0, h: 80 },
  portrait: { x: 50, bottom: 0, h: 74 },
}

/** 합류한 다른 부원들이 앉는 자리 (앞에서부터 채움). 최대 7명 */
export const SEAT_SLOTS: { landscape: Slot; portrait: Slot }[] = [
  { landscape: { x: 24, bottom: 6, h: 48 }, portrait: { x: 18, bottom: 26, h: 30 } },
  { landscape: { x: 76, bottom: 6, h: 48 }, portrait: { x: 82, bottom: 26, h: 30 } },
  { landscape: { x: 35, bottom: 20, h: 39 }, portrait: { x: 34, bottom: 34, h: 24 } },
  { landscape: { x: 65, bottom: 20, h: 39 }, portrait: { x: 66, bottom: 34, h: 24 } },
  { landscape: { x: 12, bottom: 24, h: 36 }, portrait: { x: 10, bottom: 40, h: 21 } },
  { landscape: { x: 88, bottom: 24, h: 36 }, portrait: { x: 90, bottom: 40, h: 21 } },
  { landscape: { x: 44, bottom: 31, h: 31 }, portrait: { x: 50, bottom: 44, h: 19 } },
]

/** CSS 변수로 넘김: --lx/--lb/--lh (가로), --px/--pb/--ph (세로) */
export function slotStyle(s: { landscape: Slot; portrait: Slot }): Record<string, string | number> {
  return {
    '--lx': `${s.landscape.x}%`, '--lb': `${s.landscape.bottom}%`, '--lh': `${s.landscape.h}%`,
    '--px': `${s.portrait.x}%`, '--pb': `${s.portrait.bottom}%`, '--ph': `${s.portrait.h}%`,
    // 뒤쪽 자리일수록 아래 레이어
    zIndex: 1 + Math.round(60 - s.landscape.bottom),
  }
}
