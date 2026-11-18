import type { ConfiguracoesDTO } from "./tipos"

/** Não fabrica defaults para respostas de outra versão da API ou dados ausentes. */
export function validarRespostaConfiguracoes(valor: unknown): ConfiguracoesDTO {
  if (valor === null || valor === undefined) throw new Error("A API não retornou as configurações. Tente novamente; se persistir, verifique a versão e a inicialização do servidor.")
  const objeto = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v)
  if (!objeto(valor)) throw new Error("A API retornou configurações em formato incompatível. Verifique a versão do servidor e tente novamente.")
  const contrato = {
    concessionaria: { texto: ["nome"], nullable: ["cnpj", "telefone", "email", "cidade", "uf"], numero: [] },
    comercial: { texto: [], nullable: [], numero: ["comissao_padrao", "limite_desconto", "comissao_maxima", "venda_dias_retroativos", "venda_acrescimo_maximo", "prazo_reserva_dias"] },
    financeiro: { texto: [], nullable: [], numero: ["dia_pagamento_comissao", "prazo_primeira_parcela", "desconto_primeira_parcela"] },
    consorcio: { texto: [], nullable: [], numero: ["lance_fixo_minimo", "lance_fixo_maximo", "lance_embutido_maximo", "desconto_primeira_parcela"] },
  }
  const invalidos: string[] = []
  for (const [bloco, campos] of Object.entries(contrato)) {
    const dados = valor[bloco]
    if (!objeto(dados)) { invalidos.push(bloco); continue }
    for (const campo of campos.texto) if (typeof dados[campo] !== "string") invalidos.push(`${bloco}.${campo}`)
    for (const campo of campos.nullable) if (dados[campo] !== null && typeof dados[campo] !== "string") invalidos.push(`${bloco}.${campo}`)
    for (const campo of campos.numero) if (typeof dados[campo] !== "number" || !Number.isFinite(dados[campo])) invalidos.push(`${bloco}.${campo}`)
  }
  if (invalidos.length) throw new Error(`Resposta de configurações incompatível com o contrato da API (${invalidos.join(", ")}). Verifique a versão do servidor e tente novamente.`)
  return valor as ConfiguracoesDTO
}
