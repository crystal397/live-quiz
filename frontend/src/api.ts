// 백엔드와 주고받는 데이터 모양과 호출 함수. (백엔드 Dto.java 와 짝)

export type QuestionType = 'CHOICE' | 'TRUE_FALSE'
export type Phase = 'LOBBY' | 'QUESTION' | 'REVEAL' | 'LEADERBOARD' | 'FINISHED'

export const TYPE_LABEL: Record<QuestionType, string> = { CHOICE: '객관식', TRUE_FALSE: 'O/X' }
export const PHASE_LABEL: Record<Phase, string> = {
  LOBBY: '입장 중', QUESTION: '문제 진행 중', REVEAL: '정답 공개', LEADERBOARD: '순위 발표', FINISHED: '종료',
}

export interface OptionView { label: string; correct: boolean }
export interface QuestionView { id: number; type: QuestionType; title: string; timeLimit: number; options: OptionView[] }
export interface QuizSummary { id: number; title: string; backgroundUrl: string | null; questionCount: number; createdAt: string }
export interface GameSummary { id: number; code: string; phase: Phase; playerCount: number; createdAt: string }
/** 장면별로 올린 음악 파일 주소. null 이면 기본 곡. */
export interface Music { lobby: string | null; question: string | null; podium: string | null }
export interface QuizDetail {
  id: number; title: string; backgroundUrl: string | null; questions: QuestionView[]; games: GameSummary[]; music: Music
}
export interface QuestionRequest { type: QuestionType; title: string; timeLimit: number; options: OptionView[] }

/** 참가자·큰 화면용 문제. 정답 정보는 없다. */
export interface PlayQuestion { type: QuestionType; title: string; options: string[]; timeLimit: number }
export interface RankRow { rank: number; nickname: string; score: number }
export interface Me { nickname: string; score: number; rank: number; playerCount: number }
export interface MyAnswer { optionIndex: number; correct: boolean | null; points: number | null }

export interface PlayerState {
  version: number
  serverTime: number
  phase: Phase
  title: string
  backgroundUrl: string | null
  questionIndex: number
  questionCount: number
  question: PlayQuestion | null
  opensAt: number | null
  closesAt: number | null
  me: Me | null
  myAnswer: MyAnswer | null
  correctIndexes: number[] | null
}

export interface ScreenState {
  gameId: number
  version: number
  serverTime: number
  code: string
  phase: Phase
  title: string
  backgroundUrl: string | null
  questionIndex: number
  questionCount: number
  question: PlayQuestion | null
  opensAt: number | null
  closesAt: number | null
  playerCount: number
  nicknames: string[] | null
  answeredCount: number
  counts: number[] | null
  correctIndexes: number[] | null
  leaderboard: RankRow[] | null
  music: Music
}

export interface PlayerRow { id: number; nickname: string; score: number; rank: number; joinedAt: string }
export interface AdminGame { screen: ScreenState; players: PlayerRow[] }

/** 서버가 {"message": "..."} 로 알려준 오류. message 는 화면에 그대로 보여줘도 된다. */
export class ApiError extends Error {
  readonly status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(method: string, url: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  const init: RequestInit = { method, headers: { ...headers } }
  if (body instanceof FormData) {
    init.body = body
  } else if (body !== undefined) {
    init.body = JSON.stringify(body)
    ;(init.headers as Record<string, string>)['Content-Type'] = 'application/json'
  }
  let res: Response
  try {
    res = await fetch(url, init)
  } catch {
    throw new ApiError(0, '서버에 연결할 수 없어요. 인터넷 연결을 확인해 주세요.')
  }
  if (res.status === 204) return undefined as T
  if (!res.ok) {
    let message = `오류가 발생했어요 (${res.status})`
    try {
      const data = await res.json()
      if (data?.message) message = data.message
    } catch { /* 본문이 JSON 이 아니면 기본 문구 */ }
    throw new ApiError(res.status, message)
  }
  const type = res.headers.get('Content-Type') ?? ''
  return (type.includes('application/json') ? res.json() : res.text()) as Promise<T>
}

// ------------------------------------------------------------ 참가자·큰 화면

export const publicApi = {
  /** 바뀐 게 없으면 undefined (서버가 204). */
  state: (code: string, version: number, key: string | null) =>
    request<PlayerState | undefined>('GET', `/api/g/${code}/state?v=${version}${key ? `&key=${encodeURIComponent(key)}` : ''}`),
  join: (code: string, nickname: string, playerKey: string | null) =>
    request<{ playerKey: string; nickname: string }>('POST', `/api/g/${code}/join`, { nickname, playerKey }),
  answer: (code: string, playerKey: string, questionIndex: number, optionIndex: number) =>
    request<MyAnswer>('POST', `/api/g/${code}/answer`, { playerKey, questionIndex, optionIndex }),
  screen: (code: string) => request<ScreenState>('GET', `/api/g/${code}/screen`),
}

// ------------------------------------------------------------ 관리자

const TOKEN_KEY = 'livequiz.adminToken'

export const adminToken = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t: string) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

function admin<T>(method: string, url: string, body?: unknown): Promise<T> {
  return request<T>(method, url, body, { Authorization: `Bearer ${adminToken.get() ?? ''}` }).catch((e) => {
    if (e instanceof ApiError && e.status === 401) {
      adminToken.clear()
      window.dispatchEvent(new Event('livequiz:logout'))
    }
    throw e
  })
}

export const adminApi = {
  login: (password: string) => request<{ token: string }>('POST', '/api/admin/login', { password }),
  quizzes: () => admin<QuizSummary[]>('GET', '/api/admin/quizzes'),
  createQuiz: (title: string) => admin<QuizDetail>('POST', '/api/admin/quizzes', { title }),
  quiz: (id: number) => admin<QuizDetail>('GET', `/api/admin/quizzes/${id}`),
  renameQuiz: (id: number, title: string) => admin<QuizDetail>('PUT', `/api/admin/quizzes/${id}`, { title }),
  deleteQuiz: (id: number) => admin<void>('DELETE', `/api/admin/quizzes/${id}`),
  uploadBackground: (id: number, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return admin<QuizDetail>('POST', `/api/admin/quizzes/${id}/background`, form)
  },
  clearBackground: (id: number) => admin<QuizDetail>('DELETE', `/api/admin/quizzes/${id}/background`),
  uploadMusic: (id: number, scene: string, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return admin<QuizDetail>('POST', `/api/admin/quizzes/${id}/music/${scene}`, form)
  },
  clearMusic: (id: number, scene: string) => admin<QuizDetail>('DELETE', `/api/admin/quizzes/${id}/music/${scene}`),
  addQuestion: (quizId: number, q: QuestionRequest) => admin<QuestionView>('POST', `/api/admin/quizzes/${quizId}/questions`, q),
  updateQuestion: (questionId: number, q: QuestionRequest) => admin<QuestionView>('PUT', `/api/admin/questions/${questionId}`, q),
  deleteQuestion: (questionId: number) => admin<QuizDetail>('DELETE', `/api/admin/questions/${questionId}`),
  reorder: (quizId: number, questionIds: number[]) =>
    admin<QuizDetail>('PUT', `/api/admin/quizzes/${quizId}/question-order`, { questionIds }),
  createGame: (quizId: number) => admin<GameSummary>('POST', `/api/admin/quizzes/${quizId}/games`),
  game: (gameId: number) => admin<AdminGame>('GET', `/api/admin/games/${gameId}`),
  next: (gameId: number) => admin<AdminGame>('POST', `/api/admin/games/${gameId}/next`),
  finish: (gameId: number) => admin<AdminGame>('POST', `/api/admin/games/${gameId}/finish`),
  deleteGame: (gameId: number) => admin<void>('DELETE', `/api/admin/games/${gameId}`),
  kick: (playerId: number) => admin<void>('DELETE', `/api/admin/players/${playerId}`),
  exportCsv: async (gameId: number, code: string) => {
    const res = await fetch(`/api/admin/games/${gameId}/export.csv`, { headers: { Authorization: `Bearer ${adminToken.get() ?? ''}` } })
    if (!res.ok) throw new ApiError(res.status, 'CSV 를 내려받지 못했어요.')
    const url = URL.createObjectURL(await res.blob())
    const a = document.createElement('a')
    a.href = url
    a.download = `live-quiz-${code}.csv`
    a.click()
    URL.revokeObjectURL(url)
  },
}
