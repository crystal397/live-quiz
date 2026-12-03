import { useCallback, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { ApiError, publicApi, type PlayerState } from '../api'
import { Backdrop } from '../components/Backdrop'
import { optionStyle, playerKeyStore, usePolling, useServerNow } from '../hooks'

/** 참가자 휴대폰. 1초마다 진행 상황을 받아 오고, 보기 버튼이 열리는 순간은 서버 시계로 맞춘다. */
export function Play() {
  const { code = '' } = useParams()
  const version = useRef(-1)
  const [key, setKey] = useState(() => playerKeyStore.get(code))
  const [state, setState] = useState<PlayerState | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [offline, setOffline] = useState(false)
  // 방금 누른 보기. 서버가 다음 단계를 알려줄 때까지 "답을 냈어요"를 보여준다.
  const [picked, setPicked] = useState<{ question: number; option: number } | null>(null)
  const [answerError, setAnswerError] = useState<string | null>(null)

  const refresh = useCallback(async () => {
    try {
      const next = await publicApi.state(code, version.current, key)
      setOffline(false)
      if (next) {
        version.current = next.version
        setState(next)
        setAnswerError(null)
        if (key && !next.me) { // 내보내졌거나 다른 게임의 열쇠
          playerKeyStore.clear(code)
          setKey(null)
        }
      }
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setError('게임을 찾을 수 없어요. 코드를 다시 확인해 주세요.')
      else setOffline(true)
      throw e
    }
  }, [code, key])

  usePolling(refresh, 1000, !error)
  const now = useServerNow(state?.serverTime)

  if (error) {
    return (
      <div className="phone-page center">
        <div className="home-card"><p>{error}</p><a className="btn block" href="/">코드 다시 입력</a></div>
      </div>
    )
  }
  if (!state) return <div className="phone-page center"><div className="spinner" /></div>

  const me = state.me
  const q = state.question

  let body: React.ReactNode
  if (!me) {
    body = state.phase === 'FINISHED'
      ? <Message title="이미 끝난 게임이에요" />
      : <JoinForm code={code} onJoined={(k) => { playerKeyStore.set(code, k); version.current = -1; setKey(k) }} />
  } else if (state.phase === 'LOBBY') {
    body = <Message big={me.nickname} title="입장 완료!" sub="큰 화면에 내 닉네임이 보이나요? 곧 시작합니다." />
  } else if (state.phase === 'QUESTION' && q && state.opensAt && state.closesAt) {
    const answered = state.myAnswer?.optionIndex ?? (picked?.question === state.questionIndex ? picked.option : null)
    if (now < state.opensAt) {
      body = (
        <div className="ready">
          <div className="muted">{state.questionIndex + 1}번 문제</div>
          <div className="ready-count">{Math.ceil((state.opensAt - now) / 1000)}</div>
          <h2 className="question-title">{q.title}</h2>
        </div>
      )
    } else if (answered != null) {
      const s = optionStyle(q.type, answered)
      body = <Message title="답을 냈어요!" sub="정답 공개를 기다리는 중…" chip={{ ...s, label: q.options[answered] }} />
    } else if (now >= state.closesAt) {
      body = <Message title="시간이 끝났어요" sub="정답 공개를 기다리는 중…" />
    } else {
      const left = state.closesAt - now
      body = (
        <div className="answer-pad">
          <div className="timer-bar"><div style={{ width: `${(left / (q.timeLimit * 1000)) * 100}%` }} /></div>
          <h2 className="question-title small">{q.title}</h2>
          <div className={`pad-grid ${q.type === 'TRUE_FALSE' ? 'two' : ''}`}>
            {q.options.map((label, i) => {
              const s = optionStyle(q.type, i)
              return (
                <button key={i} className="pad-button" style={{ background: s.color }}
                  onClick={async () => {
                    setPicked({ question: state.questionIndex, option: i })
                    try {
                      await publicApi.answer(code, key!, state.questionIndex, i)
                    } catch (e) {
                      if (e instanceof ApiError && e.message.includes('이미 답')) return
                      setPicked(null)
                      setAnswerError(e instanceof Error ? e.message : '답을 보내지 못했어요')
                    }
                  }}>
                  <span className="pad-mark">{s.mark}</span>
                  <span className="pad-label">{label}</span>
                </button>
              )
            })}
          </div>
          {answerError && <p className="error center-text">{answerError}</p>}
        </div>
      )
    }
  } else if (state.phase === 'REVEAL' && q) {
    const a = state.myAnswer
    const correctLabels = (state.correctIndexes ?? []).map((i) => q.options[i]).join(', ')
    body = a == null
      ? <Result tone="miss" title="시간 초과" sub={`정답: ${correctLabels}`} me={me} />
      : a.correct
        ? <Result tone="good" title="정답!" points={a.points ?? 0} me={me} />
        : <Result tone="bad" title="아쉬워요" sub={`정답: ${correctLabels}`} me={me} />
  } else if (state.phase === 'LEADERBOARD') {
    body = <Message title={`지금 ${me.rank}위`} big={`${me.score.toLocaleString()}점`} sub={`${me.playerCount}명 중`} />
  } else if (state.phase === 'FINISHED') {
    body = (
      <div className={`final ${me.rank <= 3 ? 'podium-' + me.rank : ''}`}>
        <div className="muted">최종 순위</div>
        <div className="final-rank">{me.rank}위</div>
        <div className="final-score">{me.score.toLocaleString()}점</div>
        <p className="muted">{me.rank === 1 ? '우승을 축하해요!' : me.rank <= 3 ? '시상대에 올랐어요!' : '함께해 주셔서 고마워요!'}</p>
      </div>
    )
  } else {
    body = <Message title="잠시만 기다려 주세요" />
  }

  return (
    <Backdrop url={state.backgroundUrl} className="phone-page">
      <header className="phone-header">
        <span>{state.title}</span>
        {me && <span className="me-chip">{me.nickname} · {me.score.toLocaleString()}점</span>}
      </header>
      {offline && <div className="offline">연결이 불안정해요. 다시 연결하는 중…</div>}
      <main className="phone-main">{body}</main>
    </Backdrop>
  )
}

function JoinForm({ code, onJoined }: { code: string; onJoined: (key: string) => void }) {
  const [nickname, setNickname] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  return (
    <form className="join-form" onSubmit={async (e) => {
      e.preventDefault()
      setBusy(true)
      setError(null)
      try {
        onJoined((await publicApi.join(code, nickname, null)).playerKey)
      } catch (err) {
        setError(err instanceof Error ? err.message : '입장하지 못했어요')
        setBusy(false)
      }
    }}>
      <h2>닉네임을 정해 주세요</h2>
      <p className="muted small">큰 화면과 순위표에 보여요 · 12자 이내</p>
      <input className="text-input big" maxLength={12} autoFocus placeholder="닉네임" value={nickname}
        onChange={(e) => setNickname(e.target.value)} />
      {error && <p className="error">{error}</p>}
      <button className="btn primary block big" disabled={!nickname.trim() || busy}>입장하기</button>
    </form>
  )
}

function Message({ title, sub, big, chip }: {
  title: string; sub?: string; big?: string; chip?: { mark: string; color: string; label: string }
}) {
  return (
    <div className="message">
      <h2>{title}</h2>
      {big && <div className="message-big">{big}</div>}
      {chip && (
        <div className="chosen" style={{ borderColor: chip.color }}>
          <span className="pad-mark small" style={{ background: chip.color }}>{chip.mark}</span>{chip.label}
        </div>
      )}
      {sub && <p className="muted">{sub}</p>}
    </div>
  )
}

function Result({ tone, title, sub, points, me }: {
  tone: 'good' | 'bad' | 'miss'; title: string; sub?: string; points?: number; me: { rank: number; score: number }
}) {
  return (
    <div className={`result ${tone}`}>
      <div className="result-icon">{tone === 'good' ? '✓' : tone === 'bad' ? '✕' : '…'}</div>
      <h2>{title}</h2>
      {points != null && <div className="result-points">+{points.toLocaleString()}</div>}
      {sub && <p>{sub}</p>}
      <p className="result-rank">지금 {me.rank}위 · {me.score.toLocaleString()}점</p>
    </div>
  )
}
