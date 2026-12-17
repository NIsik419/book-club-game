import { Component, type ErrorInfo, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'

interface InnerProps {
  children: ReactNode
  onGoLobby: () => void
}

interface State {
  hasError: boolean
}

class ErrorBoundaryInner extends Component<InnerProps, State> {
  state: State = { hasError: false }

  static getDerivedStateFromError(): State {
    return { hasError: true }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('[ErrorBoundary]', error, info.componentStack)
  }

  private resetToLobby = () => {
    this.setState({ hasError: false })
    this.props.onGoLobby()
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="soft-fallback" role="alert">
          <div className="soft-fallback-card">
            <h1>앗, 화면이 꼬였어</h1>
            <p className="muted">잠깐 동아리방으로 돌아가서 다시 열어 볼래?</p>
            <button className="primary" onClick={this.resetToLobby}>로비로</button>
          </div>
        </div>
      )
    }
    return this.props.children
  }
}

export default function ErrorBoundary({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  return (
    <ErrorBoundaryInner onGoLobby={() => navigate('/lobby', { replace: true })}>
      {children}
    </ErrorBoundaryInner>
  )
}
