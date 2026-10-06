import { AlertTriangle, ArrowRight, BadgePercent, Car, CircleDollarSign, Clock, Receipt, Tag, Wallet } from "lucide-react"
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts"

import { useApp } from "@/app-context"
import { useAuth } from "@/auth-context"
import { KpiCard } from "@/components/kpi-card"
import { StatusDot } from "@/components/status-badge"
import { Button } from "@/components/ui/button"
import { VeiculoTile } from "@/components/veiculo-tile"
import { ORDEM_STATUS, ROTULO_STATUS } from "@/lib/opcoes"
import { dataCurta, moeda, moedaCompacta, moedaCurta } from "@/lib/format"
import { cn } from "@/lib/utils"
import { useVisaoGeral } from "./use-visao-geral"
import { alertasDeEstoque } from "./visao-geral-helpers"

function variacao(atual: number, anterior: number) {
  if (anterior === 0) return atual === 0 ? 0 : 100
  return Math.round(((atual - anterior) / anterior) * 100)
}

function Painel({
  titulo,
  acao,
  children,
  className,
}: {
  titulo: string
  acao?: React.ReactNode
  children: React.ReactNode
  className?: string
}) {
  return (
    <section className={cn("bg-card shadow-card flex flex-col rounded-xl", className)}>
      <header className="flex items-center justify-between gap-2 px-4 pt-3.5 pb-2">
        <h2 className="text-[14px] font-semibold tracking-[-0.01em]">{titulo}</h2>
        {acao}
      </header>
      {children}
    </section>
  )
}

type PontoTooltip = { active?: boolean; payload?: Array<{ payload: { rotulo: string; faturamento: number; vendas: number } }> }

function TooltipGrafico({ active, payload }: PontoTooltip) {
  if (!active || !payload?.length) return null
  const p = payload[0]!.payload
  return (
    <div className="glass shadow-pop rounded-lg px-3 py-2 text-[12.5px]">
      <p className="text-muted-foreground capitalize">{p.rotulo}</p>
      <p className="tabular font-semibold">{moeda(p.faturamento)}</p>
      <p className="text-muted-foreground tabular">
        {p.vendas} {p.vendas === 1 ? "venda" : "vendas"}
      </p>
    </div>
  )
}

export function VisaoGeralPage() {
  const leitura = useVisaoGeral()
  const { usuario } = useAuth()
  const { navegar, setNovoVeiculo, setVenda, setVendaVeiculoId } = useApp()

  const primeiroNome = usuario?.nome.trim().split(/\s+/)[0] || "Usuário"
  const podeGerenciarEstoque =
    usuario?.perfil === "admin" || usuario?.perfil === "gerente"
  const vendedor = usuario?.perfil === "vendedor"

  const cabecalho = (
    <div className="flex flex-wrap items-end justify-between gap-3 px-0.5">
      <div>
        <p className="text-muted-foreground text-[13px] first-letter:uppercase">
          {new Date().toLocaleDateString("pt-BR", { weekday: "long", day: "numeric", month: "long" })}
        </p>
        <h2 className="text-[22px] font-semibold tracking-[-0.02em]">Bom dia, {primeiroNome}</h2>
      </div>
      <div className="flex gap-2">
        <Button
          variant="outline"
          size="sm"
          className="bg-card"
          onClick={() => {
            setVendaVeiculoId(null)
            setVenda(true)
          }}
        >
          <Receipt className="size-4" />
          Registrar venda
        </Button>
        {podeGerenciarEstoque && (
          <Button
            size="sm"
            onClick={() => {
              navegar("estoque")
              setNovoVeiculo(true)
            }}
          >
            <Car className="size-4" />
            Cadastrar veículo
          </Button>
        )}
      </div>
    </div>
  )

  if (leitura.erro) {
    return (
      <div className="space-y-4">
        {cabecalho}
        <section role="alert" className="bg-card shadow-card rounded-xl p-6 text-center">
          <h2 className="font-semibold">Não foi possível carregar a visão geral</h2>
          <p className="text-muted-foreground mt-2 text-sm">{leitura.erro}</p>
          <Button className="mt-4" onClick={leitura.recarregar}>Tentar novamente</Button>
        </section>
      </div>
    )
  }
  if (leitura.carregando || !leitura.dados) {
    return (
      <div role="status" aria-label="Carregando visão geral" aria-busy="true" className="space-y-4">
        <span className="sr-only">Carregando visão geral...</span>
        {cabecalho}
        <div aria-hidden="true" className={cn("grid gap-3 sm:grid-cols-2", vendedor ? "xl:grid-cols-5" : "xl:grid-cols-4")}>
          {Array.from({ length: vendedor ? 5 : 4 }, (_, i) => (
            <div key={i} className="bg-card shadow-card h-28 animate-pulse rounded-xl p-4">
              <div className="bg-secondary h-3 w-28 rounded" />
              <div className="bg-secondary mt-4 h-7 w-20 rounded" />
            </div>
          ))}
        </div>
        <div aria-hidden="true" className="grid gap-3 xl:grid-cols-3">
          <div className="bg-card shadow-card h-[300px] animate-pulse rounded-xl xl:col-span-2" />
          <div className="bg-card shadow-card h-[300px] animate-pulse rounded-xl" />
        </div>
        <div aria-hidden="true" className="grid gap-3 xl:grid-cols-2">
          <div className="bg-card shadow-card h-56 animate-pulse rounded-xl" />
          <div className="bg-card shadow-card h-56 animate-pulse rounded-xl" />
        </div>
      </div>
    )
  }

  const { indicadores: ind, meses, marcas: porMarca, veiculos: listaVeiculos, vendas } = leitura.dados
  const taxaComissaoVendedor = usuario?.funcionario?.cargo === "vendedor"
    ? usuario.funcionario.comissao
    : null
  const comissaoMesAtual = taxaComissaoVendedor === null ? null : ind.faturamento_mes * (taxaComissaoVendedor / 100)
  const comissaoMesAnterior = taxaComissaoVendedor === null ? null : ind.faturamento_mes_anterior * (taxaComissaoVendedor / 100)
  const ultimas = vendas.slice(0, 5)
  const veiculos = listaVeiculos.itens
  const atencao = alertasDeEstoque(veiculos)
  const maxMarca = Math.max(...porMarca.map((m) => m.valor), 1)
  const contagemStatus = ORDEM_STATUS.map((s) => ({ s, n: listaVeiculos.resumo.por_status[s] }))
  const totalVeic = listaVeiculos.total || 1

  const mesAtual = new Date().toLocaleDateString("pt-BR", { month: "long" })

  return (
    <div className="space-y-4">
      {cabecalho}

      {/* Indicadores conforme o perfil */}
      <div className={cn("grid gap-3 sm:grid-cols-2", vendedor ? "xl:grid-cols-5" : "xl:grid-cols-4")}>
        <KpiCard
          rotulo="Veículos em estoque"
          valor={ind.veiculos_em_estoque}
          icone={Car}
          tom="primary"
          detalhe={`${ind.disponiveis} disponíveis · ${ind.reservados} reservados`}
        />

        {vendedor ? (
          <KpiCard
            rotulo={`Minhas vendas em ${mesAtual}`}
            valor={ind.vendas_no_mes}
            icone={Receipt}
            tom="success"
            tendencia={{
              valor: variacao(ind.vendas_no_mes, ind.vendas_mes_anterior),
              rotulo: "vs. mês anterior",
            }}
            detalhe={`${ind.vendas_mes_anterior} no mês anterior`}
          />
        ) : (
          <KpiCard
            rotulo="Valor em estoque"
            valor={moedaCompacta(ind.valor_estoque)}
            icone={Wallet}
            tom="neutral"
            detalhe={`${moedaCurta(
              ind.veiculos_em_estoque ? ind.valor_estoque / ind.veiculos_em_estoque : 0
            )} por veículo`}
          />
        )}

        {vendedor ? (
          <KpiCard
            rotulo="Meu faturamento no mês"
            valor={moedaCompacta(ind.faturamento_mes)}
            icone={CircleDollarSign}
            tom="success"
            tendencia={{
              valor: variacao(ind.faturamento_mes, ind.faturamento_mes_anterior),
              rotulo: "vs. mês anterior",
            }}
            detalhe={`${moedaCurta(ind.faturamento_mes_anterior)} no mês anterior`}
          />
        ) : (
          <KpiCard
            rotulo={`Vendas em ${mesAtual}`}
            valor={ind.vendas_no_mes}
            icone={Receipt}
            tom="success"
            tendencia={{
              valor: variacao(ind.vendas_no_mes, ind.vendas_mes_anterior),
              rotulo: "vs. mês anterior",
            }}
            detalhe={`${ind.vendas_mes_anterior} no mês anterior`}
          />
        )}

        {vendedor ? (
          <KpiCard
            rotulo="Meu ticket médio"
            valor={
              ind.vendas_no_mes
                ? moedaCompacta(ind.faturamento_mes / ind.vendas_no_mes)
                : "—"
            }
            icone={Wallet}
            tom="neutral"
            detalhe="Valor médio das minhas vendas"
          />
        ) : (
          <KpiCard
            rotulo="Faturamento do mês"
            valor={moedaCompacta(ind.faturamento_mes)}
            icone={CircleDollarSign}
            tom="success"
            tendencia={{
              valor: variacao(ind.faturamento_mes, ind.faturamento_mes_anterior),
              rotulo: "vs. mês anterior",
            }}
            detalhe={`${moedaCurta(ind.faturamento_mes_anterior)} no mês anterior`}
          />
        )}

        {vendedor && (
          <KpiCard
            rotulo="Minha comissão no mês"
            valor={comissaoMesAtual === null ? "—" : moedaCompacta(comissaoMesAtual)}
            icone={BadgePercent}
            tom="warning"
            tendencia={comissaoMesAtual !== null && comissaoMesAnterior !== null ? {
              valor: variacao(comissaoMesAtual, comissaoMesAnterior),
              rotulo: "vs. mês anterior",
            } : undefined}
            detalhe={
              taxaComissaoVendedor !== null
                ? `Taxa cadastrada de ${taxaComissaoVendedor.toLocaleString("pt-BR", {
                    minimumFractionDigits: 1,
                    maximumFractionDigits: 2,
                  })}%`
                : "Comissão não configurada"
            }
          />
        )}
      </div>

      <div className="grid gap-3 xl:grid-cols-3">
        {/* Gráfico de faturamento */}
        <Painel
          titulo={vendedor ? "Meu faturamento nos últimos 6 meses" : "Faturamento nos últimos 6 meses"}
          className="xl:col-span-2"
          acao={
            <span className="text-muted-foreground tabular text-[12px]">
              {meses.reduce((s, m) => s + m.vendas, 0)} vendas · {moedaCurta(meses.reduce((s, m) => s + m.faturamento, 0))}
            </span>
          }
        >
          {(meses.length === 0 || meses.every((m) => m.vendas === 0 && m.faturamento === 0)) && (
            <p className="text-muted-foreground px-4 text-[13px]">Nenhuma venda nos últimos 6 meses.</p>
          )}
          <div className="h-[240px] px-2 pb-2">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={meses} margin={{ top: 12, right: 12, bottom: 0, left: 0 }}>
                <defs>
                  <linearGradient id="fat" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="var(--chart-1)" stopOpacity={0.32} />
                    <stop offset="100%" stopColor="var(--chart-1)" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid vertical={false} stroke="var(--border)" strokeDasharray="0" />
                <XAxis
                  dataKey="rotulo"
                  axisLine={false}
                  tickLine={false}
                  tick={{ fill: "var(--muted-foreground)", fontSize: 12 }}
                  dy={6}
                />
                <YAxis
                  axisLine={false}
                  tickLine={false}
                  width={56}
                  tick={{ fill: "var(--muted-foreground)", fontSize: 11 }}
                  tickFormatter={(v: number) => (v === 0 ? "0" : moedaCompacta(v).replace("R$ ", ""))}
                />
                <Tooltip content={<TooltipGrafico />} cursor={{ stroke: "var(--border)" }} />
                <Area
                  type="monotone"
                  dataKey="faturamento"
                  stroke="var(--chart-1)"
                  strokeWidth={2}
                  fill="url(#fat)"
                  dot={{ r: 3, fill: "var(--card)", stroke: "var(--chart-1)", strokeWidth: 2 }}
                  activeDot={{ r: 5, fill: "var(--chart-1)", stroke: "var(--card)", strokeWidth: 2 }}
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Painel>

        {/* Estoque por status */}
        <Painel
          titulo="Estoque por status"
          acao={
            <Button variant="ghost" size="xs" className="text-muted-foreground -mr-1.5" onClick={() => navegar("estoque")}>
              Ver estoque
              <ArrowRight className="size-3" />
            </Button>
          }
        >
          <div className="flex flex-1 flex-col gap-4 px-4 pb-4">
            <div className="flex h-2.5 w-full overflow-hidden rounded-full">
              {contagemStatus.map(({ s, n }) => (
                <span
                  key={s}
                  className={cn(
                    "h-full",
                    s === "disponivel" && "bg-success-solid",
                    s === "reservado" && "bg-warning-solid",
                    s === "vendido" && "bg-neutral-solid"
                  )}
                  style={{ width: `${(n / totalVeic) * 100}%` }}
                />
              ))}
            </div>
            <ul className="space-y-2.5">
              {contagemStatus.map(({ s, n }) => (
                <li key={s} className="flex items-center gap-2.5 text-[13px]">
                  <StatusDot status={s} />
                  <span className="flex-1">{ROTULO_STATUS[s]}</span>
                  <span className="tabular text-muted-foreground text-[12px]">{Math.round((n / totalVeic) * 100)}%</span>
                  <span className="tabular w-6 text-right font-semibold">{n}</span>
                </li>
              ))}
            </ul>
            <div className="mt-auto border-t pt-3">
              <p className="text-muted-foreground text-[12px]">Por marca</p>
              <ul className="mt-2 space-y-2">
                {porMarca.length === 0 && (
                  <li className="text-muted-foreground py-2 text-[13px]">Nenhuma marca em estoque.</li>
                )}
                {porMarca.slice(0, 5).map((m) => (
                  <li key={m.marca} className="text-[12.5px]">
                    <div className="flex items-baseline justify-between">
                      <span>{m.marca}</span>
                      <span className="tabular text-muted-foreground">
                        {vendedor ? `${m.quantidade} veículos` : `${m.quantidade} · ${moedaCurta(m.valor)}`}
                      </span>
                    </div>
                    <div className="bg-secondary mt-1 h-1.5 overflow-hidden rounded-full">
                      <div
                        className="bg-primary/70 h-full rounded-full"
                        style={{
                          width: `${vendedor
                            ? (m.quantidade /
                                Math.max(...porMarca.map((item) => item.quantidade), 1)) *
                              100
                            : (m.valor / maxMarca) * 100}%`,
                        }}
                      />
                    </div>
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </Painel>
      </div>

      <div className="grid gap-3 xl:grid-cols-2">
        {/* Últimas vendas */}
        <Painel
          titulo={vendedor ? "Minhas últimas vendas" : "Últimas vendas"}
          acao={
            <Button variant="ghost" size="xs" className="text-muted-foreground -mr-1.5" onClick={() => navegar("vendas")}>
              Ver histórico
              <ArrowRight className="size-3" />
            </Button>
          }
        >
          <ul className="divide-y">
            {ultimas.length === 0 && (
              <li className="text-muted-foreground px-4 py-8 text-center text-[13px]">Nenhuma venda registrada.</li>
            )}
            {ultimas.map((v) => {
              const veic = v.veiculo
              const cor = veiculos.find((item) => item.id === veic.id)?.cor ?? ""
              const cli = v.cliente
              return (
                <li key={v.id} className="flex items-center gap-3 px-4 py-2.5">
                  {veic && <VeiculoTile marca={veic.marca} cor={cor} size="sm" />}
                  <div className="min-w-0 flex-1 leading-tight">
                    <p className="truncate text-[13px] font-medium">
                      {veic ? `${veic.marca} ${veic.modelo}` : "Veículo removido"}
                    </p>
                    <p className="text-muted-foreground truncate text-[12px]">
                      {cli?.nome ?? "—"} · {v.vendedor}
                    </p>
                  </div>
                  <div className="text-right leading-tight">
                    <p className="tabular text-[13px] font-semibold">{moedaCurta(v.valor_venda)}</p>
                    <p className="text-muted-foreground tabular text-[11.5px]">{dataCurta(v.data_venda)}</p>
                  </div>
                </li>
              )
            })}
          </ul>
        </Painel>

        {/* Atenção */}
        <Painel
          titulo="Precisa de atenção"
          acao={
            atencao.length > 0 && (
              <span className="bg-warning text-warning-foreground tabular rounded-full px-2 py-px text-[11.5px] font-medium">
                {atencao.length}
              </span>
            )
          }
        >
          {atencao.length === 0 ? (
            <p className="text-muted-foreground px-4 py-8 text-center text-[13px]">Tudo em dia no estoque.</p>
          ) : (
            <ul className="divide-y">
              {atencao.map(({ v, tipo, texto }) => (
                <li key={`${tipo}-${v.id}`} className="flex items-center gap-3 px-4 py-2.5">
                  <span
                    className={cn(
                      "flex size-8 shrink-0 items-center justify-center rounded-[8px]",
                      tipo === "reserva" && "bg-warning text-warning-foreground",
                      tipo === "parado" && "bg-warning text-warning-foreground",
                      tipo === "placa" && "bg-info text-info-foreground"
                    )}
                  >
                    {tipo === "reserva" ? <Clock className="size-4" /> : tipo === "parado" ? <AlertTriangle className="size-4" /> : <Tag className="size-4" />}
                  </span>
                  <div className="min-w-0 flex-1 leading-tight">
                    <p className="truncate text-[13px] font-medium">
                      {v.marca} {v.modelo}
                    </p>
                    <p className="text-muted-foreground truncate text-[12px]">{texto}</p>
                  </div>
                  {!vendedor && (
                    <span className="tabular text-muted-foreground text-[12.5px]">
                      {moedaCurta(v.preco)}
                    </span>
                  )}
                </li>
              ))}
            </ul>
          )}
        </Painel>
      </div>
    </div>
  )
}
