import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { heroineApi } from '../api/client'
import type { HeroineState } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import PageHeader from '../components/PageHeader'

export default function ChatListPage() {
  const navigate = useNavigate()
  const [heroines, setHeroines] = useState<HeroineState[]>([])

  useEffect(() => {
    heroineApi.list().then((list) => setHeroines(list.filter((h) => h.unlocked))).catch(() => setHeroines([]))
  }, [])

  return (
    <div className="page">
      <PageHeader title="대화" />
      <ul className="chat-list">
        {heroines.map((h) => (
          <li key={h.code}>
            <button type="button" className="chat-list-btn" onClick={() => navigate(`/chat/${h.code}`)}>
              <div className="avatar"><HeroineImage code={h.code} /></div>
              <div className="chat-list-info">
                <strong>{h.name}</strong>
                <span className="muted">{h.greeting}</span>
              </div>
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}
