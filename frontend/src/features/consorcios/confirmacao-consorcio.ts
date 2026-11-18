import { consorciosApi } from "@/api/consorcios"
import type { ConsorcioDTO } from "@/api/tipos"
import type { AlvoPrimeiraParcela } from "@/components/acao-primeira-parcela"
import { criarConfirmacaoPrimeiraParcela } from "@/lib/confirmacao-primeira-parcela"
import { atualizarConsorcios } from "./use-consorcios"

export const confirmacaoConsorcio = criarConfirmacaoPrimeiraParcela<ConsorcioDTO>({
  enviar: (id, dataPagamento) => consorciosApi.confirmarPrimeiraParcela(id, dataPagamento),
  listar: () => consorciosApi.listar(),
  atualizar: atualizarConsorcios,
})

export const alvoConsorcio = (cota: ConsorcioDTO): AlvoPrimeiraParcela => ({
  titulo: `Cota #${cota.numero_cota} · ${cota.administradora} · ${cota.cliente.nome}`,
  vencimento: cota.vencimento_primeira_parcela,
  parcela: cota.valor_parcela,
  comDesconto: cota.primeira_parcela_com_desconto,
  desconto: cota.desconto_primeira_parcela,
  dataMinima: cota.data_adesao,
})

/** Em análise: a cota precisa aguardar a 1ª parcela antes da confirmação. */
export const avisoLiberacaoConsorcio = (cota: Pick<ConsorcioDTO, "status">) =>
  cota.status === "em_analise" ? "Passe a cota para Aguardando 1ª parcela para confirmar." : undefined
