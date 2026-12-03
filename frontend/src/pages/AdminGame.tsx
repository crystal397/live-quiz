import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { adminApi, PHASE_LABEL, type AdminGame as Game } from '../api'
import { joinUrl, usePolling, useServerNow } from '../hooks'

/** 운영자용 진행 화면. 태블릿·노트북에 띄워 두고 "다음"을 누르며 진행한다. */
export function AdminGame() {
  const id = Number(useParams().id)
  const [game, setGame] = useState<Game | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => setGame(await adminApi.game(id)), [id])
  usePolling(load, 1000)
  const now = useServerNow(game?.screen.serverTime)

  const act = async (action: () => Promise<unknown>) => {
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      await action()
      await load()
    } catch (e) {
      setError(e instanceof Error ? e.message : '실패했어요')
    } finally {
      setBusy(false)
    }
  }

  if (!game) return <div className="admin-page">{error ? <p className="error">{error}</p> : <div className="spinner" />}</div>
  const s = game.screen
  const last = s.questionIndex >= s.questionCount - 1

  const nextLabel = {
    LOBBY: '첫 문제 시작 →',
    QUESTION: '지금 마감하고 정답 공개',
    REVEAL: last ? '최종 결과(시상대) →' : '순위 보기 →',
    LEADERBOARD: '다음 문제 →',
    FINISHED: '게임이 끝났어요',
  }[s.phase]

  let status = ''
  if (s.phase === 'QUESTION' && s.opensAt && s.closesAt) {
    status = now < s.opensAt
      ? `준비 중… ${Math.ceil((s.opensAt - now) / 1000)}초 뒤 보기가 열려요`
      : `남은 시간 ${Math.max(0, Math.ceil((s.closesAt - now) / 1000))}초 · ${s.answeredCount}/${s.playerCount}명 답함`
  } else if (s.phase === 'REVEAL') {
    status = `${s.answeredCount}/${s.playerCount}명 답함`
  }

  return (
    <div className="admin-page">
      <header className="admin-header">
        <div>
          <Link to="/admin" className="muted small">‹ 퀴즈 목록</Link>
          <h1>{s.title} <span className={`phase-chip ${s.phase.toLowerCase()}`}>{PHASE_LABEL[s.phase]}</span></h1>
          <div className="muted small">참가 코드 <b>{s.code}</b> · 참가 주소 {joinUrl(s.code)}</div>
        </div>
        <a className="btn" href={`/screen/${s.code}`} target="_blank" rel="noreferrer">큰 화면 열기 ↗</a>
      </header>
      {error && <p className="error">{error}</p>}

      <div className="live-grid">
        <div className="stack">
          <div className="panel stack">
            <div className="muted small">
              {s.phase === 'LOBBY' ? '참가자가 모이면 시작하세요' : `${s.questionIndex + 1} / ${s.questionCount}번 문제`}
            </div>
            {s.question && <h2>{s.question.title}</h2>}
            {status && <div className="status-line">{status}</div>}
            <button className="btn primary big block" disabled={busy || s.phase === 'FINISHED'} onClick={() => act(() => adminApi.next(id))}>
              {nextLabel}
            </button>
            <p className="muted small">큰 화면에서 → 키(또는 무선 프레젠터)를 눌러도 똑같이 진행돼요.</p>
          </div>
          <div className="panel row">
            <button className="btn" onClick={() => act(() => adminApi.exportCsv(id, s.code))}>결과 CSV</button>
            {s.phase !== 'FINISHED' && (
              <button className="btn danger" onClick={() => {
                if (confirm('남은 문제를 건너뛰고 바로 최종 결과로 갈까요?')) act(() => adminApi.finish(id))
              }}>바로 최종 결과로</button>
            )}
          </div>
        </div>

        <div className="panel stack tight">
          <div className="row between">
            <b>참가자 {game.players.length}명</b>
            <span className="muted small">부적절한 닉네임은 내보내기</span>
          </div>
          {game.players.length === 0 && <p className="muted">아직 아무도 들어오지 않았어요.</p>}
          {game.players.map((p) => (
            <div key={p.id} className="moderation-item">
              <span className="rank-no">{p.rank}</span>
              <span className="grow">{p.nickname}</span>
              <span className="muted small">{p.score.toLocaleString()}점</span>
              <button className="btn small" onClick={() => {
                if (confirm(`"${p.nickname}" 님을 내보낼까요? 점수도 사라져요.`)) act(() => adminApi.kick(p.id))
              }}>내보내기</button>
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}
