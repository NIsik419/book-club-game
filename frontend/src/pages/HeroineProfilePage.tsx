import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { bookApi, heroineApi } from '../api/client'
import type { HeroineDetail, UserBook } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'
import StoryPlayer from '../components/StoryPlayer'
import { firstMeetScene, legacyScene } from '../lib/script'
import { useDelayedLoading } from '../lib/useDelayedLoading'

export default function HeroineProfilePage() {
  const { code = '' } = useParams()
  const navigate = useNavigate()
  const [detail, setDetail] = useState<HeroineDetail | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [busyMain, setBusyMain] = useState(false)
  const [replay, setReplay] = useState(false)
  const [unlockBook, setUnlockBook] = useState<string | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      setDetail(await heroineApi.detail(code))
    } catch (err) {
      setDetail(null)
      setError((err as Error).message || '부원 정보를 불러오지 못했어요.')
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => {
    void load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [code])

  const scene = useMemo(() => {
    if (!detail) return undefined
    return firstMeetScene(code) ?? (detail.firstMeetStory.length > 0 ? legacyScene(code, detail.firstMeetStory) : undefined)
  }, [code, detail])

  const startReplay = async () => {
    if (detail && code !== 'seoha') {
      const books = await bookApi.mine('READ').catch(() => [] as UserBook[])
      setUnlockBook(findUnlockBook(books, detail.state.genreCode, detail.state.threshold))
    }
    setReplay(true)
  }

  const showLoading = useDelayedLoading(loading && !detail)

  if (loading && !detail) {
    return (
      <div className="page">
        <PageHeader title="부원" back fallback="/members" />
        {showLoading && <p className="muted center-text">불러오는 중…</p>}
      </div>
    )
  }
  if (!detail) {
    return (
      <div className="page center-text">
        <PageHeader title="부원" back fallback="/members" />
        <p className="error">{error ?? '부원 정보를 찾을 수 없어요.'}</p>
        <button className="ghost" onClick={() => void load()}>다시 불러오기</button>
      </div>
    )
  }
  const s = detail.state

  if (replay && scene) {
    return (
      <StoryPlayer scene={scene} vars={{ bookTitle: unlockBook }} names={{ [code]: s.name }}
                   onFinish={() => setReplay(false)} />
    )
  }

  const handleSetMain = async () => {
    if (busyMain || s.main || !s.unlocked) return
    setBusyMain(true)
    setError(null)
    try {
      await heroineApi.setMain(code)
      await load()
    } catch (err) {
      setError((err as Error).message || '로비 부원을 바꾸지 못했어요.')
    } finally {
      setBusyMain(false)
    }
  }

  return (
    <div className="page profile">
      <PageHeader title={s.name ?? '???'} back fallback="/members" />
      <div className="profile-layout">
        <HeroineImage code={code} pose={code === 'otaku' ? 'standing_excited' : 'standing'} locked={!s.unlocked} className="profile-art" />
        <div className="profile-info">
          <h2>{s.unlocked ? s.name : '???'} {s.unlocked && s.title && <small>{s.title}</small>}</h2>
          <p className="genre-chip">{s.genreName}</p>
          {s.unlocked ? (
            <p className="muted">
              호감도 {s.affection} · {s.stage}단계 {s.stageName}
              {s.nextStageAt != null && ` (다음 ${s.nextStageAt})`}
            </p>
          ) : (
            <p className="muted">{s.genreHint}</p>
          )}
          {error && <p className="error">{error}</p>}
          {detail.personality && <p className="description">{detail.personality}</p>}
          {s.unlocked && (
            <div className="row">
              <button className="primary" onClick={() => navigate(`/chat/${code}`)}>대화하기</button>
              <button disabled={s.main || busyMain} onClick={() => void handleSetMain()}>
                {s.main ? '로비에 있음' : busyMain ? '변경 중…' : '로비에 세우기'}
              </button>
            </div>
          )}
          <div className="profile-links">
            {s.unlocked && <button className="link" onClick={() => navigate(`/cards?h=${code}`)}>카드 보기</button>}
            {s.unlocked && scene && (
              <button className="link" onClick={startReplay}>첫 만남 다시 보기</button>
            )}
          </div>
        </div>
      </div>
    </div>
  )
}

/** 다시 보기의 {bookTitle}: 이 장르 점수가 해금선을 넘긴 그 책 (등록 순으로 점수를 쌓아 찾음) */
function findUnlockBook(books: UserBook[], genreCode: string, threshold: number): string | null {
  const inGenre = books.filter((b) => b.genreCode === genreCode).reverse() // 서버는 최신순
  let sum = 0
  for (const b of inGenre) {
    sum += b.pointsEarned
    if (sum >= threshold) return b.title
  }
  return inGenre.at(-1)?.title ?? null
}
