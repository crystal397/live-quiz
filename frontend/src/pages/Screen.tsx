import { QRCodeSVG } from 'qrcode.react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { adminApi, adminToken, ApiError, publicApi, type RankRow, type ScreenState } from '../api'
import { Backdrop } from '../components/Backdrop'
import { SoundControl } from '../components/SoundControl'
import { track } from '../music'
import { sound } from '../sound'
import { joinUrl, optionStyle, usePolling, useServerNow } from '../hooks'

/**
 * 프로젝터용 큰 화면. 1초마다 진행 상황을 받아 온다.
 * 관리자로 로그인한 브라우저라면 →/스페이스(무선 프레젠터의 PageDown 포함)로 진행할 수 있다.
 */
export function Screen() {
  const { code = '' } = useParams()
  const [screen, setScreen] = useState<ScreenState | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)
  const [showHelp, setShowHelp] = useState(true)
  const busy = useRef(false)

  const load = useCallback(async () => {
    try {
      setScreen(await publicApi.screen(code))
      setError(null)
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setError('게임을 찾을 수 없어요.')
      throw e
    }
  }, [code])

  usePolling(load, 1000)
  const now = useServerNow(screen?.serverTime)
  useQuizSound(screen, now)

  useEffect(() => {
    const t = window.setTimeout(() => setShowHelp(false), 6000)
    return () => window.clearTimeout(t)
  }, [])

  const next = useCallback(async () => {
    if (!screen) return
    if (!adminToken.get()) {
      setToast('진행하려면 관리자 화면(/admin)에서 먼저 로그인하세요')
      window.setTimeout(() => setToast(null), 2500)
      return
    }
    if (busy.current) return
    busy.current = true
    try {
      await adminApi.next(screen.gameId)
      await load()
    } catch (e) {
      setToast(e instanceof Error ? e.message : '진행하지 못했어요')
      window.setTimeout(() => setToast(null), 2500)
    } finally {
      busy.current = false
    }
  }, [screen, load])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'ArrowRight' || e.key === 'PageDown' || e.key === ' ') { e.preventDefault(); next() }
      else if (e.key === 'f' || e.key === 'F') {
        if (document.fullscreenElement) document.exitFullscreen()
        else document.documentElement.requestFullscreen().catch(() => {})
      } else if (e.key === '?') setShowHelp((s) => !s)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [next])

  if (error) return <div className="present center"><h1>{error}</h1></div>
  if (!screen) return <div className="present center"><div className="spinner" /></div>

  return (
    <Backdrop url={screen.backgroundUrl} className="present">
      <Stage screen={screen} now={now} />
      <SoundControl />
      {showHelp && <div className="help">→ / 스페이스 다음 · F 전체화면 · M 음소거 · ? 도움말</div>}
      {toast && <div className="toast">{toast}</div>}
    </Backdrop>
  )
}

/**
 * 장면에 맞는 소리. 화면을 처음 열었을 때는 효과음을 내지 않고, 단계가 "바뀌는" 순간에만 낸다.
 * - 입장: 입장 음악 / 준비 카운트다운: 째깍 / 보기 열림: 시작음 + 문제 음악 / 마지막 5초: 째깍
 * - 정답 공개: 차임 / 순위: 드럼롤 / 최종 결과: 드럼롤 뒤 시상대 음악
 */
function useQuizSound(s: ScreenState | null, now: number) {
  const phaseKey = s ? `${s.phase}:${s.questionIndex}` : null
  const previous = useRef<string | null>(null)
  const finishedAt = useRef(0)
  const lastTick = useRef('')

  // 1. 단계가 바뀔 때 효과음
  useEffect(() => {
    if (!phaseKey) return
    const before = previous.current
    previous.current = phaseKey
    if (before === null || before === phaseKey) return
    const phase = phaseKey.split(':')[0]
    if (phase === 'REVEAL') sound.sfx('reveal')
    else if (phase === 'LEADERBOARD') sound.sfx('drumroll')
    else if (phase === 'FINISHED') {
      sound.sfx('drumroll')
      finishedAt.current = Date.now()
    }
  }, [phaseKey])

  // 2. 카운트다운·마지막 5초 째깍, 보기가 열릴 때 시작음
  let tick = ''
  if (s?.phase === 'QUESTION' && s.opensAt && s.closesAt) {
    if (now < s.opensAt) tick = `ready${Math.ceil((s.opensAt - now) / 1000)}`
    else if (now < s.closesAt) {
      const left = Math.ceil((s.closesAt - now) / 1000)
      tick = left <= 5 ? `last${left}` : 'open'
    }
    tick = `${s.questionIndex}:${tick}`
  }
  useEffect(() => {
    const before = lastTick.current
    lastTick.current = tick
    if (!before || !tick || before === tick || tick.endsWith(':')) return
    if (tick.includes('ready')) sound.sfx('tick')
    else if (before.includes('ready')) sound.sfx('go')
    else if (tick.includes('last')) sound.sfx('tick')
  }, [tick])

  // 3. 배경 음악
  const opened = !!(s?.opensAt && now >= s.opensAt)
  const closed = !!(s?.closesAt && now >= s.closesAt)
  const phase = s?.phase
  const { lobby, question, podium } = s?.music ?? { lobby: null, question: null, podium: null }
  useEffect(() => {
    let want = null
    let delay = 0
    if (phase === 'LOBBY') want = track('lobby', lobby)
    else if (phase === 'QUESTION' && opened && !closed) want = track('question', question)
    else if (phase === 'FINISHED') {
      want = track('podium', podium)
      delay = Math.max(0, 1600 - (Date.now() - finishedAt.current)) // 드럼롤이 끝난 뒤
    }
    const t = window.setTimeout(() => sound.playMusic(want), delay)
    return () => window.clearTimeout(t)
  }, [phase, opened, closed, lobby, question, podium])

  // 화면을 떠나면 음악을 끈다
  useEffect(() => () => sound.playMusic(null), [])
}

function Stage({ screen: s, now }: { screen: ScreenState; now: number }) {
  const url = joinUrl(s.code)
  const q = s.question

  if (s.phase === 'LOBBY') {
    return (
      <div className="lobby">
        <h1 className="lobby-title">{s.title}</h1>
        <div className="lobby-join">
          <div className="qr-box big"><QRCodeSVG value={url} size={300} marginSize={2} /></div>
          <div className="lobby-text">
            <p className="lobby-step">휴대폰 카메라로 QR을 찍거나</p>
            <p className="lobby-url">{window.location.host}</p>
            <p className="lobby-step">에서 코드를 입력하세요</p>
            <div className="lobby-code">{s.code.slice(0, 3)} {s.code.slice(3)}</div>
          </div>
        </div>
        <div className="lobby-players">
          <div className="lobby-count"><b>{s.playerCount}</b>명 입장</div>
          <div className="nick-cloud">
            {(s.nicknames ?? []).map((n) => <span key={n} className="nick">{n}</span>)}
          </div>
        </div>
      </div>
    )
  }

  if (s.phase === 'QUESTION' && q && s.opensAt && s.closesAt) {
    const progress = `${s.questionIndex + 1} / ${s.questionCount}`
    if (now < s.opensAt) {
      return (
        <div className="stage center-stage">
          <div className="stage-progress">{progress}</div>
          <h1 className="stage-title big">{q.title}</h1>
          <div className="countdown">{Math.ceil((s.opensAt - now) / 1000)}</div>
        </div>
      )
    }
    const left = Math.max(0, s.closesAt - now)
    return (
      <div className="stage">
        <header className="stage-header">
          <div className="stage-progress">{progress}</div>
          <div className="stage-join"><span>{window.location.host} · 코드 <b>{s.code}</b></span></div>
        </header>
        <h1 className="stage-title">{q.title}</h1>
        <div className="timer-row">
          <div className="timer-num">{Math.ceil(left / 1000)}</div>
          <div className="timer-bar big"><div style={{ width: `${(left / (q.timeLimit * 1000)) * 100}%` }} /></div>
          <div className="answered"><b>{s.answeredCount}</b> / {s.playerCount}명 답함</div>
        </div>
        <OptionGrid screen={s} />
      </div>
    )
  }

  if (s.phase === 'REVEAL' && q) {
    return (
      <div className="stage">
        <header className="stage-header">
          <div className="stage-progress">{s.questionIndex + 1} / {s.questionCount} · 정답 공개</div>
          <div className="answered"><b>{s.answeredCount}</b> / {s.playerCount}명 답함</div>
        </header>
        <h1 className="stage-title">{q.title}</h1>
        <OptionGrid screen={s} />
      </div>
    )
  }

  if (s.phase === 'LEADERBOARD') {
    return (
      <div className="stage">
        <header className="stage-header"><div className="stage-progress">{s.questionIndex + 1} / {s.questionCount} 문제 후</div></header>
        <h1 className="stage-title">지금 순위</h1>
        <Leaderboard rows={s.leaderboard ?? []} />
      </div>
    )
  }

  if (s.phase === 'FINISHED') {
    return <Podium title={s.title} rows={s.leaderboard ?? []} />
  }
  return null
}

function OptionGrid({ screen: s }: { screen: ScreenState }) {
  const q = s.question!
  const revealed = s.phase === 'REVEAL'
  const total = Math.max(1, ...(s.counts ?? [0]))
  return (
    <div className={`option-grid ${q.type === 'TRUE_FALSE' ? 'two' : ''}`}>
      {q.options.map((label, i) => {
        const st = optionStyle(q.type, i)
        const correct = s.correctIndexes?.includes(i) ?? false
        const count = s.counts?.[i] ?? 0
        return (
          <div key={i} className={`option-tile ${revealed ? (correct ? 'correct' : 'dim') : ''}`} style={{ borderColor: st.color }}>
            <span className="tile-mark" style={{ background: st.color }}>{st.mark}</span>
            <span className="tile-label">{label}</span>
            {revealed && (
              <span className="tile-count">
                <span className="tile-bar" style={{ width: `${(count / total) * 100}%`, background: st.color }} />
                <b>{count}</b>{correct && <span className="tile-check">✓</span>}
              </span>
            )}
          </div>
        )
      })}
    </div>
  )
}

function Leaderboard({ rows }: { rows: RankRow[] }) {
  const top = Math.max(1, ...rows.map((r) => r.score))
  return (
    <div className="leaderboard">
      {rows.map((r, i) => (
        <div key={r.nickname} className="lb-row" style={{ animationDelay: `${i * 0.12}s` }}>
          <span className="lb-rank">{r.rank}</span>
          <span className="lb-name">{r.nickname}</span>
          <span className="lb-track"><span className="lb-fill" style={{ width: `${Math.max(4, (r.score / top) * 100)}%` }} /></span>
          <span className="lb-score">{r.score.toLocaleString()}</span>
        </div>
      ))}
      {rows.length === 0 && <p className="muted">아직 참가자가 없어요</p>}
    </div>
  )
}

function Podium({ title, rows }: { title: string; rows: RankRow[] }) {
  // 1등 가운데, 2등 왼쪽, 3등 오른쪽
  const places = [rows[1], rows[0], rows[2]]
  const heights = ['58%', '78%', '44%']
  const rest = rows.slice(3)
  return (
    <div className="podium-stage">
      <h1 className="stage-title center-text">{title} · 최종 결과</h1>
      <div className="podium">
        {places.map((r, i) => (
          <div key={i} className={`podium-col ${r ? '' : 'empty'}`} style={{ animationDelay: `${[0.6, 1.2, 0][i]}s` }}>
            {r && (
              <>
                <div className="podium-name">{r.nickname}</div>
                <div className="podium-score">{r.score.toLocaleString()}점</div>
              </>
            )}
            <div className={`podium-block place-${[2, 1, 3][i]}`} style={{ height: heights[i] }}>
              <span>{r ? r.rank : ''}</span>
            </div>
          </div>
        ))}
      </div>
      {rest.length > 0 && (
        <div className="podium-rest">
          {rest.map((r) => <span key={r.nickname}>{r.rank}. {r.nickname} · {r.score.toLocaleString()}</span>)}
        </div>
      )}
    </div>
  )
}
