import { useEffect, useState } from 'react'
import { DEMO_BASE } from './demoMode'
import { resetDemo } from './mockApi'

/** 데모 모드 표시. 누르면 "처음부터 다시" (가짜 데이터·로그인 지우고 스플래시로) */
export default function DemoBadge() {
  const [open, setOpen] = useState(false)

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open])

  const restart = () => {
    resetDemo()
    localStorage.removeItem('bookclub.demo.token')
    window.location.href = `${DEMO_BASE}/`
  }

  return (
    <div className="demo-badge">
      <button type="button" className="demo-pill" aria-expanded={open} onClick={() => setOpen(!open)}>데모</button>
      {open && (
        <div className="demo-menu" role="dialog" aria-label="데모 모드 안내">
          <p>서버 없이 이 폰 안의 가짜 데이터로 돌아가요. 책 한 권이면 그 장르 부원이 바로 합류해요.</p>
          <div className="row">
            <button type="button" className="ghost" onClick={() => setOpen(false)}>닫기</button>
            <button type="button" className="primary" onClick={restart}>처음부터 다시</button>
          </div>
        </div>
      )}
    </div>
  )
}
