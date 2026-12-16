import { useEffect, useMemo, useState } from 'react'
import { bookApi, heroineApi } from '../api/client'
import { useAuth } from '../lib/auth'
import { usePlacement } from '../layout/placement'
import {
  fillText, isChoice, poseFor, shortName,
  type Scene, type ScriptChoice, type ScriptLine, type ScriptSay, type ScriptVars,
} from '../lib/script'
import { artCacheKey, failedArtUrls, heroineArtCandidates, resolvedArtCache } from './HeroineImage'

interface Props {
  scene: Scene
  /** {bookTitle} 등. 닉네임은 로그인 정보에서 자동으로 */
  vars?: ScriptVars
  /** 부원 code → 이름. 안 주면 서버 목록에서 */
  names?: Record<string, string | null | undefined>
  /** 끝에 추천 책(hook) 카드 보여 주기 */
  showHook?: boolean
  onFinish: () => void
}

/**
 * 비주얼노벨 대사창 (대본 JSON 재생).
 * 탭하면 글자 다 보이기 → 한 번 더 탭하면 다음 줄. 선택지는 버튼, 고른 쪽 대사를 재생하고 본 줄로 합류.
 * 부원 그림은 마지막으로 말한 부원의 표정을 유지 (주인공 대사·나레이션 땐 그대로).
 */
export default function StoryPlayer({ scene, vars, names, showHook = true, onFinish }: Props) {
  const { me } = useAuth()
  const place = usePlacement()
  const fetchedNames = useHeroineNames()
  const allNames: Record<string, string | null | undefined> = { ...fetchedNames, ...names }
  const fill = (t: string) => fillText(t, { nickname: me?.nickname, ...vars })

  const [seq, setSeq] = useState<ScriptLine[]>(scene.lines)
  const [index, setIndex] = useState(0)
  const [shown, setShown] = useState(0)
  const [phase, setPhase] = useState<'lines' | 'hook'>('lines')

  // 다른 장면으로 바뀌면 처음부터
  useEffect(() => {
    setSeq(scene.lines)
    setIndex(0)
    setPhase('lines')
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scene.id])

  const current: ScriptLine | undefined = seq[index]
  const say = current && !isChoice(current) ? current : null
  const choice = current && isChoice(current) ? current : null
  const text = say ? fill(say.text) : ''
  const typing = phase === 'lines' && shown < text.length

  // 지금 줄까지 마지막으로 말한 부원과 표정
  const { artCode, expr } = useMemo(() => {
    let artCode = scene.heroine
    let expr: string | undefined
    for (let i = 0; i <= index && i < seq.length; i++) {
      const l = seq[i]
      if (isChoice(l) || !l.speaker || l.speaker === 'player') continue
      artCode = l.speaker
      expr = l.expr
    }
    return { artCode, expr }
  }, [seq, index, scene.heroine])
  const artSrc = useArt(artCode, poseFor(expr))

  useEffect(() => {
    setShown(0)
  }, [index, seq])

  useEffect(() => {
    if (!typing) return
    const t = setTimeout(() => setShown((s) => s + 1), 35)
    return () => clearTimeout(t)
  }, [shown, typing])

  const end = () => {
    if (phase === 'lines' && showHook && scene.hook) setPhase('hook')
    else onFinish()
  }

  const advance = () => {
    if (phase !== 'lines' || choice) return
    if (typing) setShown(text.length)
    else if (index < seq.length - 1) setIndex(index + 1)
    else end()
  }

  const pick = (opt: ScriptChoice['choice'][number]) => {
    const next = [...seq.slice(0, index), ...opt.lines, ...seq.slice(index + 1)]
    setSeq(next)
    if (index >= next.length) end()
  }

  const speakerName = (l: ScriptSay): string | null => {
    if (l.name) return l.name
    if (!l.speaker) return null
    if (l.speaker === 'player') return me?.nickname || '나'
    return shortName(allNames[l.speaker]) ?? '???'
  }

  const name = say ? speakerName(say) : null
  const boxClass = ['story-box', say?.speaker === 'player' ? 'is-player' : '', say && !name ? 'is-narration' : '']
    .filter(Boolean).join(' ')

  return (
    <div className={`story bg-${scene.background ?? 'default'}`} onClick={advance}>
      {artSrc && <img className="heroine-img story-art" src={artSrc} alt="" draggable={false} decoding="async" {...place('story.character')} />}

      {phase === 'lines' && choice && (
        <div className="story-choices" onClick={(e) => e.stopPropagation()}>
          {choice.choice.map((opt, n) => (
            <button key={n} className="story-choice" onClick={() => pick(opt)}>{fill(opt.text)}</button>
          ))}
        </div>
      )}

      {phase === 'lines' && say && (
        <div className={boxClass} {...place('story.dialogue')}>
          {name && <div className="story-speaker">{name}</div>}
          <p className="story-text">{text.slice(0, shown)}</p>
          {!typing && <span className="story-next">▼</span>}
        </div>
      )}

      {phase === 'hook' && scene.hook && (
        <HookCard hook={scene.hook} recommender={allNames[scene.heroine] ?? null} onDone={onFinish} />
      )}

      {phase === 'lines' && (
        <button className="story-skip" onClick={(e) => { e.stopPropagation(); end() }}>건너뛰기</button>
      )}
    </div>
  )
}

/** 장면 끝 추천 책: "읽을 책에 담기" */
function HookCard({ hook, recommender, onDone }: {
  hook: NonNullable<Scene['hook']>
  recommender: string | null
  onDone: () => void
}) {
  const [state, setState] = useState<'idle' | 'saving' | 'done' | 'error'>('idle')
  const [msg, setMsg] = useState('')

  const save = async () => {
    setState('saving')
    setMsg('')
    try {
      const results = await bookApi.search(hook.query)
      const norm = (s: string) => s.replace(/\s+/g, '')
      const hit = results.find((b) => norm(b.title).includes(norm(hook.title))) ?? results[0]
      if (!hit) throw new Error('책을 못 찾았어요. 나중에 서재에서 검색해 담아 줘요.')
      await bookApi.wantToRead(hit.isbn13, recommender ?? undefined)
      setMsg(`『${hit.title}』, 읽을 책에 담았어요.`)
      setState('done')
    } catch (err) {
      setMsg((err as Error).message)
      setState('error')
    }
  }

  return (
    <div className="story-hook" onClick={(e) => e.stopPropagation()}>
      <small>{recommender ? `${shortName(recommender)}의 추천` : '추천 책'}</small>
      <strong>『{hook.title}』</strong>
      <span className="muted">{hook.author}</span>
      {msg && <p className={state === 'error' ? 'error' : 'muted'}>{msg}</p>}
      <div className="row">
        {state !== 'done' && (
          <button className="primary" disabled={state === 'saving'} onClick={save}>
            {state === 'saving' ? '담는 중…' : '읽을 책에 담기'}
          </button>
        )}
        <button className={state === 'done' ? 'primary' : 'ghost'} onClick={onDone}>
          {state === 'done' ? '계속' : '다음에'}
        </button>
      </div>
    </div>
  )
}

/** 부원 이름 목록 (잠긴 부원은 null) */
function useHeroineNames(): Record<string, string | null> {
  const [names, setNames] = useState<Record<string, string | null>>({})
  useEffect(() => {
    let alive = true
    heroineApi.list()
      .then((list) => { if (alive) setNames(Object.fromEntries(list.map((h) => [h.code, h.name]))) })
      .catch(() => undefined)
    return () => { alive = false }
  }, [])
  return names
}

/**
 * 표정 그림 주소. standing_{expr}.webp → .png → .svg → standing.webp → .png → .svg 순서로 먼저 불러 보고,
 * 찾을 때까지는 앞 그림을 그대로 둬서 표정 바뀔 때 깜빡이지 않게 함.
 * HeroineImage 와 같은 캐시(resolvedArtCache / failedArtUrls)를 공유함.
 */
function useArt(code: string, pose: string): string | null {
  const key = artCacheKey(code, pose)
  const [src, setSrc] = useState<string | null>(() => resolvedArtCache.get(key) ?? null)
  useEffect(() => {
    const cached = resolvedArtCache.get(key)
    if (cached) {
      setSrc(cached)
      return
    }
    let alive = true
    const list = heroineArtCandidates(code, pose)
    const tryAt = (i: number) => {
      let idx = i
      while (idx < list.length && failedArtUrls.has(list[idx])) idx++
      if (idx >= list.length) return
      const url = list[idx]
      const img = new Image()
      img.onload = () => {
        resolvedArtCache.set(key, url)
        if (alive) setSrc(url)
      }
      img.onerror = () => {
        failedArtUrls.add(url)
        tryAt(idx + 1)
      }
      img.src = url
    }
    tryAt(0)
    return () => { alive = false }
  }, [key, code, pose])
  return src
}
