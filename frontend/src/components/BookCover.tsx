import { useEffect, useState } from 'react'

/** 표지가 없거나(스텁 모드) 깨지면 제목 박스로 대체 */
export default function BookCover({ title, coverUrl, small }: { title: string; coverUrl: string | null; small?: boolean }) {
  const [broken, setBroken] = useState(false)
  useEffect(() => { setBroken(false) }, [coverUrl])
  if (!coverUrl || broken) {
    return <div className={`cover cover-fallback ${small ? 'small' : ''}`}><span>{title}</span></div>
  }
  return <img className={`cover ${small ? 'small' : ''}`} src={coverUrl} alt={title} onError={() => setBroken(true)} />
}
