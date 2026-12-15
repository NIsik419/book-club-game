import { useNavigate } from 'react-router-dom'
import { authApi } from '../api/client'
import PageHeader from '../components/PageHeader'
import RegisterFlow from '../components/RegisterFlow'
import { useAuth } from '../lib/auth'

/** 첫 책 등록 튜토리얼. 등록 흐름은 일반 등록과 같고 서하 안내 말풍선만 붙음 */
export default function TutorialPage() {
  const navigate = useNavigate()
  const { refresh } = useAuth()

  const done = async () => {
    await authApi.progress({ tutorialDone: true })
    await refresh()
    navigate('/lobby', { replace: true })
  }

  return (
    <div className="page tutorial">
      <PageHeader title="첫 책 등록하기" />
      <RegisterFlow
        guide={{
          search: '최근에 읽은 책을 검색해 봐. 장르마다 담당 부원이 있어!',
          rate: '별점이랑 한 줄 감상을 남겨 줘. 감상은 안 써도 괜찮아.',
          result: '장르 점수가 쌓였지? 30점이 되면 그 장르 부원이 동아리에 와.',
        }}
        onFinished={done}
      />
      <button className="link" onClick={done}>나중에 할게요</button>
    </div>
  )
}
