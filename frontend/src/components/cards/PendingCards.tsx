import { useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { cardApi } from '../../api/client'
import type { CardView } from '../../api/types'
import CardReveal from './CardReveal'

/**
 * 화면이 바뀔 때마다 아직 안 본 카드가 있는지 확인해서 획득 연출을 띄움.
 * 호감도가 독후감·대화 어디서 올랐든 같은 길로 보여 줌.
 */
export default function PendingCards() {
  const location = useLocation()
  const [queue, setQueue] = useState<CardView[]>([])

  useEffect(() => {
    if (queue.length) return
    cardApi.pending().then(setQueue).catch(() => undefined)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.pathname])

  if (!queue.length) return null
  return (
    <CardReveal
      cards={queue}
      onSeen={(c) => { void cardApi.seen(c.code).catch(() => undefined) }}
      onDone={() => setQueue([])}
    />
  )
}
