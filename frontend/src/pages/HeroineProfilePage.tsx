import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { bookApi, heroineApi } from '../api/client'
import type { HeroineDetail, UserBook } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'
import StoryPlayer from '../components/StoryPlayer'
import { firstMeetScene, legacyScene } from '../lib/script'

export default function HeroineProfilePage() {
  const { code = '' } = useParams()
  const navigate = useNavigate()
  const [detail, setDetail] = useState<HeroineDetail | null>(null)
  const [replay, setReplay] = useState(false)
  const [unlockBook, setUnlockBook] = useState<string | null>(null)

  const load = () => heroineApi.detail(code).then(setDetail)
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

  if (!detail) return <div className="page"><PageHeader title="부원" back /></div>
  const s = detail.state

  if (replay && scene) {
    return (
      <StoryPlayer scene={scene} vars={{ bookTitle: unlockBook }} names={{ [code]: s.name }}
                   onFinish={() => setReplay(false)} />
    )
  }

  return (
    <div className="page profile">
      <PageHeader title={s.name ?? '???'} back />
      <HeroineImage code={code} pose={code === 'otaku' ? 'standing_excited' : 'standing'} className="profile-art" />
      <h2>{s.name} {s.title && <small>{s.title}</small>}</h2>
      <p className="genre-chip">{s.genreName}</p>
      <p className="muted">
        호감도 {s.affection} · {s.stage}단계 {s.stageName}
        {s.nextStageAt != null && ` (다음 ${s.nextStageAt})`}
      </p>
      {detail.personality && <p className="description">{detail.personality}</p>}
      <div className="row">
        <button className="primary" onClick={() => navigate(`/chat/${code}`)}>대화하기</button>
        <button disabled={s.main} onClick={async () => { await heroineApi.setMain(code); await load() }}>
          {s.main ? '로비에 있음' : '로비에 세우기'}
        </button>
      </div>
      <button className="link" onClick={() => navigate(`/cards?h=${code}`)}>카드 보기</button>
      {s.unlocked && scene && (
        <button className="link" onClick={startReplay}>첫 만남 다시 보기</button>
      )}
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
