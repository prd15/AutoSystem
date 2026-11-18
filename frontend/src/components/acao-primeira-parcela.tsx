import { useEffect, useState, type RefObject } from "react"
import { CircleCheck } from "lucide-react"
import { toast } from "sonner"

import { ApiError, type Decimal } from "@/api"
import { useAuth } from "@/auth-context"
import { Field } from "@/components/field"
import { Button } from "@/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { podeConfirmarPrimeiraParcela, useEstadosConfirmacao, type ConfirmacaoPrimeiraParcela } from "@/lib/confirmacao-primeira-parcela"
import { dataBR, hojeISO, moeda } from "@/lib/format"
import { percentualBR } from "@/lib/primeira-parcela"

type ItemConfirmavel = {
  id: number
  status: string
  primeira_parcela_desconto: Decimal | null
}

export type AlvoPrimeiraParcela = {
  titulo: string
  vencimento: string
  parcela: Decimal
  comDesconto: Decimal
  /** Percentual gravado no contrato ou na cota. */
  desconto: Decimal
  /** A API recusa pagamento anterior a esta data, quando o front a conhece. */
  dataMinima?: string
}

const mensagem = (erro: unknown) => (erro instanceof Error ? erro.message : "Tente novamente.")
const descricaoResultado = (desconto: number | null) =>
  desconto ? `Desconto de ${moeda(desconto)} aplicado. O subsídio foi lançado no caixa.` : "Sem desconto: pagamento depois do vencimento."

/** Confirmar 1ª parcela (admin e gerente), inclusive a verificação quando a resposta não chegou. */
export function AcaoPrimeiraParcela<T extends ItemConfirmavel>({ item, confirmacao, alvo, avisoLiberacao, focoAoFechar }: {
  item: T
  confirmacao: ConfirmacaoPrimeiraParcela<T>
  alvo: AlvoPrimeiraParcela
  /** Texto para quem ainda não chegou a aguardar a 1ª parcela, quando há o que fazer antes. */
  avisoLiberacao?: string
  /** Painel que recebe o foco ao fechar o diálogo, quando ele não é um Dialog que já o retém. */
  focoAoFechar?: RefObject<HTMLElement | null>
}) {
  const { usuario } = useAuth()
  const estados = useEstadosConfirmacao(confirmacao)
  const [aberto, setAberto] = useState(false)
  if (usuario?.perfil !== "admin" && usuario?.perfil !== "gerente") return null

  const estado = estados.get(item.id)

  async function verificar() {
    try {
      const resultado = await confirmacao.verificar(item.id)
      if (resultado?.situacao === "confirmada") toast.success("1ª parcela confirmada", { description: descricaoResultado(resultado.item.primeira_parcela_desconto) })
      if (resultado?.situacao === "nao_registrada") toast.error("A confirmação não foi registrada", { description: "Confirme a 1ª parcela novamente." })
    } catch (e) {
      toast.error("Não foi possível verificar a confirmação", { description: mensagem(e) })
    }
  }

  if (estado?.fase === "incerto" || estado?.fase === "verificando") {
    return (
      <div role="alert" className="flex flex-wrap items-center gap-2 text-[12px]">
        <p>{estado.erro ?? "Não sabemos se a confirmação foi registrada."}</p>
        <Button size="sm" variant="outline" disabled={estado.fase === "verificando"} onClick={() => void verificar()}>
          {estado.fase === "verificando" ? "Verificando..." : "Verificar confirmação"}
        </Button>
      </div>
    )
  }

  if (!podeConfirmarPrimeiraParcela(item)) {
    return avisoLiberacao ? <p className="text-muted-foreground text-[12px] leading-snug">{avisoLiberacao}</p> : null
  }

  return (
    <>
      <Button size="sm" disabled={estado !== undefined} onClick={() => setAberto(true)}>
        <CircleCheck className="size-4" />
        Confirmar 1ª parcela
      </Button>
      {aberto && <ConfirmarDialog item={item} confirmacao={confirmacao} alvo={alvo} focoAoFechar={focoAoFechar} onFechar={() => setAberto(false)} />}
    </>
  )
}

function ConfirmarDialog<T extends ItemConfirmavel>({ item, confirmacao, alvo, focoAoFechar, onFechar }: {
  item: T
  confirmacao: ConfirmacaoPrimeiraParcela<T>
  alvo: AlvoPrimeiraParcela
  focoAoFechar?: RefObject<HTMLElement | null>
  onFechar: () => void
}) {
  const hoje = hojeISO()
  const [data, setData] = useState(hoje)
  const [salvando, setSalvando] = useState(false)
  const [focar, setFocar] = useState(false)
  const [erros, setErros] = useErrosFormulario({ data_pagamento: data })
  const noPrazo = Boolean(data) && data <= alvo.vencimento
  const comDesconto = noPrazo && alvo.desconto > 0

  useEffect(() => {
    if (salvando || !focar) return
    document.getElementById("confirmar-data-pagamento")?.focus()
    // eslint-disable-next-line react/set-state-in-effect
    setFocar(false)
  }, [salvando, focar])

  function erroLocal() {
    if (!data) return "Informe a data do pagamento."
    if (data > hoje) return "A data do pagamento não pode ser futura."
    if (alvo.dataMinima && data < alvo.dataMinima) return `A data do pagamento não pode ser anterior a ${dataBR(alvo.dataMinima)}.`
  }

  async function confirmar(evento: React.FormEvent) {
    evento.preventDefault()
    if (salvando) return
    const invalida = erroLocal()
    if (invalida) {
      setErros((atual) => ({ ...atual, data_pagamento: invalida }))
      setFocar(true)
      return
    }
    setSalvando(true)
    try {
      const confirmado = await confirmacao.confirmar(item, data)
      if (confirmado) toast.success("1ª parcela confirmada", { description: descricaoResultado(confirmado.primeira_parcela_desconto) })
      onFechar()
    } catch (e) {
      toast.error("Não foi possível confirmar a 1ª parcela", { description: mensagem(e) })
      if (e instanceof ApiError && e.campos.data_pagamento) {
        setErros((atual) => ({ ...atual, data_pagamento: e.campos.data_pagamento! }))
        setFocar(true)
      } else {
        onFechar()
      }
    } finally {
      setSalvando(false)
    }
  }

  return (
    <Dialog open onOpenChange={(valor) => { if (!valor && !salvando) onFechar() }}>
      <DialogContent
        className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[440px]"
        onCloseAutoFocus={focoAoFechar ? (evento) => { evento.preventDefault(); focoAoFechar.current?.focus() } : undefined}
      >
        <form onSubmit={confirmar} noValidate>
          <DialogHeader className="border-b px-6 py-5">
            <DialogTitle className="text-[17px] tracking-[-0.01em]">Confirmar 1ª parcela</DialogTitle>
            <DialogDescription className="text-[13px]">{alvo.titulo}. Depois de confirmar, esta ação não pode ser desfeita.</DialogDescription>
          </DialogHeader>
          <fieldset disabled={salvando} className="space-y-4 px-6 py-5 disabled:opacity-70">
            <Field id="confirmar-data-pagamento" label="Data do pagamento" erro={erros.data_pagamento} dica={`Vencimento: ${dataBR(alvo.vencimento)}.`}>
              {(p) => <Input {...p} type="date" className="bg-card tabular h-10" min={alvo.dataMinima} max={hoje} value={data} onChange={(e) => setData(e.target.value)} />}
            </Field>
            <div role="status" className="bg-primary/5 border-primary/10 rounded-lg border p-3 text-[13px]">
              <p className="font-medium">{comDesconto ? `Com desconto de ${percentualBR(alvo.desconto)}` : noPrazo ? "Sem desconto neste contrato" : "Sem desconto: pagamento depois do vencimento"}</p>
              <p className="text-muted-foreground tabular mt-0.5">Valor da 1ª parcela: {moeda(comDesconto ? alvo.comDesconto : alvo.parcela)}</p>
            </div>
          </fieldset>
          <DialogFooter className="border-t px-6 py-4">
            <Button type="button" variant="outline" disabled={salvando} onClick={onFechar}>Voltar</Button>
            <Button type="submit" className="min-w-32" disabled={salvando}>{salvando ? "Confirmando…" : "Confirmar"}</Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
