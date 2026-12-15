import { StrictMode, useRef, useState } from 'react'
import { createRoot } from 'react-dom/client'
import HeroineFocus from './components/HeroineFocus'
import HeroineImage from './components/HeroineImage'
import LiveLayer from './components/LiveLayer'
import LobbyRoom from './components/LobbyRoom'
import './styles/global.css'

/**
 * 백엔드 없이 로비 + 라이브 리그만 보는 시험 페이지 (npm run build:demo → dist-demo).
 * 실제 게임 로비는 pages/LobbyPage.tsx 에서 같은 컴포넌트를 씀.
 */
const chaerin = { code: 'chaerin', name: '한채린', title: '추리 담당', greeting: '왔구나. 오늘 들고 온 책, 범인부터 맞혀 볼까?' }

function Demo() {
  const [mainEl, setMainEl] = useState<HTMLButtonElement | null>(null)
  const [ready, setReady] = useState(false)
  const [focus, setFocus] = useState(false)
  const onReady = useRef(() => setReady(true)).current
  return (
    <div className="app-frame" style={{ height: '100dvh' }}>
      <div className="lobby">
        <LobbyRoom sparkle={false} onShelfClick={() => undefined} />
        <div className="room-scene scene-layer">
          <button ref={setMainEl} className={`lobby-member main scene-stand ${ready ? 'live' : ''}`}
                  onClick={() => setFocus(true)} aria-label="한채린 크게 보기">
            <HeroineImage code="chaerin" />
          </button>
          <button className="lobby-bubble scene-bubble" onClick={() => setFocus(true)}>
            <small>{chaerin.name} · {chaerin.title}</small>
            {chaerin.greeting}
          </button>
        </div>
        <LiveLayer anchors={{ chaerin: mainEl }} paused={focus} onReady={onReady} tint={0xf7e6d1} />
        <div className="room-scene scene-fg" aria-hidden>
          <img src={`${import.meta.env.BASE_URL}assets/backgrounds/clubroom_fg_plant.webp`} alt="" />
        </div>
        <div className="lobby-shade" />
        <div className="demo-hint">채린을 누르면 크게 보기 · 크게 본 화면에서 채린을 누르면 포즈 바뀜</div>
        {focus && (
          <HeroineFocus code={chaerin.code} name={chaerin.name} title={chaerin.title} greeting={chaerin.greeting}
                        onChat={() => setFocus(false)} onClose={() => setFocus(false)} />
        )}
      </div>
    </div>
  )
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <Demo />
  </StrictMode>,
)
