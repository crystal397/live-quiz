import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { adminApi, adminToken, type QuizSummary } from '../api'

/** 관리자가 로그인돼 있지 않으면 로그인 화면, 로그인돼 있으면 children. */
export function RequireAdmin({ children }: { children: React.ReactNode }) {
  const [loggedIn, setLoggedIn] = useState(() => adminToken.get() != null)

  useEffect(() => {
    const onLogout = () => setLoggedIn(false)
    window.addEventListener('livequiz:logout', onLogout)
    return () => window.removeEventListener('livequiz:logout', onLogout)
  }, [])

  return loggedIn ? <>{children}</> : <Login onDone={() => setLoggedIn(true)} />
}

function Login({ onDone }: { onDone: () => void }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  return (
    <div className="admin-page center">
      <form
        className="panel login"
        onSubmit={async (e) => {
          e.preventDefault()
          setBusy(true)
          setError(null)
          try {
            adminToken.set((await adminApi.login(password)).token)
            onDone()
          } catch (err) {
            setError(err instanceof Error ? err.message : '로그인하지 못했어요')
          } finally {
            setBusy(false)
          }
        }}
      >
        <h1>관리자 로그인</h1>
        <input className="text-input" type="password" autoFocus placeholder="관리자 비밀번호"
          value={password} onChange={(e) => setPassword(e.target.value)} />
        {error && <p className="error">{error}</p>}
        <button className="btn primary block" disabled={!password || busy}>로그인</button>
      </form>
    </div>
  )
}

export function AdminHome() {
  const [events, setEvents] = useState<QuizSummary[] | null>(null)
  const [title, setTitle] = useState('')
  const [error, setError] = useState<string | null>(null)

  const load = () => adminApi.quizzes().then(setEvents).catch((e) => setError(e.message))
  useEffect(() => { load() }, [])

  return (
    <div className="admin-page">
      <header className="admin-header">
        <h1>Live Quiz 관리</h1>
        <button className="btn ghost" onClick={() => { adminToken.clear(); window.dispatchEvent(new Event('livequiz:logout')) }}>
          로그아웃
        </button>
      </header>

      <form className="panel row" onSubmit={async (e) => {
        e.preventDefault()
        try {
          await adminApi.createQuiz(title)
          setTitle('')
          load()
        } catch (err) {
          setError(err instanceof Error ? err.message : '만들지 못했어요')
        }
      }}>
        <input className="text-input grow" maxLength={200} placeholder="새 퀴즈 이름 (예: 2026 연말 상식 퀴즈)"
          value={title} onChange={(e) => setTitle(e.target.value)} />
        <button className="btn primary" disabled={!title.trim()}>퀴즈 만들기</button>
      </form>
      {error && <p className="error">{error}</p>}

      <div className="event-list">
        {events?.length === 0 && <p className="muted">아직 만든 퀴즈가 없어요.</p>}
        {events?.map((ev) => (
          <Link key={ev.id} to={`/admin/quizzes/${ev.id}`} className="panel event-item">
            <div>
              <div className="event-title">{ev.title}</div>
              <div className="muted small">문제 {ev.questionCount}개 · {new Date(ev.createdAt).toLocaleDateString('ko-KR')}</div>
            </div>
            <span className="chev">›</span>
          </Link>
        ))}
      </div>
    </div>
  )
}
