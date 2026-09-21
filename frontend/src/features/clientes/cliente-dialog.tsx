import { useEffect, useState } from "react"
import { toast } from "sonner"

import {
  ApiError,
  clientesApi,
  type ClienteDTO,
} from "@/api"
import { Button } from "@/components/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog"
import { mascaraCPF, mascaraTelefone } from "@/lib/format"
import {
  ClienteForm,
  clienteVazio,
  separarNomeCompleto,
  validarCliente,
  type ClienteFormDados,
} from "./cliente-form"

export function ClienteDialog({
  aberto,
  onOpenChange,
  cliente = null,
  onSalvo,
}: {
  aberto: boolean
  onOpenChange: (v: boolean) => void
  cliente?: ClienteDTO | null
  onSalvo: () => void
}) {
  const [dados, setDados] = useState<ClienteFormDados>(clienteVazio)
  const [erros, setErros] = useState<
    Partial<Record<keyof ClienteFormDados, string>>
  >({})
  const [salvando, setSalvando] = useState(false)
  const editando = cliente !== null

  useEffect(() => {
    if (!aberto) return

    setErros({})

    if (cliente === null) {
      setDados(clienteVazio)
      return
    }

    const nomeSeparado = separarNomeCompleto(cliente.nome)

    setDados({
      nome: nomeSeparado.nome,
      sobrenome: nomeSeparado.sobrenome,
      cpf: mascaraCPF(cliente.cpf),
      telefone: mascaraTelefone(cliente.telefone),
      email: cliente.email ?? "",
    })
  }, [aberto, cliente])

  const salvar = async (e: React.FormEvent) => {
    e.preventDefault()

    const encontrados = validarCliente(
      dados,
      cliente?.id,
      cliente?.cpf
    )

    setErros(encontrados)

    if (Object.keys(encontrados).length > 0) return

    const nomeCompleto = `${dados.nome.trim()} ${dados.sobrenome?.trim() ?? ""}`.trim()
    const payload = {
      nome: nomeCompleto,
      cpf: dados.cpf,
      telefone: dados.telefone,
      email: dados.email.trim() || null,
    }

    setSalvando(true)

    try {
      if (cliente !== null) {
        await clientesApi.atualizar(cliente.id, payload)
      } else {
        await clientesApi.criar(payload)
      }

      toast.success(
        cliente !== null ? "Cliente atualizado" : "Cliente cadastrado",
        { description: nomeCompleto }
      )
      onOpenChange(false)
      onSalvo()
    } catch (erro) {
      if (erro instanceof ApiError) {
        const errosServidor: Partial<
          Record<keyof ClienteFormDados, string>
        > = {}

        if (erro.campos.nome) errosServidor.nome = erro.campos.nome
        if (erro.campos.cpf) errosServidor.cpf = erro.campos.cpf
        if (erro.campos.telefone) {
          errosServidor.telefone = erro.campos.telefone
        }
        if (erro.campos.email) errosServidor.email = erro.campos.email

        if (Object.keys(errosServidor).length > 0) {
          setErros((atuais) => ({
            ...atuais,
            ...errosServidor,
          }))
        }

        toast.error(
          cliente !== null
            ? "Não foi possível atualizar o cliente"
            : "Não foi possível cadastrar o cliente",
          { description: erro.message }
        )
      } else {
        toast.error(
          cliente !== null
            ? "Não foi possível atualizar o cliente"
            : "Não foi possível cadastrar o cliente",
          { description: "Tente novamente em instantes." }
        )
      }
    } finally {
      setSalvando(false)
    }
  }

  return (
    <Dialog
      open={aberto}
      onOpenChange={(proximo) => {
        if (!salvando) onOpenChange(proximo)
      }}
    >
      <DialogContent className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[520px]">
        <form onSubmit={salvar} noValidate>
          <DialogHeader className="border-b px-6 py-5">
            <DialogTitle className="text-[17px] tracking-[-0.01em]">
              {editando ? "Editar cliente" : "Novo cliente"}
            </DialogTitle>
            <DialogDescription className="text-[13px]">
              {editando
                ? "Atualize os dados cadastrais do cliente."
                : "Nome e sobrenome são obrigatórios. CPF único. E-mail é opcional."}
            </DialogDescription>
          </DialogHeader>

          <div className="px-6 py-5">
            <ClienteForm
              dados={dados}
              onChange={setDados}
              erros={erros}
            />
          </div>

          <DialogFooter className="border-t px-6 py-4">
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={salvando}
            >
              Cancelar
            </Button>
            <Button
              type="submit"
              className="min-w-28"
              disabled={salvando}
            >
              {salvando
                ? "Salvando..."
                : editando
                  ? "Salvar alterações"
                  : "Cadastrar"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
