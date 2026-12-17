import { useEffect, useRef, useState } from 'react'
import { RigActor } from '../rig/RigActor'
import { RigStage } from '../rig/RigStage'
import { RIGGED, hasRig, loadRig } from '../rig/registry'
import HeroineImage from './HeroineImage'

/** 문장 끝 글자의 모음으로 입 모양 고르기: 아 계열 talk, 오·우·어 계열 o, 이·에·으 계열 i, 그 외 다문 입 */
const JUNG_TALK = new Set([0, 1, 2, 3, 9, 10, 14, 15])
const JUNG_O = new Set([4, 6, 8, 11, 12, 13, 17])
function mouthFor(ch: string | undefined): string | null {
  if (!ch) return null
  const code = ch.charCodeAt(0) - 0xac00
  if (code < 0 || code > 11171) return /[a-zA-Z0-9]/.test(ch) ? 'talk' : null
  const jung = Math.floor((code % 588) / 28)
  if (JUNG_TALK.has(jung)) return 'talk'
  if (JUNG_O.has(jung)) return 'o'
  return 'i'
}

/** 문장(또는 대사)의 마지막 글자인지: 뒤에 문장부호나 끝만 남았으면 그 글자 모음으로 입을 잠깐 멈춤 */
function isLastSpoken(chars: string[], idx: number): boolean {
  for (let j = idx + 1; j < chars.length; j++) {
    const c = chars[j]
    if (/[.!?…~]/.test(c)) return true
    if (!/[\s,]/.test(c)) return false
  }
  return true
}

interface Props {
  code: string
  name: string
  title?: string | null
  greeting?: string | null
  /** 라이브 리그가 없는 부원이거나 리그 로드 실패 시 사용할 표정 */
  expr?: string | null
  onChat: () => void
  onClose: () => void
}

/**
 * 로비에서 부원을 누르면 뜨는 확대 화면.
 * 라이브 리그가 있으면 풀 리그(머리카락 흔들림, 시선 따라오기, 말할 때 입)를 쓰고,
 * 리그가 없거나 로드에 실패하면 공용 표정 폴백(HeroineImage)으로 스탠딩을 표시함.
 */
export default function HeroineFocus({ code, name, title, greeting, expr, onChat, onClose }: Props) {
  const hostRef = useRef<HTMLDivElement>(null)
  const anchorRef = useRef<HTMLDivElement>(null)
  const actorRef = useRef<RigActor | null>(null)
  const rigged = hasRig(code)
  const [rigFailed, setRigFailed] = useState(false)
  const [ready, setReady] = useState(!rigged)
  const [line, setLine] = useState(greeting ?? '')
  const [shown, setShown] = useState('')
  const poseLines = RIGGED[code]?.poseLines ?? {}
  const useStatic = !rigged || rigFailed

  // 무대 + 풀 리그 (리그가 있는 부원만)
  useEffect(() => {
    if (!rigged) {
      setReady(true)
      return
    }
    setRigFailed(false)
    const host = hostRef.current
    const anchor = anchorRef.current
    if (!host || !anchor) return
    const stage = new RigStage(host, { followPointer: true })
    let alive = true
    Promise.all([stage.whenReady(), loadRig(code, 'full')])
      .then(([, { rig, textures }]) => {
        if (!alive) return
        const actor = new RigActor(rig, textures, 'full')
        actorRef.current = actor
        stage.add(code, actor, anchor, { minTop: 0.06 })
        setReady(true)
      })
      .catch(() => {
        if (!alive) return
        setRigFailed(true)
        setReady(true)
      })
    return () => {
      alive = false
      actorRef.current = null
      stage.destroy()
    }
  }, [code, rigged])

  // 대사를 한 글자씩, 그동안 입이 움직임
  useEffect(() => {
    if (!ready) return
    setShown('')
    if (!line) return
    const chars = [...line]
    let i = 0
    let stopTimer: number | undefined
    actorRef.current?.setTalking(true)
    const id = window.setInterval(() => {
      i += 1
      setShown(chars.slice(0, i).join(''))
      const a = actorRef.current
      const ch = chars[i - 1]
      // 문장부호·띄어쓰기에서는 입을 다물고, 글자가 나오면 다시 뻐끔
      if (/[\s.,!?…~]/.test(ch)) a?.setMouthShape(null)
      else if (isLastSpoken(chars, i - 1)) a?.setMouthShape(mouthFor(ch))
      else a?.setMouthShape(undefined)
      if (i >= chars.length) {
        window.clearInterval(id)
        stopTimer = window.setTimeout(() => actorRef.current?.setTalking(false), 320)
      }
    }, 95)
    return () => {
      window.clearInterval(id)
      if (stopTimer !== undefined) window.clearTimeout(stopTimer)
      actorRef.current?.setTalking(false)
    }
  }, [line, ready])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  const switchPose = () => {
    const a = actorRef.current
    if (!a) return
    const poses = a.rig.poses
    if (poses.length < 2) return
    const next = poses[(poses.indexOf(a.getPose()) + 1) % poses.length]
    a.setPose(next)
    setLine(poseLines[next] ?? greeting ?? '')
  }

  return (
    <div className="focus-overlay" role="dialog" aria-label={`${name} 크게 보기`}>
      <button className="focus-backdrop" onClick={onClose} aria-label="닫기" />
      <div ref={hostRef} className="focus-stage">
        <div ref={anchorRef} className="focus-anchor">
          {useStatic && <HeroineImage code={code} expr={expr} className="focus-art" alt={name} />}
        </div>
        {!useStatic && <button className="focus-hit" onClick={switchPose} aria-label={`${name} 포즈 바꾸기`} />}
      </div>
      {!ready && <div className="focus-loading">불러오는 중…</div>}
      <div className="focus-card">
        <small>{name}{title ? ` · ${title}` : ''}</small>
        <p>{shown || ' '}</p>
        <div className="focus-actions">
          <button className="focus-chat" onClick={onChat}>대화하기</button>
          <button className="focus-close" onClick={onClose}>닫기</button>
        </div>
      </div>
    </div>
  )
}
