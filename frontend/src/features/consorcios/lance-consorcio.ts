import type { ConsorcioDTO, LimitesConsorcioDTO } from "@/api"

export function percentualDoCampo(valor: string) {
  return /^\d{1,3}(?:[,.]\d{1,2})?$/.test(valor.trim()) ? Number(valor.trim().replace(",", ".")) : NaN
}

// Prévia em centavos com HALF_UP, sem multiplicação imprecisa de valores monetários.
// Os valores definitivos continuam sendo os devolvidos pelo servidor.
export function previaPercentual(carta: number, percentual: number) {
  if (!Number.isFinite(carta) || !Number.isFinite(percentual) || carta < 0 || percentual < 0) return NaN
  const centavos = Math.round(carta * 100), centesimos = Math.round(percentual * 100)
  if (!Number.isSafeInteger(centavos) || !Number.isSafeInteger(centesimos)) return NaN
  return Number((BigInt(centavos) * BigInt(centesimos) + 5000n) / 10000n) / 100
}

export function validarLance(tipo: ConsorcioDTO["tipo_lance"], carta: number, valor: number | null, percentual: number, limites: LimitesConsorcioDTO, tetoGrupo: number) {
  const erros: Record<string, string> = {}
  if (tipo === "fixo") {
    if (!Number.isFinite(percentual) || percentual < limites.lance_fixo_minimo || percentual > limites.lance_fixo_maximo) {
      erros.percentual_lance = `Informe um percentual entre ${limites.lance_fixo_minimo}% e ${limites.lance_fixo_maximo}% da carta.`
    }
  } else if (tipo === "livre" || tipo === "embutido") {
    if (valor === null || !Number.isFinite(valor) || valor <= 0) erros.valor_lance = "Informe um valor de lance maior que zero."
    else if (tipo === "livre" && valor > carta) erros.valor_lance = "O lance livre não pode ser maior que o valor da carta."
    else if (tipo === "embutido" && valor > previaPercentual(carta, Math.min(tetoGrupo, limites.lance_embutido_maximo))) erros.valor_lance = "O lance embutido ultrapassa o teto vigente deste grupo."
  }
  return erros
}
