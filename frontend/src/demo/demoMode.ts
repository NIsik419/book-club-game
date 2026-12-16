/**
 * 데모 모드: 주소가 /demo 로 시작하면 서버 없이 브라우저 안의 가짜 데이터로 돈다.
 * (PC 백엔드가 꺼져 있어도 폰에서 흐름을 볼 수 있게)
 * 진짜 빌드와 같은 파일이고, /demo 가 아닌 주소에서는 아무것도 바뀌지 않는다.
 */
export const DEMO_BASE = '/demo'

export const IS_DEMO =
  typeof window !== 'undefined' &&
  (window.location.pathname === DEMO_BASE || window.location.pathname.startsWith(`${DEMO_BASE}/`))
