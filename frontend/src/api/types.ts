// 백엔드 DTO 와 1:1. 바뀌면 같이 고치기

export interface TokenResponse {
  accessToken: string
  userId: number
  nickname: string
}

export interface Me {
  id: number
  email: string
  nickname: string
  rank: string
  booksRead: number
  prologueSeen: boolean
  tutorialDone: boolean
  mainHeroineCode: string | null
  /** 주간 상한·단계 날짜 조건으로 호감도에 못 들어간 점수 (나중에 의상·소품에 씀) */
  bookmarks: number
}

export interface BookSearchItem {
  isbn13: string
  title: string
  author: string
  publisher: string
  coverUrl: string | null
  categoryName: string
  genreCode: string | null
  genreName: string | null
  alreadyRead: boolean
}

export interface BookSearchResponse {
  items: BookSearchItem[]
  page: number
  isEnd: boolean
}

export type UserBookStatus = 'READ' | 'WANT_TO_READ'

export interface UserBook {
  id: number
  isbn13: string
  title: string
  author: string
  publisher: string
  coverUrl: string | null
  genreCode: string | null
  genreName: string | null
  status: UserBookStatus
  rating: number | null
  review: string | null
  pointsEarned: number
  readAt: string | null
  recommendedBy: string | null
  description: string | null
}

export interface UnlockedHeroine {
  code: string
  name: string
  title: string | null
  genreName: string
  firstMeetStory: string[]
}

export interface RegisterBookResponse {
  userBook: UserBook
  genreCode: string | null
  genreName: string | null
  pointsAdded: number
  scoreBefore: number
  scoreAfter: number
  threshold: number
  unlockedHeroines: UnlockedHeroine[]
}

export interface GenreScore {
  code: string
  name: string
  color: string
  score: number
  threshold: number
  progress: number
  nearUnlock: boolean
}

export interface HeroineState {
  code: string
  name: string | null
  title: string | null
  genreCode: string
  genreName: string
  genreHint: string
  unlocked: boolean
  main: boolean
  firstMeetSeen: boolean
  affection: number
  /** 호감도 단계 0~5 */
  stage: number
  stageName: string
  /** 다음 단계 호감도. 마지막 단계면 null */
  nextStageAt: number | null
  genreScore: number
  threshold: number
  progress: number
  nearUnlock: boolean
  greeting: string | null
}

export interface HeroineDetail {
  state: HeroineState
  personality: string | null
  firstMeetStory: string[]
}

export interface ChatMessage {
  id: number
  role: 'USER' | 'HEROINE'
  content: string
  createdAt: string
  /** 선택적 표정 (서버/데모가 내려주면 standing_<expr> 로 매핑, 없으면 standing 폴백) */
  expr?: Expr | string
}

export interface RecommendationCard {
  isbn13: string
  title: string
  author: string
  coverUrl: string | null
  genreName: string
  recommendedBy: string
}

export type RecommendationSlot = 'TASTE' | 'POPULAR'

export interface RecommendedBook {
  isbn13: string
  title: string
  author: string
  publisher: string | null
  coverUrl: string | null
  genreCode: string | null
  genreName: string | null
  recommendedBy: string
  slot: RecommendationSlot
  reason: string
}

export interface RecommendationResponse {
  books: RecommendedBook[]
  popularCount: number
  /** 일부 출처(정보나루 등)가 늦거나 실패해서 빠진 결과일 때만 true */
  partial?: boolean
}

// ---- 카드 (호감도 단계마다 1장)
export type CardRarity = 'R' | 'SR' | 'SAR'

export interface CardView {
  code: string
  heroineCode: string
  heroineName: string | null
  genreCode: string | null
  stage: number
  stageName: string
  threshold: number
  rarity: CardRarity
  /** 이 단계에서 같이 열리는 것 (의상, 이벤트 등) */
  unlocks: string[]
  owned: boolean
  isNew: boolean
  obtainedAt: string | null
  /** 안 가진 카드면 아래 셋은 null */
  title: string | null
  quote: string | null
  /** 그림 경로. 가졌는데 null 이면 아직 전용 그림이 없어서 서 있는 그림으로 대신 */
  art: string | null
}

export interface HeroineCards {
  heroineCode: string
  heroineName: string | null
  genreCode: string
  unlocked: boolean
  affection: number
  stage: number
  stageName: string
  nextThreshold: number | null
  cards: CardView[]
}

export interface CardCollection {
  owned: number
  total: number
  heroines: HeroineCards[]
}

// ---- 독후감 → 부원 답장 + 선택지 3개 → 호감도
export type Expr = 'normal' | 'smile' | 'surprised' | 'shy' | 'serious' | 'tired' | 'excited'

export interface ReplyLine {
  expr: Expr | string
  text: string
}

/** 선택지는 id 와 문장만 (말투 태그·점수는 서버에만) */
export interface ReflectionChoice {
  id: number
  text: string
}

export interface ReflectionResponse {
  reflectionId: number
  heroineCode: string
  /** 독후감 없이 "그 책 어땠어?" 로 넘어간 경우 */
  skipped: boolean
  lines: ReplyLine[]
  choices: ReflectionChoice[]
}

export interface ChooseResponse {
  reaction: ReplyLine
  affectionDelta: number
  affectionAfter: number
  stageUp: boolean
  /** 0~5 */
  stage: number
  stageName: string
  nextThreshold: number | null
  newCards: CardView[]
  /** 주간 상한·날짜 조건 때문에 호감도 대신 책갈피로 간 양 */
  bookmarksEarned: number
  /** 다음 단계가 합류 날짜 조건에 걸려 있으면 열리기까지 남은 날 */
  gateOpensInDays: number | null
}

/** "오늘 읽었어" 기록 결과. 점수는 하루 1번 (책 상관없이) */
export interface ReadingLogResponse {
  logId: number
  alreadyLoggedToday: boolean
  rewarded: boolean
  logDays: number
  heroineCode: string | null
  affectionDelta: number
  affectionAfter: number
  bookmarksEarned: number
  gateOpensInDays: number | null
  genreCode: string | null
  genrePointsAdded: number
  genreScoreAfter: number
  unlockedHeroines: UnlockedHeroine[]
}

export interface ReadingLogSummary {
  logDays: number
  loggedToday: boolean
  recent: { day: string; memo: string | null }[]
}

export interface ReflectionDetail {
  reflectionId: number
  heroineCode: string
  skipped: boolean
  text: string
  /** ANSWERED | CHOSEN | FALLBACK */
  status: string
  lines: ReplyLine[]
  choices: ReflectionChoice[]
  chosenChoiceId: number | null
  reaction: ReplyLine | null
  affectionDelta: number | null
}

// ---- 책갈피 상점 · 기록장
export interface ShopItemView {
  id: string
  name: string
  description: string
  price: number
  enabled: boolean
}

export interface BookmarkLogView {
  id: number
  amount: number
  reason: string
  createdAt: string
}

export interface ShopResponse {
  bookmarks: number
  items: ShopItemView[]
  history: BookmarkLogView[]
}

export interface BuyResponse {
  itemId: string
  itemName: string
  spent: number
  bookmarks: number
}
