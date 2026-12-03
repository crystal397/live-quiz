import { useEffect, useRef, useState } from 'react'

/**
 * fn 을 intervalMs 마다 부른다. 이전 호출이 끝난 뒤에 다음 호출을 예약하므로 요청이 겹치지 않는다.
 * 탭이 백그라운드에 있으면(휴대폰 화면 꺼짐 등) 5초 간격으로 늦추고, 다시 보이면 바로 한 번 부른다.
 */
export function usePolling(fn: () => Promise<void>, intervalMs: number, enabled = true) {
  const fnRef = useRef(fn)
  useEffect(() => {
    fnRef.current = fn
  })

  useEffect(() => {
    if (!enabled) return
    let stopped = false
    let timer: number | undefined

    const tick = async () => {
      try {
        await fnRef.current()
      } catch {
        // 일시적인 네트워크 오류는 다음 주기에 다시 시도한다.
      }
      if (stopped) return
      timer = window.setTimeout(tick, document.hidden ? Math.max(intervalMs, 5000) : intervalMs)
    }
    const wake = () => {
      if (!document.hidden && !stopped) {
        window.clearTimeout(timer)
        tick()
      }
    }

    tick()
    document.addEventListener('visibilitychange', wake)
    return () => {
      stopped = true
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', wake)
    }
  }, [intervalMs, enabled])
}

/**
 * 서버 시계 기준의 "지금"을 tickMs 마다 다시 그린다.
 * 휴대폰 시계는 기기마다 몇 초씩 다를 수 있어서, 서버가 알려준 시각과의 차이(offset)를 더해 맞춘다.
 */
export function useServerNow(serverTime: number | undefined, tickMs = 100): number {
  const offset = useRef(0)
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    if (serverTime != null) offset.current = serverTime - Date.now()
  }, [serverTime])

  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now() + offset.current), tickMs)
    return () => window.clearInterval(t)
  }, [tickMs])

  return now
}

/** 게임별 참가자 열쇠. 새로고침해도 같은 사람으로 이어지게 한다. */
export const playerKeyStore = {
  get: (code: string) => localStorage.getItem(`livequiz.player.${code}`),
  set: (code: string, key: string) => localStorage.setItem(`livequiz.player.${code}`, key),
  clear: (code: string) => localStorage.removeItem(`livequiz.player.${code}`),
}

export function joinUrl(code: string): string {
  return `${window.location.origin}/p/${code}`
}

/** 보기 표시: 글자와 색. 특정 게임의 모양·색을 따라 하지 않은 자체 팔레트. */
export function optionStyle(type: 'CHOICE' | 'TRUE_FALSE', index: number): { mark: string; color: string } {
  if (type === 'TRUE_FALSE') return index === 0 ? { mark: 'O', color: '#7fd1c7' } : { mark: 'X', color: '#ff8a7a' }
  return [
    { mark: 'A', color: '#ffb347' },
    { mark: 'B', color: '#7fd1c7' },
    { mark: 'C', color: '#ff8a7a' },
    { mark: 'D', color: '#b9a7ff' },
  ][index] ?? { mark: '?', color: '#888' }
}
