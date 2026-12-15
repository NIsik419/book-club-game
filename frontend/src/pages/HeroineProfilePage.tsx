import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { heroineApi } from '../api/client'
import type { HeroineDetail } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'
import StoryPlayer from '../components/StoryPlayer'

export default function HeroineProfilePage() {
  const { code = '' } = useParams()
  const navigate = useNavigate()
  const [detail, setDetail] = useState<HeroineDetail | null>(null)
  const [replay, setReplay] = useState(false)

  const load = () => heroineApi.detail(code).then(setDetail)
  useEffect(() => {
    void load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [code])

  if (!detail) return <div className="page"><PageHeader title="부원" back /></div>
  const s = detail.state

  if (replay) {
    return <StoryPlayer heroineCode={code} lines={detail.firstMeetStory} onFinish={() => setReplay(false)} />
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
      {detail.firstMeetStory.length > 0 && (
        <button className="link" onClick={() => setReplay(true)}>첫 만남 다시 보기</button>
      )}
    </div>
  )
}
