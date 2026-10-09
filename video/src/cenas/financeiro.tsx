import { ArrowDownLeft, ArrowUpRight, BadgePercent, PiggyBank } from "lucide-react"
import { useCurrentFrame } from "remotion"

import { KpiCard } from "@/components/kpi-card"
import { cn } from "@/lib/utils"
import { brl, entrada, progresso, subir } from "../anim"
import { FLUXO_CAIXA, LANCAMENTOS } from "../dados"

export function Financeiro() {
  const f = useCurrentFrame()
  const conta = progresso(f, 10, 60)

  const kpis = [
    { rotulo: "Entradas no mês", valor: brl(146_000 * conta), detalhe: "6 lançamentos", icone: ArrowDownLeft, tom: "success" as const, tendencia: { valor: 11, rotulo: "" } },
    { rotulo: "Saídas no mês", valor: brl(79_000 * conta), detalhe: "Despesas e comissões", icone: ArrowUpRight, tom: "warning" as const },
    { rotulo: "Saldo", valor: brl(67_000 * conta), detalhe: "Entradas menos saídas", icone: PiggyBank, tom: "primary" as const },
    { rotulo: "Comissões a pagar", valor: brl(8_430 * conta), detalhe: "3 vendedores", icone: BadgePercent, tom: "neutral" as const, chip: { texto: "Pendente", tom: "warning" as const } },
  ]

  return (
    <div className="flex h-full flex-col gap-4 p-5">
      <div style={subir(entrada(f, 0), 12)}>
        <p className="text-[22px] font-semibold tracking-[-0.02em]">Gestão Financeira</p>
        <p className="text-muted-foreground text-[13px]">Fluxo de caixa, comissões e financiamentos de outubro</p>
      </div>

      <div className="grid grid-cols-4 gap-4">
        {kpis.map((k, i) => (
          <div key={k.rotulo} style={subir(entrada(f, 4 + i * 4))}>
            <KpiCard {...k} />
          </div>
        ))}
      </div>

      <div className="grid min-h-0 flex-1 grid-cols-[1fr_440px] gap-4">
        <div className="bg-card shadow-card flex flex-col rounded-xl p-5" style={subir(entrada(f, 18))}>
          <div className="flex items-center justify-between">
            <p className="text-[14px] font-semibold">Fluxo de caixa</p>
            <div className="text-muted-foreground flex gap-4 text-[12px]">
              <span className="flex items-center gap-1.5">
                <span className="size-2 rounded-full" style={{ background: "var(--chart-1)" }} /> Entradas
              </span>
              <span className="flex items-center gap-1.5">
                <span className="size-2 rounded-full" style={{ background: "var(--chart-3)" }} /> Saídas
              </span>
            </div>
          </div>
          <div className="mt-4 flex flex-1 items-end gap-6 px-2">
            {FLUXO_CAIXA.map((m, i) => {
              const p = progresso(f, 14 + i * 3, 50 + i * 3)
              return (
                <div key={m.mes} className="flex h-full flex-1 flex-col items-center justify-end gap-2">
                  <div className="flex h-full w-full items-end justify-center gap-1.5">
                    <div className="w-1/3 rounded-t-md" style={{ height: `${(m.entradas / 150_000) * 100 * p}%`, background: "var(--chart-1)" }} />
                    <div className="w-1/3 rounded-t-md" style={{ height: `${(m.saidas / 150_000) * 100 * p}%`, background: "var(--chart-3)" }} />
                  </div>
                  <span className="text-muted-foreground text-[12px]">{m.mes}</span>
                </div>
              )
            })}
          </div>
        </div>

        <div className="bg-card shadow-card flex flex-col rounded-xl" style={subir(entrada(f, 24))}>
          <p className="border-b px-5 py-4 text-[14px] font-semibold">Últimos lançamentos</p>
          {LANCAMENTOS.map((l, i) => (
            <div key={l.descricao} className="flex items-center gap-3 border-b px-5 py-3.5 last:border-b-0" style={subir(entrada(f, 26 + i * 4), 14)}>
              <div
                className={cn(
                  "flex size-8 items-center justify-center rounded-lg",
                  l.tipo === "entrada" ? "bg-success text-success-foreground" : "bg-warning text-warning-foreground"
                )}
              >
                {l.tipo === "entrada" ? <ArrowDownLeft className="size-4" /> : <ArrowUpRight className="size-4" />}
              </div>
              <div className="min-w-0 flex-1">
                <p className="truncate text-[13.5px] font-medium">{l.descricao}</p>
                <p className="text-muted-foreground text-[12px]">{l.categoria}</p>
              </div>
              <span className={cn("tabular text-[13.5px] font-medium", l.tipo === "entrada" ? "text-success-foreground" : "")}>
                {l.valor > 0 ? "+ " : "− "}
                {brl(Math.abs(l.valor))}
              </span>
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}
