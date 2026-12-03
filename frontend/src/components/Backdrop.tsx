import type { ReactNode } from 'react'

/** 배경 이미지 + 글씨가 잘 보이도록 어둡게 덮는 층. 이미지가 없으면 기본 그라데이션. */
export function Backdrop({ url, children, className = '' }: { url: string | null; children: ReactNode; className?: string }) {
  return (
    <div className={`backdrop ${className}`}>
      {url && <div className="backdrop-image" style={{ backgroundImage: `url(${url})` }} />}
      <div className={url ? 'backdrop-shade' : 'backdrop-shade plain'} />
      <div className="backdrop-content">{children}</div>
    </div>
  )
}
