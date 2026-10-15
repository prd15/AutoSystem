import { Calculator, CalendarClock, CircleCheck, FileText, Landmark, PiggyBank } from "lucide-react"
import { toast } from "sonner"

import { EmptyState } from "@/components/empty-state"
import { KpiCard } from "@/components/kpi-card"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { VeiculoTile } from "@/components/veiculo-tile"
import { useAuth } from "@/auth-context"
import type { FinanciamentoDTO } from "@/api/tipos"
import { ROTULO_STATUS_FINANCIAMENTO } from "@/lib/opcoes"
import { mensagemErro, useFinanciamentos } from "@/features/financiamentos/use-financiamentos"
import { aguardaAtivacao, pagarParcela, podeRegistrarParcela, reconciliarPagamento, usePagamentosParcela } from "@/features/financiamentos/pagamento-parcela"
import { percentual, proximaParcela, saldoExigivel } from "@/lib/financeiro"
import { dataBR, hojeISO, iniciais, moeda, moedaCompacta, moedaCurta } from "@/lib/format"
import { cn } from "@/lib/utils"

export function Financiamentos({ onSimular }: { onSimular: () => void }) {
  const { dados: contratos, carregando, erro, recarregar } = useFinanciamentos()
  const { usuario } = useAuth()
  const podePagar = usuario?.perfil === "admin" || usuario?.perfil === "gerente"
  const pagamentos = usePagamentosParcela()
  async function pagar(contrato: FinanciamentoDTO) {
    try {
      const f = await pagarParcela(contrato)
      if (!f) return
      toast.success(f.status === "quitado" ? "Contrato quitado" : "Parcela registrada", { description: `${f.parcelas_pagas} de ${f.parcelas} · ${moeda(f.valor_parcela)}` })
    } catch (e) { toast.error(mensagemErro(e)) }
  }
  async function verificar(id: number) {
    try {
      if (await reconciliarPagamento(id)) toast.success("Situação do pagamento atualizada")
    } catch (e) { toast.error(mensagemErro(e)) }
  }
  const ativos = contratos.filter((f) => f.status === "ativo")
  const financiado = contratos.filter((f) => f.status !== "cancelado").reduce((s, f) => s + f.valor_financiado, 0)
  const recebido = contratos.reduce((s, f) => s + f.parcelas_pagas * f.valor_parcela, 0)
  const mes = hojeISO().slice(0, 7)
  const vencendoMes = ativos.filter((f) => proximaParcela(f)?.startsWith(mes))
  const valorMes = vencendoMes.reduce((s, f) => s + f.valor_parcela, 0)

  if (carregando) return <p role="status">Carregando financiamentos...</p>
  if (erro) return <div role="alert"><p>{erro}</p><Button onClick={() => void recarregar()}>Tentar novamente</Button></div>

  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard rotulo="Contratos ativos" valor={ativos.length} icone={FileText} tom="primary" detalhe={`${contratos.filter((f) => f.status === "quitado").length} quitados`} />
        <KpiCard rotulo="Total financiado" valor={moedaCompacta(financiado)} icone={Landmark} tom="neutral" detalhe="Soma dos contratos em carteira" />
        <KpiCard rotulo="Parcelas recebidas" valor={moedaCompacta(recebido)} icone={PiggyBank} tom="success" detalhe={financiado ? `${Math.round((recebido / financiado) * 100)}% do financiado` : "—"} />
        <KpiCard rotulo="Vencendo este mês" valor={moedaCompacta(valorMes)} icone={CalendarClock} tom={vencendoMes.length ? "warning" : "neutral"} chip={vencendoMes.length ? { texto: `${vencendoMes.length} ${vencendoMes.length === 1 ? "parcela" : "parcelas"}`, tom: "warning" } : undefined} detalhe="Próximas parcelas dos clientes" />
      </div>

      <section className="space-y-3">
        <div className="flex items-center justify-between px-0.5">
          <h2 className="text-[14px] font-semibold tracking-[-0.01em]">Contratos</h2>
          <Button size="sm" variant="outline" className="bg-card h-8" onClick={onSimular}>
            <Calculator className="size-4" />
            Simular financiamento
          </Button>
        </div>

        {contratos.length === 0 ? (
          <div className="bg-card shadow-card rounded-xl">
            <EmptyState icone={Landmark} titulo="Nenhum contrato registrado" descricao="Simule um financiamento e registre o contrato para acompanhar as parcelas." acao={<Button size="sm" onClick={onSimular}><Calculator className="size-4" />Simular</Button>} />
          </div>
        ) : (
          <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
            {contratos.map((f) => {
              const veic = f.veiculo
              const cli = f.cliente
              const proxima = proximaParcela(f)
              const quitado = f.status === "quitado"
              const final = quitado || f.status === "cancelado"
              const atrasada = proxima !== null && proxima < hojeISO()
              const progresso = (f.parcelas_pagas / f.parcelas) * 100
              const saldo = saldoExigivel(f)
              const pagamento = pagamentos.get(f.id)
              const bloqueado = pagamento !== undefined && (pagamento.fase !== "confirmado" || f.parcelas_pagas < pagamento.minimoConfirmado)

              return (
                <article key={f.id} className={cn("bg-card shadow-card flex flex-col gap-3 rounded-xl p-4", quitado && "opacity-75")}>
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
                      <Badge variant={final ? quitado ? "success" : "destructive" : "info"}>{ROTULO_STATUS_FINANCIAMENTO[f.status]}</Badge>
                      {atrasada && <Badge className="bg-destructive/10 text-destructive">Em atraso</Badge>}
                      <span className="text-muted-foreground text-[12px]">{f.banco}</span>
                    </div>
                  </div>

                  <div>
                    <div className="flex items-baseline justify-between text-[12.5px]">
                      <span className="text-muted-foreground">
                        Parcela <span className="tabular text-foreground font-medium">{Math.min(f.parcelas_pagas + 1, f.parcelas)}</span> de {f.parcelas}
                      </span>
                      <span className="tabular font-semibold">{moeda(f.valor_parcela)}</span>
                    </div>
                    <div className="bg-secondary mt-1.5 h-1.5 overflow-hidden rounded-full">
                      <div className={cn("h-full rounded-full", quitado ? "bg-success-solid" : atrasada ? "bg-destructive/70" : "bg-primary")} style={{ width: `${progresso}%` }} />
                    </div>
                  </div>

                  <dl className="tabular grid grid-cols-2 gap-x-3 gap-y-1 text-[12px]">
                    <dt className="text-muted-foreground">Financiado</dt>
                    <dd className="text-right">{moedaCurta(f.valor_financiado)}</dd>
                    <dt className="text-muted-foreground">Entrada</dt>
                    <dd className="text-right">{moedaCurta(f.entrada)}</dd>
                    <dt className="text-muted-foreground">Taxa</dt>
                    <dd className="text-right">{percentual(f.taxa_mensal)} a.m.</dd>
                    <dt className="text-muted-foreground">Saldo a receber</dt>
                    <dd className="text-right font-medium">{moedaCurta(saldo)}</dd>
                  </dl>

                  <div className="mt-auto flex items-center justify-between border-t pt-3">
                    <span className={cn("text-[12px]", atrasada ? "text-destructive font-medium" : "text-muted-foreground")}>
                      {final ? "Contrato encerrado" : proxima ? `Próxima ${dataBR(proxima)}` : "Sem parcelas pendentes"}
                    </span>
                    {podePagar && aguardaAtivacao(f) && (
                      <span className="text-muted-foreground max-w-[55%] text-right text-[12px] leading-tight">Ative o contrato para registrar parcelas</span>
                    )}
                    {podePagar && podeRegistrarParcela(f) && (
                      <Button
                        size="sm"
                        variant="ghost"
                        className="text-primary h-7"
                        disabled={bloqueado}
                        onClick={() => void pagar(f)}
                      >
                        <CircleCheck className="size-3.5" />
                        Parcela paga
                      </Button>
                    )}
                  </div>
                  {podePagar && pagamento?.fase === "incerto" && (
                    <div role="alert" className="space-y-2 text-[12px]">
                      <p>{pagamento.erro ?? "Confirme o resultado do pagamento antes de registrar outra parcela."}</p>
                      <Button size="sm" variant="outline" onClick={() => void verificar(f.id)}>Verificar pagamento</Button>
                    </div>
                  )}
                </article>
              )
            })}
          </div>
        )}
      </section>
    </div>
  )
}
