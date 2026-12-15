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
