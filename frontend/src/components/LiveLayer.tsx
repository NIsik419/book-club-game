import { useEffect, useRef } from 'react'
import { RigActor } from '../rig/RigActor'
import { RigStage } from '../rig/RigStage'
import { loadRig } from '../rig/registry'

interface Props {
  /** 리그로 그릴 부원 code → 자리 잡을 DOM 요소 (로비 버튼) */
  anchors: Record<string, HTMLElement | null>
  /** 확대 화면이 떠 있으면 로비 쪽은 멈춤 */
  paused?: boolean
  /** 리그가 준비되면 알려줌 (그 전까지는 원래 스탠딩 그림이 보임) */
  onReady?: (code: string) => void
  /** 배경 빛에 맞춰 곱하는 색 */
  tint?: number
}

/**
 * 로비 전체를 덮는 캔버스 하나 (클릭은 통과). 부원이 늘어도 캔버스는 하나만 씀.
 * 여기서는 가벼운 버전(합친 레이어 몇 장, 숨쉬기와 깜빡임만)을 그림.
 */
export default function LiveLayer({ anchors, paused = false, onReady, tint }: Props) {
  const hostRef = useRef<HTMLDivElement>(null)
  const stageRef = useRef<RigStage | null>(null)
  const readyRef = useRef(onReady)
  readyRef.current = onReady

  useEffect(() => {
    if (!hostRef.current) return
    const stage = new RigStage(hostRef.current)
    stageRef.current = stage
    return () => {
      stage.destroy()
      stageRef.current = null
    }
  }, [])

  const key = Object.entries(anchors)
    .filter(([, el]) => el)
    .map(([c]) => c)
    .sort()
    .join(',')

  useEffect(() => {
    const stage = stageRef.current
    if (!stage) return
    let cancelled = false
    const codes = key ? key.split(',') : []
    for (const code of codes) {
      const el = anchors[code]
      if (!el) continue
      Promise.all([stage.whenReady(), loadRig(code, 'lite')])
        .then(([, { rig, textures }]) => {
          if (cancelled || stageRef.current !== stage) return
          stage.add(code, new RigActor(rig, textures, 'lite'), el, { tint })
          readyRef.current?.(code)
        })
        .catch((err) => console.warn('[rig] 로비 리그를 못 불러와서 그림으로 보여줌', code, err))
    }
    return () => {
      cancelled = true
      for (const code of codes) stage.remove(code)
    }
    // anchors 객체는 매 렌더 새로 만들어지므로 key 로만 다시 실행
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key])

  useEffect(() => {
    stageRef.current?.setPaused(paused)
  }, [paused])

  return <div ref={hostRef} className="live-layer" aria-hidden />
}
