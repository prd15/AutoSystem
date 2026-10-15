import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useEffect, useLayoutEffect, useRef, useState } from "react"
import { toast } from "sonner"

import {
  ApiError,
  clientesApi,
  type ClienteDTO,
} from "@/api"
import { Button } from "@/components/ui/button"
import { useErrosFormulario } from "@/components/use-erros-formulario"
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
  const [erros, setErros] = useErrosFormulario({ ...dados, nome: `${dados.nome} ${dados.sobrenome ?? ""}` })
  const [salvando, setSalvando] = useState(false)
  const tentativa = useRef(0)
  const trava = useRef(false)
  const ativo = useRef(false)
  const dadosAtuais = useRef(dados)
  const revisoes = useRef<Record<string, number>>({})
  const editando = cliente !== null

  useLayoutEffect(() => {
    ativo.current = aberto
    trava.current = false
    tentativa.current++
    setSalvando(false)
    return () => { ativo.current = false; tentativa.current++ }
  }, [aberto, cliente])

  useLayoutEffect(() => { dadosAtuais.current = dados }, [dados])

  function alterarDados(proximos: ClienteFormDados) {
    for (const campo of Object.keys(proximos) as (keyof ClienteFormDados)[]) {
      if (!Object.is(proximos[campo], dadosAtuais.current[campo])) {
        revisoes.current[campo] = (revisoes.current[campo] ?? 0) + 1
      }
    }
    dadosAtuais.current = proximos
    setDados(proximos)
  }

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
  }, [aberto, cliente, setErros])

  const salvar = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!ativo.current || trava.current) return
    const origem = geracaoDaSessao()
    const numeroTentativa = ++tentativa.current
    const revisoesEnviadas = { ...revisoes.current }
    const vigente = () => ativo.current && tentativa.current === numeroTentativa && pertenceASessaoAtual(origem)

    const encontrados = validarCliente(
      dados,
      cliente?.id,
      cliente?.cpf
    )

    setErros(atuais => ({ ...atuais, ...encontrados }))

    if (Object.keys(encontrados).length > 0) {
      setSalvando(false)
      return
    }

    const nomeCompleto = `${dados.nome.trim()} ${dados.sobrenome?.trim() ?? ""}`.trim()
    const payload = {
      nome: nomeCompleto,
      cpf: dados.cpf,
      telefone: dados.telefone,
      email: dados.email.trim() || null,
    }

    trava.current = true
    setSalvando(true)

    try {
      if (cliente !== null) {
        await clientesApi.atualizar(cliente.id, payload)
      } else {
        await clientesApi.criar(payload)
      }

      if (!vigente()) return

      toast.success(
        cliente !== null ? "Cliente atualizado" : "Cliente cadastrado",
        { description: nomeCompleto }
      )
      onOpenChange(false)
      onSalvo()
    } catch (erro) {
      if (!vigente()) return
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

        // A API recebe nome completo; alterações no sobrenome também invalidam seu erro.
        for (const campo of Object.keys(errosServidor)) {
          const dependencias = campo === "nome" ? ["nome", "sobrenome"] : [campo]
          if (dependencias.some(chave => (revisoes.current[chave] ?? 0) !== (revisoesEnviadas[chave] ?? 0))) {
            delete errosServidor[campo as keyof ClienteFormDados]
          }
        }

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
      if (vigente()) { trava.current = false; setSalvando(false) }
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
                : "Informe o nome e um CPF único. Sobrenome e e-mail são opcionais."}
            </DialogDescription>
          </DialogHeader>

          <div className="px-6 py-5">
            <ClienteForm
              dados={dados}
              onChange={alterarDados}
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
