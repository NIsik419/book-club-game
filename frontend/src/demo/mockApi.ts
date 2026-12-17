import { apiUrl } from '../api/client'
import type {
  BookmarkLogView, BookSearchItem, BookSearchResponse, BuyResponse, CardCollection, CardView, ChatMessage, ChooseResponse, GenreScore, HeroineCards, HeroineDetail,
  HeroineState, Me, ReadingLogResponse, ReadingLogSummary, RecommendationCard, RecommendationResponse, RecommendedBook, ReflectionDetail, ReflectionResponse, RegisterBookResponse, ReplyLine, ShopItemView, ShopResponse, UserBook,
  UserBookStatus,
} from '../api/types'

/**
 * 데모 모드 전용 가짜 백엔드. window.fetch 를 감싸서 /api 요청만 여기서 답한다.
 * 규칙은 백엔드와 같게 맞춤 (책 1권 15점, 해금 문턱 30점, 호감도 단계 0/10/25/45/70/100).
 * 데모라서 처음부터 장르마다 22점씩 깔아 둬서 책 한 권이면 (같은 날 두 번째 책 8점이어도) 바로 부원이 합류함.
 * 속도 조절 (backend PacingPolicy): 같은 날 두 번째 책부터 장르 점수·독후감 호감도 절반, "오늘 읽었어" 기록 +1(메모 +1).
 * 주간 상한(14)과 단계 날짜 조건(45/70/100 = 합류 후 21/42/63일)은 데모에선 뺌: 데모는 몇 분 만에 끝까지 보는 용도라서.
 * 상태는 이 브라우저의 localStorage 에만 저장 (bookclub.demo.state).
 */

const STATE_KEY = 'bookclub.demo.state'
const POINTS_PER_BOOK = 15
const THRESHOLD = 30
const NEAR_RATIO = 0.8
const DEMO_START_SCORE = 22
// backend PacingPolicy 와 같게
const SAME_DAY_FACTOR = 0.5
const LOG_AFFECTION = 1
const LOG_MEMO_BONUS = 1
const LOG_MEMO_MIN = 5
const LOG_GENRE_POINTS = 1
const LOG_GENRE_CAP_PER_BOOK = 10
/** 오늘 n번째(0부터)면 첫 번째는 그대로, 그 뒤는 절반 (올림, 최소 1) */
const sameDay = (amount: number, nthToday: number) =>
  nthToday <= 0 || amount <= 0 ? amount : Math.max(1, Math.ceil(amount * SAME_DAY_FACTOR))

// ---- 고정 데이터 (backend DataSeeder / AffectionStage / CardCatalog / StubBookClient 와 같게)

interface GenreDef { code: string; name: string; hint: string; color: string }
const GENRES: GenreDef[] = [
  { code: 'LITERATURE', name: '문학·고전', hint: '부장이 아끼는 고전 문학', color: '#8b5e3c' },
  { code: 'MYSTERY', name: '추리', hint: '범인은 이 안에 있다… 추리 소설을 읽어 보자', color: '#4a5a8a' },
  { code: 'SF_FANTASY', name: 'SF·판타지', hint: '별과 마법 사이 어딘가', color: '#d0679a' },
  { code: 'ESSAY_POETRY', name: '에세이·시', hint: '조용한 문장을 좋아하는 누군가', color: '#6aa37a' },
  { code: 'HUMANITIES_SCIENCE', name: '인문·과학', hint: '질문이 많은 사람에게 끌린대', color: '#3f8fa6' },
  { code: 'HISTORY_ART', name: '역사·예술', hint: '오래된 그림과 연표를 사랑하는 부원', color: '#b08a3e' },
  { code: 'SUBCULTURE', name: '만화·라노벨·웹소설', hint: '동아리방 구석, 만화책 탑 뒤에…', color: '#9b6fd1' },
  { code: 'BUSINESS_SELFHELP', name: '경제경영·자기계발', hint: '다이어리가 빼곡한 계획파', color: '#c9733c' },
]
const genreOf = (code: string) => GENRES.find((g) => g.code === code)!

interface HeroineDef {
  code: string; name: string; title: string | null; genre: string; personality: string; greeting: string
  story: string[]; replies: string[]
}
const HEROINES: HeroineDef[] = [
  {
    code: 'seoha', name: '윤서하', title: '부장', genre: 'LITERATURE',
    personality: '늘 실눈으로 웃는 다정한 언니 같은 부장. 느긋하지만 책 얘기엔 진심. 고전 문학을 사랑함.',
    greeting: '오늘은 어떤 책이랑 같이 왔어?',
    story: ['서하|어서 와, 신입! 독서 동아리에 온 걸 환영해.', '서하|나는 부장 윤서하. 고전 문학을 제일 좋아해.'],
    replies: ['후후, 그 얘기 좀 더 해 줄래? 차라도 한 잔 하면서.', '그 문장 나도 밑줄 그어 뒀어. 우리 통하는 데가 있네.', '천천히 읽어도 괜찮아. 책은 도망 안 가니까.'],
  },
  {
    code: 'chaerin', name: '한채린', title: null, genre: 'MYSTERY',
    personality: '논리적이고 날카로운 추리 소설 마니아. 상대를 관찰하고 추리하는 걸 즐김.',
    greeting: '흠… 오늘 너, 뭔가 숨기는 게 있지?',
    story: ['???|잠깐. 너, 그 책 반납일 지났지?', '채린|…농담이야. 책 고르는 손을 보면 대충 알 수 있거든.'],
    replies: ['흠, 그 말투. 범인 이미 짐작했다는 얼굴인데?', '단서는 3장에 다 나와 있었어. 다시 읽어 봐.', '좋아, 네 추리 들어 줄게. 근거부터 말해 봐.'],
  },
  {
    code: 'ara', name: '서아라', title: null, genre: 'SF_FANTASY',
    personality: '핑크머리에 장난기 많은 SF·판타지 덕후. 텐션이 높고 까불지만 상상력이 풍부함.',
    greeting: '야야, 오늘 외계인 나오는 책 읽을래?',
    story: ['???|우와! 신입이다, 신입!', '아라|나 서아라! SF랑 판타지라면 뭐든 물어봐.'],
    replies: ['헐 대박, 그거 완전 내 취향이잖아!', '만약 우리가 그 행성에 떨어지면? 생각만 해도 두근거려!', '헤헤, 다음엔 내가 아끼는 은하 책 빌려줄게.'],
  },
  {
    code: 'jiwoo', name: '민지우', title: null, genre: 'ESSAY_POETRY',
    personality: '수줍음 많고 조용한 에세이·시 담당. 말수는 적지만 문장 하나하나를 소중히 여김.',
    greeting: '저, 저기… 오늘 읽은 문장 중에 좋은 거 있었어요?',
    story: ['???|아… 죄, 죄송해요. 여기 앉으시는 줄 몰랐어요.', '지우|민지우예요. 에세이랑 시를… 좋아해요.'],
    replies: ['아… 그 문장, 저도 오래 들여다봤어요.', '말해 줘서… 고마워요. 조금 따뜻해졌어요.', '그럼, 저도 하나 알려 드릴까요? 좋아하는 구절.'],
  },
  {
    code: 'soeun', name: '백소은', title: null, genre: 'HUMANITIES_SCIENCE',
    personality: '쿨데레. 인문·과학 담당으로 말투는 건조하지만 은근히 챙겨 줌.',
    greeting: '…왔어? 앉아. 오늘 읽을 거 정했어?',
    story: ['???|그 책, 3장부터 읽어도 돼. 앞부분은 배경 설명이라.', '소은|백소은. 인문이랑 과학 담당.'],
    replies: ['…그건 가설이지 결론이 아니야. 근데 나쁘지 않네.', '궁금하면 찾아보면 돼. 같이 봐 줄 수도 있고.', '딱히 칭찬하는 건 아니야. 그냥, 잘 읽었다고.'],
  },
  {
    code: 'history', name: '(가칭) 역사예술 부원', title: null, genre: 'HISTORY_ART',
    personality: '[이름·성격 미정] 역사와 예술을 좋아하는 부원.', greeting: '[미정] 로비 대사',
    story: ['???|[첫 만남 스토리 미정]'],
    replies: ['그 시대 그림을 보면 사람들 마음이 보여.', '연표로 정리해 보면 훨씬 재밌어져.'],
  },
  {
    code: 'otaku', name: '(가칭) 오타쿠 부원', title: null, genre: 'SUBCULTURE',
    personality: '[이름 미정] 만화·라노벨·웹소설 덕후. 평소엔 피곤해 보이다가 좋아하는 얘기만 나오면 눈이 반짝임.',
    greeting: '[미정] 로비 대사',
    story: ['???|[첫 만남 스토리 미정]'],
    replies: ['잠깐, 그 장면 얘기하는 거야? 나 그거 열 번 봤어.', '…졸려. 근데 그 작품 얘기면 밤새 할 수 있어.'],
  },
  {
    code: 'business', name: '(가칭) 경제경영 부원', title: null, genre: 'BUSINESS_SELFHELP',
    personality: '[이름·성격 미정] 경제경영·자기계발 담당 계획파 부원.', greeting: '[미정] 로비 대사',
    story: ['???|[첫 만남 스토리 미정]'],
    replies: ['좋아, 그럼 이번 주 독서 목표부터 정해 보자.', '작은 습관이 쌓이면 결국 크게 바뀌어.'],
  },
]
const heroineDef = (code: string) => HEROINES.find((h) => h.code === code)

const STAGES = [
  { threshold: 0, label: '처음 만난 사이', rarity: null, unlocks: [] as string[] },
  { threshold: 10, label: '아는 부원', rarity: 'R', unlocks: ['로비 대사가 늘어나요'] },
  { threshold: 25, label: '책 친구', rarity: 'R', unlocks: ['이 부원이 책을 추천해 줘요'] },
  { threshold: 45, label: '독서 메이트', rarity: 'SR', unlocks: ['사복 의상', '개인 이벤트 1: 같이 서점 가기'] },
  { threshold: 70, label: '특별한 사이', rarity: 'SR', unlocks: ['이름으로 불러 줘요', '개인 이벤트 2: 동아리방에 단둘이'] },
  { threshold: 100, label: '둘도 없는 사이', rarity: 'SAR', unlocks: ['특별 의상', '마지막 이벤트'] },
] as const
const stageOf = (affection: number) => {
  let n = 0
  STAGES.forEach((s, i) => { if (affection >= s.threshold) n = i })
  return n
}

const COMMON_CARDS: [string, string][] = [
  ['동아리방의 오후', '오늘도 왔네. 자리 맡아 뒀어.'],
  ['추천 메모', '다음 책은 내가 골라 줄게. 기대해도 돼.'],
  ['서점 나들이', '여기 오면 시간 가는 줄 모르겠어. 너도 그렇지?'],
  ['단둘의 동아리방', '다들 갔네. …조금만 더 얘기하다 갈래?'],
  ['너에게 건네는 책', '이 책, 너한테 제일 먼저 주고 싶었어.'],
]
const CHAERIN_CARDS: [string, string, string | null][] = [
  ['관찰 개시', '흠, 또 왔네. 네 독서 패턴, 슬슬 보이기 시작했어.', '/assets/heroines/chaerin/standing.webp'],
  ['추리 노트', '다음 책은 내가 골라 줄게. 결말은 절대 먼저 말 안 해.', '/assets/heroines/chaerin/standing.webp'],
  ['서점의 탐정', '이 서점 추리 코너 동선은 다 외웠어. 따라와.', null],
  ['단서는 너', '요즘 제일 궁금한 미스터리가 하나 있어. …너야.', null],
  ['마지막 페이지', '트릭은 다 풀었어. 남은 건 네 대답 하나뿐이야.', '/assets/heroines/chaerin/unlock.webp'],
]
function cardDef(heroine: string, stage: number): { title: string; quote: string; art: string | null } {
  if (heroine === 'chaerin') {
    const [title, quote, art] = CHAERIN_CARDS[stage - 1]
    return { title, quote, art }
  }
  const [title, quote] = COMMON_CARDS[stage - 1]
  return { title, quote, art: null }
}

interface BookDef { isbn13: string; title: string; author: string; category: string }
const BOOKS: BookDef[] = [
  ['9790000000011', '데미안', '헤르만 헤세', '국내도서>소설/시/희곡>독일소설'],
  ['9790000000012', '이방인', '알베르 카뮈', '국내도서>소설/시/희곡>프랑스소설'],
  ['9790000000013', '논어', '공자', '국내도서>고전>동양고전문학'],
  ['9790000000021', '셜록 홈즈 전집 1', '아서 코난 도일', '국내도서>소설/시/희곡>추리/미스터리소설>영미 추리/미스터리소설'],
  ['9790000000022', '그리고 아무도 없었다', '애거사 크리스티', '국내도서>소설/시/희곡>추리/미스터리소설>영미 추리/미스터리소설'],
  ['9790000000023', '용의자 X의 헌신', '히가시노 게이고', '국내도서>소설/시/희곡>추리/미스터리소설>일본 추리/미스터리소설'],
  ['9790000000031', '삼체', '류츠신', '국내도서>소설/시/희곡>과학소설(SF)>외국 과학소설'],
  ['9790000000032', '우리가 빛의 속도로 갈 수 없다면', '김초엽', '국내도서>소설/시/희곡>과학소설(SF)>한국 과학소설'],
  ['9790000000033', '반지의 제왕 1', 'J.R.R. 톨킨', '국내도서>소설/시/희곡>판타지/환상문학>외국판타지/환상소설'],
  ['9790000000041', '보통의 존재', '이석원', '국내도서>에세이>한국에세이'],
  ['9790000000042', '서른 즈음의 시', '샘플 시인', '국내도서>소설/시/희곡>시>한국시'],
  ['9790000000043', '빛의 한가운데 에세이', '샘플 작가', '국내도서>에세이>사진/그림 에세이'],
  ['9790000000051', '코스모스', '칼 세이건', '국내도서>과학>천문학>천문학 일반'],
  ['9790000000052', '사피엔스', '유발 하라리', '국내도서>인문학>인문 일반'],
  ['9790000000053', '이기적 유전자', '리처드 도킨스', '국내도서>과학>생명과학>생명과학 일반'],
  ['9790000000061', '총, 균, 쇠', '재레드 다이아몬드', '국내도서>역사>세계사>세계사 일반'],
  ['9790000000062', '서양미술사', 'E.H. 곰브리치', '국내도서>예술/대중문화>미술>미술사'],
  ['9790000000071', '샘플 라이트노벨 1권', '샘플 작가', '국내도서>만화>라이트 노벨>라이트 노벨 일반'],
  ['9790000000072', '샘플 판타지 만화 1권', '샘플 작가', '국내도서>만화>판타지만화'],
  ['9790000000073', '귀멸의 칼날 1', '고토게 코요하루', '국내도서>만화>소년만화'],
  ['9790000000081', '부의 추월차선', '엠제이 드마코', '국내도서>경제경영>재테크/투자>재테크/투자 일반'],
  ['9790000000082', '아주 작은 습관의 힘', '제임스 클리어', '국내도서>자기계발>성공>성공학'],
  ['9790000000091', '샘플 요리책', '샘플 작가', '국내도서>요리/살림>집밥'],
].map(([isbn13, title, author, category]) => ({ isbn13, title, author, category }))

/** 가장 긴 접두사가 이김 (백엔드 장르 매핑 시드와 같음) */
const CATEGORY_PREFIX: [string, string][] = [
  ['국내도서>소설/시/희곡', 'LITERATURE'], ['국내도서>고전', 'LITERATURE'],
  ['국내도서>소설/시/희곡>추리/미스터리소설', 'MYSTERY'], ['국내도서>소설/시/희곡>과학소설(SF)', 'SF_FANTASY'],
  ['국내도서>소설/시/희곡>판타지/환상문학', 'SF_FANTASY'], ['국내도서>소설/시/희곡>시', 'ESSAY_POETRY'],
  ['국내도서>에세이', 'ESSAY_POETRY'], ['국내도서>인문학', 'HUMANITIES_SCIENCE'], ['국내도서>과학', 'HUMANITIES_SCIENCE'],
  ['국내도서>사회과학', 'HUMANITIES_SCIENCE'], ['국내도서>역사', 'HISTORY_ART'], ['국내도서>예술/대중문화', 'HISTORY_ART'],
  ['국내도서>만화', 'SUBCULTURE'], ['국내도서>라이트 노벨', 'SUBCULTURE'], ['국내도서>장르소설', 'SUBCULTURE'],
  ['국내도서>경제경영', 'BUSINESS_SELFHELP'], ['국내도서>자기계발', 'BUSINESS_SELFHELP'],
]
function genreForCategory(category: string): string | null {
  let best: [string, string] | null = null
  for (const m of CATEGORY_PREFIX) {
    if (category.startsWith(m[0]) && (!best || m[0].length > best[0].length)) best = m
  }
  return best ? best[1] : null
}

// ---- 상태

interface HeroineRow { unlocked: boolean; main: boolean; firstMeetSeen: boolean; affection: number }
interface CardRow { obtainedAt: string; seen: boolean }
interface ShelfRow {
  id: number; isbn13: string; status: UserBookStatus; rating: number | null; review: string | null
  pointsEarned: number; readAt: string | null; recommendedBy: string | null; createdAt: string
}
type Tone = 'DEEP' | 'QUESTION' | 'PLAYFUL' | 'PERSONAL' | 'CHALLENGE'
interface ReflectionRow {
  id: number; userBookId: number; heroine: string; text: string; skipped: boolean
  lines: ReplyLine[]; choices: { tone: Tone; text: string; reaction: ReplyLine }[]
  chosen: number | null; delta: number | null
  /** 고른 날 (하루 상한 계산용) */
  day?: string
}
interface LogRow {
  id: number; userBookId: number; day: string; memo: string | null
  heroine: string | null; affection: number; genrePoints: number
}
interface DemoState {
  reflections: ReflectionRow[]
  logs: LogRow[]
  bookmarks: number
  bookmarkLogs: BookmarkLogView[]
  me: { id: number; email: string; nickname: string; prologueSeen: boolean; tutorialDone: boolean } | null
  scores: Record<string, number>
  heroines: Record<string, HeroineRow>
  shelf: ShelfRow[]
  chat: Record<string, ChatMessage[]>
  cards: Record<string, CardRow>
  seq: number
}

const DEMO_SHOP_ITEMS: ShopItemView[] = [
  { id: 'history-log', name: '책갈피 기록장', description: '책갈피를 모으고 쓴 기록을 한눈에 볼 수 있어요.', price: 0, enabled: true },
  { id: 'extra-chat', name: '대화 한 번 더', description: '부원과 대화를 한 번 더 이어갈 수 있어요.', price: 3, enabled: false },
  { id: 'lobby-bg', name: '로비 배경 바꾸기', description: '동아리방 분위기를 다른 시간대 배경으로 바꿔요.', price: 10, enabled: false },
  { id: 'casual-preview', name: '부원 사복 미리보기', description: '부원의 사복 일러스트를 미리 구경할 수 있어요.', price: 15, enabled: false },
]

function freshState(): DemoState {
  const yesterday = new Date(Date.now() - 86400_000).toISOString().slice(0, 19)
  const twoDaysAgo = new Date(Date.now() - 2 * 86400_000).toISOString().slice(0, 19)
  return {
    me: null,
    scores: Object.fromEntries(GENRES.map((g) => [g.code, DEMO_START_SCORE])),
    heroines: Object.fromEntries(HEROINES.map((h) => [h.code, {
      unlocked: h.code === 'seoha', main: h.code === 'seoha', firstMeetSeen: h.code === 'seoha',
      // 서하는 1단계 카드를 바로 볼 수 있게 호감도 12로 시작
      affection: h.code === 'seoha' ? 12 : 0,
    }])),
    shelf: [],
    chat: {},
    cards: {},
    reflections: [],
    logs: [],
    bookmarks: 4,
    bookmarkLogs: [
      { id: 2, amount: 1, reason: '윤서하 · 오늘 읽었어 넘친 호감도', createdAt: yesterday },
      { id: 1, amount: 3, reason: '윤서하 · 독후감 넘친 호감도', createdAt: twoDaysAgo },
    ],
    seq: 10,
  }
}

let state: DemoState = load()

function load(): DemoState {
  try {
    const raw = localStorage.getItem(STATE_KEY)
    if (raw) return { ...freshState(), ...JSON.parse(raw) }
  } catch { /* 망가졌으면 새로 */ }
  return freshState()
}
const save = () => localStorage.setItem(STATE_KEY, JSON.stringify(state))
const nextId = () => state.seq++
const now = () => new Date().toISOString().slice(0, 19)

/** 데모 처음부터 다시 (상태 + 토큰 지움) */
export function resetDemo() {
  state = freshState()
  save()
}

// ---- 응답 만들기

class HttpError extends Error {
  constructor(public status: number, public code: string, message: string, public retryAfterSec?: number) { super(message) }
}

const recentDemoChats: number[] = []
function checkDemoRateLimit(text: string): Response | null {
  const nowMs = Date.now()
  while (recentDemoChats.length > 0 && nowMs - recentDemoChats[0] > 10_000) recentDemoChats.shift()
  if (text.includes('429') || recentDemoChats.length >= 3) {
    return json(429, {
      code: 'LLM_BUSY',
      retryAfterSec: 5,
      message: '지금 부원들이 다른 책 얘기로 바빠요. 잠시 뒤 다시 말해 줘요.',
    })
  }
  recentDemoChats.push(nowMs)
  return null
}

function meView(): Me {
  const m = state.me
  if (!m) throw new HttpError(401, 'UNAUTHORIZED', '다시 로그인해 주세요.')
  const read = state.shelf.filter((b) => b.status === 'READ').length
  const rank = read >= 40 ? '명예 부원' : read >= 20 ? '책벌레' : read >= 10 ? '열혈 부원' : read >= 3 ? '정회원' : '신입'
  const main = Object.entries(state.heroines).find(([, h]) => h.main)?.[0] ?? null
  return { ...m, rank, booksRead: read, mainHeroineCode: main, bookmarks: state.bookmarks ?? 0 }
}

function shopView(): ShopResponse {
  return {
    bookmarks: state.bookmarks ?? 0,
    items: DEMO_SHOP_ITEMS,
    history: [...(state.bookmarkLogs ?? [])],
  }
}

function buyShopItem(itemId: string): BuyResponse {
  const item = DEMO_SHOP_ITEMS.find((x) => x.id === itemId)
  if (!item) throw new HttpError(404, 'SHOP_ITEM_NOT_FOUND', '없는 상점 항목이에요.')
  if (!item.enabled) throw new HttpError(400, 'SHOP_ITEM_DISABLED', '아직 준비 중인 항목이에요.')
  if (item.price > 0) {
    if ((state.bookmarks ?? 0) < item.price) {
      throw new HttpError(400, 'NOT_ENOUGH_BOOKMARKS', '책갈피가 부족해요.')
    }
    state.bookmarks -= item.price
    state.bookmarkLogs = [
      { id: nextId(), amount: -item.price, reason: `${item.name} 사용`, createdAt: now() },
      ...(state.bookmarkLogs ?? []),
    ]
    save()
  }
  return { itemId: item.id, itemName: item.name, spent: item.price, bookmarks: state.bookmarks ?? 0 }
}

function heroineState(code: string): HeroineState {
  const d = heroineDef(code)!
  const row = state.heroines[code]
  const g = genreOf(d.genre)
  const score = state.scores[d.genre] ?? 0
  const stage = stageOf(row.affection)
  const progress = row.unlocked ? 1 : Math.min(1, score / THRESHOLD)
  return {
    code, name: row.unlocked ? d.name : null, title: d.title, genreCode: g.code, genreName: g.name, genreHint: g.hint,
    unlocked: row.unlocked, main: row.main, firstMeetSeen: row.firstMeetSeen, affection: row.affection,
    stage, stageName: STAGES[stage].label, nextStageAt: STAGES[stage + 1]?.threshold ?? null,
    genreScore: score, threshold: THRESHOLD, progress,
    nearUnlock: !row.unlocked && score < THRESHOLD && progress >= NEAR_RATIO,
    greeting: row.unlocked ? d.greeting : null,
  }
}

function requireUnlocked(code: string) {
  const row = state.heroines[code]
  if (!row) throw new HttpError(404, 'HEROINE_NOT_FOUND', '그런 부원은 없어요.')
  if (!row.unlocked) throw new HttpError(400, 'HEROINE_LOCKED', '아직 합류하지 않은 부원이에요.')
  return row
}

function bookDef(isbn: string) {
  const b = BOOKS.find((x) => x.isbn13 === isbn)
  if (!b) throw new HttpError(404, 'BOOK_NOT_FOUND', '책 정보를 찾지 못했어요.')
  return b
}

function userBookView(r: ShelfRow): UserBook {
  const b = bookDef(r.isbn13)
  const gc = genreForCategory(b.category)
  return {
    id: r.id, isbn13: b.isbn13, title: b.title, author: b.author, publisher: '샘플출판사', coverUrl: null,
    genreCode: gc, genreName: gc ? genreOf(gc).name : null, status: r.status, rating: r.rating, review: r.review,
    pointsEarned: r.pointsEarned, readAt: r.readAt, recommendedBy: r.recommendedBy,
    description: '데모용 샘플 책이에요.',
  }
}

/** 지금 호감도 단계까지의 카드 중 없는 것 채우기 */
function syncCards() {
  for (const [code, row] of Object.entries(state.heroines)) {
    if (!row.unlocked) continue
    for (let s = 1; s <= stageOf(row.affection); s++) {
      const key = `${code}-${s}`
      if (!state.cards[key]) state.cards[key] = { obtainedAt: now(), seen: false }
    }
  }
}

function cardView(heroine: string, stage: number): CardView {
  const code = `${heroine}-${stage}`
  const owned = state.cards[code]
  const row = state.heroines[heroine]
  const d = heroineDef(heroine)!
  const def = cardDef(heroine, stage)
  const st = STAGES[stage]
  return {
    code, heroineCode: heroine, heroineName: row.unlocked ? d.name : null, genreCode: d.genre,
    stage, stageName: st.label, threshold: st.threshold, rarity: st.rarity as CardView['rarity'], unlocks: [...st.unlocks],
    owned: !!owned, isNew: !!owned && !owned.seen, obtainedAt: owned?.obtainedAt ?? null,
    title: owned ? def.title : null, quote: owned ? def.quote : null, art: owned ? def.art : null,
  }
}

function collection(): CardCollection {
  syncCards()
  save()
  const heroines: HeroineCards[] = HEROINES.map((d) => {
    const row = state.heroines[d.code]
    const stage = stageOf(row.affection)
    return {
      heroineCode: d.code, heroineName: row.unlocked ? d.name : null, genreCode: d.genre, unlocked: row.unlocked,
      affection: row.affection, stage, stageName: STAGES[stage].label,
      nextThreshold: STAGES[stage + 1]?.threshold ?? null,
      cards: [1, 2, 3, 4, 5].map((s) => cardView(d.code, s)),
    }
  })
  return { owned: Object.keys(state.cards).length, total: HEROINES.length * 5, heroines }
}

function register(body: { isbn13: string; rating: number; review?: string }): RegisterBookResponse {
  const b = bookDef(body.isbn13)
  let row = state.shelf.find((r) => r.isbn13 === b.isbn13)
  if (row?.status === 'READ') throw new HttpError(409, 'ALREADY_READ', '이미 등록한 책이에요.')
  const gc = genreForCategory(b.category)
  const today = now().slice(0, 10)
  const nthToday = state.shelf.filter((r) => r.status === 'READ' && r.readAt?.slice(0, 10) === today).length
  const points = gc ? sameDay(POINTS_PER_BOOK, nthToday) : 0
  if (!row) {
    row = { id: nextId(), isbn13: b.isbn13, status: 'WANT_TO_READ', rating: null, review: null, pointsEarned: 0,
      readAt: null, recommendedBy: null, createdAt: now() }
    state.shelf.push(row)
  }
  Object.assign(row, { status: 'READ', rating: body.rating, review: body.review?.trim() || null, pointsEarned: points,
    readAt: now() })
  if (!gc) {
    save()
    return { userBook: userBookView(row), genreCode: null, genreName: null, pointsAdded: 0, scoreBefore: 0, scoreAfter: 0,
      threshold: THRESHOLD, unlockedHeroines: [] }
  }
  const { before, after, unlocked } = addGenrePoints(gc, points)
  save()
  return {
    userBook: userBookView(row), genreCode: gc, genreName: genreOf(gc).name, pointsAdded: points,
    scoreBefore: before, scoreAfter: after, threshold: THRESHOLD, unlockedHeroines: unlocked,
  }
}

/** 장르 점수 더하고, 문턱 넘으면 그 장르 부원 합류 */
function addGenrePoints(gc: string, points: number) {
  const before = state.scores[gc] ?? 0
  const after = before + points
  state.scores[gc] = after
  const joined = after >= THRESHOLD
    ? HEROINES.filter((h) => h.genre === gc && !state.heroines[h.code].unlocked)
    : []
  joined.forEach((h) => { state.heroines[h.code].unlocked = true })
  const unlocked = joined.map((h) => ({
    code: h.code, name: h.name, title: h.title, genreName: genreOf(h.genre).name, firstMeetStory: h.story,
  }))
  return { before, after, unlocked }
}

// ---- "오늘 읽었어" 기록 (읽는 중인 책에 하루 한 번)

function anyShelfRow(userBookId: number) {
  const row = state.shelf.find((r) => r.id === userBookId)
  if (!row) throw new HttpError(404, 'USER_BOOK_NOT_FOUND', '서재에 없는 책이에요.')
  return row
}

function logReading(userBookId: number, rawMemo: unknown): ReadingLogResponse {
  const row = anyShelfRow(userBookId)
  if (row.status === 'READ') throw new HttpError(400, 'BOOK_ALREADY_READ', '다 읽은 책은 독후감으로 남겨 주세요.')
  const memo = typeof rawMemo === 'string' && rawMemo.trim() ? rawMemo.trim().slice(0, 100) : null
  const today = now().slice(0, 10)
  const logDays = () => state.logs.filter((l) => l.userBookId === userBookId).length
  const existing = state.logs.find((l) => l.userBookId === userBookId && l.day === today)
  const base = { bookmarksEarned: 0, gateOpensInDays: null, unlockedHeroines: [] }
  if (existing) {
    return { ...base, logId: existing.id, alreadyLoggedToday: true, rewarded: false, logDays: logDays(),
      heroineCode: existing.heroine, affectionDelta: 0, affectionAfter: existing.heroine ? state.heroines[existing.heroine].affection : 0,
      genreCode: null, genrePointsAdded: 0, genreScoreAfter: 0 }
  }
  // 점수는 사람당 하루 한 번 (다른 책 기록은 남기기만)
  const rewardedToday = state.logs.some((l) => l.day === today && l.heroine != null)
  const log: LogRow = { id: nextId(), userBookId, day: today, memo, heroine: null, affection: 0, genrePoints: 0 }
  state.logs.push(log)
  if (rewardedToday) {
    save()
    return { ...base, logId: log.id, alreadyLoggedToday: false, rewarded: false, logDays: logDays(),
      heroineCode: null, affectionDelta: 0, affectionAfter: 0, genreCode: null, genrePointsAdded: 0, genreScoreAfter: 0 }
  }
  const heroine = receiverFor(row.isbn13)
  const gain = LOG_AFFECTION + (memo && memo.length >= LOG_MEMO_MIN ? LOG_MEMO_BONUS : 0)
  const h = state.heroines[heroine]
  h.affection += gain
  Object.assign(log, { heroine, affection: gain })
  const gc = genreForCategory(bookDef(row.isbn13).category)
  let genrePoints = 0
  let scoreAfter = 0
  let unlocked: ReadingLogResponse['unlockedHeroines'] = []
  if (gc) {
    const already = state.logs.filter((l) => l.userBookId === userBookId).reduce((a, l) => a + l.genrePoints, 0)
    genrePoints = Math.max(0, Math.min(LOG_GENRE_POINTS, LOG_GENRE_CAP_PER_BOOK - already))
    log.genrePoints = genrePoints
    const r = addGenrePoints(gc, genrePoints)
    scoreAfter = r.after
    unlocked = r.unlocked
  }
  syncCards()
  save()
  return { ...base, logId: log.id, alreadyLoggedToday: false, rewarded: true, logDays: logDays(), heroineCode: heroine,
    affectionDelta: gain, affectionAfter: h.affection, genreCode: gc, genrePointsAdded: genrePoints,
    genreScoreAfter: scoreAfter, unlockedHeroines: unlocked }
}

function readingLogs(userBookId: number): ReadingLogSummary {
  anyShelfRow(userBookId)
  const mine = state.logs.filter((l) => l.userBookId === userBookId).slice().reverse()
  const today = now().slice(0, 10)
  return { logDays: mine.length, loggedToday: mine.some((l) => l.day === today),
    recent: mine.slice(0, 5).map((l) => ({ day: l.day, memo: l.memo })) }
}

function wantToRead(body: { isbn13: string; recommendedBy?: string }): UserBook {
  const b = bookDef(body.isbn13)
  if (state.shelf.some((r) => r.isbn13 === b.isbn13)) throw new HttpError(409, 'ALREADY_ON_SHELF', '이미 서재에 있는 책이에요.')
  const row: ShelfRow = { id: nextId(), isbn13: b.isbn13, status: 'WANT_TO_READ', rating: null, review: null,
    pointsEarned: 0, readAt: null, recommendedBy: body.recommendedBy ?? null, createdAt: now() }
  state.shelf.push(row)
  save()
  return userBookView(row)
}

const DEMO_SEARCH_PAGE_SIZE = 8

function search(q: string, rawPage = 1): BookSearchResponse {
  const page = Math.max(1, Math.min(50, Math.floor(Number(rawPage) || 1)))
  const query = q.toLowerCase().trim()
  if (!query) return { items: [], page, isEnd: true }
  // 장르 이름으로도 찾히게 ("추리", "소설", "에세이", "만화" 등). 2~3페이지 테스트가 쉽도록 페이지당 8권
  const all: BookSearchItem[] = BOOKS.filter((b) => {
    const gc = genreForCategory(b.category)
    const gname = gc ? genreOf(gc).name.toLowerCase() : ''
    return b.title.toLowerCase().includes(query) || b.author.toLowerCase().includes(query)
      || b.category.toLowerCase().includes(query) || gname.includes(query)
  }).map((b) => {
    const gc = genreForCategory(b.category)
    return {
      isbn13: b.isbn13, title: b.title, author: b.author, publisher: '샘플출판사', coverUrl: null, categoryName: b.category,
      genreCode: gc, genreName: gc ? genreOf(gc).name : null,
      alreadyRead: state.shelf.some((r) => r.isbn13 === b.isbn13 && r.status === 'READ'),
    }
  })
  const from = (page - 1) * DEMO_SEARCH_PAGE_SIZE
  const items = all.slice(from, from + DEMO_SEARCH_PAGE_SIZE)
  const isEnd = from + items.length >= all.length || page >= 50
  return { items, page, isEnd }
}

function genreScores(): GenreScore[] {
  return GENRES.map((g) => {
    const score = state.scores[g.code] ?? 0
    const progress = Math.min(1, score / THRESHOLD)
    return { code: g.code, name: g.name, color: g.color, score, threshold: THRESHOLD, progress,
      nearUnlock: score < THRESHOLD && progress >= NEAR_RATIO }
  })
}

function recommend(code: string): RecommendationCard | null {
  const d = heroineDef(code)!
  const mine = new Set(state.shelf.map((r) => r.isbn13))
  const b = BOOKS.find((x) => genreForCategory(x.category) === d.genre && !mine.has(x.isbn13))
  return b ? { isbn13: b.isbn13, title: b.title, author: b.author, coverUrl: null, genreName: genreOf(d.genre).name,
    recommendedBy: code } : null
}

/** 추천 10권 (요즘 인기 3권 + 취향 7권). 백엔드 RecommendationDtos.RecommendationResponse 와 같은 구조 */
function recommendations(): RecommendationResponse {
  const mine = new Set(state.shelf.map((r) => r.isbn13))
  const pool = BOOKS.filter((b) => !mine.has(b.isbn13))
  const candidates = pool.length >= 10 ? pool : [...pool, ...BOOKS.filter((b) => mine.has(b.isbn13))]

  const popularIsbns = ['9790000000031', '9790000000052', '9790000000082']
  const popularRaw = popularIsbns
    .map((id) => candidates.find((b) => b.isbn13 === id))
    .filter((b): b is BookDef => !!b)
  while (popularRaw.length < 3 && popularRaw.length < candidates.length) {
    const next = candidates.find((b) => !popularRaw.includes(b))
    if (!next) break
    popularRaw.push(next)
  }
  const popularSet = new Set(popularRaw.map((b) => b.isbn13))

  const tasteRaw = candidates
    .filter((b) => !popularSet.has(b.isbn13))
    .sort((a, b) => {
      const ga = genreForCategory(a.category)
      const gb = genreForCategory(b.category)
      return (gb ? state.scores[gb] ?? 0 : 0) - (ga ? state.scores[ga] ?? 0 : 0)
    })
    .slice(0, 10 - popularRaw.length)

  const toItem = (b: BookDef, slot: 'POPULAR' | 'TASTE'): RecommendedBook => {
    const gc = genreForCategory(b.category)
    const gname = gc ? genreOf(gc).name : null
    const recBy = receiverFor(b.isbn13)
    const reason = slot === 'POPULAR'
      ? '요즘 도서관에서 많이 찾는 책이에요'
      : gname
        ? `${gname} 취향에 잘 맞을 것 같아요`
        : '기분 전환으로 읽기 좋은 책이에요'
    return {
      isbn13: b.isbn13,
      title: b.title,
      author: b.author,
      publisher: '샘플출판사',
      coverUrl: null,
      genreCode: gc,
      genreName: gname,
      recommendedBy: recBy,
      slot,
      reason,
    }
  }

  const popularBooks = popularRaw.map((b) => toItem(b, 'POPULAR'))
  const tasteBooks = tasteRaw.map((b) => toItem(b, 'TASTE'))
  return { books: [...popularBooks, ...tasteBooks], popularCount: popularBooks.length }
}

// ---- 대화 (SSE 흉내)

function chatStream(code: string, content: string): Response {
  const row = requireUnlocked(code)
  const d = heroineDef(code)!
  const list = (state.chat[code] ??= [])
  list.push({ id: nextId(), role: 'USER', content, createdAt: now() })
  const wantsRec = content.includes('추천')
  const card = wantsRec ? recommend(code) : null
  const reply = wantsRec
    ? (card ? '좋아, 내가 아끼는 책 하나 골라 줄게. 아래 카드 확인해 봐!' : '음, 지금은 더 추천할 책이 없네. 다 읽었구나!')
    : d.replies[(list.length / 2 | 0) % d.replies.length]
  const msg: ChatMessage = { id: nextId(), role: 'HEROINE', content: reply, createdAt: now() }
  list.push(msg)
  // 데모라 대화마다 호감도 +2 (진짜 서버는 하루 첫 대화 +1, 주 공급원은 독후감)
  row.affection += 2
  syncCards()
  save()

  const enc = new TextEncoder()
  const events: string[] = []
  for (let i = 0; i < reply.length; i += 3) events.push(`event:chunk\ndata:${reply.slice(i, i + 3)}\n\n`)
  if (card) events.push(`event:recommendation\ndata:${JSON.stringify(card)}\n\n`)
  events.push(`event:done\ndata:${JSON.stringify(msg)}\n\n`)
  const body = new ReadableStream<Uint8Array>({
    async start(controller) {
      await sleep(350)
      for (const e of events) {
        controller.enqueue(enc.encode(e))
        await sleep(40)
      }
      controller.close()
    },
  })
  return new Response(body, { status: 200, headers: { 'Content-Type': 'text/event-stream' } })
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

// ---- 라우팅

type Handler = (m: RegExpMatchArray, body: any, url: URL) => unknown
// ---- 독후감 → 답장 + 선택지 3개 → 호감도 (backend ReflectionService / AffectionPolicy 와 같은 규칙, 대사는 고정)

const TONES: Tone[] = ['DEEP', 'QUESTION', 'PLAYFUL', 'PERSONAL', 'CHALLENGE']
/** 말투 선호표 (AffectionPolicy.TONE_WEIGHTS 와 같음) */
const TONE_WEIGHTS: Record<string, number[]> = {
  seoha: [3, 1, 1, 2, 1], chaerin: [1, 2, 1, 0, 3], ara: [1, 2, 3, 1, 0], jiwoo: [2, 1, -1, 3, -1],
  soeun: [1, 3, -1, 0, 2], history: [2, 3, 0, 1, 1], otaku: [2, 1, 2, 3, 1], business: [1, 1, 0, 2, 2],
}
const toneWeight = (h: string, t: Tone) => (TONE_WEIGHTS[h] ?? [1, 1, 1, 1, 1])[TONES.indexOf(t)]
const DAILY_CAP = 10
const SKIP_MAX = 2

/** 좋아하는 말투 1 + 보통 1 + 별로 1, 섞어서 */
function pickTones(h: string): Tone[] {
  const rand = <T,>(xs: T[]) => xs[Math.floor(Math.random() * xs.length)]
  const ws = TONES.map((t) => toneWeight(h, t))
  const max = Math.max(...ws)
  const min = Math.min(...ws)
  const liked = rand(TONES.filter((t) => toneWeight(h, t) === max))
  const rest = TONES.filter((t) => t !== liked)
  const disliked = rand(rest.filter((t) => toneWeight(h, t) === min).length ? rest.filter((t) => toneWeight(h, t) === min) : rest)
  const left = rest.filter((t) => t !== disliked)
  const mid = left.filter((t) => toneWeight(h, t) > min && toneWeight(h, t) < max)
  const neutral = rand(mid.length ? mid : left)
  return [liked, neutral, disliked].sort(() => Math.random() - 0.5)
}

/** 호감도는 깎이지 않고 최소 +1 */
const delta = (t: number, fit: number, q: number) => 1 + Math.max(0, Math.min(5, Math.round(t * fit * q)))

/** 데모용 고정 대사 (장르별 맞춤). 진짜 게임에서는 LLM 이 독후감을 읽고 씀 */
type ChoiceTable = Record<Tone, [string, ReplyLine]>
type ChoiceGroup = 'novel' | 'essay' | 'nonfiction'

const WRITTEN_BY_GROUP: Record<ChoiceGroup, ChoiceTable> = {
  novel: {
    DEEP: ['그 장면이 계속 마음에 남아.', { expr: 'smile', text: '응, 거기서 이야기가 확 깊어지지. 나도 한참 멈춰 있었어.' }],
    QUESTION: ['너는 결말 어떻게 읽었어?', { expr: 'normal', text: '음… 나는 열린 결말 쪽으로 읽었어. 다음에 길게 얘기하자.' }],
    PLAYFUL: ['솔직히 중간에 좀 졸았어 ㅋㅋ', { expr: 'surprised', text: '에이, 그래도 끝까지 읽었잖아. 그거면 됐지 뭐.' }],
    PERSONAL: ['읽으면서 내 얘기 같았어.', { expr: 'shy', text: '그런 책 만나면 좀 오래 남지. 말해 줘서 고마워.' }],
    CHALLENGE: ['난 주인공 선택이 좀 이해 안 갔어.', { expr: 'serious', text: '오, 그렇게 볼 수도 있겠다. 어디서부터 걸렸는지 궁금해.' }],
  },
  essay: {
    DEEP: ['한 문장 한 문장이 오래 남더라.', { expr: 'smile', text: '응, 천천히 곱씹게 되는 글이지. 나도 그 부분에 밑줄 그어 뒀어.' }],
    QUESTION: ['너는 제일 마음에 든 구절이 뭐야?', { expr: 'normal', text: '음… 조용한 밤에 다시 펼치고 싶은 페이지가 하나 있어. 다음에 보여 줄게.' }],
    PLAYFUL: ['감성 터져서 창밖만 한참 봤어 ㅋㅋ', { expr: 'surprised', text: '에이, 가끔은 그렇게 멍때리는 시간도 좋지 뭐.' }],
    PERSONAL: ['읽으면서 내 마음 들킨 기분이었어.', { expr: 'shy', text: '그런 문장 만나면 위로가 되지. 말해 줘서 고마워.' }],
    CHALLENGE: ['담담하긴 한데 조금 밋밋한 느낌도 들었어.', { expr: 'serious', text: '그럴 수 있지. 어떤 대목이 아쉬웠는지 궁금해.' }],
  },
  nonfiction: {
    DEEP: ['세상을 보는 관점이 확 달라졌어.', { expr: 'smile', text: '응, 읽고 나면 평소 당연하던 게 다르게 보이지. 나도 그랬어.' }],
    QUESTION: ['책에 나온 생각 중에 뭐가 제일 흥미로웠어?', { expr: 'normal', text: '음… 후반부 사례가 꽤 설득력 있더라. 다음에 같이 짚어 보자.' }],
    PLAYFUL: ['머리 좀 썼더니 당 떨어지네 ㅋㅋ', { expr: 'surprised', text: '하하, 그래도 끝까지 정리하면서 읽었잖아. 대단한걸.' }],
    PERSONAL: ['내 일상에도 바로 써먹어 보고 싶어졌어.', { expr: 'shy', text: '읽은 걸 바로 옮겨 보려는 태도 멋지다. 어땠는지 나중에 알려 줘.' }],
    CHALLENGE: ['저자 논리에 조금 빈틈이 있는 것 같아.', { expr: 'serious', text: '오, 날카로운데? 어느 부분에서 걸렸는지 꼭 들어 보고 싶어.' }],
  },
}

const SKIP_BY_GROUP: Record<ChoiceGroup, ChoiceTable> = {
  novel: {
    DEEP: ['여운이 오래 남는 이야기였어.', { expr: 'smile', text: '그치? 다음에 시간 될 때 어떤 장면이 남았는지 꼭 들려줘.' }],
    QUESTION: ['너도 이 책 읽어 봤어?', { expr: 'normal', text: '응, 나도 읽어 봤어. 같이 얘기해 보면 재밌겠다.' }],
    PLAYFUL: ['솔직히 반은 졸면서 읽었어 ㅋㅋ', { expr: 'surprised', text: '에이, 그래도 끝까지 읽은 게 어디야.' }],
    PERSONAL: ['주인공 감정이 내 얘기 같더라.', { expr: 'shy', text: '그런 책 만나면 좀 오래 남지. 말해 줘서 고마워.' }],
    CHALLENGE: ['기대보다는 전개가 좀 별로였어.', { expr: 'serious', text: '그럴 수도 있지. 어디가 아쉬웠는지는 궁금하네.' }],
  },
  essay: {
    DEEP: ['여운이 오래 남는 분위기였어.', { expr: 'smile', text: '그치? 조용할 때 한 번 더 펼쳐 보기 좋은 책이야.' }],
    QUESTION: ['너도 이 책 좋아하는 구절 있어?', { expr: 'normal', text: '응, 나도 아끼는 페이지가 있어. 다음에 같이 얘기해 보자.' }],
    PLAYFUL: ['커피 마시면서 쉬엄쉬엄 읽었어 ㅋㅋ', { expr: 'surprised', text: '그런 책은 그렇게 천천히 읽는 게 제맛이지.' }],
    PERSONAL: ['요즘 내 기분이랑 딱 맞더라.', { expr: 'shy', text: '딱 맞는 때에 좋은 책을 만났네. 말해 줘서 고마워.' }],
    CHALLENGE: ['기대보다는 조금 잔잔한 편이었어.', { expr: 'serious', text: '그럴 수도 있지. 다음엔 좀 더 선명한 책으로 골라 볼까?' }],
  },
  nonfiction: {
    DEEP: ['생각할 거리가 참 많은 책이었어.', { expr: 'smile', text: '그치? 나중에 어떤 대목이 남았는지 꼭 들려줘.' }],
    QUESTION: ['너도 이 분야 책 자주 읽어?', { expr: 'normal', text: '응, 종종 찾아 읽어. 같이 얘기해 보면 재밌겠다.' }],
    PLAYFUL: ['중간에 어려운 데서 잠깐 멈췄어 ㅋㅋ', { expr: 'surprised', text: '에이, 그래도 완독했잖아. 그거면 충분해.' }],
    PERSONAL: ['요즘 고민하던 거랑 딱 맞닿아 있더라.', { expr: 'shy', text: '그럴 때 만나는 책이 제일 오래 남지. 잘 골랐네.' }],
    CHALLENGE: ['조금 어렵거나 뻔한 부분도 있었어.', { expr: 'serious', text: '그럴 수도 있지. 어디가 아쉬웠는지 다음에 얘기해 보자.' }],
  },
}

function choiceGroupFor(genreCode: string | null): ChoiceGroup {
  if (genreCode === 'ESSAY_POETRY') return 'essay'
  if (genreCode === 'HUMANITIES_SCIENCE' || genreCode === 'HISTORY_ART' || genreCode === 'BUSINESS_SELFHELP') return 'nonfiction'
  return 'novel'
}

function shelfRow(userBookId: number) {
  const row = state.shelf.find((r) => r.id === userBookId)
  if (!row) throw new HttpError(404, 'USER_BOOK_NOT_FOUND', '서재에 없는 책이에요.')
  if (row.status !== 'READ') throw new HttpError(400, 'BOOK_NOT_READ', '다 읽은 책에만 독후감을 쓸 수 있어요.')
  return row
}

/** 그 책 장르 부원이 합류했으면 그 부원, 아니면 서하 */
function receiverFor(isbn: string) {
  const gc = genreForCategory(bookDef(isbn).category)
  const h = HEROINES.find((x) => x.genre === gc && state.heroines[x.code].unlocked)
  return h?.code ?? 'seoha'
}

const reflectionView = (r: ReflectionRow): ReflectionResponse => ({
  reflectionId: r.id, heroineCode: r.heroine, skipped: r.skipped, lines: r.lines,
  choices: r.choices.map((c, i) => ({ id: i, text: c.text })),
})

function writeReflection(userBookId: number, rawText: string | undefined, skip: boolean): ReflectionResponse {
  const row = shelfRow(userBookId)
  if (state.reflections.some((r) => r.userBookId === userBookId)) {
    throw new HttpError(409, 'REFLECTION_EXISTS', '이 책의 독후감은 이미 보냈어요.')
  }
  const text = (rawText ?? '').trim()
  if (!skip && (text.length < 20 || text.length > 300)) {
    throw new HttpError(400, 'REFLECTION_LENGTH', '독후감은 20~300자로 써 주세요.')
  }
  const heroine = receiverFor(row.isbn13)
  const book = bookDef(row.isbn13)
  const title = book.title
  const group = choiceGroupFor(genreForCategory(book.category))
  const tones = pickTones(heroine)
  const table = skip ? SKIP_BY_GROUP[group] : WRITTEN_BY_GROUP[group]
  const snippet = text.length > 22 ? `${text.slice(0, 22)}…` : text
  const lines: ReplyLine[] = skip
    ? [{ expr: 'smile', text: `『${title}』 다 읽었구나!` }, { expr: 'normal', text: '그 책 어땠어?' }]
    : [{ expr: 'smile', text: `『${title}』 독후감 잘 읽었어!` },
       { expr: 'normal', text: `"${snippet}" 이 부분, 나도 읽으면서 오래 생각했던 데야.` }]
  const r: ReflectionRow = {
    id: nextId(), userBookId, heroine, text: skip ? '' : text, skipped: skip, lines,
    choices: tones.map((t) => ({ tone: t, text: table[t][0], reaction: table[t][1] })), chosen: null, delta: null,
  }
  state.reflections.push(r)
  save()
  return reflectionView(r)
}

function chooseReflection(id: number, choiceId: number): ChooseResponse {
  const r = state.reflections.find((x) => x.id === id)
  if (!r) throw new HttpError(404, 'REFLECTION_NOT_FOUND', '독후감을 찾을 수 없어요.')
  if (r.chosen != null) throw new HttpError(409, 'ALREADY_CHOSEN', '이미 선택했어요.')
  const choice = r.choices[choiceId]
  if (!choice) throw new HttpError(400, 'INVALID_CHOICE', '없는 선택지예요.')
  const row = state.shelf.find((b) => b.id === r.userBookId)!
  const fit = genreForCategory(bookDef(row.isbn13).category) === heroineDef(r.heroine)!.genre ? 1.5 : 0.7
  const t = toneWeight(r.heroine, choice.tone)
  const today = now().slice(0, 10)
  // 같은 날 두 번째 독후감부터 절반 (backend PacingPolicy.sameDay)
  const nthToday = state.reflections.filter((x) => x.delta != null && x.day === today).length
  const raw = sameDay(r.skipped ? Math.min(delta(t, fit, 0.8), SKIP_MAX) : delta(t, fit, 1.0), nthToday)
  // 하루 상한: 데모는 오늘 고른 독후감 합으로 계산
  const used = state.reflections.filter((x) => x.heroine === r.heroine && x.delta != null && x.day === today)
    .reduce((a, x) => a + (x.delta ?? 0), 0)
  const remaining = Math.max(0, DAILY_CAP - used)
  const granted = remaining === 0 ? 1 : Math.min(raw, remaining)

  const h = state.heroines[r.heroine]
  const before = stageOf(h.affection)
  h.affection += granted
  const after = stageOf(h.affection)
  r.chosen = choiceId
  r.delta = granted
  r.day = today
  syncCards()
  save()
  const newCards = after > before ? Array.from({ length: after - before }, (_, i) => cardView(r.heroine, before + i + 1)) : []
  return {
    reaction: choice.reaction, affectionDelta: granted, affectionAfter: h.affection, stageUp: after > before,
    stage: after, stageName: STAGES[after].label, nextThreshold: STAGES[after + 1]?.threshold ?? null, newCards,
    bookmarksEarned: 0, gateOpensInDays: null,
  }
}

function reflectionDetail(userBookId: number): ReflectionDetail {
  const r = state.reflections.find((x) => x.userBookId === userBookId)
  if (!r) throw new HttpError(404, 'REFLECTION_NOT_FOUND', '아직 독후감을 보내지 않았어요.')
  return {
    ...reflectionView(r), text: r.text, status: r.chosen == null ? 'ANSWERED' : 'CHOSEN',
    chosenChoiceId: r.chosen, reaction: r.chosen == null ? null : r.choices[r.chosen].reaction, affectionDelta: r.delta,
  }
}

const routes: [string, RegExp, Handler][] = [
  ['POST', /^\/auth\/(signup|login)$/, (_m, body) => {
    const nickname = (body?.nickname as string)?.trim() || state.me?.nickname || '신입'
    if (!state.me) state.me = { id: 1, email: body?.email || 'demo@example.com', nickname, prologueSeen: false, tutorialDone: false }
    else if (body?.nickname) state.me.nickname = nickname
    save()
    return { accessToken: 'demo-token', userId: 1, nickname: state.me.nickname }
  }],
  ['GET', /^\/me$/, () => meView()],
  ['PATCH', /^\/me\/progress$/, (_m, body) => {
    meView()
    if (body?.prologueSeen !== undefined) state.me!.prologueSeen = !!body.prologueSeen
    if (body?.tutorialDone !== undefined) state.me!.tutorialDone = !!body.tutorialDone
    save()
    return meView()
  }],
  ['PATCH', /^\/me\/nickname$/, (_m, body) => {
    meView()
    const trimmed = typeof body?.nickname === 'string' ? body.nickname.trim() : ''
    if (trimmed.length < 2 || trimmed.length > 12) {
      throw new HttpError(400, 'INVALID_NICKNAME', '닉네임은 2~12자로 적어 줘요.')
    }
    state.me!.nickname = trimmed
    save()
    return meView()
  }],
  ['GET', /^\/books\/search$/, (_m, _b, url) => search(url.searchParams.get('q') ?? '', Number(url.searchParams.get('page') ?? '1'))],
  ['POST', /^\/books$/, (_m, body) => register(body)],
  ['POST', /^\/books\/want$/, (_m, body) => wantToRead(body)],
  ['GET', /^\/books\/me$/, (_m, _b, url) => {
    const status = (url.searchParams.get('status') ?? 'READ') as UserBookStatus
    return state.shelf.filter((r) => r.status === status).slice().reverse().map(userBookView)
  }],
  ['GET', /^\/books\/me\/(\d+)$/, (m) => {
    const r = state.shelf.find((x) => x.id === Number(m[1]))
    if (!r) throw new HttpError(404, 'BOOK_NOT_FOUND', '서재에 없는 책이에요.')
    return userBookView(r)
  }],
  ['POST', /^\/books\/me\/(\d+)\/logs$/, (m, body) => logReading(Number(m[1]), body?.memo)],
  ['GET', /^\/books\/me\/(\d+)\/logs$/, (m) => readingLogs(Number(m[1]))],
  ['GET', /^\/genres\/scores$/, () => genreScores()],
  ['GET', /^\/recommendations$/, () => recommendations()],
  ['GET', /^\/heroines$/, () => HEROINES.map((h) => heroineState(h.code))],
  ['GET', /^\/heroines\/([\w-]+)$/, (m): HeroineDetail => {
    const d = heroineDef(m[1])
    if (!d) throw new HttpError(404, 'HEROINE_NOT_FOUND', '그런 부원은 없어요.')
    const s = heroineState(d.code)
    return s.unlocked ? { state: s, personality: d.personality, firstMeetStory: d.story } : { state: s, personality: null, firstMeetStory: [] }
  }],
  ['PUT', /^\/heroines\/main$/, (_m, body) => {
    requireUnlocked(body?.code)
    Object.values(state.heroines).forEach((h) => { h.main = false })
    state.heroines[body.code].main = true
    save()
    return undefined
  }],
  ['POST', /^\/heroines\/([\w-]+)\/first-meet-seen$/, (m) => {
    const row = state.heroines[m[1]]
    if (row) { row.firstMeetSeen = true; save() }
    return undefined
  }],
  ['POST', /^\/user-books\/(\d+)\/reflection$/, (m, body) => writeReflection(Number(m[1]), body?.text, false)],
  ['POST', /^\/user-books\/(\d+)\/reflection\/skip$/, (m) => writeReflection(Number(m[1]), undefined, true)],
  ['GET', /^\/user-books\/(\d+)\/reflection$/, (m) => reflectionDetail(Number(m[1]))],
  ['POST', /^\/reflections\/(\d+)\/choice$/, (m, body) => chooseReflection(Number(m[1]), Number(body?.choiceId))],
  ['GET', /^\/cards$/, () => collection()],
  ['GET', /^\/cards\/pending$/, () => {
    syncCards()
    save()
    return Object.entries(state.cards).filter(([, c]) => !c.seen)
      .sort(([, a], [, b]) => a.obtainedAt.localeCompare(b.obtainedAt))
      .map(([code]) => { const [h, s] = code.split('-'); return cardView(h, Number(s)) })
  }],
  ['POST', /^\/cards\/([\w-]+)\/seen$/, (m) => {
    const c = state.cards[m[1]]
    if (!c) throw new HttpError(404, 'CARD_NOT_OWNED', '아직 없는 카드예요.')
    c.seen = true
    save()
    return undefined
  }],
  ['GET', /^\/shop$/, () => shopView()],
  ['POST', /^\/shop\/([\w-]+)\/buy$/, (m) => buyShopItem(m[1])],
  ['GET', /^\/chat\/([\w-]+)\/messages$/, (m) => { requireUnlocked(m[1]); return state.chat[m[1]] ?? [] }],
]

const json = (status: number, data: unknown) =>
  data === undefined
    ? new Response(null, { status: 204 })
    : new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })

async function handle(url: URL, method: string, rawBody: unknown): Promise<Response> {
  const path = url.pathname.replace(/^.*?\/api(?=\/)/, '')
  const body = typeof rawBody === 'string' && rawBody ? JSON.parse(rawBody) : undefined
  if (!(method === 'POST' && path.endsWith('/reflection/skip'))) {
    await sleep(120) // 서버 같은 느낌으로 살짝 늦게 (건너뛰기는 즉시 응답)
  }
  try {
    const chat = path.match(/^\/chat\/([\w-]+)\/messages$/)
    if (chat && method === 'POST') {
      const limited = checkDemoRateLimit(String(body?.content ?? ''))
      if (limited) return limited
      return chatStream(chat[1], body?.content ?? '')
    }
    for (const [m, re, fn] of routes) {
      if (m !== method) continue
      const match = path.match(re)
      if (match) return json(200, fn(match, body, url))
    }
    return json(404, { code: 'NOT_FOUND', message: '데모에서는 아직 없는 기능이에요.' })
  } catch (e) {
    if (e instanceof HttpError) {
      return json(e.status, {
        code: e.code,
        message: e.message,
        ...(e.retryAfterSec != null ? { retryAfterSec: e.retryAfterSec } : {}),
      })
    }
    return json(500, { code: 'DEMO_ERROR', message: (e as Error).message })
  }
}

/** /api 로 가는 fetch 만 가로채서 위의 가짜 서버가 답함. 나머지(그림 등)는 그대로 */
export function installMockApi() {
  const realFetch = window.fetch.bind(window)
  const apiPrefix = new URL(apiUrl('/'), window.location.href).href
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
    const href = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url
    const url = new URL(href, window.location.href)
    if (!url.href.startsWith(apiPrefix)) return realFetch(input, init)
    const method = (init?.method ?? (input instanceof Request ? input.method : 'GET')).toUpperCase()
    return handle(url, method, init?.body)
  }
}
