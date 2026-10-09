import { interpolate } from "remotion"

import { progresso } from "../anim"

/** Um passo do cursor: chega em (x, y) no quadro `em` e, se `clique`, clica. */
export type Passo = { em: number; x: number; y: number; clique?: boolean }

/** Cursor do macOS que percorre os passos dentro da janela (coordenadas da janela). */
export function Cursor({ frame, passos, aparece, some }: { frame: number; passos: Passo[]; aparece: number; some: number }) {
  // Entre dois passos, o movimento ocupa os últimos 18 quadros antes da chegada.
  let x = passos[0]!.x
  let y = passos[0]!.y
  for (let i = 1; i < passos.length; i++) {
    const a = passos[i - 1]!
    const b = passos[i]!
    const p = progresso(frame, b.em - 18, b.em)
    if (frame >= b.em - 18) {
      x = a.x + (b.x - a.x) * p
      y = a.y + (b.y - a.y) * p
    }
  }
  const opacidade = interpolate(frame, [aparece, aparece + 8, some - 8, some], [0, 1, 1, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  })
  const clique = passos.find((p) => p.clique && frame >= p.em && frame < p.em + 12)
  const anel = clique ? (frame - clique.em) / 12 : 0
  const aperto = clique && frame - clique.em < 5 ? 0.88 : 1

  return (
    <div className="pointer-events-none absolute top-0 left-0" style={{ transform: `translate(${x}px, ${y}px)`, opacity: opacidade }}>
      {clique && (
        <div
          className="border-primary absolute rounded-full border-2"
          style={{ width: 44, height: 44, left: -22, top: -22, opacity: 1 - anel, transform: `scale(${0.4 + anel})` }}
        />
      )}
      <svg width="26" height="30" viewBox="0 0 26 30" style={{ transform: `scale(${aperto})`, transformOrigin: "0 0", filter: "drop-shadow(0 2px 3px rgb(0 0 0 / 0.35))" }}>
        <path d="M2 2 L2 24 L8 18.5 L12.2 27.5 L16 25.8 L11.8 17 L20 17 Z" fill="#111" stroke="#fff" strokeWidth="2" strokeLinejoin="round" />
      </svg>
    </div>
  )
}
