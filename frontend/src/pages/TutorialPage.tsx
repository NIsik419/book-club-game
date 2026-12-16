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

  const finish = async () => {
    await authApi.progress({ tutorialDone: true })
    await refresh()
    navigate('/lobby', { replace: true })
  }

  if (ending) {
    return (
      <div className="page tutorial">
        <PageHeader title="첫 책 등록하기" />
        <div className="guide-bubble"><strong>서하</strong> {say(ending)}</div>
        <div className="row">
          {ending === 'skip' && <button className="ghost" onClick={() => setEnding(null)}>지금 할게요</button>}
          <button className="primary" onClick={finish}>동아리방으로</button>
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
