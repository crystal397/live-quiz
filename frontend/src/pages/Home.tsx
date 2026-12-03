import { useState } from 'react'
import { useNavigate } from 'react-router-dom'

/** QR 없이 들어온 사람이 6자리 코드를 입력하는 첫 화면. */
export function Home() {
  const [code, setCode] = useState('')
  const navigate = useNavigate()
  const valid = /^\d{6}$/.test(code)

  return (
    <div className="phone-page center">
      <div className="home-card">
        <div className="brand">Live Quiz</div>
        <p className="muted">화면에 보이는 참가 코드 6자리를 입력하세요</p>
        <form onSubmit={(e) => { e.preventDefault(); if (valid) navigate(`/p/${code}`) }}>
          <input
            className="code-input"
            inputMode="numeric"
            autoComplete="off"
            maxLength={6}
            placeholder="000000"
            value={code}
            onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
          />
          <button className="btn primary block" disabled={!valid}>입장하기</button>
        </form>
      </div>
    </div>
  )
}
