import { CircleCheck, Search } from "lucide-react"
import { interpolate, useCurrentFrame } from "remotion"

import { StatusBadge } from "@/components/status-badge"
import { CorSwatch, VeiculoTile } from "@/components/veiculo-tile"
import { brl, entrada, num, subir } from "../anim"
import { VEICULO_VENDIDO, VEICULOS } from "../dados"

/** Quadro (relativo à cena) em que a venda é registrada. */
export const QUADRO_VENDA = 78

export function Estoque() {
  const f = useCurrentFrame()
  const destaque = interpolate(f, [QUADRO_VENDA - 18, QUADRO_VENDA - 6, QUADRO_VENDA + 40, QUADRO_VENDA + 60], [0, 1, 1, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  })
  const aviso = entrada(f, QUADRO_VENDA + 2)

  return (
    <div className="flex h-full flex-col gap-4 p-5">
      <div className="flex items-end justify-between" style={subir(entrada(f, 0), 12)}>
        <div>
          <p className="text-[22px] font-semibold tracking-[-0.02em]">Estoque</p>
          <p className="text-muted-foreground text-[13px]">11 veículos · R$ 1,1 mi em estoque</p>
        </div>
      </div>

      <div className="flex items-center gap-3" style={subir(entrada(f, 4), 12)}>
        <div className="bg-card shadow-card text-muted-foreground flex h-9 w-72 items-center gap-2 rounded-lg px-3 text-[13px]">
          <Search className="size-3.5" />
          Buscar por marca, modelo ou placa
        </div>
        <div className="bg-secondary flex rounded-lg p-0.5 text-[12.5px] font-medium">
          {["Todos", "Disponível", "Reservado", "Vendido"].map((s, i) => (
            <span key={s} className={i === 0 ? "bg-card shadow-card rounded-md px-3 py-1" : "text-muted-foreground px-3 py-1"}>
              {s}
            </span>
          ))}
        </div>
      </div>

      <div className="bg-card shadow-card overflow-hidden rounded-xl" style={subir(entrada(f, 8))}>
        <div className="text-muted-foreground grid grid-cols-[2.2fr_0.7fr_1fr_1fr_1.1fr_1.1fr] border-b px-5 py-3 text-[12px] font-medium">
          <span>Veículo</span>
          <span>Ano</span>
          <span>Km</span>
          <span>Placa</span>
          <span className="text-right">Preço</span>
          <span className="text-right">Status</span>
        </div>
        {VEICULOS.map((v, i) => {
          const p = entrada(f, 12 + i * 4)
          const vendido = i === VEICULO_VENDIDO && f >= QUADRO_VENDA
          return (
            <div
              key={v.placa}
              className="relative grid grid-cols-[2.2fr_0.7fr_1fr_1fr_1.1fr_1.1fr] items-center border-b px-5 py-3 text-[13.5px] last:border-b-0"
              style={subir(p, 16)}
            >
              {i === VEICULO_VENDIDO && (
                <div className="bg-primary/8 absolute inset-0" style={{ opacity: destaque }} />
              )}
              <div className="relative flex items-center gap-3">
                <VeiculoTile marca={v.marca} cor={v.cor} />
                <div>
                  <p className="font-medium">
                    {v.marca} {v.modelo}
                  </p>
                  <p className="text-muted-foreground flex items-center gap-1.5 text-[12px]">
                    <CorSwatch cor={v.cor} /> {v.cor}
                  </p>
                </div>
              </div>
              <span className="tabular relative">{v.ano}</span>
              <span className="tabular relative">{num(v.km)} km</span>
              <span className="tabular text-muted-foreground relative">{v.placa}</span>
              <span className="tabular relative text-right font-medium">{brl(v.preco)}</span>
              <span className="relative flex justify-end">
                <StatusBadge
                  status={vendido ? "vendido" : v.status}
                  className={vendido ? "scale-110" : undefined}
                />
              </span>
            </div>
          )
        })}
      </div>

      <div
        className="glass shadow-pop absolute right-5 bottom-5 flex items-center gap-3 rounded-xl px-4 py-3"
        style={{ opacity: aviso, transform: `translateY(${(1 - aviso) * 30}px) scale(${0.96 + aviso * 0.04})` }}
      >
        <CircleCheck className="text-success-solid size-5" />
        <div>
          <p className="text-[13.5px] font-medium">Venda registrada</p>
          <p className="text-muted-foreground text-[12px]">Toyota Corolla XEi · {brl(118_500)} · Patrícia Gomes</p>
        </div>
      </div>
    </div>
  )
}
