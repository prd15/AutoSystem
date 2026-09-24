import { Badge } from "@/components/ui/badge"
import type {
  LancamentoDTO,
} from "@/api"
import { dataCurta } from "@/lib/format"

const calendarioSaoPaulo = new Intl.DateTimeFormat("en-US", {
  timeZone: "America/Sao_Paulo",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
})

export function hojeFinanceiroISO() {
  const partes = calendarioSaoPaulo.formatToParts(new Date())
  const valor = (tipo: Intl.DateTimeFormatPartTypes) =>
    partes.find((parte) => parte.type === tipo)!.value

  return `${valor("year")}-${valor("month")}-${valor("day")}`
}

export function estadoLancamento(l: LancamentoDTO): "pago" | "pendente" | "atrasado" {
  if (l.status === "pago") return "pago"
  return l.data < hojeFinanceiroISO() ? "atrasado" : "pendente"
}

export function LancamentoStatusBadge({ l }: { l: LancamentoDTO }) {
  const e = estadoLancamento(l)
  if (e === "pago") return <Badge variant="success">Pago</Badge>
  if (e === "atrasado")
    return <Badge className="bg-destructive/10 text-destructive">Atrasado · {dataCurta(l.data)}</Badge>
  return <Badge variant="warning">Vence {dataCurta(l.data)}</Badge>
}
