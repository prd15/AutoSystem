import { CircleDollarSign, Car, Receipt, Wallet } from "lucide-react"
import { useCurrentFrame } from "remotion"

import { KpiCard } from "@/components/kpi-card"
import { brl, entrada, num, progresso, subir } from "../anim"
import { ESTOQUE_POR_STATUS, FATURAMENTO_6_MESES, POR_MARCA } from "../dados"

const COR_STATUS = {
  disponivel: "var(--success-solid)",
  reservado: "var(--warning-solid)",
  vendido: "var(--neutral-solid)",
}

export function VisaoGeral() {
  const f = useCurrentFrame()
  const conta = progresso(f, 14, 70)

  const kpis = [
    {
      rotulo: "Veículos em estoque",
      valor: num(11 * conta),
      detalhe: "9 disponíveis · 2 reservados",
      icone: Car,
      tom: "primary" as const,
    },
    {
      rotulo: "Valor em estoque",
      valor: `R$ ${(1.1 * conta).toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })} mi`,
      detalhe: "R$ 99.255 por veículo",
      icone: Wallet,
      tom: "neutral" as const,
    },
    {
      rotulo: "Vendas em outubro",
      valor: num(4 * conta),
      detalhe: "3 no mês anterior",
      icone: Receipt,
      tom: "success" as const,
      tendencia: { valor: 33, rotulo: "vs. mês anterior" },
    },
    {
      rotulo: "Faturamento do mês",
      valor: `R$ ${num(117 * conta)} mil`,
      detalhe: "R$ 109.500 no mês anterior",
      icone: CircleDollarSign,
      tom: "success" as const,
      tendencia: { valor: 7, rotulo: "vs. mês anterior" },
    },
  ]

  return (
    <div className="flex h-full flex-col gap-4 p-5">
      <div style={subir(entrada(f, 0), 12)}>
        <p className="text-muted-foreground text-[13px]">Quinta-feira, 9 de outubro</p>
        <p className="text-[22px] font-semibold tracking-[-0.02em]">Bom dia, Administrador</p>
      </div>

      <div className="grid grid-cols-4 gap-4">
        {kpis.map((k, i) => (
          <div key={k.rotulo} style={subir(entrada(f, 6 + i * 5))}>
            <KpiCard {...k} />
          </div>
        ))}
      </div>

      <div className="grid min-h-0 flex-1 grid-cols-[1fr_360px] gap-4">
        <div className="bg-card shadow-card flex flex-col rounded-xl p-5" style={subir(entrada(f, 24))}>
          <div className="flex items-baseline justify-between">
            <p className="text-[14px] font-semibold">Faturamento nos últimos 6 meses</p>
            <p className="text-muted-foreground tabular text-[12px]">
              17 vendas · {brl(479_400 * conta)}
            </p>
          </div>
          <Grafico p={progresso(f, 30, 95)} />
        </div>

        <div className="bg-card shadow-card flex flex-col gap-4 rounded-xl p-5" style={subir(entrada(f, 30))}>
          <p className="text-[14px] font-semibold">Estoque por status</p>
          <BarraStatus p={progresso(f, 40, 85)} />
          <div className="flex flex-col gap-2.5">
            {ESTOQUE_POR_STATUS.map((s) => (
              <div key={s.status} className="flex items-center gap-2 text-[13px]">
                <span className="size-2 rounded-full" style={{ background: COR_STATUS[s.status] }} />
                <span className="flex-1">{s.rotulo}</span>
                <span className="tabular font-semibold">{s.qtd}</span>
              </div>
            ))}
          </div>
          <div className="border-t pt-3">
            <p className="text-muted-foreground mb-2 text-[12px]">Por marca</p>
            {POR_MARCA.map((m, i) => (
              <div key={m.marca} className="mb-2.5">
                <div className="flex justify-between text-[12.5px]">
                  <span>{m.marca}</span>
                  <span className="text-muted-foreground tabular">
                    {m.qtd} · {brl(m.valor)}
                  </span>
                </div>
                <div className="bg-secondary mt-1 h-1.5 overflow-hidden rounded-full">
                  <div
                    className="bg-primary/80 h-full rounded-full"
                    style={{ width: `${(m.valor / 280_000) * 100 * progresso(f, 46 + i * 5, 90 + i * 5)}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  )
}

function BarraStatus({ p }: { p: number }) {
  const total = ESTOQUE_POR_STATUS.reduce((s, x) => s + x.qtd, 0)
  return (
    <div className="bg-secondary flex h-2.5 overflow-hidden rounded-full">
      {ESTOQUE_POR_STATUS.map((s) => (
        <div
          key={s.status}
          style={{ width: `${(s.qtd / total) * 100 * p}%`, background: COR_STATUS[s.status] }}
        />
      ))}
    </div>
  )
}

/** Gráfico de área em SVG: a linha é desenhada conforme `p` vai de 0 a 1. */
function Grafico({ p }: { p: number }) {
  const L = 830
  const A = 560
  const max = 120_000
  const pontos = FATURAMENTO_6_MESES.map((d, i) => ({
    x: 40 + (i * (L - 60)) / (FATURAMENTO_6_MESES.length - 1),
    y: 14 + (1 - d.valor / max) * (A - 44),
    ...d,
  }))
  // Curva suave (Catmull-Rom → Bézier), como a do Recharts no app.
  let d = `M ${pontos[0]!.x} ${pontos[0]!.y}`
  for (let i = 0; i < pontos.length - 1; i++) {
    const p0 = pontos[i - 1] ?? pontos[i]!
    const p1 = pontos[i]!
    const p2 = pontos[i + 1]!
    const p3 = pontos[i + 2] ?? p2
    d += ` C ${p1.x + (p2.x - p0.x) / 6} ${p1.y + (p2.y - p0.y) / 6}, ${p2.x - (p3.x - p1.x) / 6} ${p2.y - (p3.y - p1.y) / 6}, ${p2.x} ${p2.y}`
  }
  const base = A - 30
  const area = `${d} L ${pontos.at(-1)!.x} ${base} L ${pontos[0]!.x} ${base} Z`
  const corte = 40 + p * (L - 60)

  return (
    <svg viewBox={`0 0 ${L} ${A}`} className="mt-3 w-full flex-1">
      <defs>
        <linearGradient id="area" x1="0" x2="0" y1="0" y2="1">
          <stop offset="0%" stopColor="var(--chart-1)" stopOpacity={0.22} />
          <stop offset="100%" stopColor="var(--chart-1)" stopOpacity={0} />
        </linearGradient>
        <clipPath id="revela">
          <rect x={0} y={0} width={corte + 4} height={A} />
        </clipPath>
      </defs>
      {[0, 30, 60, 90, 120].map((v) => {
        const y = 14 + (1 - v / 120) * (A - 44)
        return (
          <g key={v}>
            <line x1={40} x2={L - 20} y1={y} y2={y} stroke="var(--border)" />
            <text x={0} y={y + 4} fontSize={11} fill="var(--muted-foreground)">
              {v === 0 ? "0" : `${v} mil`}
            </text>
          </g>
        )
      })}
      <g clipPath="url(#revela)">
        <path d={area} fill="url(#area)" />
        <path d={d} fill="none" stroke="var(--chart-1)" strokeWidth={2.5} />
      </g>
      {pontos.map((pt) => (
        <g key={pt.mes}>
          {pt.x <= corte + 1 && (
            <circle cx={pt.x} cy={pt.y} r={4} fill="var(--card)" stroke="var(--chart-1)" strokeWidth={2} />
          )}
          <text x={pt.x} y={A - 8} fontSize={12} textAnchor="middle" fill="var(--muted-foreground)">
            {pt.mes}
          </text>
        </g>
      ))}
    </svg>
  )
}
