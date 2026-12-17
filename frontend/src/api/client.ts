import type {
  BookSearchResponse, CardCollection, CardView, ChatMessage, ChooseResponse, GenreScore, HeroineDetail, HeroineState, Me,
  ReadingLogResponse, ReadingLogSummary, RecommendationCard, RecommendationResponse, ReflectionDetail, ReflectionResponse,
  RegisterBookResponse, ShopResponse, TokenResponse, UserBook, UserBookStatus, BuyResponse,
} from './types'
import { IS_DEMO } from '../demo/demoMode'

// 데모 모드(/demo)는 진짜 로그인과 섞이지 않게 토큰 칸을 따로 씀
const TOKEN_KEY = IS_DEMO ? 'bookclub.demo.token' : 'bookclub.token'

/**
 * 백엔드 주소. 비워 두면 지금처럼 같은 사이트의 /api 로 보냄 (로컬 vite 프록시).
 * Cloudflare 같은 곳에 프론트만 올릴 땐 빌드할 때 VITE_API_BASE=https://백엔드주소 를 넣는다.
 * 끝에 / 나 /api 는 붙여도 되고 안 붙여도 됨.
 */
const API_BASE = ((import.meta.env.VITE_API_BASE as string | undefined) ?? '')
  .trim()
  .replace(/\/+$/, '')
  .replace(/\/api$/, '')

export const apiUrl = (path: string) => `${API_BASE}/api${path}`

/**
 * 앱 부팅 시 무료 호스팅(Render 등) 슬립 해제를 앞당기기 위한 조기 핑.
 * /demo 모드이거나 별도 API_BASE 가 없을 때는 보내지 않고, 실패해도 조용히 무시한다.
 */
export function wakeServer(): void {
  if (IS_DEMO || !API_BASE) return
  fetch(`${API_BASE}/actuator/health`, { method: 'GET', mode: 'cors' }).catch(() => { /* 무시 */ })
}

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t: string) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

export interface RateLimitEvent {
  code: string
  retryAfterSec: number
  message: string
}

const rateLimitListeners = new Set<(evt: RateLimitEvent) => void>()

export function subscribeRateLimit(listener: (evt: RateLimitEvent) => void): () => void {
  rateLimitListeners.add(listener)
  return () => { rateLimitListeners.delete(listener) }
}

function emitRateLimit(evt: RateLimitEvent) {
  rateLimitListeners.forEach((fn) => fn(evt))
}

function parseRetryAfter(res: Response, bodyRetry?: unknown): number {
  if (typeof bodyRetry === 'number' && Number.isFinite(bodyRetry) && bodyRetry > 0) {
    return Math.ceil(bodyRetry)
  }
  const hdr = Number(res.headers.get('Retry-After'))
  if (Number.isFinite(hdr) && hdr > 0) return Math.ceil(hdr)
  return 10
}

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public retryAfterSec?: number,
  ) {
    super(message)
  }
}

function headers(json = true): HeadersInit {
  const h: Record<string, string> = {}
  if (json) h['Content-Type'] = 'application/json'
  const token = tokenStore.get()
  if (token) h['Authorization'] = `Bearer ${token}`
  return h
}

const DEFAULT_TIMEOUT_MS = 30_000
const WAKE_TIMEOUT_MS = 90_000

async function request<T>(
  method: string,
  path: string,
  body?: unknown,
  opts?: { timeoutMs?: number },
): Promise<T> {
  const timeoutMs = opts?.timeoutMs ?? DEFAULT_TIMEOUT_MS
  const controller = new AbortController()
  const timer = timeoutMs > 0 ? window.setTimeout(() => controller.abort(), timeoutMs) : 0
  let res: Response
  try {
    res = await fetch(apiUrl(path), {
      method,
      headers: headers(body !== undefined),
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    })
  } catch (err) {
    if ((err as DOMException)?.name === 'AbortError') {
      throw new ApiError(0, 'TIMEOUT', '서버 응답이 너무 오래 걸려요. 잠시 뒤 다시 시도해 줘요.')
    }
    throw new ApiError(0, 'NETWORK_ERROR', '서버에 연결하지 못했어요.')
  } finally {
    if (timer) window.clearTimeout(timer)
  }

  if (res.status === 401) {
    tokenStore.clear()
    throw new ApiError(401, 'UNAUTHORIZED', '다시 로그인해 주세요.')
  }
  if (res.status === 429) {
    const err = await res.json().catch(() => ({})) as { code?: string; retryAfterSec?: number; message?: string }
    const retryAfterSec = parseRetryAfter(res, err.retryAfterSec)
    const code = err.code === 'LLM_BUSY' ? 'LLM_BUSY' : 'RATE_LIMITED'
    const message = err.message || '요청이 조금 몰렸어요. 잠시 뒤 다시 시도해 줘요.'
    emitRateLimit({ code, retryAfterSec, message })
    throw new ApiError(429, code, message, retryAfterSec)
  }
  if (!res.ok) {
    const err = await res.json().catch(() => ({ code: 'UNKNOWN', message: '문제가 생겼어요.' }))
    throw new ApiError(res.status, err.code, err.message)
  }
  if (res.status === 204) return undefined as T
  return res.json() as Promise<T>
}

// ---- auth / me
export const authApi = {
  signup: (email: string, password: string, nickname: string) =>
    request<TokenResponse>('POST', '/auth/signup', { email, password, nickname }, { timeoutMs: WAKE_TIMEOUT_MS }),
  login: (email: string, password: string) =>
    request<TokenResponse>('POST', '/auth/login', { email, password }, { timeoutMs: WAKE_TIMEOUT_MS }),
  me: () => request<Me>('GET', '/me', undefined, { timeoutMs: WAKE_TIMEOUT_MS }),
  progress: (p: { prologueSeen?: boolean; tutorialDone?: boolean }) => request<Me>('PATCH', '/me/progress', p),
  updateNickname: (nickname: string) => request<Me>('PATCH', '/me/nickname', { nickname }),
}

// ---- 책 검색 / 등록 / 서재
export const bookApi = {
  search: (q: string, page = 1) =>
    request<BookSearchResponse>('GET', `/books/search?q=${encodeURIComponent(q)}&page=${page}`),
  register: (isbn13: string, rating: number, review?: string) =>
    request<RegisterBookResponse>('POST', '/books', { isbn13, rating, review }),
  wantToRead: (isbn13: string, recommendedBy?: string) =>
    request<UserBook>('POST', '/books/want', { isbn13, recommendedBy }),
  mine: (status: UserBookStatus = 'READ') => request<UserBook[]>('GET', `/books/me?status=${status}`),
  myBook: (id: number) => request<UserBook>('GET', `/books/me/${id}`),
  /** 읽을 책에 "오늘 읽었어" (메모는 없어도 됨, 5자 이상이면 호감도 +1 더) */
  logReading: (userBookId: number, memo?: string) =>
    request<ReadingLogResponse>('POST', `/books/me/${userBookId}/logs`, { memo }),
  readingLogs: (userBookId: number) => request<ReadingLogSummary>('GET', `/books/me/${userBookId}/logs`),
}

// ---- 독후감 (책당 1번: 쓰거나 건너뛰기)
export const reflectionApi = {
  /** 20~300자. 부원 답장(LLM)을 기다리느라 몇 초~1분 걸릴 수 있음 */
  write: (userBookId: number, text: string) =>
    request<ReflectionResponse>('POST', `/user-books/${userBookId}/reflection`, { text }, { timeoutMs: WAKE_TIMEOUT_MS }),
  /** 독후감 없이 "그 책 어땠어?" 선택지만 */
  skip: (userBookId: number) => request<ReflectionResponse>('POST', `/user-books/${userBookId}/reflection/skip`),
  get: (userBookId: number) => request<ReflectionDetail>('GET', `/user-books/${userBookId}/reflection`),
  choose: (reflectionId: number, choiceId: number) =>
    request<ChooseResponse>('POST', `/reflections/${reflectionId}/choice`, { choiceId }),
}

// ---- 책 추천 (10권: 요즘 인기 2~3권 + 취향 7~8권)
export const recommendApi = {
  // 막 깨어난 서버는 느리고 정보나루까지 기다려야 해서 기본 30초로는 잘릴 수 있음
  list: () => request<RecommendationResponse>('GET', '/recommendations', undefined, { timeoutMs: WAKE_TIMEOUT_MS }),
}

// ---- 장르 점수
export const genreApi = {
  scores: () => request<GenreScore[]>('GET', '/genres/scores'),
}

// ---- 히로인 상태
export const heroineApi = {
  list: () => request<HeroineState[]>('GET', '/heroines'),
  detail: (code: string) => request<HeroineDetail>('GET', `/heroines/${code}`),
  setMain: (code: string) => request<void>('PUT', '/heroines/main', { code }),
  firstMeetSeen: (code: string) => request<void>('POST', `/heroines/${code}/first-meet-seen`),
}

// ---- 카드 도감
export const cardApi = {
  collection: () => request<CardCollection>('GET', '/cards'),
  /** 아직 획득 연출을 안 본 카드 */
  pending: () => request<CardView[]>('GET', '/cards/pending'),
  seen: (code: string) => request<void>('POST', `/cards/${code}/seen`),
}

// ---- 책갈피 상점 · 기록장
export const shopApi = {
  get: () => request<ShopResponse>('GET', '/shop'),
  buy: (id: string) => request<BuyResponse>('POST', `/shop/${encodeURIComponent(id)}/buy`),
}

// ---- 대화 (SSE over fetch)
export interface ChatStreamHandlers {
  onChunk: (text: string) => void
  onRecommendation?: (card: RecommendationCard) => void
  onDone: (message: ChatMessage) => void
  onError: (message: string) => void
  onRateLimit?: (retryAfterSec: number, message: string) => void
}

export const chatApi = {
  history: (code: string) => request<ChatMessage[]>('GET', `/chat/${code}/messages`),

  /** EventSource 는 POST 를 못 해서 fetch 스트림을 직접 파싱 */
  async send(code: string, content: string, h: ChatStreamHandlers, signal?: AbortSignal) {
    const res = await fetch(apiUrl(`/chat/${code}/messages`), {
      method: 'POST',
      headers: { ...headers(true), Accept: 'text/event-stream' },
      body: JSON.stringify({ content }),
      signal,
    })
    if (res.status === 401) {
      tokenStore.clear()
      h.onError('다시 로그인해 주세요.')
      return
    }
    if (res.status === 429) {
      const err = await res.json().catch(() => ({})) as { code?: string; retryAfterSec?: number; message?: string }
      const retryAfterSec = parseRetryAfter(res, err.retryAfterSec)
      const errCode = err.code === 'LLM_BUSY' ? 'LLM_BUSY' : 'RATE_LIMITED'
      const message = err.message || '지금 부원들이 바빠요. 잠시 뒤 다시 말해 줘요.'
      emitRateLimit({ code: errCode, retryAfterSec, message })
      if (h.onRateLimit) h.onRateLimit(retryAfterSec, message)
      else h.onError(message)
      return
    }
    if (!res.ok || !res.body) {
      const err = await res.json().catch(() => ({ message: '답장을 못 받았어요.' }))
      h.onError(err.message)
      return
    }
    const reader = res.body.pipeThrough(new TextDecoderStream()).getReader()
    let buffer = ''
    // done 도 error 도 없이 연결이 끝나면 반쪽 문장이 완성된 답처럼 남으므로 따로 알린다
    let finished = false
    const handlers: ChatStreamHandlers = {
      ...h,
      onDone: (m) => { finished = true; h.onDone(m) },
      onError: (m) => { finished = true; h.onError(m) },
    }
    for (;;) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += value
      const sepRe = /\r?\n\r?\n/
      let m: RegExpExecArray | null
      while ((m = sepRe.exec(buffer)) !== null) {
        const raw = buffer.slice(0, m.index)
        buffer = buffer.slice(m.index + m[0].length)
        dispatch(raw, handlers)
      }
    }
    if (!finished && !signal?.aborted) h.onError('답장이 중간에 끊겼어요. 다시 보내 줄래?')
  },
}

function dispatch(raw: string, h: ChatStreamHandlers) {
  let event = 'message'
  const data: string[] = []
  for (const line of raw.split(/\r?\n/)) {
    if (line.startsWith('event:')) event = line.slice(6).trim()
    else if (line.startsWith('data:')) data.push(line.slice(5))
  }
  const payload = data.join('\n')
  try {
    switch (event) {
      case 'chunk':
        h.onChunk(payload)
        break
      case 'recommendation':
        h.onRecommendation?.(JSON.parse(payload))
        break
      case 'done':
        h.onDone(JSON.parse(payload))
        break
      case 'error':
        h.onError(JSON.parse(payload).message ?? '답장을 못 받았어요.')
        break
    }
  } catch {
    h.onError('답장을 읽는 중 문제가 생겼어요.')
  }
}
