import { useState } from "react"
import {
  CircleDollarSign,
  Handshake,
  Landmark,
  ReceiptText,
} from "lucide-react"

import { AcaoPrimeiraParcela } from "@/components/acao-primeira-parcela"
import { Badge } from "@/components/ui/badge"
import { Card } from "@/components/ui/card"
import { useConsorcios } from "@/features/consorcios/use-consorcios"
import { Button } from "@/components/ui/button"
import { useVeiculosFinanceiros } from "./use-veiculos-financeiros"
import {
  dataBR,
  moeda,
} from "@/lib/format"
import { textoAtraso, valorPrimeiraParcela } from "@/lib/primeira-parcela"
import { cn } from "@/lib/utils"
import { alvoConsorcio, avisoLiberacaoConsorcio, confirmacaoConsorcio } from "@/features/consorcios/confirmacao-consorcio"
import { primeiraParcelaConfirmada, ROTULO_STATUS, VARIANTE_STATUS_CONSORCIO } from "@/features/consorcios/consorcio-helpers"

export function Consorcios() {
  const { consorcios, carregando, carregado, erro, recarregar } = useConsorcios()
  const veiculos = useVeiculosFinanceiros(consorcios.flatMap(item => item.veiculo_id === null ? [] : [item.veiculo_id]))
  const [somenteAtraso, setSomenteAtraso] = useState(false)
  const atrasadas = consorcios.filter((item) => item.em_atraso)
  const visiveis = somenteAtraso ? atrasadas : consorcios

  const totalCartas =
    consorcios.reduce(
      (soma, item) =>
        soma +
        item.valor_carta,
      0
    )

  const totalPlanos =
    consorcios.reduce(
      (soma, item) =>
        soma +
        item.valor_total_plano,
      0
    )

  const aguardando =
    consorcios.filter(
      (item) =>
        item.status ===
        "aguardando_primeira_parcela"
    )

  const valorAguardando =
    aguardando.reduce(
      (soma, item) =>
        soma +
        valorPrimeiraParcela(item),
      0
    )

  const pagas =
    consorcios.filter(
      (item) =>
        item.status ===
        "ativo"
    ).length

  const contemplados =
    consorcios.filter(
      (item) =>
        item.status ===
        "contemplado"
    ).length

  const encerrados =
    consorcios.filter(
      (item) =>
        item.status ===
        "encerrado"
    ).length

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2 text-sm"><Button variant="outline" disabled={carregando} onClick={() => void recarregar()}>Atualizar consórcios</Button>{carregando && <p role="status">{carregado ? "Atualizando consórcios…" : "Carregando consórcios…"}</p>}</div>
      {erro && <p role="alert" className="text-destructive">{erro} {carregado ? "Os dados exibidos podem estar desatualizados." : "Tente atualizar os consórcios."}</p>}
      {Object.values(veiculos.dados ?? {}).some(item => item.erro) && <div role="alert" className="text-sm"><p>Alguns veículos não puderam ser carregados. As cotas continuam disponíveis.</p><Button variant="outline" size="sm" onClick={() => void veiculos.recarregar()}>Recarregar veículos</Button></div>}
      {carregado && <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Cartas de crédito
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {moeda(
                  totalCartas
                )}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {consorcios.length}{" "}
                {consorcios.length ===
                1
                  ? "cota cadastrada"
                  : "cotas cadastradas"}
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <Handshake className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Valor dos planos
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {moeda(
                  totalPlanos
                )}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                Inclui taxas e
                custos previstos
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <ReceiptText className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Aguardando 1ª parcela
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {moeda(
                  valorAguardando
                )}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {aguardando.length}{" "}
                {aguardando.length === 1
                  ? "cota em acompanhamento"
                  : "cotas em acompanhamento"}
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <CircleDollarSign className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Situação das cotas
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {pagas} com 1ª parcela paga
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {
                  contemplados
                }{" "}
                contempladas ·{" "}
                {encerrados}{" "}
                encerradas
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <Landmark className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>
      </div>}
      <Card className="overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b px-4 py-3">
          <div>
            <h2 className="text-[14px] font-semibold">
              Visão financeira dos
              consórcios
            </h2>

            <p className="text-muted-foreground mt-0.5 text-[12px]">
              Cartas de crédito,
              parcelas e situação
              das cotas cadastradas
            </p>
          </div>

          <Button size="sm" variant={somenteAtraso ? "default" : "outline"} className="h-8" aria-pressed={somenteAtraso} onClick={() => setSomenteAtraso((atual) => !atual)}>
            1ª parcela em atraso ({atrasadas.length})
          </Button>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full min-w-[1420px] text-left text-[13px]">
            <thead className="bg-muted/40 text-muted-foreground">
              <tr>
                <th className="px-4 py-2.5 font-medium">
                  Cota
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Cliente
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Administradora
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Grupo
                </th>

                <th className="px-4 py-2.5 text-right font-medium">
                  Carta
                </th>

                <th className="px-4 py-2.5 text-right font-medium">
                  Plano
                </th>

                <th className="px-4 py-2.5 text-right font-medium">
                  Parcela
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Parcelamento
                </th>

                <th className="px-4 py-2.5 font-medium">
                  1ª parcela
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Adesão
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Veículo
                </th>

                <th className="px-4 py-2.5 font-medium">
                  Status
                </th>
              </tr>
            </thead>

            <tbody>
              {!carregado || (consorcios.length === 0 && (carregando || erro)) ? <tr><td colSpan={12} className="px-4 py-10 text-center">{erro ? "Dados indisponíveis. Atualize a lista." : "Aguardando dados dos consórcios…"}</td></tr> : visiveis.length === 0 ? (
                <tr>
                  <td
                    colSpan={12}
                    className="text-muted-foreground px-4 py-10 text-center"
                  >
                    {consorcios.length === 0 ? "Nenhum consórcio cadastrado." : "Nenhuma cota com a 1ª parcela em atraso."}
                  </td>
                </tr>
              ) : (
                visiveis.map(
                  (item) => {
                    const cliente = item.cliente

                    const auxiliar = item.veiculo_id === null ? null : veiculos.dados?.[item.veiculo_id]
                    const veiculo = auxiliar?.veiculo

                    const totalPlano =
                      item.valor_total_plano

                    return (
                      <tr
                        key={
                          item.id
                        }
                        className={cn("border-t", item.em_atraso && "bg-destructive/5")}
                      >
                        <td className="px-4 py-3 font-medium">
                          #
                          {
                            item.numero_cota
                          }
                        </td>

                        <td className="px-4 py-3">
                          <div className="max-w-[220px]">
                            <p className="truncate font-medium">
                              {cliente?.nome ??
                                "Cliente não encontrado"}
                            </p>

                            <p className="text-muted-foreground truncate text-[11px]">
                              {
                                item.vendedor
                              }
                            </p>
                          </div>
                        </td>

                        <td className="px-4 py-3">
                          {
                            item.administradora
                          }
                        </td>

                        <td className="px-4 py-3">
                          {
                            item.grupo
                          }
                        </td>

                        <td className="px-4 py-3 text-right font-medium tabular-nums">
                          {moeda(
                            item.valor_carta
                          )}
                        </td>

                        <td className="px-4 py-3 text-right tabular-nums">
                          {moeda(
                            totalPlano
                          )}
                        </td>

                        <td className="px-4 py-3 text-right tabular-nums">
                          {moeda(
                            item.valor_parcela
                          )}
                        </td>

                        <td className="px-4 py-3">
                          {
                            item.parcelas
                          }
                          x
                        </td>

                        <td className="px-4 py-3">
                          <p className="tabular-nums">{moeda(item.primeira_parcela_valor_pago ?? valorPrimeiraParcela(item))}</p>

                          <p className={cn("mb-1.5 text-[11px]", item.em_atraso ? "text-destructive font-medium" : "text-muted-foreground")}>
                            {primeiraParcelaConfirmada(item.status)
                              ? item.primeira_parcela_paga_em ? `paga em ${dataBR(item.primeira_parcela_paga_em)}` : "paga"
                              : item.em_atraso
                                ? `venceu em ${dataBR(item.vencimento_primeira_parcela)}, sem desconto`
                                : `vence em ${dataBR(item.vencimento_primeira_parcela)}`}
                          </p>

                          <AcaoPrimeiraParcela item={item} confirmacao={confirmacaoConsorcio} alvo={alvoConsorcio(item)} avisoLiberacao={avisoLiberacaoConsorcio(item)} />
                        </td>

                        <td className="px-4 py-3">
                          {dataBR(
                            item.data_adesao
                          )}
                        </td>

                        <td className="px-4 py-3">
                          {veiculo ? (
                            <div className="max-w-[220px]">
                              <p className="truncate font-medium">
                                {
                                  veiculo.marca
                                }{" "}
                                {
                                  veiculo.modelo
                                }
                              </p>

                              <p className="text-muted-foreground truncate text-[11px]">
                                {veiculo.placa ||
                                  "Sem placa"}
                              </p>
                            </div>
                          ) : (
                            <span className="text-muted-foreground">
                              {item.veiculo_id === null ? "Não vinculado" : auxiliar?.erro ? `Veículo #${item.veiculo_id}: ${auxiliar.erro}` : `Carregando veículo #${item.veiculo_id}…`}
                            </span>
                          )}
                        </td>

                        <td className="px-4 py-3">
                          <Badge
                            variant={VARIANTE_STATUS_CONSORCIO[item.status]}
                          >
                            {
                              ROTULO_STATUS[
                                item.status
                              ]
                            }
                          </Badge>

                          {item.em_atraso && <p className="text-destructive mt-1 text-[11px] font-medium whitespace-nowrap">{textoAtraso(item.dias_em_atraso)}</p>}
                        </td>
                      </tr>
                    )
                  }
                )
              )}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}
