import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  adminApi, PHASE_LABEL, TYPE_LABEL,
  type OptionView, type QuestionRequest, type QuestionType, type QuestionView, type QuizDetail,
} from '../api'
import { MusicSlots } from '../components/SoundControl'
import { optionStyle } from '../hooks'
import { DEFAULT_MUSIC } from '../music'

/** 연말 행사용 예시 문제. 버튼 한 번으로 넣고, 회사 이야기로 바꿔 쓰면 된다. */
const TEMPLATE: QuestionRequest[] = [
  { type: 'CHOICE', title: '2026년은 무슨 동물의 해였을까요?', timeLimit: 20,
    options: [{ label: '용', correct: false }, { label: '뱀', correct: false }, { label: '말', correct: true }, { label: '양', correct: false }] },
  { type: 'TRUE_FALSE', title: '2026년은 윤년이다', timeLimit: 10,
    options: [{ label: 'O', correct: false }, { label: 'X', correct: true }] },
  { type: 'CHOICE', title: '1년은 약 몇 주일까요?', timeLimit: 20,
    options: [{ label: '48주', correct: false }, { label: '52주', correct: true }, { label: '56주', correct: false }, { label: '60주', correct: false }] },
  { type: 'CHOICE', title: '크리스마스는 몇 월 며칠일까요?', timeLimit: 10,
    options: [{ label: '12월 24일', correct: false }, { label: '12월 25일', correct: true }, { label: '12월 31일', correct: false }, { label: '1월 1일', correct: false }] },
  { type: 'TRUE_FALSE', title: '동지는 1년 중 낮이 가장 짧은 날이다', timeLimit: 10,
    options: [{ label: 'O', correct: true }, { label: 'X', correct: false }] },
]

type Run = (action: () => Promise<unknown>) => Promise<void>

export function AdminQuiz() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const [quiz, setQuiz] = useState<QuizDetail | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => adminApi.quiz(id).then(setQuiz).catch((e) => setError(e.message)), [id])
  useEffect(() => { load() }, [load])

  const run: Run = useCallback(async (action) => {
    setError(null)
    try {
      const result = await action()
      if (result && typeof result === 'object' && 'questions' in result) setQuiz(result as QuizDetail)
      else await load()
    } catch (e) {
      setError(e instanceof Error ? e.message : '실패했어요')
    }
  }, [load])

  if (!quiz) return <div className="admin-page">{error ? <p className="error">{error}</p> : <div className="spinner" />}</div>

  return (
    <div className="admin-page">
      <header className="admin-header">
        <div>
          <Link to="/admin" className="muted small">‹ 퀴즈 목록</Link>
          <h1>{quiz.title}</h1>
          <div className="muted small">문제 {quiz.questions.length}개</div>
        </div>
        <button className="btn primary" disabled={quiz.questions.length === 0} onClick={() => run(async () => {
          const game = await adminApi.createGame(quiz.id)
          navigate(`/admin/games/${game.id}`)
        })}>새 게임 시작 ▶</button>
      </header>
      {error && <p className="error">{error}</p>}

      <Games quiz={quiz} run={run} />
      <Questions quiz={quiz} run={run} />
      <Settings quiz={quiz} run={run} />
    </div>
  )
}

// ================================================================ 게임 목록

function Games({ quiz, run }: { quiz: QuizDetail; run: Run }) {
  if (quiz.games.length === 0) return null
  return (
    <section className="stack tight">
      <h2 className="section-title">게임 기록</h2>
      {quiz.games.map((g) => (
        <div key={g.id} className="panel row between">
          <div>
            <b>코드 {g.code}</b> <span className={`phase-chip ${g.phase.toLowerCase()}`}>{PHASE_LABEL[g.phase]}</span>
            <div className="muted small">참가 {g.playerCount}명 · {new Date(g.createdAt).toLocaleString('ko-KR')}</div>
          </div>
          <div className="row tight">
            <Link className="btn small primary" to={`/admin/games/${g.id}`}>진행 화면</Link>
            <button className="btn small" onClick={() => run(() => adminApi.exportCsv(g.id, g.code))}>CSV</button>
            <button className="btn small danger" onClick={() => {
              if (confirm(`코드 ${g.code} 게임 기록(참가자·점수)을 삭제할까요?`)) run(() => adminApi.deleteGame(g.id))
            }}>삭제</button>
          </div>
        </div>
      ))}
    </section>
  )
}

// ================================================================ 문제

function Questions({ quiz, run }: { quiz: QuizDetail; run: Run }) {
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const ids = quiz.questions.map((q) => q.id)

  const move = (index: number, delta: number) => {
    const next = [...ids]
    const [item] = next.splice(index, 1)
    next.splice(index + delta, 0, item)
    run(() => adminApi.reorder(quiz.id, next))
  }

  return (
    <section className="stack">
      <h2 className="section-title">문제</h2>
      {quiz.questions.length === 0 && (
        <div className="panel">
          <p>아직 문제가 없어요. 직접 만들거나, 연말 상식 예시 문제 5개를 넣고 회사 이야기로 바꿔 보세요.</p>
          <button className="btn" onClick={() => run(async () => {
            for (const q of TEMPLATE) await adminApi.addQuestion(quiz.id, q)
          })}>예시 문제 5개 넣기</button>
        </div>
      )}

      {quiz.questions.map((q, i) => (
        editing === q.id ? (
          <QuestionForm key={q.id} initial={q} onCancel={() => setEditing(null)}
            onSave={(req) => run(async () => { await adminApi.updateQuestion(q.id, req); setEditing(null) })} />
        ) : (
          <div key={q.id} className="panel question-item">
            <div className="question-no">{i + 1}</div>
            <div className="grow">
              <div className="question-item-title">{q.title}</div>
              <div className="option-preview">
                {q.options.map((o, j) => {
                  const s = optionStyle(q.type, j)
                  return (
                    <span key={j} className={`opt ${o.correct ? 'correct' : ''}`}>
                      <span className="pad-mark tiny" style={{ background: s.color }}>{s.mark}</span>
                      {q.type === 'CHOICE' && o.label}{o.correct && ' ✓'}
                    </span>
                  )
                })}
                <span className="muted small">{TYPE_LABEL[q.type]} · {q.timeLimit}초</span>
              </div>
            </div>
            <div className="row tight">
              <button className="icon" title="위로" disabled={i === 0} onClick={() => move(i, -1)}>↑</button>
              <button className="icon" title="아래로" disabled={i === ids.length - 1} onClick={() => move(i, 1)}>↓</button>
              <button className="btn small" onClick={() => setEditing(q.id)}>수정</button>
              <button className="btn small danger" onClick={() => {
                if (confirm(`"${q.title}" 문제를 삭제할까요?`)) run(() => adminApi.deleteQuestion(q.id))
              }}>삭제</button>
            </div>
          </div>
        )
      ))}

      {editing === 'new' ? (
        <QuestionForm onCancel={() => setEditing(null)}
          onSave={(req) => run(async () => { await adminApi.addQuestion(quiz.id, req); setEditing(null) })} />
      ) : (
        <button className="btn block dashed" onClick={() => setEditing('new')}>+ 문제 추가</button>
      )}
    </section>
  )
}

const TIME_LIMITS = [5, 10, 15, 20, 30, 45, 60, 90, 120]

function QuestionForm({ initial, onSave, onCancel }: {
  initial?: QuestionView
  onSave: (req: QuestionRequest) => void
  onCancel: () => void
}) {
  const [type, setType] = useState<QuestionType>(initial?.type ?? 'CHOICE')
  const [title, setTitle] = useState(initial?.title ?? '')
  const [timeLimit, setTimeLimit] = useState(initial?.timeLimit ?? 20)
  const [options, setOptions] = useState<OptionView[]>(
    initial?.type === 'CHOICE' ? initial.options
      : [{ label: '', correct: true }, { label: '', correct: false }, { label: '', correct: false }, { label: '', correct: false }],
  )
  const [oCorrect, setOCorrect] = useState(initial?.type === 'TRUE_FALSE' ? initial.options[0].correct : true)

  const setOption = (i: number, patch: Partial<OptionView>) =>
    setOptions((os) => os.map((o, j) => (j === i ? { ...o, ...patch } : o)))

  return (
    <form className="panel question-form" onSubmit={(e) => {
      e.preventDefault()
      onSave({
        type, title, timeLimit,
        options: type === 'TRUE_FALSE'
          ? [{ label: 'O', correct: oCorrect }, { label: 'X', correct: !oCorrect }]
          : options,
      })
    }}>
      <div className="row between">
        <div className="type-picker">
          {(Object.keys(TYPE_LABEL) as QuestionType[]).map((t) => (
            <button type="button" key={t} className={type === t ? 'on' : ''} onClick={() => setType(t)}>{TYPE_LABEL[t]}</button>
          ))}
        </div>
        <label className="row">제한시간
          <select value={timeLimit} onChange={(e) => setTimeLimit(Number(e.target.value))}>
            {TIME_LIMITS.map((s) => <option key={s} value={s}>{s}초</option>)}
          </select>
        </label>
      </div>
      <input className="text-input" maxLength={300} placeholder="문제" autoFocus value={title} onChange={(e) => setTitle(e.target.value)} />

      {type === 'CHOICE' ? (
        <div className="stack tight">
          <p className="muted small">보기 2~4개 · 정답에 체크 (여러 개 가능)</p>
          {options.map((o, i) => {
            const s = optionStyle('CHOICE', i)
            return (
              <div key={i} className="row">
                <span className="pad-mark small" style={{ background: s.color }}>{s.mark}</span>
                <input className="text-input grow" maxLength={100} placeholder={`보기 ${s.mark}${i >= 2 ? ' (선택)' : ''}`}
                  value={o.label} onChange={(e) => setOption(i, { label: e.target.value })} />
                <label className="row check-row">
                  <input type="checkbox" checked={o.correct} onChange={(e) => setOption(i, { correct: e.target.checked })} /> 정답
                </label>
              </div>
            )
          })}
        </div>
      ) : (
        <div className="row">
          정답:
          <button type="button" className={`btn ${oCorrect ? 'primary' : ''}`} onClick={() => setOCorrect(true)}>O</button>
          <button type="button" className={`btn ${!oCorrect ? 'primary' : ''}`} onClick={() => setOCorrect(false)}>X</button>
        </div>
      )}

      <div className="row end">
        <button type="button" className="btn ghost" onClick={onCancel}>취소</button>
        <button className="btn primary" disabled={!title.trim()}>저장</button>
      </div>
    </form>
  )
}

// ================================================================ 설정

function Settings({ quiz, run }: { quiz: QuizDetail; run: Run }) {
  const [title, setTitle] = useState(quiz.title)
  const navigate = useNavigate()

  return (
    <section className="stack">
      <h2 className="section-title">설정</h2>
      <form className="panel row" onSubmit={(e) => { e.preventDefault(); run(() => adminApi.renameQuiz(quiz.id, title)) }}>
        <input className="text-input grow" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} />
        <button className="btn" disabled={!title.trim() || title === quiz.title}>이름 바꾸기</button>
      </form>

      <div className="panel stack">
        <b>배경 이미지</b>
        <p className="muted small">큰 화면과 참가자 휴대폰에 같이 쓰여요. 가로 1920px 정도의 PNG·JPG·WEBP, 10MB 이하. 글씨가 잘 보이도록 자동으로 어둡게 덮어요.</p>
        {quiz.backgroundUrl && <img className="bg-preview" src={quiz.backgroundUrl} alt="현재 배경" />}
        <div className="row">
          <label className="btn">
            이미지 올리기
            <input type="file" accept="image/png,image/jpeg,image/webp,image/gif" hidden onChange={(e) => {
              const file = e.target.files?.[0]
              if (file) run(() => adminApi.uploadBackground(quiz.id, file))
              e.target.value = ''
            }} />
          </label>
          {quiz.backgroundUrl && <button className="btn ghost" onClick={() => run(() => adminApi.clearBackground(quiz.id))}>배경 지우기</button>}
        </div>
      </div>

      <MusicSlots
        slots={[
          { scene: 'lobby', label: '입장 화면', hint: 'QR·닉네임이 모일 때', uploaded: quiz.music.lobby, fallback: DEFAULT_MUSIC.lobby },
          { scene: 'question', label: '문제 풀이', hint: '보기가 열려 있는 동안', uploaded: quiz.music.question, fallback: DEFAULT_MUSIC.question },
          { scene: 'podium', label: '최종 결과(시상대)', hint: '드럼롤 뒤에', uploaded: quiz.music.podium, fallback: DEFAULT_MUSIC.podium },
        ]}
        onUpload={(scene, file) => run(() => adminApi.uploadMusic(quiz.id, scene, file))}
        onClear={(scene) => run(() => adminApi.clearMusic(quiz.id, scene))}
      />

      <div className="panel stack">
        <b>퀴즈 삭제</b>
        <button className="btn danger" onClick={() => {
          if (confirm(`"${quiz.title}" 퀴즈와 모든 문제·게임 기록을 삭제할까요? 되돌릴 수 없어요.`)) {
            run(async () => { await adminApi.deleteQuiz(quiz.id); navigate('/admin') })
          }
        }}>퀴즈 삭제</button>
      </div>
    </section>
  )
}
