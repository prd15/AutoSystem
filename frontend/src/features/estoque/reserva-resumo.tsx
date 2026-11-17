import { CalendarClock } from "lucide-react"

import type { ReservaDTO } from "@/api"
import { dataBR, moeda } from "@/lib/format"
import { cn } from "@/lib/utils"

import { reservaPertoDeVencer, textoVencimento } from "./reserva-helpers"

/**
 * Cliente, vendedor, sinal e vencimento de uma reserva ativa. Sem `reserva`,
 * o veículo está reservado mas a API não devolveu os dados para este perfil:
 * para o vendedor, a reserva é de outro vendedor.
 */
export function ReservaResumo({
  reserva,
  reservaDeOutroVendedor,
  compacto = false,
  className,
}: {
  reserva: ReservaDTO | undefined
  reservaDeOutroVendedor: boolean
  compacto?: boolean
  className?: string
}) {
  if (!reserva) {
    return (
      <p className={cn("text-muted-foreground text-[12px] leading-snug", className)}>
        {reservaDeOutroVendedor ? "Reservado por outro vendedor." : "Não foi possível carregar os dados da reserva."}
      </p>
    )
  }

  const perto = reservaPertoDeVencer(reserva)

  if (compacto) {
    return (
      <div className={cn("space-y-0.5 text-[12px] leading-snug", className)}>
        <p className="truncate">
          <span className="text-muted-foreground">Cliente </span>
          <span className="font-medium">{reserva.cliente.nome}</span>
        </p>
        <p className="text-muted-foreground truncate">
          {reserva.vendedor} · sinal <span className="tabular text-foreground">{moeda(reserva.valor_sinal)}</span>
        </p>
        <p className={cn("flex items-center gap-1", perto ? "text-warning-foreground font-medium" : "text-muted-foreground")}>
          <CalendarClock className="size-3" aria-hidden />
          {textoVencimento(reserva.dias_restantes)} ({dataBR(reserva.valida_ate)})
        </p>
      </div>
    )
  }

  return (
    <dl className={cn("grid grid-cols-2 gap-x-4 gap-y-3 text-[13px]", className)}>
      <div className="col-span-2">
        <dt className="text-muted-foreground text-[12px]">Cliente</dt>
        <dd className="font-medium">{reserva.cliente.nome}</dd>
      </div>
      <div>
        <dt className="text-muted-foreground text-[12px]">Vendedor</dt>
        <dd>{reserva.vendedor}</dd>
      </div>
      <div>
        <dt className="text-muted-foreground text-[12px]">Sinal</dt>
        <dd className="tabular">{moeda(reserva.valor_sinal)}</dd>
      </div>
      <div className="col-span-2">
        <dt className="text-muted-foreground text-[12px]">Validade</dt>
        <dd className={cn("flex items-center gap-1.5", perto && "text-warning-foreground font-medium")}>
          <CalendarClock className="size-3.5" aria-hidden />
          Até {dataBR(reserva.valida_ate)}, {textoVencimento(reserva.dias_restantes)}
        </dd>
      </div>
    </dl>
  )
}
