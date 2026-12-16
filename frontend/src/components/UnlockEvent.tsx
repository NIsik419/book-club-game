import { useEffect, useMemo, useRef, useState } from 'react'
import { heroineApi } from '../api/client'
import type { UnlockedHeroine } from '../api/types'
import { firstMeetScene, legacyScene } from '../lib/script'
import { DEFAULT_UNLOCK_ART, UNLOCK_ART, josa, loadFirstImage, unlockArtUrls } from '../lib/unlockData'
import StoryPlayer from './StoryPlayer'

const W = 844
const H = 390

type Scene = 'book' | 'quote' | 'cutin' | 'full'

/**
 * 해금 연출 4장면: 책이 열림 → 장르색으로 빛나는 대사 → CG 컷인 3개 → 전체샷.
 * 연출 중 탭하면 전체샷으로 건너뛰고, 전체샷에서 탭하면 첫 만남 스토리(StoryPlayer)로.
 * 여러 명이면 차례대로.
 */
export default function UnlockEvent({ heroines, bookTitle = '', onDone }: {
  heroines: UnlockedHeroine[]
  bookTitle?: string
  onDone: () => void
}) {
  const [i, setI] = useState(0)
  const [phase, setPhase] = useState<'reveal' | 'story'>('reveal')
  const h = heroines[i]

  const next = async () => {
    await heroineApi.firstMeetSeen(h.code).catch(() => undefined)
    if (i < heroines.length - 1) {
      setI(i + 1)
      setPhase('reveal')
    } else {
      onDone()
    }
  }

  // 대본 JSON 이 있으면 그걸로, 없으면 서버의 옛 대사
  const scene = useMemo(() => firstMeetScene(h.code) ?? legacyScene(h.code, h.firstMeetStory), [h])

  if (phase === 'story') {
    return <StoryPlayer key={h.code} scene={scene} vars={{ bookTitle }} names={{ [h.code]: h.name }} onFinish={next} />
  }
  return <Reveal key={h.code} h={h} bookTitle={bookTitle} onTapEnd={() => setPhase('story')} />
}

function Reveal({ h, bookTitle, onTapEnd }: { h: UnlockedHeroine; bookTitle: string; onTapEnd: () => void }) {
  const art = UNLOCK_ART[h.code] ?? DEFAULT_UNLOCK_ART
  const viewRef = useRef<HTMLDivElement>(null)
  const stageRef = useRef<HTMLDivElement>(null)
  const sceneRef = useRef<Scene>('book')
  const skipRef = useRef<() => void>(() => undefined)
  const [scene, setScene] = useState<Scene>('book')
  const [imgSrc, setImgSrc] = useState('')

  const book = bookTitle || '이 책'
  const goScene = (s: Scene) => { sceneRef.current = s; setScene(s) }

  // 무대(844x390)를 화면 크기에 맞춰 줄임
  useEffect(() => {
    const view = viewRef.current
    const stage = stageRef.current
    if (!view || !stage) return
    const fit = () => {
      const s = Math.min(view.clientWidth / W, view.clientHeight / H)
      stage.style.transform = `translate(-50%, -50%) scale(${s})`
    }
    fit()
    const ro = new ResizeObserver(fit)
    ro.observe(view)
    return () => ro.disconnect()
  }, [])

  // 연출 진행. 컴포넌트가 사라지거나 건너뛰면 token 이 바뀌어 중단됨
  useEffect(() => {
    const stage = stageRef.current
    if (!stage) return
    let alive = true
    let skipped = false
    const anims: Animation[] = []
    const q = <T extends HTMLElement>(sel: string) => stage.querySelector(sel) as T
    const qa = (sel: string) => [...stage.querySelectorAll<HTMLElement>(sel)]
    const wait = (ms: number) => new Promise<void>((r) => setTimeout(r, ms))
    // CG 가 있는 부원은 .u-hero 가 없음 → 없는 요소는 건너뜀 (안 그러면 그 뒤 이름판·힌트가 안 나타남)
    const go = (el: HTMLElement | null, kf: Keyframe[], ms: number, o: KeyframeAnimationOptions = {}) => {
      if (!el) return undefined
      const a = el.animate(kf, { duration: ms, fill: 'forwards', easing: 'cubic-bezier(.2,.7,.2,1)', ...o })
      anims.push(a)
      return a
    }
    const show = (sel: string, v: number) => { q(sel).style.opacity = String(v) }
    const live = () => alive && !skipped

    const runFull = () => {
      anims.splice(0).forEach((a) => a.cancel())
      ;['.u-cs', '.u-qs', '.u-book', '.u-label', '.u-dim', '.u-rays', '.u-tint'].forEach((s) => show(s, 0))
      stage.style.setProperty('--c', art.color)
      goScene('full')
      show('.u-fs', 1)
      show('.u-skip', 0)
      go(q('.u-flash'), [{ opacity: 1 }, { opacity: 0 }], 600, { easing: 'ease-in' })
      go(q('.u-hero'), [{ transform: 'translateX(60px) scale(1.18) rotate(-6deg)' }, { transform: 'translateX(0) scale(1) rotate(-3deg)' }], 1100, { easing: 'cubic-bezier(.15,.7,.2,1)' })
      go(q('.u-cgimg'), [{ transform: 'scale(1.16) translate(18px,6px)' }, { transform: 'scale(1.03)' }], 5200)
      go(q('.u-bign'), [{ opacity: 0, transform: 'translateX(80px) rotate(-7deg)' }, { opacity: 0.16, transform: 'translateX(-40px) rotate(-7deg)' }], 5000, { easing: 'linear' })
      qa('.u-streak').forEach((s, n) => {
        const r = s.style.transform
        go(s, [{ transform: `translateX(-900px) ${r}`, opacity: 0 }, { opacity: 1, offset: 0.3 }, { transform: `translateX(700px) ${r}`, opacity: 0 }],
          900 + n * 120, { delay: 80 + n * 90, easing: 'cubic-bezier(.3,0,.3,1)' })
      })
      go(q('.u-bar'), [{ opacity: 0, transform: 'skewX(-24deg) translateX(80px)' }, { opacity: 1, transform: 'skewX(-24deg)' }], 450, { delay: 650 })
      go(q('.u-plate'), [{ opacity: 0, transform: 'translateX(30px)' }, { opacity: 1, transform: 'none' }], 500, { delay: 770 })
      const hint = q('.u-hint')
      hint?.classList.remove('on')
      const hintAnim = go(hint, [{ opacity: 0 }, { opacity: 0.4 }], 400, { delay: 1500, fill: 'backwards' })
      if (hintAnim && hint) {
        hintAnim.onfinish = () => {
          if (alive) hint.classList.add('on')
        }
      }
    }
    skipRef.current = () => {
      if (sceneRef.current === 'full' || skipped) return
      skipped = true
      runFull()
    }

    const play = async () => {
      const img = await loadFirstImage(unlockArtUrls(h.code, art.cg))
      if (!alive) return
      const src = img?.src ?? ''
      setImgSrc(src)
      const nw = img?.naturalWidth || 560
      const nh = img?.naturalHeight || 820
      // 이미지가 DOM 에 반영되길 한 프레임 기다림
      await wait(30)
      if (!live()) return
      if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) { runFull(); return }

      // 1. 책이 열림
      go(q('.u-dim'), [{ opacity: 0 }, { opacity: 0.55 }], 500)
      go(q('.u-label'), [{ opacity: 0, transform: 'translateY(-6px)' }, { opacity: 1, transform: 'none' }], 400)
      go(q('.u-book'), [{ opacity: 0, transform: 'translate(-60px,-70px) scale(.75) rotateX(20deg)' }, { opacity: 1, transform: 'translate(-60px,0) scale(1)' }], 550, { easing: 'cubic-bezier(.3,1.4,.5,1)' })
      await wait(600); if (!live()) return
      go(q('.u-book'), [{ transform: 'translate(-60px,0) scale(1)' }, { transform: 'translate(0,10px) scale(1.25) rotateX(18deg)' }], 600)
      go(q('.u-cover'), [{ transform: 'rotateY(0)' }, { transform: 'rotateY(-178deg)' }], 600, { easing: 'cubic-bezier(.5,0,.2,1)' })
      go(q('.u-gutter'), [{ opacity: 0, transform: 'translateZ(1px) scale(.3)' }, { opacity: 0.9, transform: 'translateZ(1px) scale(1)' }], 900)
      await wait(400); if (!live()) return
      qa('.u-leaf').forEach((l, n) => go(l, [{ transform: 'rotateY(0)' }, { transform: `rotateY(${-176 + n}deg)` }], 280, { delay: n * 85, easing: 'ease-in-out' }))
      await wait(420); if (!live()) return
      stage.style.setProperty('--c', art.color)
      q('.u-label').innerHTML = `${h.genreName} 장르 점수가 가득 찼어요<small>책 사이로 누군가의 기척이…</small>`
      go(q('.u-rays'), [{ opacity: 0 }, { opacity: 0.85 }], 800)
      go(q('.u-glow'), [{ transform: 'scale(.6)' }, { transform: 'none' }], 800)
      go(q('.u-tint'), [{ opacity: 0 }, { opacity: 0.9 }], 800)
      await wait(800); if (!live()) return
      go(q('.u-label'), [{ opacity: 1 }, { opacity: 0 }], 300)
      go(q('.u-persp'), [{ transform: 'scale(1)' }, { transform: 'scale(2.8)' }], 750, { easing: 'cubic-bezier(.6,0,.9,.6)' })
      go(q('.u-gutter'), [{ transform: 'translateZ(1px) scale(1)' }, { transform: 'translateZ(1px) scale(5)' }], 750, { easing: 'ease-in' })
      await wait(650); if (!live()) return

      // 2. 장르색으로 빛나는 대사 한 줄
      goScene('quote')
      go(q('.u-flash'), [{ opacity: 0 }, { opacity: 1 }], 120)
      await wait(140); if (!live()) return
      ;['.u-book', '.u-label', '.u-dim', '.u-rays', '.u-tint'].forEach((s) => show(s, 0))
      show('.u-qs', 1)
      go(q('.u-flash'), [{ opacity: 1 }, { opacity: 0 }], 500)
      go(q('.u-emblem'), [{ transform: 'scale(.9) rotate(-8deg)', opacity: 0 }, { transform: 'scale(1.05) rotate(4deg)', opacity: 0.13 }], 2000, { easing: 'ease-out' })
      const chars = qa('.u-qt span')
      chars.forEach((s, n) => go(s, [{ opacity: 0, filter: 'blur(6px)', transform: 'translateY(6px)' }, { opacity: 1, filter: 'none', transform: 'none' }], 420, { delay: 250 + n * 38 }))
      await wait(250 + chars.length * 38 + 1100); if (!live()) return

      // 3. CG 에서 잘라낸 컷인 3개
      goScene('cutin')
      go(q('.u-qs'), [{ opacity: 1 }, { opacity: 0 }], 200)
      show('.u-cs', 1)
      const ci = q<HTMLImageElement>('.u-cimg')
      ci.style.width = `${nw}px`
      ci.style.height = `${nh}px`
      const dirs = [[30, 0], [0, -24], [-30, 10]]
      const place = (fx: number, fy: number, z: number, dx: number, dy: number, s: number) => {
        const h0 = H * z * s
        const w0 = h0 * (nw / nh)
        return `translate(${145 - fx * w0 + dx}px,${195 - fy * h0 + dy}px) scale(${(z * s * H) / nh})`
      }
      for (let n = 0; n < 3; n++) {
        const [fx, fy, z] = art.cutins[n]
        const [dx, dy] = dirs[n]
        go(q('.u-pflash'), [{ opacity: 0.9 }, { opacity: 0 }], 220)
        go(ci, [{ transform: place(fx, fy, z, dx, dy, 1.08) }, { transform: place(fx, fy, z, 0, 0, 1) }], 620, { easing: 'cubic-bezier(.15,.6,.3,1)' })
        go(q('.u-leak'), [{ transform: 'translateX(-110%)' }, { transform: 'translateX(110%)' }], 620, { easing: 'ease-in-out' })
        await wait(620); if (!live()) return
      }

      // 4. 전체샷
      show('.u-flash', 0)
      go(q('.u-flash'), [{ opacity: 0 }, { opacity: 1 }], 110)
      await wait(130); if (!live()) return
      skipped = true
      runFull()
    }
    play()
    return () => { alive = false; anims.forEach((a) => a.cancel()) }
  }, [h.code, h.genreName, art])

  const onTap = () => {
    if (sceneRef.current !== 'full') skipRef.current()
    else onTapEnd()
  }

  const heroSrc = art.cg ? '' : imgSrc
  const quote = [...art.catchphrase]
  return (
    <div className="unlock-ev" ref={viewRef} onClick={onTap}>
      <div className="u-stage" ref={stageRef} style={{ '--c': '#fff1cf' } as React.CSSProperties}>
        <div className="u-l u-shade" />
        <div className="u-l u-dim" />
        <div className="u-l u-glow"><div className="u-rays u-spin" /><div className="u-l u-tint" /></div>
        <div className="u-label">『{book}』{josa(book, '을', '를')} 서재에 꽂았어요</div>
        <div className="u-persp">
          <div className="u-book">
            <div className="u-pg l" /><div className="u-pg r" />
            {Array.from({ length: 10 }, (_, n) => <div className="u-leaf" key={n} />)}
            <div className="u-gutter" />
            <div className="u-cover"><i className="out"><b>{book}</b></i><i className="in" /></div>
          </div>
        </div>

        <div className="u-l u-qs">
          {art.cg && imgSrc && <div className="u-cbg u-qbg" style={{ backgroundImage: `url(${imgSrc})` }} />}
          <svg className="u-emblem" viewBox="0 0 100 100" fill="none" stroke="#fff" strokeWidth="1.6">
            <circle cx="50" cy="50" r="46" /><circle cx="50" cy="50" r="40" strokeDasharray="2 3" />
            <path d="M50 32c-8-5-19-6-28-4v40c9-2 20-1 28 4 8-5 19-6 28-4V28c-9-2-20-1-28 4Z" /><path d="M50 32v40" />
          </svg>
          <div className="u-qt">
            {quote.map((c, n) => {
              const dist = quote.length > 1 ? Math.abs((n / (quote.length - 1)) * 2 - 1) : 0
              return (
                <span key={n} className={c === ' ' ? 'u-sp' : undefined} style={{ '--edge': dist.toFixed(3) } as React.CSSProperties}>
                  {c === ' ' ? '\u00a0' : c}
                </span>
              )
            })}
          </div>
        </div>

        <div className="u-l u-cs">
          <div className="u-cbg" style={{ backgroundImage: imgSrc ? `url(${imgSrc})` : 'none' }} />
          <div className="u-panel">
            {imgSrc && <img className="u-cimg" src={imgSrc} alt="" draggable={false} />}
            <div className="u-leak" /><div className="u-pflash" />
          </div>
        </div>

        <div className={`u-l u-fs ${art.cg ? 'hascg' : ''}`}>
          <div className="u-spines" />
          {art.cg && imgSrc && <img className="u-cgimg" src={imgSrc} alt="" draggable={false} />}
          <div className="u-cgshade" />
          <div className="u-bign">{`${art.en}  ·  ${h.name}  ·  ${art.en}`}</div>
          <div>{[[60, 10], [150, 22], [230, 6], [300, 14], [110, 3]].map(([y, hh], n) =>
            <div className="u-streak" key={n} style={{ top: y, height: hh, transform: 'rotate(-24deg)' }} />)}</div>
          {heroSrc && <img className="u-hero" src={heroSrc} alt="" draggable={false} />}
          <div className="u-bar" />
          <div className="u-plate">
            <em>『{book}』{josa(book, '과', '와')} 함께한 {art.title}</em>
            <b>{h.name}{h.title ? ` · ${h.title}` : ''}</b>
            <span>{h.genreName} 담당</span>
          </div>
        </div>

        <div className="u-l u-flash" />
        <div className="u-hint">탭해서 첫 만남 보기 ▸</div>
        <div className="u-skip">탭해서 건너뛰기 ▸▸</div>
      </div>
      <span className="sr-only" aria-live="polite">{scene === 'full' ? `${h.name} 합류` : ''}</span>
    </div>
  )
}
