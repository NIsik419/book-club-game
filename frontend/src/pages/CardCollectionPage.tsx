import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { cardApi } from '../api/client'
import type { CardCollection as Collection } from '../api/types'
import CardCollection from '../components/cards/CardCollection'
import PageHeader from '../components/PageHeader'

/** 카드 도감. /cards?h=chaerin 으로 들어오면 그 부원 탭부터 */
export default function CardCollectionPage() {
  const [params] = useSearchParams()
  const [data, setData] = useState<Collection | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    cardApi.collection().then(setData).catch((e: Error) => setError(e.message))
  }, [])

  return (
    <div className="page">
      <PageHeader title="카드 도감" back fallback="/members" />
      {error && <p className="error">{error}</p>}
      {data && <CardCollection data={data} initial={params.get('h') ?? undefined} />}
    </div>
  )
}
