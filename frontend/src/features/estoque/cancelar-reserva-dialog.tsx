import { useState } from "react"
import { toast } from "sonner"

import { ApiError, reservasApi, type ReservaDTO } from "@/api"
import { Field } from "@/components/field"
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog"
import { Textarea } from "@/components/ui/textarea"
import { dataBR, moeda } from "@/lib/format"

/** Limite do POST /api/reservas/{id}/cancelar (docs/contrato-de-api.md). */
export const LIMITE_MOTIVO = 200

export function CancelarReservaDialog({
  reserva,
  onOpenChange,
  onCancelada,
}: {
  reserva: ReservaDTO | null
  onOpenChange: (aberto: boolean) => void
  onCancelada: () => void
}) {
  return (
    <AlertDialog open={reserva !== null} onOpenChange={onOpenChange}>
      {reserva && <Confirmacao key={reserva.id} reserva={reserva} onOpenChange={onOpenChange} onCancelada={onCancelada} />}
    </AlertDialog>
  )
}

function Confirmacao({ reserva, onOpenChange, onCancelada }: { reserva: ReservaDTO; onOpenChange: (aberto: boolean) => void; onCancelada: () => void }) {
  const [motivo, setMotivo] = useState("")
  const [erro, setErro] = useState<string | null>(null)
  const [cancelando, setCancelando] = useState(false)

  async function confirmar() {
    if (cancelando) return
    setCancelando(true)
    try {
      await reservasApi.cancelar(reserva.id, motivo.trim() || undefined)
      toast.success("Reserva cancelada", { description: `${reserva.veiculo.marca} ${reserva.veiculo.modelo} voltou para disponível.` })
      onCancelada()
      onOpenChange(false)
    } catch (e) {
      const mensagem = e instanceof Error ? e.message : "Não foi possível cancelar a reserva."
      toast.error("Não foi possível cancelar a reserva", { description: mensagem })
      if (e instanceof ApiError && e.campos.motivo) {
        setErro(e.campos.motivo)
        document.getElementById("cancelar-reserva-motivo")?.focus()
      } else if (e instanceof ApiError && (e.status === 404 || e.status === 409)) {
        // Reserva já encerrada (venda, expiração ou outro cancelamento): mostra a situação atual.
        onCancelada()
        onOpenChange(false)
      }
    } finally {
      setCancelando(false)
    }
  }

  return (
    <AlertDialogContent onEscapeKeyDown={(e) => { if (cancelando) e.preventDefault() }}>
      <AlertDialogHeader>
        <AlertDialogTitle>Cancelar reserva?</AlertDialogTitle>
        <AlertDialogDescription>
          {reserva.veiculo.marca} {reserva.veiculo.modelo} volta para disponível. A reserva de {reserva.cliente.nome}, com sinal de {moeda(reserva.valor_sinal)} e validade até {dataBR(reserva.valida_ate)}, fica registrada como cancelada.
        </AlertDialogDescription>
      </AlertDialogHeader>

      <Field
        id="cancelar-reserva-motivo"
        label="Motivo"
        opcional
        erro={erro}
        dica={`${motivo.length}/${LIMITE_MOTIVO} caracteres`}
      >
        {(p) => (
          <Textarea
            {...p}
            value={motivo}
            disabled={cancelando}
            maxLength={LIMITE_MOTIVO}
            placeholder="Ex.: cliente desistiu da compra"
            onChange={(e) => { setMotivo(e.target.value); setErro(null) }}
          />
        )}
      </Field>

      <AlertDialogFooter>
        <AlertDialogCancel disabled={cancelando}>Voltar</AlertDialogCancel>
        <AlertDialogAction
          onClick={(evento) => { evento.preventDefault(); void confirmar() }}
          disabled={cancelando}
          className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
        >
          {cancelando ? "Cancelando..." : "Cancelar reserva"}
        </AlertDialogAction>
      </AlertDialogFooter>
    </AlertDialogContent>
  )
}
