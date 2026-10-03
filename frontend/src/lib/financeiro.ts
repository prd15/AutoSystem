import type { FinanciamentoDTO } from "@/api/tipos"

/** Desloca a vírgula duas casas sem dividir um percentual em ponto flutuante. */
export function taxaMensalContratual(percentualDigitado: string): number {
  const texto = percentualDigitado.trim().replace(/%$/, "").trim().replace(",", ".")
  const partes = /^([+-]?)(\d+)(?:\.(\d*))?$/.exec(texto)
  if (!partes) return NaN
  const sinal = partes[1]!
  const inteiro = partes[2]!
  const decimal = (partes[3] ?? "").replace(/0+$/, "")
  // Mais de quatro casas percentuais não cabe nas seis casas da fração.
  // Não arredondar silenciosamente uma taxa economicamente diferente.
  if (decimal.length > 4) return NaN
  const digitos = inteiro.padStart(2, "0")
  return Number(`${sinal}${digitos.slice(0, -2) || "0"}.${digitos.slice(-2)}${decimal}`)
}

export function saldoExigivel(f: Pick<FinanciamentoDTO, "status" | "parcelas" | "parcelas_pagas" | "valor_parcela">): number {
  if (f.status === "cancelado" || f.status === "quitado") return 0
  return Math.max(0, f.parcelas - f.parcelas_pagas) * f.valor_parcela
}

/** Soma `n` meses a uma data ISO, preservando o dia quando possível. */
export function somarMeses(iso: string, n: number) {
  const [a, m, d] = iso.split("-").map(Number)
  const alvo = new Date(a!, m! - 1 + n, 1)
  const ultimo = new Date(alvo.getFullYear(), alvo.getMonth() + 1, 0).getDate()
  alvo.setDate(Math.min(d!, ultimo))
  return alvo.toISOString().slice(0, 10)
}

export function proximaParcela(f: Pick<FinanciamentoDTO, "inicio" | "parcelas" | "parcelas_pagas" | "status">): string | null {
  if (f.status === "cancelado" || f.status === "quitado" || f.parcelas_pagas >= f.parcelas) return null
  return somarMeses(f.inicio, f.parcelas_pagas)
}

export const percentual = (fracao: number, casas = 2) =>
  `${(fracao * 100).toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas })}%`
