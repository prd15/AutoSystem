import { useEffect, useState } from "react"
import { Lock, Trash2 } from "lucide-react"
import { toast } from "sonner"

import { ApiError, veiculosApi, type VeiculoDTO } from "@/api"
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
import { dataBR, moeda } from "@/lib/format"

type VendaBloqueio = {
  id?: number
  data_venda?: string
  valor_venda?: number
  cliente?: string
}

function obterVendaBloqueio(dados: unknown): VendaBloqueio | null {
  if (!dados || typeof dados !== "object") {
    return null
  }

  const conteudo = dados as Record<string, unknown>
  const venda = conteudo.venda

  if (!venda || typeof venda !== "object") {
    return null
  }

  return venda as VendaBloqueio
}

export function ExcluirDialog({
  veiculo,
  onOpenChange,
  onExcluido,
}: {
  veiculo: VeiculoDTO | null
  onOpenChange: (aberto: boolean) => void
  onExcluido: () => void | Promise<void>
}) {
  const [venda, setVenda] = useState<VendaBloqueio | null>(null)
  const [excluindo, setExcluindo] = useState(false)

  useEffect(() => {
    if (veiculo) {
      setVenda(null)
      setExcluindo(false)
    }
  }, [veiculo])

  const confirmar = async () => {
    if (!veiculo || excluindo) return

    setExcluindo(true)

    try {
      await veiculosApi.excluir(veiculo.id)

      toast.success("Veículo excluído", {
        description: `${veiculo.marca} ${veiculo.modelo} saiu do estoque.`,
      })

      onOpenChange(false)
      await onExcluido()
    } catch (erro) {
      if (erro instanceof ApiError) {
        if (erro.status === 409) {
          setVenda(obterVendaBloqueio(erro.dados))
        }

        toast.error("Não foi possível excluir", {
          description: erro.message,
        })
      } else {
        toast.error("Não foi possível excluir", {
          description: "Ocorreu um erro inesperado. Tente novamente.",
        })
      }
    } finally {
      setExcluindo(false)
    }
  }

  const bloqueado = venda !== null

  return (
    <AlertDialog
      open={veiculo !== null}
      onOpenChange={onOpenChange}
    >
      <AlertDialogContent>
        <AlertDialogHeader>
          <div className="mb-1 flex items-center gap-3">
            <div
              className={
                bloqueado
                  ? "bg-warning text-warning-foreground flex size-10 items-center justify-center rounded-xl"
                  : "bg-destructive/10 text-destructive flex size-10 items-center justify-center rounded-xl"
              }
            >
              {bloqueado ? (
                <Lock className="size-5" />
              ) : (
                <Trash2 className="size-5" />
              )}
            </div>

            <AlertDialogTitle>
              {bloqueado
                ? "Este veículo não pode ser excluído"
                : "Excluir veículo?"}
            </AlertDialogTitle>
          </div>

          <AlertDialogDescription>
            {bloqueado
              ? "Existe uma venda registrada para este veículo. O registro precisa ser preservado."
              : veiculo
                ? `Você está prestes a excluir ${veiculo.marca} ${veiculo.modelo} do estoque. Esta ação não pode ser desfeita.`
                : ""}
          </AlertDialogDescription>
        </AlertDialogHeader>

        {bloqueado && (
          <div className="bg-muted/60 rounded-xl border px-4 py-3 text-[13px]">
            <p className="font-medium">Venda vinculada</p>

            <dl className="text-muted-foreground mt-2 grid gap-1.5">
              {venda.data_venda && (
                <div className="flex items-center justify-between gap-4">
                  <dt>Data</dt>
                  <dd className="text-foreground font-medium">
                    {dataBR(venda.data_venda)}
                  </dd>
                </div>
              )}

              {typeof venda.valor_venda === "number" && (
                <div className="flex items-center justify-between gap-4">
                  <dt>Valor</dt>
                  <dd className="text-foreground font-medium">
                    {moeda(venda.valor_venda)}
                  </dd>
                </div>
              )}

              {venda.cliente && (
                <div className="flex items-center justify-between gap-4">
                  <dt>Cliente</dt>
                  <dd className="text-foreground text-right font-medium">
                    {venda.cliente}
                  </dd>
                </div>
              )}
            </dl>
          </div>
        )}

        <AlertDialogFooter>
          {bloqueado ? (
            <AlertDialogAction onClick={() => onOpenChange(false)}>
              Entendi
            </AlertDialogAction>
          ) : (
            <>
              <AlertDialogCancel disabled={excluindo}>
                Cancelar
              </AlertDialogCancel>

              <AlertDialogAction
                onClick={(evento) => {
                  evento.preventDefault()
                  void confirmar()
                }}
                disabled={excluindo}
                className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
              >
                {excluindo ? "Excluindo..." : "Excluir veículo"}
              </AlertDialogAction>
            </>
          )}
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}