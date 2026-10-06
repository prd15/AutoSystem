import { useEffect, useRef, useState } from "react"
import { financeiroApi, funcionariosApi, type ComissaoVendedorDTO, type LancamentoDTO, type FormaPagamento } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useLeituraFinanceira, type LeituraFinanceira } from "./use-leitura-financeira"
import { useVeiculosFinanceiros } from "./use-veiculos-financeiros"
import { useResumoFinanceiro } from "./resumo-financeiro-context"
import { BadgePercent, CircleCheck, HandCoins, Hourglass, Trophy } from "lucide-react"
import { toast } from "sonner"

import { EmptyState } from "@/components/empty-state"
import { KpiCard } from "@/components/kpi-card"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table"
import { VeiculoTile } from "@/components/veiculo-tile"
import { dataBR, iniciais, moeda, moedaCompacta, moedaCurta } from "@/lib/format"
import { cn } from "@/lib/utils"

import { LancamentoStatusBadge } from "./lancamento-status"

const ROTULO_FORMA = { pix: "Pix", transferencia: "Transferência", dinheiro: "Dinheiro" }
const carregarVendedores = (signal: AbortSignal) => funcionariosApi.listarVendedoresAtivos(signal)

function EstadoLeitura({ leitura, nome }: { leitura: LeituraFinanceira<unknown>; nome: string }) {
  return <>
    {leitura.carregando && <p role="status" className="px-4 py-3 text-sm">{leitura.dados ? "Atualizando" : "Carregando"} {nome}…</p>}
    {leitura.erro && <div role="alert" className="space-y-2 px-4 py-3 text-sm">
      <p>{leitura.erro} {leitura.dados ? "Os dados exibidos podem estar desatualizados." : ""}</p>
      <Button variant="outline" size="sm" onClick={() => void leitura.recarregar()}>Tentar novamente: {nome}</Button>
    </div>}
  </>
}
const FORMAS = ["pix", "transferencia", "dinheiro"] as const satisfies readonly FormaPagamento[]

export function Comissoes({ grupos, pendencias, periodoInvalido, rotuloPeriodo, onDadosAlterados }: {
  grupos: LeituraFinanceira<ComissaoVendedorDTO[]>
  pendencias: LeituraFinanceira<LancamentoDTO[]>
  periodoInvalido: boolean
  rotuloPeriodo: string
  onDadosAlterados: () => Promise<boolean>
}) {
  const porVendedor = grupos.dados ?? []
  const pendentes = pendencias.dados ?? []
  const vendedores = useLeituraFinanceira("vendedores", carregarVendedores)
  const veiculos = useVeiculosFinanceiros(pendentes.flatMap(l => l.veiculo_id === null ? [] : [l.veiculo_id]))
  const { pagando, iniciarPagamento, finalizarPagamento } = useResumoFinanceiro()
  const ativo = useRef(true)
  const sessao = useRef(geracaoDaSessao())
  const [desatualizado, setDesatualizado] = useState(false)
  const [erroMutacao, setErroMutacao] = useState<string | null>(null)
  useEffect(() => { ativo.current = true; return () => { ativo.current = false } }, [])
  const vigente = () => ativo.current && pertenceASessaoAtual(sessao.current)
  const bloqueado = pagando || desatualizado || grupos.carregando || Boolean(grupos.erro) || pendencias.carregando || Boolean(pendencias.erro)
  const atualizar = async () => {
    const atualizado = await onDadosAlterados()
    if (vigente()) setDesatualizado(!atualizado)
    return atualizado
  }
  const executar = async (operacao: () => Promise<string>) => {
    if (bloqueado || !vigente() || !iniciarPagamento()) return
    setErroMutacao(null)
    try {
      let descricao: string
      try {
        descricao = await operacao()
      } catch (e) {
        if (vigente()) {
          const mensagem = e instanceof Error ? e.message : "Tente novamente em instantes."
          setErroMutacao(mensagem)
          toast.error("Não foi possível pagar a comissão", { description: mensagem })
        }
        return
      }
      if (!pertenceASessaoAtual(sessao.current)) return
      if (vigente()) toast.success("Comissão paga", { description: descricao })
      let atualizado = false
      try { atualizado = await atualizar() } catch { if (vigente()) setDesatualizado(true) }
      if (vigente() && !atualizado) toast.warning("Pagamento concluído, mas os dados podem estar desatualizados. Atualize apenas a leitura.")
    } finally { finalizarPagamento() }
  }
  const gerada = porVendedor.reduce((s, v) => s + v.gerada, 0)
  const paga = porVendedor.reduce((s, v) => s + v.paga, 0)
  const pendente = porVendedor.reduce((s, v) => s + v.pendente, 0)
  const melhor = porVendedor[0]

  const vendedoresAtivos = vendedores.dados ?? []
  const taxasComissao = vendedoresAtivos.map((v) => v.comissao)
  const menorComissao = taxasComissao.length ? Math.min(...taxasComissao) : 0
  const maiorComissao = taxasComissao.length ? Math.max(...taxasComissao) : 0

  const regraComissao =
    taxasComissao.length === 0
      ? "—"
      : menorComissao === maiorComissao
        ? `${menorComissao.toLocaleString("pt-BR", {
            minimumFractionDigits: 1,
            maximumFractionDigits: 2,
          })}%`
        : `${menorComissao.toLocaleString("pt-BR", {
            minimumFractionDigits: 1,
            maximumFractionDigits: 2,
          })}% a ${maiorComissao.toLocaleString("pt-BR", {
            minimumFractionDigits: 1,
            maximumFractionDigits: 2,
          })}%`

  const pagar = (vendedor: string, forma: (typeof FORMAS)[number]) => executar(async () => {
    const resposta = await financeiroApi.comissoes.pagar(vendedor, forma)
    return `${vendedor} · ${moeda(resposta.total_pago)} via ${ROTULO_FORMA[forma]}`
  })
  const quitarUma = (id: number, forma: (typeof FORMAS)[number]) => executar(async () => {
    const pago = await financeiroApi.lancamentos.quitar(id, forma)
    return `${pago.vendedor ?? "Sem vendedor vinculado"} · ${moeda(pago.valor)} via ${ROTULO_FORMA[forma]}`
  })
  const totalGlobal = pendentes.reduce((soma, item) => soma + item.valor, 0)

  return (
    <div className="space-y-4">
      {pagando && <p role="status">Registrando pagamento e atualizando os dados…</p>}
      {erroMutacao && <p role="alert" className="text-destructive">{erroMutacao}</p>}
      {desatualizado && <div role="alert" className="space-y-2"><p>Pagamento concluído, mas os dados podem estar desatualizados.</p><Button variant="outline" disabled={pagando || grupos.carregando || pendencias.carregando} onClick={() => void atualizar()}>Atualizar dados financeiros</Button></div>}
      <EstadoLeitura leitura={vendedores} nome="percentuais dos vendedores" />
      {Object.values(veiculos.dados ?? {}).some(item => item.erro) && <div role="alert" className="text-sm"><p>Alguns veículos não puderam ser carregados. As comissões continuam disponíveis.</p><Button variant="outline" size="sm" onClick={() => void veiculos.recarregar()}>Recarregar veículos</Button></div>}
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard rotulo={`Comissão gerada ${rotuloPeriodo}`} valor={grupos.dados ? moedaCompacta(gerada) : "—"} icone={HandCoins} tom="primary" detalhe={`${porVendedor.reduce((s, v) => s + v.vendas, 0)} vendas comissionadas`} />
        <KpiCard rotulo="Já paga" valor={grupos.dados ? moedaCompacta(paga) : "—"} icone={CircleCheck} tom="success" detalhe={gerada ? `${Math.round((paga / gerada) * 100)}% do gerado` : "—"} />
        <KpiCard rotulo={`A pagar ${rotuloPeriodo}`} valor={grupos.dados ? moedaCompacta(pendente) : "—"} icone={Hourglass} tom={pendente > 0 ? "warning" : "neutral"} chip={!pendencias.carregando && !pendencias.erro && pendentes.length > 0 ? { texto: `${pendentes.length} ${pendentes.length === 1 ? "pendente" : "pendentes"} no total`, tom: "warning" } : undefined} detalhe="Comissões do período ainda não liquidadas" />
        <KpiCard rotulo="Comissão por vendedor" valor={regraComissao} icone={BadgePercent} tom="neutral" detalhe="Percentual definido no cadastro do funcionário" />
      </div>

      <div className="grid gap-3 xl:grid-cols-5">
        {/* Por vendedor */}
        <section className="bg-card shadow-card overflow-hidden rounded-xl xl:col-span-3">
          <header className="flex items-center justify-between px-4 py-3">
            <h2 className="text-[14px] font-semibold tracking-[-0.01em]">Por vendedor</h2>
            {melhor && (
              <span className="text-muted-foreground flex items-center gap-1.5 text-[12px]">
                <Trophy className="text-warning-solid size-3.5" />
                {melhor.vendedor} lidera com {moedaCurta(melhor.faturamento)}
              </span>
            )}
          </header>
          {grupos.dados && <EstadoLeitura leitura={grupos} nome="comissões do período" />}
          {periodoInvalido ? <p role="alert" className="px-4 py-3">Período inválido: a data inicial não pode ser posterior à final.</p> : !grupos.dados ? <EstadoLeitura leitura={grupos} nome="comissões do período" /> : porVendedor.length === 0 && !grupos.erro && !grupos.carregando ? (
            <div className="border-t">
              <EmptyState icone={HandCoins} titulo="Nenhuma comissão no período" descricao="As comissões nascem automaticamente ao registrar uma venda." />
            </div>
          ) : (
            <div className="scroll-mac overflow-x-auto border-t">
              <Table className="text-[13px]">
                <TableHeader>
                  <TableRow className="bg-muted/40 hover:bg-muted/40 dark:bg-white/3 [&>th]:text-muted-foreground [&>th]:h-10 [&>th]:text-[12px] [&>th]:font-medium">
                    <TableHead className="pl-4">Vendedor</TableHead>
                    <TableHead className="text-right">Vendas</TableHead>
                    <TableHead className="text-right">Faturamento</TableHead>
                    <TableHead className="text-right">Comissão</TableHead>
                    <TableHead className="text-right">Pendente</TableHead>
                    <TableHead className="w-28 pr-4 text-right" />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {porVendedor.map((v) => (
                    <TableRow key={v.vendedor}>
                      <TableCell className="py-2.5 pl-4">
                        <div className="flex items-center gap-2.5">
                          <span className="bg-primary/10 text-primary flex size-8 items-center justify-center rounded-full text-[11px] font-semibold">
                            {iniciais(v.vendedor)}
                          </span>
                          <div className="leading-tight">
                            <p className="font-medium">{v.vendedor}</p>
                            <p className="text-muted-foreground text-[11.5px]">
                              {v.pendente === 0 ? "Em dia" : `${v.itens.filter((i) => i.status === "pendente").length} a liquidar`}
                            </p>
                          </div>
                        </div>
                      </TableCell>
                      <TableCell className="tabular text-right">{v.vendas}</TableCell>
                      <TableCell className="tabular text-right">{moeda(v.faturamento)}</TableCell>
                      <TableCell className="tabular text-right font-medium">{moeda(v.gerada)}</TableCell>
                      <TableCell className={cn("tabular text-right", v.pendente > 0 ? "text-warning-foreground font-medium" : "text-muted-foreground")}>
                        {v.pendente > 0 ? moeda(v.pendente) : "—"}
                      </TableCell>
                      <TableCell className="pr-4 text-right">
                        {v.pendente > 0 && v.vendedor.trim() !== "" && v.vendedor !== "—" && v.itens.some(item => Boolean(item.vendedor?.trim())) && (
                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <Button disabled={bloqueado} size="sm" variant="outline" className="h-7">
                                Pagar
                              </Button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end" className="glass shadow-pop min-w-44">
                              <DropdownMenuLabel className="text-muted-foreground max-w-64 whitespace-normal text-[11.5px]">
                                Todas as pendentes de {v.vendedor.split(" ")[0]}, inclusive fora do período
                              </DropdownMenuLabel>
                              <DropdownMenuSeparator />
                              {FORMAS.map((f) => (
                                <DropdownMenuItem disabled={bloqueado} key={f} onClick={() => void pagar(v.vendedor, f)}>
                                  {ROTULO_FORMA[f]}
                                </DropdownMenuItem>
                              ))}
                            </DropdownMenuContent>
                          </DropdownMenu>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}
        </section>

        {/* Pendentes */}
        <section className="bg-card shadow-card flex flex-col overflow-hidden rounded-xl xl:col-span-2">
          <header className="flex items-center justify-between px-4 py-3">
            <h2 className="text-[14px] font-semibold tracking-[-0.01em]">Aguardando pagamento</h2>
            <span className="tabular text-muted-foreground text-[12px]">{pendencias.dados ? moedaCurta(totalGlobal) : "—"}</span>
          </header>
          <p className="text-muted-foreground px-4 pb-3 text-xs">Pendências de todos os períodos.</p>
          {pendencias.dados && <EstadoLeitura leitura={pendencias} nome="pendências globais" />}
          {!pendencias.dados ? <EstadoLeitura leitura={pendencias} nome="pendências globais" /> : pendentes.length === 0 && !pendencias.erro && !pendencias.carregando ? (
            <p className="text-muted-foreground border-t px-4 py-8 text-center text-[13px]">Todas as comissões estão pagas.</p>
          ) : (
            <ul className="divide-y border-t">
              {pendentes.map((l) => {
                const auxiliar = l.veiculo_id === null ? null : veiculos.dados?.[l.veiculo_id]
                const veic = auxiliar?.veiculo
                return (
                  <li key={l.id} className="flex items-center gap-3 px-4 py-2.5">
                    {veic && <VeiculoTile marca={veic.marca} cor={veic.cor} size="sm" />}
                    <div className="min-w-0 flex-1 leading-tight">
                      <p className="truncate text-[13px] font-medium">{l.vendedor ?? "Sem vendedor vinculado"}</p>
                      <p className="text-muted-foreground truncate text-[12px]">
                        {veic ? `${veic.marca} ${veic.modelo}` : l.descricao} · vencimento em {dataBR(l.data)}
                      </p>
                      {l.veiculo_id !== null && !veic && <p className="text-muted-foreground text-xs">{auxiliar?.erro ? `Veículo #${l.veiculo_id}: ${auxiliar.erro}` : `Carregando veículo #${l.veiculo_id}…`}</p>}
                    </div>
                    <div className="flex flex-col items-end gap-1">
                      <span className="tabular text-[13px] font-semibold">{moeda(l.valor)}</span>
                      <LancamentoStatusBadge l={l} />
                    </div>
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <Button disabled={bloqueado} size="icon-sm" variant="ghost" aria-label="Pagar comissão" className="text-muted-foreground">
                          <CircleCheck className="size-4" />
                        </Button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end" className="glass shadow-pop">
                        {FORMAS.map((f) => (
                          <DropdownMenuItem disabled={bloqueado} key={f} onClick={() => void quitarUma(l.id, f)}>
                            {ROTULO_FORMA[f]}
                          </DropdownMenuItem>
                        ))}
                      </DropdownMenuContent>
                    </DropdownMenu>
                  </li>
                )
              })}
            </ul>
          )}
        </section>
      </div>
    </div>
  )
}
