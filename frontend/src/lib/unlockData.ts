/**
 * 해금 연출용 히로인 데이터 (claude-handoff/unlock-mockup 의 H 배열을 옮긴 것).
 * 이름·장르명·직함은 서버 응답을 쓰고, 여기엔 연출에만 쓰는 값만 둔다.
 */
export type Cutin = [x: number, y: number, zoom: number]

export interface UnlockArt {
  /** 장르색. 빛, 대사 글자, 빛줄기, 이름표가 전부 이 색을 따라감 */
  color: string
  /** 어두운 화면에 빛나는 한 줄 대사 */
  catchphrase: string
  /** true 면 public/assets/heroines/<code>/unlock.webp (가로 CG)를 읽음. false 면 standing 그림 */
  cg: boolean
  /** 컷인 3장면. [x, y, zoom] = 그림 안 초점 위치(0~1 비율)와 확대 배율 */
  cutins: [Cutin, Cutin, Cutin]
  /** 전체샷 오른쪽 아래: 『책』과 함께한 {title} */
  title: string
  /** 전체샷 배경의 큰 영문 이름 */
  en: string
}

export const UNLOCK_ART: Record<string, UnlockArt> = {
  seoha: { color: '#f5b942', catchphrase: '첫 장을 넘긴 순간부터, 넌 우리 부원이야.', cg: false, title: '첫 오후', en: 'YUN SEOHA',
    cutins: [[0.47, 0.2, 3.2], [0.7, 0.13, 3.4], [0.2, 0.7, 2.4]] },
  chaerin: { color: '#9b6bff', catchphrase: '진실은 언제나, 마지막 장에 숨어 있어.', cg: true, title: '비 오는 밤', en: 'HAN CHAERIN',
    cutins: [[0.35, 0.2, 3], [0.36, 0.42, 2.4], [0.6, 0.56, 1.9]] },
  ara: { color: '#4cc3ff', catchphrase: '이 우주 어딘가엔, 우리가 읽을 별이 있어!', cg: false, title: '한낮', en: 'SEO ARA',
    cutins: [[0.5, 0.2, 3.2], [0.68, 0.24, 3], [0.18, 0.6, 2.6]] },
  jiwoo: { color: '#ff8fb6', catchphrase: '말 대신… 이 문장을 건넬게요.', cg: false, title: '창가의 오후', en: 'MIN JIWOO',
    cutins: [[0.44, 0.21, 2.6], [0.47, 0.13, 3.6], [0.67, 0.12, 3.8]] },
  soeun: { color: '#36dcc4', catchphrase: '모르는 건, 물어보면 돼. 끝날 때까지.', cg: false, title: '실험 끝난 저녁', en: 'BAEK SOEUN',
    cutins: [[0.53, 0.1, 3.6], [0.6, 0.45, 2.8], [0.8, 0.84, 2.8]] },
  history: { color: '#e8495e', catchphrase: '모든 그림 뒤엔, 아직 못 들은 이야기가 있어요.', cg: false, title: '피렌체의 오후', en: 'HISTORY & ART',
    cutins: [[0.47, 0.16, 3.3], [0.85, 0.24, 3], [0.58, 0.6, 2.6]] },
  otaku: { color: '#c4f43a', catchphrase: '다음 화까지 못 기다려. 같이 읽자.', cg: false, title: '새벽', en: 'MANGA & NOVEL',
    cutins: [[0.55, 0.17, 3.3], [0.2, 0.33, 2.6], [0.55, 0.55, 3]] },
  business: { color: '#ff9a3c', catchphrase: '책 한 권. 투자 대비 수익, 이만한 게 없어.', cg: false, title: '3시 2분', en: 'BUSINESS',
    cutins: [[0.5, 0.17, 3], [0.5, 0.4, 2.6], [0.5, 0.9, 3]] },
}

export const DEFAULT_UNLOCK_ART: UnlockArt = {
  color: '#f5b942', catchphrase: '새 책, 새 부원. 잘 부탁해!', cg: false, title: '어느 날', en: 'NEW MEMBER',
  cutins: [[0.5, 0.2, 3], [0.5, 0.4, 2.6], [0.5, 0.7, 2.6]],
}

/** 받침 유무에 따라 을/를, 과/와 고르기 */
export function josa(word: string, withBatchim: string, without: string): string {
  const ch = word.trim().slice(-1)
  if (/[0-9]/.test(ch)) return '013678'.includes(ch) ? withBatchim : without
  const c = ch.charCodeAt(0) - 0xac00
  if (c < 0 || c > 11171) return withBatchim
  return c % 28 ? withBatchim : without
}

/** 후보 주소를 차례로 시도해서 처음 로드되는 이미지를 돌려줌 */
export function loadFirstImage(urls: string[]): Promise<HTMLImageElement | null> {
  return urls.reduce<Promise<HTMLImageElement | null>>(
    (prev, url) => prev.then((found) => found ?? new Promise((resolve) => {
      const img = new Image()
      img.onload = () => resolve(img)
      img.onerror = () => resolve(null)
      img.src = url
    })),
    Promise.resolve(null),
  )
}

export function unlockArtUrls(code: string, cg: boolean): string[] {
  const base = `/assets/heroines/${code}`
  return [...(cg ? [`${base}/unlock.webp`] : []), `${base}/standing.webp`, `${base}/standing.svg`]
}
