import { useEffect, useState, useSyncExternalStore } from 'react'
import type { CSSProperties, PointerEvent as RPointerEvent } from 'react'
import { currentProfile, getLayouts, setLayouts, type Box, type Layouts, type Profile } from './placement'
import saved from './layout.json'

/**
 * 개발용 배치 편집기 (?edit=1 로 켜고 ?edit=0 으로 끔). main.tsx 에서 DEV 일 때만 불러옴.
 * 화면에 있는 [data-place] 요소 위에 손잡이를 그리고, 끌면 현재 프로필의 값만 바꿈.
 */
const PROFILE_LABEL: Record<Profile, string> = { phone: '폰 가로', desktop: '데스크탑', portrait: '세로' }
const CORNERS = [[0, 0], [1, 0], [0, 1], [1, 1]] as const

interface Target { id: string; el: HTMLElement; rect: DOMRect }

function findTargets(): Target[] {
  return [...document.querySelectorAll<HTMLElement>('[data-place]')]
    .map((el) => ({ id: el.dataset.place!, el, rect: el.getBoundingClientRect() }))
    .filter((t) => t.rect.width > 0 && t.rect.height > 0)
    // 작은 요소의 손잡이가 위에 오게
    .sort((a, b) => b.rect.width * b.rect.height - a.rect.width * a.rect.height)
}

/** 원래 값의 단위(% 또는 px)를 유지해서 px 값을 문자열로 */
function toUnit(px: number, base: number, like: string | undefined): string {
  if (like && /^-?[\d.]+px$/.test(like)) return `${Math.round(px)}px`
  return `${Math.round((px / base) * 10000) / 100}%`
}

function startDrag(e: RPointerEvent, t: Target, corner: readonly [number, number] | null) {
  e.preventDefault()
  e.stopPropagation()
  const profile = currentProfile()
  const box = getLayouts()[profile][t.id]
  const parent = t.el.offsetParent as HTMLElement | null
  if (!box || !parent) return
  const cw = parent.clientWidth, ch = parent.clientHeight
  // 해금 연출처럼 무대가 scale 돼 있어도 마우스 이동량이 맞게
  const scale = parent.getBoundingClientRect().width / parent.offsetWidth || 1
  const cs = getComputedStyle(t.el)
  const [ax, ay] = box.anchor
  const x = parseFloat(cs.left), y = parseFloat(cs.top)
  const w = t.el.offsetWidth, h = t.el.offsetHeight
  const x0 = e.clientX, y0 = e.clientY

  const move = (ev: PointerEvent) => {
    const dx = (ev.clientX - x0) / scale, dy = (ev.clientY - y0) / scale
    const next: Box = { ...box }
    if (!corner) {
      next.left = toUnit(x + dx, cw, box.left)
      next.top = toUnit(y + dy, ch, box.top)
    } else {
      const [cx, cy] = corner
      let nw = Math.max(40, w + (cx ? dx : -dx))
      let nh = h
      if (box.maxWidth) {
        next.maxWidth = toUnit(nw, cw, box.maxWidth)
      } else {
        nh = Math.max(24, h + (cy ? dy : -dy))
        if (box.width) next.width = toUnit(nw, cw, box.width)
        else nw = w * (nh / h) // 높이만 있는 요소는 비율 유지
        if (box.height) next.height = toUnit(nh, ch, box.height)
        else nh = h
      }
      // 잡은 모서리의 반대편이 제자리에 있게 기준점을 옮김
      const l = x - ax * w + (cx ? 0 : w - nw)
      const top = y - ay * h + (cy ? 0 : h - nh)
      next.left = toUnit(l + ax * nw, cw, box.left)
      next.top = toUnit(top + ay * nh, ch, box.top)
    }
    const all = getLayouts()
    setLayouts({ ...all, [profile]: { ...all[profile], [t.id]: next } })
  }
  const up = () => {
    window.removeEventListener('pointermove', move)
    window.removeEventListener('pointerup', up)
    window.removeEventListener('pointercancel', up)
  }
  window.addEventListener('pointermove', move)
  window.addEventListener('pointerup', up)
  window.addEventListener('pointercancel', up)
}

const format = (l: Layouts) => JSON.stringify(l, null, 2) + '\n'

export default function LayoutEditor() {
  const [targets, setTargets] = useState<Target[]>([])
  const [locked, setLocked] = useState(true)
  const [atTop, setAtTop] = useState(false)
  const [msg, setMsg] = useState('')
  const [copyText, setCopyText] = useState<string | null>(null)
  useSyncExternalStore(
    (l) => { window.addEventListener('resize', l); return () => window.removeEventListener('resize', l) },
    currentProfile,
  )

  useEffect(() => {
    let id = 0, last = ''
    const tick = () => {
      const found = findTargets()
      const key = found.map((t) => `${t.id}:${t.rect.x},${t.rect.y},${t.rect.width},${t.rect.height}`).join('|')
      if (key !== last) { last = key; setTargets(found) }
      id = requestAnimationFrame(tick)
    }
    tick()
    return () => cancelAnimationFrame(id)
  }, [])

  const save = async () => {
    setMsg('저장 중…')
    try {
      const res = await fetch('/__layout-editor/save', {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: format(getLayouts()),
      })
      if (!res.ok) throw new Error(`${res.status} ${await res.text()}`)
      setMsg('layout.json 에 저장됨')
    } catch (e) {
      setMsg(`저장 실패 (${(e as Error).message}). JSON 복사를 써 주세요`)
    }
  }

  const copy = async () => {
    const text = format(getLayouts())
    try {
      await navigator.clipboard.writeText(text)
      setMsg('복사됨')
    } catch {
      setCopyText(text) // 클립보드가 막힌 환경(http 로 폰 접속 등)
    }
  }

  return (
    <>
      {locked && targets.map((t) => (
        <div key={t.id} onPointerDown={(e) => startDrag(e, t, null)}
             style={{ ...S.box, left: t.rect.left, top: t.rect.top, width: t.rect.width, height: t.rect.height }}>
          <span style={S.label}>{t.id}</span>
          {CORNERS.map((c) => (
            <i key={c.join()} data-corner={c.join()} onPointerDown={(e) => startDrag(e, t, c)}
               style={{ ...S.handle, left: `${c[0] * 100}%`, top: `${c[1] * 100}%`,
                        // 화면 끝에 붙은 요소도 잡히게 손잡이를 상자 안쪽에 둠
                        translate: `${-c[0] * 100}% ${-c[1] * 100}%`, cursor: c[0] === c[1] ? 'nwse-resize' : 'nesw-resize' }} />
          ))}
        </div>
      ))}
      <div style={{ ...S.toolbar, ...(atTop ? { top: 4 } : { bottom: 4 }) }}>
        <b>{PROFILE_LABEL[currentProfile()]}</b>
        <button style={S.btn} onClick={save}>저장</button>
        <button style={S.btn} onClick={copy}>JSON 복사</button>
        <button style={S.btn} onClick={() => { setLayouts(saved as unknown as Layouts); setMsg('파일 값으로 되돌림') }}>되돌리기</button>
        <button style={S.btn} onClick={() => setLocked(!locked)}>{locked ? '앱 조작' : '배치 편집'}</button>
        <button style={S.btn} onClick={() => setAtTop(!atTop)} title="도구 막대 위치 바꾸기">↕</button>
        {msg && <span>{msg}</span>}
      </div>
      {copyText !== null && (
        <div style={S.copyBox}>
          <textarea readOnly value={copyText} style={{ flex: 1, fontSize: 11 }} onFocus={(e) => e.target.select()} autoFocus />
          <button style={S.btn} onClick={() => setCopyText(null)}>닫기</button>
        </div>
      )}
    </>
  )
}

const S = {
  box: { position: 'fixed', zIndex: 100000, outline: '1.5px dashed #00a3ff', background: 'rgba(0,163,255,.08)', cursor: 'move', touchAction: 'none' },
  label: { position: 'absolute', left: 18, top: 0, padding: '0 4px', font: '10px/16px monospace', color: '#fff', background: '#00a3ff', pointerEvents: 'none', whiteSpace: 'nowrap' },
  handle: { position: 'absolute', width: 16, height: 16, background: '#fff', border: '2px solid #00a3ff', borderRadius: 4, touchAction: 'none' },
  toolbar: { position: 'fixed', left: 4, zIndex: 100001, display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 4, maxWidth: 135, padding: 6, borderRadius: 10, background: 'rgba(20,20,24,.88)', color: '#fff', font: '11px system-ui' },
  btn: { padding: '4px 7px', fontSize: 11, borderRadius: 6, border: 0, background: '#fff', color: '#111' },
  copyBox: { position: 'fixed', inset: 24, zIndex: 100002, display: 'flex', flexDirection: 'column', gap: 6, padding: 8, borderRadius: 10, background: 'rgba(20,20,24,.95)' },
} satisfies Record<string, CSSProperties>
