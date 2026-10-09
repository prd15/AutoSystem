import { Easing, interpolate, spring } from "remotion"

import { FPS } from "./tempo"

const ease = Easing.bezier(0.32, 0.72, 0, 1) // o mesmo --ease-mac do tema

/** 0 → 1 entre dois quadros, com a curva do macOS. */
export function progresso(frame: number, inicio: number, fim: number) {
  return interpolate(frame, [inicio, fim], [0, 1], {
    easing: ease,
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  })
}

/** Mola curta para entradas de cartão. */
export function entrada(frame: number, atraso = 0) {
  return spring({ frame: frame - atraso, fps: FPS, config: { damping: 18, stiffness: 140 } })
}

/** Estilo de "sobe e aparece" a partir de uma mola. */
export function subir(p: number, distancia = 24): React.CSSProperties {
  return { opacity: p, transform: `translateY(${(1 - p) * distancia}px)` }
}

const moeda = new Intl.NumberFormat("pt-BR", {
  style: "currency",
  currency: "BRL",
  maximumFractionDigits: 0,
})
export const brl = (n: number) => moeda.format(n)

const inteiro = new Intl.NumberFormat("pt-BR")
export const num = (n: number) => inteiro.format(Math.round(n))
