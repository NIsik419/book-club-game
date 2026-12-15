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
}

export interface RecommendationCard {
  isbn13: string
  title: string
  author: string
  coverUrl: string | null
  genreName: string
  recommendedBy: string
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
