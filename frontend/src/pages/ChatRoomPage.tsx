import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { bookApi, chatApi, heroineApi } from '../api/client'
import type { HeroineState, RecommendationCard } from '../api/types'
import BookCover from '../components/BookCover'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'
import { useCooldown } from '../components/RateLimitToast'

interface Item {
  key: string
  role: 'USER' | 'HEROINE'
  content: string
  expr?: string
  card?: RecommendationCard
}

export default function ChatRoomPage() {
  const { code = '' } = useParams()
  const navigate = useNavigate()
  const [heroine, setHeroine] = useState<HeroineState | null>(null)
  const [items, setItems] = useState<Item[]>([])
  const [input, setInput] = useState('')
  const [streaming, setStreaming] = useState(false)
  const [added, setAdded] = useState<Set<string>>(new Set())
  const [loadError, setLoadError] = useState<string | null>(null)
  const [shelfError, setShelfError] = useState<string | null>(null)
  const { cooldown, startCooldown } = useCooldown()
  const bottomRef = useRef<HTMLDivElement>(null)
  const abortRef = useRef<AbortController | null>(null)

  useEffect(() => {
    let alive = true
    setLoadError(null)
    setShelfError(null)
    abortRef.current?.abort()
    abortRef.current = null
    setStreaming(false)

    Promise.all([heroineApi.detail(code), chatApi.history(code)])
      .then(([d, msgs]) => {
        if (!alive) return
        setHeroine(d.state)
        setItems(msgs.map((m) => ({ key: `m${m.id}`, role: m.role, content: m.content, expr: m.expr })))
      })
      .catch((err) => {
        if (!alive) return
        setLoadError((err as Error).message || '대화 내용을 불러오지 못했어요.')
      })

    return () => {
      alive = false
      abortRef.current?.abort()
      abortRef.current = null
    }
  }, [code])

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [items])

  const send = async (e: FormEvent) => {
    e.preventDefault()
    const text = input.trim()
    if (!text || streaming || cooldown > 0) return
    setInput('')
    setStreaming(true)
    const replyKey = `r${Date.now()}`
    setItems((prev) => [...prev, { key: `u${Date.now()}`, role: 'USER', content: text },
      { key: replyKey, role: 'HEROINE', content: '' }])

    const patch = (fn: (it: Item) => Item) => setItems((prev) => prev.map((it) => (it.key === replyKey ? fn(it) : it)))
    const controller = new AbortController()
    abortRef.current?.abort()
    abortRef.current = controller
    try {
      await chatApi.send(code, text, {
        onChunk: (chunk) => { if (!controller.signal.aborted) patch((it) => ({ ...it, content: it.content + chunk })) },
        onRecommendation: (card) => { if (!controller.signal.aborted) patch((it) => ({ ...it, card })) },
        onDone: (msg) => { if (!controller.signal.aborted) patch((it) => ({ ...it, content: msg.content, expr: msg.expr ?? it.expr })) },
        onRateLimit: (sec, msg) => {
          if (controller.signal.aborted) return
          startCooldown(sec)
          patch((it) => ({ ...it, content: `(${msg})` }))
        },
        onError: (msg) => { if (!controller.signal.aborted) patch((it) => ({ ...it, content: `(${msg})` })) },
      }, controller.signal)
    } catch {
      if (!controller.signal.aborted) patch((it) => ({ ...it, content: '(연결이 끊겼어요)' }))
    } finally {
      if (abortRef.current === controller) {
        abortRef.current = null
        setStreaming(false)
      }
    }
  }

  const addToShelf = async (card: RecommendationCard) => {
    setShelfError(null)
    try {
      await bookApi.wantToRead(card.isbn13, card.recommendedBy)
      setAdded((s) => new Set(s).add(card.isbn13))
    } catch (err) {
      if ((err as { code?: string }).code === 'ALREADY_ON_SHELF') {
        setAdded((s) => new Set(s).add(card.isbn13))
      } else {
        setShelfError((err as Error).message || '읽을 책에 담지 못했어요.')
      }
    }
  }

  const lastHeroine = [...items].reverse().find((it) => it.role === 'HEROINE')
  const chatExpr = lastHeroine?.expr ?? (lastHeroine?.card ? 'smile' : code === 'otaku' ? 'excited' : 'normal')

  return (
    <div className="page chat-room">
      <PageHeader title={heroine?.name ?? '대화'} back fallback="/chat" />
      <div className="chat-art"><HeroineImage code={code} expr={chatExpr} alt={heroine?.name ?? ''} /></div>
      {loadError && <p className="error center-text">{loadError}</p>}
      {shelfError && <p className="error center-text">{shelfError}</p>}
      <div className="chat-log">
        {items.map((it) => (
          <div key={it.key} className={`bubble ${it.role === 'USER' ? 'me' : 'her'}`}>
            {it.content || '…'}
            {it.card && (
              <div className="rec-card">
                <BookCover title={it.card.title} coverUrl={it.card.coverUrl} small />
                <div>
                  <strong>{it.card.title}</strong>
                  <span className="muted">{it.card.author} · {it.card.genreName}</span>
                  <div className="rec-card-actions">
                    <button disabled={added.has(it.card.isbn13)} onClick={() => addToShelf(it.card!)}>
                      {added.has(it.card.isbn13) ? '읽을 책에 담음' : '읽을 책에 담기'}
                    </button>
                    <button className="ghost" onClick={() => navigate('/recommendations')}>
                      추천 더 보기
                    </button>
                  </div>
                </div>
              </div>
            )}
          </div>
        ))}
        <div ref={bottomRef} />
      </div>
      <form className="chat-input" onSubmit={send}>
        <input value={input} onChange={(e) => setInput(e.target.value)} placeholder='"추천해줘"라고 해 봐요' maxLength={500} />
        <button disabled={streaming || cooldown > 0}>
          {cooldown > 0 ? `${cooldown}초` : '보내기'}
        </button>
      </form>
    </div>
  )
}
