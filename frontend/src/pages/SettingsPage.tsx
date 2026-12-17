import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import pkg from '../../package.json'
import { authApi } from '../api/client'
import PageHeader from '../components/PageHeader'
import ServerWakeNotice from '../components/ServerWakeNotice'
import { IS_DEMO } from '../demo/demoMode'
import { useAuth } from '../lib/auth'

const MIN_NICK = 2
const MAX_NICK = 12

export default function SettingsPage() {
  const navigate = useNavigate()
  const { me, refresh, logout } = useAuth()
  const [editing, setEditing] = useState(false)
  const [nickname, setNickname] = useState(me?.nickname ?? '')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [savedMsg, setSavedMsg] = useState<string | null>(null)

  const startEdit = () => {
    setNickname(me?.nickname ?? '')
    setError(null)
    setSavedMsg(null)
    setEditing(true)
  }

  const saveNickname = async (e: FormEvent) => {
    e.preventDefault()
    const trimmed = nickname.trim()
    if (trimmed.length < MIN_NICK || trimmed.length > MAX_NICK) {
      setError(`닉네임은 ${MIN_NICK}~${MAX_NICK}자로 적어 줘요.`)
      return
    }
    setSaving(true)
    setError(null)
    try {
      await authApi.updateNickname(trimmed)
      await refresh()
      setEditing(false)
      setSavedMsg('닉네임을 바꿨어요!')
    } catch (err) {
      setError((err as Error).message || '닉네임을 바꾸지 못했어요.')
    } finally {
      setSaving(false)
    }
  }

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className={`page settings-page${IS_DEMO ? ' is-demo' : ''}`}>
      <PageHeader title="설정" back fallback="/lobby" />

      <div className="settings-grid">
        <section className="settings-card">
          <h2>내 정보</h2>
          {!editing ? (
            <div className="settings-row">
              <div>
                <span className="settings-label">닉네임</span>
                <strong className="settings-val">{me?.nickname ?? '신입'}</strong>
              </div>
              <button type="button" onClick={startEdit}>수정</button>
            </div>
          ) : (
            <form className="settings-nick-form" onSubmit={saveNickname}>
              <input
                value={nickname}
                maxLength={MAX_NICK}
                placeholder="2~12자 닉네임"
                onChange={(e) => setNickname(e.target.value)}
                autoFocus
              />
              <div className="settings-nick-actions">
                <button type="button" className="ghost" disabled={saving} onClick={() => setEditing(false)}>취소</button>
                <button type="submit" className="primary" disabled={saving}>{saving ? '저장 중…' : '저장'}</button>
              </div>
              <ServerWakeNotice active={saving} compact />
            </form>
          )}
          {error && <p className="error settings-msg">{error}</p>}
          {savedMsg && <p className="settings-ok settings-msg">{savedMsg}</p>}

          <div className="settings-divider" />

          <div className="settings-row">
            <div>
              <span className="settings-label">계정</span>
              <span className="muted settings-email">{me?.email ?? (IS_DEMO ? '데모 계정' : '')}</span>
            </div>
            <button type="button" className="settings-logout" onClick={handleLogout}>로그아웃</button>
          </div>
        </section>

        <section className="settings-card">
          <h2>앱 정보 &amp; 크레딧</h2>
          <div className="settings-row">
            <span className="settings-label">버전</span>
            <span className="settings-ver">v{pkg.version}</span>
          </div>
          <div className="settings-credits">
            <p><b>책 동아리</b> · 읽은 책으로 부원을 모으는 독서 동아리 게임</p>
            <p className="muted">기획 · 개발: 책 동아리 팀 (크레딧 준비 중)</p>
            <p className="muted">일러스트 · 대본: 동아리방 제작진 (크레딧 준비 중)</p>
            <p className="muted">도서 검색 · 추천 데이터: 카카오 도서 API · 도서관 정보나루</p>
          </div>
        </section>
      </div>
    </div>
  )
}
