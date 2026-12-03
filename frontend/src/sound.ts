// 큰 화면(프로젝터)의 소리.
// - 배경 음악: mp3 등 파일을 <audio> 로 반복 재생. 장면이 바뀌면 소리를 줄였다가 바꾼다.
// - 효과음: 파일 없이 Web Audio 로 그때그때 만든다 (저작권 걱정 없음).
// 브라우저는 사용자가 화면을 한 번 누르거나 키를 치기 전에는 소리를 막는다. 그래서 unlock() 을 먼저 불러야 한다.

export interface Track {
  url: string
  /** 화면 구석에 보여 줄 출처 (기본 곡은 CC BY 라 출처 표시가 필요). 직접 올린 파일은 null. */
  credit: string | null
}

export interface SoundState {
  unlocked: boolean
  muted: boolean
  volume: number
  /** 지금 재생 중인 곡의 출처 표시 */
  credit: string | null
}

export type Sfx = 'tick' | 'go' | 'reveal' | 'drumroll' | 'fanfare' | 'ding'

const VOLUME_KEY = 'sound.volume'
const MUTED_KEY = 'sound.muted'
const MUSIC_LEVEL = 0.55 // 효과음보다 배경 음악을 조금 작게
const FADE_MS = 450

class SoundEngine {
  private ctx: AudioContext | null = null
  private sfxBus: GainNode | null = null
  private audio: HTMLAudioElement | null = null
  private currentUrl: string | null = null
  private desired: Track | null = null
  private fadeTimer: number | undefined
  private noiseBuffer: AudioBuffer | null = null
  private listeners = new Set<() => void>()
  private state: SoundState = {
    unlocked: false,
    muted: localStorage.getItem(MUTED_KEY) === '1',
    volume: Number(localStorage.getItem(VOLUME_KEY) ?? '0.7'),
    credit: null,
  }

  // ---------------------------------------------------------------- React 연결 (useSyncExternalStore)

  subscribe = (listener: () => void) => {
    this.listeners.add(listener)
    return () => { this.listeners.delete(listener) }
  }

  snapshot = () => this.state

  private set(patch: Partial<SoundState>) {
    this.state = { ...this.state, ...patch }
    this.listeners.forEach((l) => l())
  }

  // ---------------------------------------------------------------- 켜기·볼륨

  /** 첫 클릭·키 입력 때 부른다. 여러 번 불러도 괜찮다. */
  unlock() {
    if (this.state.unlocked) return
    const Ctx = window.AudioContext ?? (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
    this.ctx = new Ctx()
    this.sfxBus = this.ctx.createGain()
    this.sfxBus.connect(this.ctx.destination)
    void this.ctx.resume()

    // 사파리는 "사용자 동작 안에서 한 번 재생한 audio 요소"만 나중에 자동 재생을 허락한다.
    // 그래서 지금 무음 파일로 한 번 재생해 두고, 이후에는 이 요소 하나만 계속 쓴다.
    this.audio = new Audio()
    this.audio.loop = true
    this.audio.preload = 'auto'
    this.audio.src = silentWavUrl()
    void this.audio.play().catch(() => {})

    this.set({ unlocked: true })
    this.applyVolume()
    const want = this.desired
    this.desired = null
    this.playMusic(want)
  }

  setVolume(volume: number) {
    localStorage.setItem(VOLUME_KEY, String(volume))
    this.set({ volume })
    this.applyVolume()
  }

  toggleMute() {
    const muted = !this.state.muted
    localStorage.setItem(MUTED_KEY, muted ? '1' : '0')
    this.set({ muted })
    this.applyVolume()
  }

  private musicVolume() {
    return this.state.muted ? 0 : this.state.volume * MUSIC_LEVEL
  }

  private applyVolume() {
    if (this.sfxBus) this.sfxBus.gain.value = this.state.muted ? 0 : this.state.volume
    if (this.audio && this.currentUrl && this.fadeTimer === undefined) this.audio.volume = this.musicVolume()
  }

  // ---------------------------------------------------------------- 배경 음악

  /** 이 곡을 반복 재생한다. 같은 곡이면 아무것도 하지 않고, null 이면 멈춘다. */
  playMusic(track: Track | null) {
    if (!this.state.unlocked || !this.audio) {
      this.desired = track
      return
    }
    if ((track?.url ?? null) === this.currentUrl) return
    this.currentUrl = track?.url ?? null
    this.set({ credit: track?.credit ?? null })
    const audio = this.audio
    this.fade(audio.volume, 0, () => {
      if (!track) {
        audio.pause()
        return
      }
      audio.src = track.url
      audio.currentTime = 0
      audio.volume = 0
      void audio.play().catch(() => {})
      this.fade(0, this.musicVolume())
    })
  }

  private fade(from: number, to: number, done?: () => void) {
    window.clearInterval(this.fadeTimer)
    const audio = this.audio!
    const start = performance.now()
    this.fadeTimer = window.setInterval(() => {
      const t = Math.min(1, (performance.now() - start) / FADE_MS)
      audio.volume = Math.max(0, Math.min(1, from + (to - from) * t))
      if (t >= 1) {
        window.clearInterval(this.fadeTimer)
        this.fadeTimer = undefined
        done?.()
      }
    }, 30)
  }

  // ---------------------------------------------------------------- 효과음

  sfx(name: Sfx) {
    const ctx = this.ctx
    if (!ctx || !this.sfxBus || this.state.muted) return
    const t = ctx.currentTime + 0.01
    switch (name) {
      case 'tick': // 카운트다운 째깍
        this.tone(1250, t, 0.05, 'square', 0.12)
        break
      case 'go': // 보기가 열리는 순간
        this.tone(660, t, 0.09, 'square', 0.12)
        this.tone(990, t + 0.09, 0.22, 'square', 0.12)
        break
      case 'reveal': { // 정답 공개 차임: 도-미-솔-도
        ;[72, 76, 79, 84].forEach((m, i) => this.tone(midi(m), t + i * 0.08, 0.5, 'triangle', 0.22))
        break
      }
      case 'drumroll': { // 순위 발표: 점점 빨라지는 스네어 + 마지막 심벌
        let at = t
        let gap = 0.07
        while (at < t + 1.4) {
          this.noise(at, 0.06, 0.12 + (at - t) * 0.08, 'bandpass', 1800)
          at += gap
          gap = Math.max(0.035, gap * 0.97)
        }
        this.noise(t + 1.45, 1.2, 0.35, 'highpass', 5000)
        this.tone(80, t + 1.45, 0.4, 'sine', 0.5, 0.002, 60)
        break
      }
      case 'fanfare': { // 시상대: 솔-도-미-솔 다음 화음
        const lead = [67, 72, 76]
        lead.forEach((m, i) => this.brass(midi(m), t + i * 0.14, 0.13, 0.18))
        ;[79, 84, 88].forEach((m) => this.brass(midi(m), t + 0.45, 1.3, 0.12))
        this.noise(t + 0.45, 1.0, 0.18, 'highpass', 6000)
        break
      }
      case 'ding': // 새 답변 도착: 작은 종소리
        this.tone(1568, t, 0.6, 'sine', 0.12, 0.003)
        this.tone(3136, t, 0.25, 'sine', 0.03, 0.003)
        break
    }
  }

  /** 짧은 음 하나. endFreq 를 주면 그 높이까지 미끄러진다(킥 드럼 같은 소리). */
  private tone(freq: number, start: number, dur: number, type: OscillatorType, gain: number,
    attack = 0.005, endFreq?: number) {
    const ctx = this.ctx!
    const osc = ctx.createOscillator()
    const env = ctx.createGain()
    osc.type = type
    osc.frequency.setValueAtTime(freq, start)
    if (endFreq) osc.frequency.exponentialRampToValueAtTime(endFreq, start + dur)
    env.gain.setValueAtTime(0, start)
    env.gain.linearRampToValueAtTime(gain, start + attack)
    env.gain.exponentialRampToValueAtTime(0.0001, start + dur)
    osc.connect(env).connect(this.sfxBus!)
    osc.start(start)
    osc.stop(start + dur + 0.05)
  }

  /** 금관 느낌: 톱니파를 저역 필터로 부드럽게. */
  private brass(freq: number, start: number, dur: number, gain: number) {
    const ctx = this.ctx!
    const osc = ctx.createOscillator()
    const filter = ctx.createBiquadFilter()
    const env = ctx.createGain()
    osc.type = 'sawtooth'
    osc.frequency.value = freq
    filter.type = 'lowpass'
    filter.frequency.setValueAtTime(900, start)
    filter.frequency.linearRampToValueAtTime(2600, start + 0.08)
    env.gain.setValueAtTime(0, start)
    env.gain.linearRampToValueAtTime(gain, start + 0.03)
    env.gain.setValueAtTime(gain, start + dur * 0.7)
    env.gain.exponentialRampToValueAtTime(0.0001, start + dur + 0.15)
    osc.connect(filter).connect(env).connect(this.sfxBus!)
    osc.start(start)
    osc.stop(start + dur + 0.2)
  }

  private noise(start: number, dur: number, gain: number, filterType: BiquadFilterType, freq: number) {
    const ctx = this.ctx!
    if (!this.noiseBuffer) {
      this.noiseBuffer = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate)
      const data = this.noiseBuffer.getChannelData(0)
      for (let i = 0; i < data.length; i++) data[i] = Math.random() * 2 - 1
    }
    const src = ctx.createBufferSource()
    const filter = ctx.createBiquadFilter()
    const env = ctx.createGain()
    src.buffer = this.noiseBuffer
    filter.type = filterType
    filter.frequency.value = freq
    env.gain.setValueAtTime(gain, start)
    env.gain.exponentialRampToValueAtTime(0.0001, start + dur)
    src.connect(filter).connect(env).connect(this.sfxBus!)
    src.start(start)
    src.stop(start + dur + 0.05)
  }
}

function midi(note: number) {
  return 440 * Math.pow(2, (note - 69) / 12)
}

/** 0.1초짜리 무음 WAV (사파리 자동 재생 허락용). */
function silentWavUrl() {
  const samples = 800
  const buf = new ArrayBuffer(44 + samples * 2)
  const v = new DataView(buf)
  const str = (o: number, s: string) => [...s].forEach((c, i) => v.setUint8(o + i, c.charCodeAt(0)))
  str(0, 'RIFF'); v.setUint32(4, 36 + samples * 2, true); str(8, 'WAVE')
  str(12, 'fmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true)
  v.setUint32(24, 8000, true); v.setUint32(28, 16000, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true)
  str(36, 'data'); v.setUint32(40, samples * 2, true)
  return URL.createObjectURL(new Blob([buf], { type: 'audio/wav' }))
}

export const sound = new SoundEngine()
