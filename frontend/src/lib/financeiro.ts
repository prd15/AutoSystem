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

export const percentual = (fracao: number, casas = 2) =>
  `${(fracao * 100).toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas })}%`
