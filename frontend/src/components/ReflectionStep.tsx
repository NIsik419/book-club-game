import { useEffect, useRef, useState } from 'react'
import { ApiError, heroineApi, reflectionApi } from '../api/client'
import type { ChooseResponse, HeroineState, ReflectionResponse, ReplyLine } from '../api/types'
import { josa } from '../lib/unlockData'
import HeroineImage from './HeroineImage'
import { useCooldown } from './RateLimitToast'

const MIN_LENGTH = 20
const MAX_LENGTH = 300

type Phase = 'write' | 'waiting' | 'reply' | 'choosing' | 'reaction' | 'error'

interface Props {
  userBookId: number
  bookTitle: string
  /** 받는 부원을 미리 보여 주려고 (그 장르 부원이 합류했으면 그 부원, 아니면 서하) */
  genreCode: string | null
  /** 이미 받은 답장이 있으면 선택지부터 (서재에서 이어서 고르기) */
  resume?: ReflectionResponse
  onDone: (result: ChooseResponse | null) => void
}

/**
 * 독후감 → 부원 답장 → 선택지 3개 → 호감도.
 * 독후감은 2~3줄(20~300자). 건너뛰면 "그 책 어땠어?" 기본 선택지가 나오고 기본 점수만 받음.
 * 호감도는 서버가 정하고 깎이지 않음.
 */
export default function ReflectionStep({ userBookId, bookTitle, genreCode, resume, onDone }: Props) {
  const [phase, setPhase] = useState<Phase>(resume ? 'reply' : 'write')
  const [heroines, setHeroines] = useState<HeroineState[]>([])
  const [text, setText] = useState('')
  const [reply, setReply] = useState<ReflectionResponse | null>(resume ?? null)
  const [lineIdx, setLineIdx] = useState(0)
  const [result, setResult] = useState<ChooseResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [skipping, setSkipping] = useState(false)
  const [textOverflow, setTextOverflow] = useState(false)
  const { cooldown, startCooldown } = useCooldown()
  const textareaRef = useRef<HTMLTextAreaElement>(null)

  useEffect(() => {
    const el = textareaRef.current
    if (!el) return
    setTextOverflow(text.length > 0 && el.scrollHeight > el.clientHeight + 1)
  }, [text, phase])

  useEffect(() => {
    heroineApi.list().then(setHeroines).catch(() => undefined)
  }, [])

  const guessed = heroines.find((h) => h.unlocked && h.genreCode === genreCode)?.code ?? 'seoha'
  const code = reply?.heroineCode ?? guessed
  const heroine = heroines.find((h) => h.code === code)
  const name = heroine?.name ?? (code === 'seoha' ? '윤서하' : '부원')
  const shortName = name.length === 3 ? name.slice(1) : name

  const length = text.trim().length
  const lines = reply?.lines ?? []
  const lastLine = lineIdx >= lines.length - 1

  const send = async (skip: boolean) => {
    setError(null)
    if (skip) setSkipping(true)
    else setPhase('waiting')
    try {
      const res = skip ? await reflectionApi.skip(userBookId) : await reflectionApi.write(userBookId, text.trim())
      setReply(res)
      setLineIdx(0)
      setPhase('reply')
    } catch (err) {
      if (err instanceof ApiError && err.status === 429) {
        startCooldown(err.retryAfterSec ?? 10)
      }
      setError((err as Error).message)
      // 길이 같은 건 고쳐서 다시 보내게, 이미 보낸 책이면 끝내기만
      setPhase((err as { code?: string }).code === 'REFLECTION_EXISTS' ? 'error' : 'write')
    } finally {
      setSkipping(false)
    }
  }

  const choose = async (choiceId: number) => {
    if (!reply) return
    setPhase('choosing')
    setError(null)
    try {
      setResult(await reflectionApi.choose(reply.reflectionId, choiceId))
      setPhase('reaction')
    } catch (err) {
      setError((err as Error).message)
      setPhase((err as { code?: string }).code === 'ALREADY_CHOSEN' ? 'error' : 'reply')
    }
  }

  let current: ReplyLine | undefined
  let speech: string
  if (phase === 'write') {
    speech = `『${bookTitle}』 다 읽었구나! 어땠는지 두세 줄로 들려줄래?`
  } else if (phase === 'waiting') {
    speech = '…'
  } else if (phase === 'reaction' && result) {
    current = result.reaction
    speech = result.reaction.text
  } else if (phase === 'error') {
    speech = '어라, 이 책 얘기는 벌써 했던 것 같은데?'
  } else {
    current = lines[Math.min(lineIdx, lines.length - 1)]
    speech = current?.text ?? ''
  }

  const canAdvance = phase === 'reply' && !lastLine
  const showChoices = (phase === 'reply' || phase === 'choosing') && lastLine && reply

  return (
    <div className="reflect">
      <div className="reflect-stage">
        <HeroineImage code={code} expr={current?.expr} className={`reflect-art expr-${current?.expr ?? 'normal'}`} alt={name} />
      </div>

      <div className="reflect-talk">
        <button type="button" className={`reflect-bubble ${canAdvance ? 'can-advance' : ''} ${phase === 'waiting' ? 'is-waiting' : ''}`}
                disabled={!canAdvance} onClick={() => setLineIdx((i) => i + 1)}>
          <strong>{shortName}</strong>
          <span key={`${phase}-${lineIdx}`}>{speech}</span>
          {canAdvance && <i className="reflect-next" aria-hidden>▼</i>}
        </button>
        {phase === 'waiting' && (
          <p className="muted reflect-wait">{shortName}{josa(shortName, '이', '가')} 읽는 중이에요. 조금 걸릴 수 있어요.</p>
        )}
        {error && <p className="error">{error}</p>}

        {phase === 'write' && (
          <div className="reflect-write">
            <textarea ref={textareaRef} value={text} maxLength={MAX_LENGTH} rows={3} onChange={(e) => setText(e.target.value)}
                      style={{ overflowY: textOverflow ? 'auto' : 'hidden' }}
                      placeholder="기억에 남는 장면이나 든 생각을 두세 줄로" />
            <div className="reflect-meta">
              <span className={length > 0 && length < MIN_LENGTH ? 'warn' : 'muted'}>
                {length < MIN_LENGTH ? `${MIN_LENGTH - length}자 더 써 줘요` : `${length}/${MAX_LENGTH}`}
              </span>
            </div>
            <div className="row">
              <button className="ghost" disabled={skipping || cooldown > 0} onClick={() => send(true)}>건너뛰기</button>
              <button className="primary" disabled={skipping || cooldown > 0 || length < MIN_LENGTH} onClick={() => send(false)}>
                {cooldown > 0 ? `${cooldown}초 뒤` : '보내기'}
              </button>
            </div>
          </div>
        )}

        {showChoices && (
          <ul className="reflect-choices">
            {reply.choices.map((c) => (
              <li key={c.id}>
                <button disabled={phase === 'choosing'} onClick={() => choose(c.id)}>{c.text}</button>
              </li>
            ))}
          </ul>
        )}

        {phase === 'reaction' && result && (
          <div className="reflect-result">
            <p className="reflect-gain">
              호감도 <b>+{result.affectionDelta}</b>
            </p>
            <div className="reflect-bar" aria-label={`호감도 ${result.affectionAfter}`}>
              <i style={{ width: `${result.nextThreshold ? Math.min(100, (result.affectionAfter / result.nextThreshold) * 100) : 100}%` }} />
            </div>
            <p className="muted">
              {result.stageName} · {result.affectionAfter}{result.nextThreshold ? ` / ${result.nextThreshold}` : ''}
            </p>
            {result.bookmarksEarned > 0 && (
              <p className="muted pace-note">
                {result.gateOpensInDays != null
                  ? `다음 단계는 ${result.gateOpensInDays}일 뒤에 열려요. `
                  : '이번 주 호감도는 다 찼어요. '}
                넘친 {result.bookmarksEarned}점은 책갈피로 모았어요.
              </p>
            )}
            {result.stageUp && (
              <p className="reflect-stageup">
                {shortName}{josa(shortName, '과', '와')} <b>{result.stageName}</b>{josa(result.stageName, '이', '가')} 됐어요!
                {result.newCards.length > 0 && ' 카드를 받았어요.'}
              </p>
            )}
            <button className="primary" onClick={() => onDone(result)}>확인</button>
          </div>
        )}

        {phase === 'error' && <button className="primary" onClick={() => onDone(null)}>확인</button>}
      </div>
    </div>
  )
}
