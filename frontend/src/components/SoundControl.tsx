import { useEffect, useSyncExternalStore, type ReactNode } from 'react'
import { sound } from '../sound'

function useSoundState() {
  return useSyncExternalStore(sound.subscribe, sound.snapshot)
}

/**
 * 큰 화면 왼쪽 아래의 소리 조절. 소리가 아직 꺼져 있으면 "소리 켜기" 버튼만 보인다.
 * 화면 어디든 클릭하거나 키를 누르면 소리가 켜진다 (브라우저 자동 재생 제한 때문).
 * M 키로 음소거.
 */
export function SoundControl({ children }: { children?: ReactNode }) {
  const st = useSoundState()

  useEffect(() => {
    const unlock = () => sound.unlock()
    const onKey = (e: KeyboardEvent) => {
      sound.unlock()
      if (e.key === 'm' || e.key === 'M') sound.toggleMute()
    }
    window.addEventListener('pointerdown', unlock)
    window.addEventListener('keydown', onKey)
    return () => {
      window.removeEventListener('pointerdown', unlock)
      window.removeEventListener('keydown', onKey)
    }
  }, [])

  if (!st.unlocked) {
    return <button className="sound-unlock" onClick={() => sound.unlock()}>🔊 소리 켜기</button>
  }
  return (
    <div className="sound-panel">
      <button className="sound-btn" title="음소거 (M)" onClick={() => sound.toggleMute()}>{st.muted ? '🔇' : '🔊'}</button>
      <input className="sound-volume" type="range" min={0} max={1} step={0.05} value={st.volume}
        onChange={(e) => sound.setVolume(Number(e.target.value))} aria-label="볼륨" />
      {children}
      {st.credit && !st.muted && <span className="sound-credit">♪ {st.credit}</span>}
    </div>
  )
}

/** 관리자 화면: 장면별 배경 음악 (기본 곡 미리 듣기, 파일 올리기, 기본 곡으로 되돌리기). */
export function MusicSlots({ slots, onUpload, onClear }: {
  slots: { scene: string; label: string; hint: string; uploaded: string | null; fallback: { url: string; title: string } }[]
  onUpload: (scene: string, file: File) => void
  onClear: (scene: string) => void
}) {
  return (
    <div className="panel stack">
      <b>배경 음악</b>
      <p className="muted small">
        큰 화면에서만 나와요. 기본 곡은 출처 표시 조건(CC BY)의 무료 음원이고, 재생 중에는 화면 구석에 출처가 보여요.
        원하는 곡을 올리면 그 장면은 올린 파일로 바뀌어요. <b>올리는 곡은 사용 허락이 있는 음원</b>이어야 해요 (MP3·M4A·OGG·WAV, 20MB 이하).
      </p>
      {slots.map((s) => (
        <div key={s.scene} className="music-slot">
          <div className="music-slot-head">
            <b>{s.label}</b>
            <span className="muted small">{s.hint}</span>
          </div>
          <div className="row">
            <span className={`music-tag ${s.uploaded ? 'custom' : ''}`}>{s.uploaded ? '올린 파일' : `기본 곡 · ${s.fallback.title}`}</span>
            <audio controls preload="none" src={s.uploaded ?? s.fallback.url} className="music-preview" />
          </div>
          <div className="row">
            <label className="btn small">
              파일 올리기
              <input type="file" hidden accept="audio/mpeg,audio/mp4,audio/x-m4a,audio/ogg,audio/wav,.mp3,.m4a,.ogg,.wav"
                onChange={(e) => {
                  const file = e.target.files?.[0]
                  if (file) onUpload(s.scene, file)
                  e.target.value = ''
                }} />
            </label>
            {s.uploaded && <button className="btn small ghost" onClick={() => onClear(s.scene)}>기본 곡으로 되돌리기</button>}
          </div>
        </div>
      ))}
    </div>
  )
}
