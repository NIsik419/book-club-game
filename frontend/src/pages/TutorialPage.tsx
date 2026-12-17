import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { authApi } from '../api/client'
import PageHeader from '../components/PageHeader'
import RegisterFlow, { type GuideContext, type Step } from '../components/RegisterFlow'
import { useAuth } from '../lib/auth'
import { tutorialScript } from '../lib/script'

const bubbles = tutorialScript?.bubbles ?? {}
const say = (...keys: string[]) => keys.map((k) => bubbles[k]?.text).filter(Boolean).join(' ') || undefined

/** 단계별 서하 말풍선 (scripts/tutorial.json) */
function guideFor({ step, hasResults, genreCode }: GuideContext): string | undefined {
  switch (step) {
    case 'search': return hasResults ? say('search') : say('intro', 'search')
    case 'rate': return say('select', 'rate')
    case 'result':
      if (!genreCode) return say('result_unmapped')
      return genreCode === 'LITERATURE' ? say('result_literature', 'result') : say('result')
    default: return undefined
  }
}

/** 첫 책 등록 튜토리얼. 등록 흐름은 일반 등록과 같고 서하 안내 말풍선만 붙음 */
export default function TutorialPage() {
  const navigate = useNavigate()
  const { refresh } = useAuth()
  const [ending, setEnding] = useState<'done' | 'skip' | null>(null)
  const [step, setStep] = useState<Step>('search')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const finish = async () => {
    if (saving) return
    setSaving(true)
    setError(null)
    try {
      await authApi.progress({ tutorialDone: true })
      await refresh()
      navigate('/lobby', { replace: true })
    } catch (err) {
      setError((err as Error).message || '진행을 저장하지 못했어요. 다시 시도해 줘요.')
    } finally {
      setSaving(false)
    }
  }

  if (ending) {
    return (
      <div className="page tutorial">
        <PageHeader title="첫 책 등록하기" />
        <div className="guide-bubble"><strong>서하</strong> {say(ending)}</div>
        {error && <p className="error center-text">{error}</p>}
        <div className="row">
          {ending === 'skip' && <button className="ghost" disabled={saving} onClick={() => setEnding(null)}>지금 할게요</button>}
          <button className="primary" disabled={saving} onClick={() => void finish()}>
            {saving ? '들어가는 중…' : '동아리방으로'}
          </button>
        </div>
      </div>
    )
  }

  return (
    <div className="page tutorial">
      <PageHeader title="첫 책 등록하기" />
      <RegisterFlow guide={guideFor} onStepChange={setStep} onFinished={() => setEnding('done')} />
      {(step === 'search' || step === 'rate') && (
        <button className="link" onClick={() => setEnding('skip')}>나중에 할게요</button>
      )}
    </div>
  )
}
