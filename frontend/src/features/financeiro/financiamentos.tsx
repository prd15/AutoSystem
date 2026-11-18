import { useState } from "react"
import { Calculator, CalendarClock, CircleCheck, FileText, Hourglass, Landmark } from "lucide-react"

import { AcaoPrimeiraParcela } from "@/components/acao-primeira-parcela"
import { EmptyState } from "@/components/empty-state"
import { KpiCard } from "@/components/kpi-card"
import { PagamentoPrimeiraParcela, ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { VeiculoTile } from "@/components/veiculo-tile"
import { ROTULO_STATUS_FINANCIAMENTO } from "@/lib/opcoes"
import { alvoFinanciamento, avisoLiberacaoFinanciamento, confirmacaoFinanciamento } from "@/features/financiamentos/confirmacao-financiamento"
import { useFinanciamentos } from "@/features/financiamentos/use-financiamentos"
import { percentual } from "@/lib/financeiro"
import { dataBR, hojeISO, iniciais, moeda, moedaCompacta, moedaCurta } from "@/lib/format"
import { textoAtraso, valorPrimeiraParcela, VARIANTE_STATUS_FINANCIAMENTO } from "@/lib/primeira-parcela"
import { cn } from "@/lib/utils"

export function Financiamentos({ onSimular }: { onSimular: () => void }) {
  const { dados: contratos, carregando, erro, recarregar } = useFinanciamentos()
  const [somenteAtraso, setSomenteAtraso] = useState(false)
  const aguardando = contratos.filter((f) => f.status === "aguardando_primeira_parcela")
  const atrasados = contratos.filter((f) => f.em_atraso)
  const visiveis = somenteAtraso ? atrasados : contratos
  const pagos = contratos.filter((f) => f.status === "primeira_parcela_paga")
  const financiado = contratos.filter((f) => f.status !== "cancelado").reduce((s, f) => s + f.valor_financiado, 0)
  const mes = hojeISO().slice(0, 7)
  const vencendoMes = aguardando.filter((f) => f.inicio.startsWith(mes))
  const valorMes = vencendoMes.reduce((s, f) => s + valorPrimeiraParcela(f), 0)

  if (carregando) return <p role="status">Carregando financiamentos...</p>
  if (erro) return <div role="alert"><p>{erro}</p><Button onClick={() => void recarregar()}>Tentar novamente</Button></div>

  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard rotulo="Aguardando 1ª parcela" valor={aguardando.length} icone={Hourglass} tom={atrasados.length ? "warning" : "primary"} detalhe="Contratos em acompanhamento" chip={atrasados.length ? { texto: `${atrasados.length} em atraso`, tom: "warning" } : undefined} />
        <KpiCard rotulo="Total financiado" valor={moedaCompacta(financiado)} icone={Landmark} tom="neutral" detalhe="Soma dos contratos em carteira" />
        <KpiCard rotulo="1ª parcela paga" valor={pagos.length} icone={CircleCheck} tom="success" detalhe="Seguem direto com o banco" />
        <KpiCard rotulo="Vencendo este mês" valor={moedaCompacta(valorMes)} icone={CalendarClock} tom={vencendoMes.length ? "warning" : "neutral"} chip={vencendoMes.length ? { texto: `${vencendoMes.length} ${vencendoMes.length === 1 ? "parcela" : "parcelas"}`, tom: "warning" } : undefined} />
      </div>

      <section className="space-y-3">
        <div className="flex items-center justify-between px-0.5">
          <h2 className="text-[14px] font-semibold tracking-[-0.01em]">Contratos</h2>
          <div className="flex flex-wrap justify-end gap-2">
            <Button size="sm" variant={somenteAtraso ? "default" : "outline"} className="h-8" aria-pressed={somenteAtraso} onClick={() => setSomenteAtraso((atual) => !atual)}>
              1ª parcela em atraso ({atrasados.length})
            </Button>
            <Button size="sm" variant="outline" className="bg-card h-8" onClick={onSimular}>
              <Calculator className="size-4" />
              Simular financiamento
            </Button>
          </div>
        </div>

        {contratos.length === 0 ? (
          <div className="bg-card shadow-card rounded-xl">
            <EmptyState icone={FileText} titulo="Nenhum contrato registrado" descricao="Simule um financiamento e registre o contrato para acompanhar até a 1ª parcela." acao={<Button size="sm" onClick={onSimular}><Calculator className="size-4" />Simular financiamento</Button>} />
          </div>
        ) : visiveis.length === 0 ? (
          <div className="bg-card shadow-card rounded-xl">
            <EmptyState icone={CircleCheck} titulo="Nenhuma 1ª parcela em atraso" />
          </div>
        ) : (
          <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
            {visiveis.map((f) => {
              const veic = f.veiculo
              const cli = f.cliente
              const paga = f.status === "primeira_parcela_paga"
              const cancelado = f.status === "cancelado"

              return (
                <article key={f.id} className={cn("bg-card shadow-card flex flex-col gap-3 rounded-xl p-4", (paga || cancelado) && "opacity-90", f.em_atraso && "ring-destructive/40 ring-1")}>
                  <div className="flex items-start gap-3">
                    {veic ? <VeiculoTile marca={veic.marca} cor={veic.cor} /> : <div className="bg-secondary size-10 rounded-[10px]" />}
                    <div className="min-w-0 flex-1 leading-tight">
                      <p className="truncate text-[13.5px] font-semibold tracking-[-0.01em]">
                        {veic ? `${veic.marca} ${veic.modelo}` : "Veículo removido"}
                      </p>
                      <p className="text-muted-foreground flex items-center gap-1.5 text-[12px]">
                        <span className="bg-secondary flex size-4 items-center justify-center rounded-full text-[8px] font-semibold">
                          {cli ? iniciais(cli.nome) : "—"}
                        </span>
                        <span className="truncate">{cli?.nome ?? "—"}</span>
                      </p>
                    </div>
                    <div className="flex flex-col items-end gap-1">
                      <Badge variant={VARIANTE_STATUS_FINANCIAMENTO[f.status]}>{ROTULO_STATUS_FINANCIAMENTO[f.status]}</Badge>
                      <span className="text-muted-foreground text-[12px]">{f.banco}</span>
                    </div>
                  </div>

                  {f.em_atraso && <p className="text-destructive text-[12px] font-medium">{textoAtraso(f.dias_em_atraso)}</p>}

                  {paga ? (
                    <PagamentoPrimeiraParcela pagaEm={f.primeira_parcela_paga_em} desconto={f.primeira_parcela_desconto} valorPago={f.primeira_parcela_valor_pago} />
                  ) : !cancelado && (
                    <ResumoPrimeiraParcela primeira={f.primeira_parcela_com_desconto} demais={f.valor_parcela} desconto={f.desconto_primeira_parcela} instituicao="banco" vencimento={f.inicio} vencida={f.em_atraso} />
                  )}

                  <dl className="tabular grid grid-cols-2 gap-x-3 gap-y-1 text-[12px]">
                    <dt className="text-muted-foreground">Financiado</dt>
                    <dd className="text-right">{moedaCurta(f.valor_financiado)}</dd>
                    <dt className="text-muted-foreground">Entrada</dt>
                    <dd className="text-right">{moedaCurta(f.entrada)}</dd>
                    <dt className="text-muted-foreground">Taxa</dt>
                    <dd className="text-right">{percentual(f.taxa_mensal)} a.m.</dd>
                    <dt className="text-muted-foreground">Parcelamento</dt>
                    <dd className="text-right">{f.parcelas}× de {moedaCurta(f.valor_parcela)}</dd>
                  </dl>

                  <div className="mt-auto flex flex-wrap items-center justify-between gap-2 border-t pt-3">
                    <span className={cn("text-[12px]", f.em_atraso ? "text-destructive font-medium" : "text-muted-foreground")}>
                      {paga ? `Total do contrato ${moeda(f.valor_total_financiamento)}` : cancelado ? "Contrato cancelado" : `Vencimento da 1ª parcela: ${dataBR(f.inicio)}`}
                    </span>
                    <AcaoPrimeiraParcela item={f} confirmacao={confirmacaoFinanciamento} alvo={alvoFinanciamento(f)} avisoLiberacao={avisoLiberacaoFinanciamento(f)} />
                  </div>
                </article>
              )
            })}
          </div>
        )}
      </section>
    </div>
  )
}
