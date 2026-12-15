import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { heroineApi } from '../api/client'
import type { HeroineState } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'

/** 부원 탭: 해금된 부원 + 잠긴 부원(실루엣) */
export default function MembersPage() {
  const navigate = useNavigate()
  const [heroines, setHeroines] = useState<HeroineState[]>([])

  useEffect(() => {
    heroineApi.list().then(setHeroines).catch(() => setHeroines([]))
  }, [])

  return (
    <div className="page">
      <PageHeader title="부원" />
      <ul className="member-grid">
        {heroines.map((h) => (
          <li key={h.code} className={h.unlocked ? '' : 'locked'}
              onClick={() => h.unlocked && navigate(`/members/${h.code}`)}>
            <HeroineImage code={h.code} pose={h.code === 'otaku' ? 'standing_tired' : 'standing'} locked={!h.unlocked} />
            <strong>{h.unlocked ? h.name : '???'}</strong>
            <span className="muted">{h.genreName}</span>
            {h.main && <span className="main-badge">로비</span>}
            {!h.unlocked && <span className="mini-progress"><i style={{ width: `${h.progress * 100}%` }} /></span>}
          </li>
        ))}
      </ul>
    </div>
  )
}
