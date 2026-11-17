import type { ReservaDTO } from "@/api"

/** "vence hoje" / "vence amanhã" / "vence em N dias", a partir de `dias_restantes` da API. */
export function textoVencimento(dias: number | null) {
  if (dias === null) return "reserva encerrada"
  if (dias <= 0) return "vence hoje"
  if (dias === 1) return "vence amanhã"
  return `vence em ${dias} dias`
}

/** A reserva vence hoje ou amanhã: o quadro avisa para confirmar com o cliente. */
export function reservaPertoDeVencer(reserva: ReservaDTO) {
  return reserva.dias_restantes !== null && reserva.dias_restantes <= 1
}
