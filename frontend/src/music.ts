import type { Track } from './sound'

/** 기본 배경 음악 (frontend/public/music, 출처는 MUSIC_CREDITS.md). 관리자가 파일을 올리면 그 장면은 올린 파일로 바뀐다. */
const credit = (title: string) => `"${title}" Kevin MacLeod (incompetech.com) · CC BY 3.0`

export const DEFAULT_MUSIC = {
  lobby: { url: '/music/lobby-fluffing-a-duck.mp3', title: 'Fluffing a Duck' },
  question: { url: '/music/question-investigations.mp3', title: 'Investigations' },
  podium: { url: '/music/podium-fanfare-for-space.mp3', title: 'Fanfare for Space' },
} as const

export type MusicScene = keyof typeof DEFAULT_MUSIC

export function track(scene: MusicScene, uploaded: string | null | undefined): Track {
  return uploaded ? { url: uploaded, credit: null } : { url: DEFAULT_MUSIC[scene].url, credit: credit(DEFAULT_MUSIC[scene].title) }
}
