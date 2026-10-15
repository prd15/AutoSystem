import { useLimitesCadastro } from "@/components/use-limites-cadastro"
import { erroNome, erroComissao } from "@/lib/validacoes-cadastro"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useEffect, useMemo, useRef, useState } from "react"
import {
  BadgePercent,
  BriefcaseBusiness,
  KeyRound,
  Mail,
  Pencil,
  ShieldCheck,
  Phone,
  Plus,
  RefreshCw,
  Search,
  UserCheck,
  UserRound,
  UserX,
  Users,
} from "lucide-react"
import { toast } from "sonner"

import {
  ApiError,
  funcionariosApi,
  type CargoFuncionario,
  type FuncionarioDTO,
  type FuncionarioEntrada,
  type PerfilAcesso,
  type StatusFuncionario,
} from "@/api"
import { useAuth } from "@/auth-context"
import { EmptyState } from "@/components/empty-state"
import { Field } from "@/components/field"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table"
import { mascaraCPF, mascaraTelefone } from "@/lib/format"
import { GerenciarAcessoDialog } from "./gerenciar-acesso-dialog"
import { RedefinirSenhaDialog } from "./redefinir-senha-dialog"
import { podeGerenciarAcesso } from "./use-operacao-acesso"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"

const ROTULO_CARGO: Record<CargoFuncionario, string> = {
  gerente: "Gerente",
  vendedor: "Vendedor(a)",
  financeiro: "Financeiro",
  administrativo: "Administrativo",
  mecanico: "Mecânico",
}

type ErrosCampos = Record<string, string>

function ErroCampo({ mensagem, id }: { mensagem?: string; id?: string }) {
  return mensagem ? (
    <p id={id} role="alert" className="text-destructive text-[11.5px]">{mensagem}</p>
  ) : null
}

function removerErroCampo(erros: ErrosCampos, campo: string) {
  const proximosErros = { ...erros }
  delete proximosErros[campo]
  return proximosErros
}

function mensagemDoErro(erro: unknown, fallback: string) {
  return erro instanceof ApiError ? erro.message : fallback
}

function dataBR(data: string) {
  if (!data) {
    return "—"
  }

  const [ano, mes, dia] = data.split("-")

  return `${dia}/${mes}/${ano}`
}

function percentual(valor: number) {
  return `${valor.toFixed(2).replace(".", ",")}%`
}

function cpfValido(valor: string) {
  const digitos = valor.replace(/\D/g, "")

  if (digitos.length !== 11 || /^(\d)\1{10}$/.test(digitos)) {
    return false
  }

  const calcularDigito = (base: string, pesoInicial: number) => {
    const soma = base
      .split("")
      .reduce(
        (total, digito, indice) =>
          total + Number(digito) * (pesoInicial - indice),
        0
      )

    const resto = (soma * 10) % 11
    return resto === 10 ? 0 : resto
  }

  const primeiroDigito = calcularDigito(digitos.slice(0, 9), 10)

  if (primeiroDigito !== Number(digitos[9])) {
    return false
  }

  const segundoDigito = calcularDigito(digitos.slice(0, 10), 11)

  return segundoDigito === Number(digitos[10])
}

const DOMINIO_EMAIL = "@autosystem.com.br"

function parteLocalEmail(valor: string) {
  return valor
    .trim()
    .toLowerCase()
    .split("@")[0]
    .replace(/\s+/g, "")
    .replace(/[^a-z0-9._-]/g, "")
}

function emailCorporativo(valor: string) {
  const parteLocal = parteLocalEmail(valor)
  return parteLocal ? `${parteLocal}${DOMINIO_EMAIL}` : ""
}

function separarNomeCompleto(nomeCompleto: string) {
  const partes = nomeCompleto.trim().split(/\s+/).filter(Boolean)
  return {
    nome: partes[0] ?? "",
    sobrenome: partes.slice(1).join(" "),
  }
}

function iniciais(nome: string) {
  return nome
    .split(" ")
    .filter(Boolean)
    .slice(0, 2)
    .map((parte) => parte[0])
    .join("")
    .toUpperCase()
}

export function FuncionariosPage() {
  const { usuario } = useAuth()

  const administrador = usuario?.perfil === "admin"

  const [busca, setBusca] = useState("")
  const [status, setStatus] = useState<
    StatusFuncionario | "todos"
  >("todos")

  const [funcionarios, setFuncionarios] = useState<FuncionarioDTO[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erroCarregamento, setErroCarregamento] = useState<string | null>(null)
  const [versaoDados, setVersaoDados] = useState(0)

  const [aberto, setAberto] = useState(false)

  const [nome, setNome] = useState("")
  const [sobrenome, setSobrenome] = useState("")
  const [cpf, setCpf] = useState("")
  const [telefone, setTelefone] = useState("")
  const [email, setEmail] = useState("")
  const [cargo, setCargo] =
    useState<CargoFuncionario>("vendedor")
  const [comissao, setComissao] = useState("1.5")
  const [statusNovo, setStatusNovo] =
    useState<StatusFuncionario>("ativo")
  const [dataAdmissao, setDataAdmissao] = useState("")

  const [criarAcesso, setCriarAcesso] = useState(false)
  const [perfilAcesso, setPerfilAcesso] =
    useState<PerfilAcesso>("vendedor")
  const [senhaInicial, setSenhaInicial] = useState("")
  const [confirmarSenhaInicial, setConfirmarSenhaInicial] =
    useState("")
  const [errosCadastro, setErrosCadastro] = useErrosFormulario({ nome: `${nome} ${sobrenome}`, cpf, telefone, email, cargo, comissao, status: statusNovo, data_admissao: dataAdmissao, perfil: perfilAcesso, senha: senhaInicial, confirmar_senha: confirmarSenhaInicial })
  const [salvandoCadastro, setSalvandoCadastro] = useState(false)

  const [funcionarioSelecionado, setFuncionarioSelecionado] =
    useState<FuncionarioDTO | null>(null)

  const [editando, setEditando] = useState(false)
  const [gerenciamento, setGerenciamento] = useState<"acesso" | "senha" | null>(null)
  const [confirmarStatus, setConfirmarStatus] = useState(false)

  const [nomeEdicao, setNomeEdicao] = useState("")
  const [sobrenomeEdicao, setSobrenomeEdicao] = useState("")
  const [cpfEdicao, setCpfEdicao] = useState("")
  const [telefoneEdicao, setTelefoneEdicao] = useState("")
  const [emailEdicao, setEmailEdicao] = useState("")
  const [cargoEdicao, setCargoEdicao] =
    useState<CargoFuncionario>("vendedor")
  const [comissaoEdicao, setComissaoEdicao] = useState("1.5")
  const [statusEdicao, setStatusEdicao] =
    useState<StatusFuncionario>("ativo")
  const [dataAdmissaoEdicao, setDataAdmissaoEdicao] =
    useState("")
  const [errosEdicao, setErrosEdicao] = useErrosFormulario({ nome: `${nomeEdicao} ${sobrenomeEdicao}`, cpf: cpfEdicao, telefone: telefoneEdicao, email: emailEdicao, cargo: cargoEdicao, comissao: comissaoEdicao, status: statusEdicao, data_admissao: dataAdmissaoEdicao })
  const limites = useLimitesCadastro(aberto || editando)
  const travaCadastro = useRef(false)
  const travaEdicao = useRef(false)
  const ativo = useRef(true)
  useEffect(() => { ativo.current = true; return () => { ativo.current = false } }, [])
  const [salvandoEdicao, setSalvandoEdicao] = useState(false)
  const [alterandoStatus, setAlterandoStatus] = useState(false)

  const [funcionarioParaAcesso, setFuncionarioParaAcesso] =
    useState<FuncionarioDTO | null>(null)
  const [emailNovoAcesso, setEmailNovoAcesso] = useState("")
  const [perfilNovoAcesso, setPerfilNovoAcesso] =
    useState<PerfilAcesso>("vendedor")
  const [senhaNovoAcesso, setSenhaNovoAcesso] = useState("")
  const [confirmarSenhaNovoAcesso, setConfirmarSenhaNovoAcesso] =
    useState("")
  const [errosNovoAcesso, setErrosNovoAcesso] = useState<ErrosCampos>({})
  const [salvandoNovoAcesso, setSalvandoNovoAcesso] = useState(false)

  useEffect(() => {
    const controller = new AbortController()

    const carregar = async () => {
      setCarregando(true)
      setErroCarregamento(null)

      try {
        const resposta = await funcionariosApi.listar(controller.signal)

        if (controller.signal.aborted) return

        setFuncionarios(resposta)
        setFuncionarioSelecionado((atual) =>
          atual
            ? resposta.find((funcionario) => funcionario.id === atual.id) ?? null
            : null
        )
      } catch (erro) {
        if (controller.signal.aborted) return

        setErroCarregamento(
          mensagemDoErro(erro, "Não foi possível carregar os funcionários.")
        )
      } finally {
        if (!controller.signal.aborted) setCarregando(false)
      }
    }

    void carregar()

    return () => controller.abort()
  }, [versaoDados])

  const recarregar = () => setVersaoDados((versao) => versao + 1)

  const lista = useMemo(() => {
    const termo = busca.trim().toLowerCase()
    const termoCpf = termo.replace(/\D/g, "")

    return funcionarios.filter((funcionario) => {
      const cargoRotulo =
        ROTULO_CARGO[funcionario.cargo].toLowerCase()

      const correspondeBusca =
        termo === "" ||
        funcionario.nome.toLowerCase().includes(termo) ||
        (termoCpf !== "" &&
          funcionario.cpf.replace(/\D/g, "").includes(termoCpf)) ||
        cargoRotulo.includes(termo)

      const correspondeStatus =
        status === "todos" ||
        funcionario.status === status

      return correspondeBusca && correspondeStatus
    })
  }, [busca, status, funcionarios])

  const ativos = funcionarios.filter(
    (funcionario) => funcionario.status === "ativo"
  ).length

  const vendedoresAtivos = funcionarios.filter(
    (funcionario) =>
      funcionario.cargo === "vendedor" && funcionario.status === "ativo"
  )

  const mediaComissao =
    vendedoresAtivos.length > 0
      ? vendedoresAtivos.reduce(
          (soma, funcionario) =>
            soma + funcionario.comissao,
          0
        ) / vendedoresAtivos.length
      : 0

  const indicadoresIndisponiveis = carregando || erroCarregamento !== null
  const descricaoIndicador = carregando
    ? "Carregando..."
    : erroCarregamento
      ? "Indisponível"
      : null

  const limparFormulario = () => {
    setNome("")
    setSobrenome("")
    setCpf("")
    setTelefone("")
    setEmail("")
    setCargo("vendedor")
    setComissao("1.5")
    setStatusNovo("ativo")
    setDataAdmissao("")
    setCriarAcesso(false)
    setPerfilAcesso("vendedor")
    setSenhaInicial("")
    setConfirmarSenhaInicial("")
    setErrosCadastro({})
  }

  const alterarCargo = (
    novoCargo: CargoFuncionario
  ) => {
    setCargo(novoCargo)

    if (novoCargo === "gerente") {
      setPerfilAcesso("gerente")
    } else if (novoCargo === "vendedor") {
      setPerfilAcesso("vendedor")
    } else {
      setPerfilAcesso(administrador ? "admin" : "vendedor")
    }

    if (novoCargo === "vendedor") {
      if (
        comissao.trim() === "" ||
        Number(comissao.replace(",", ".")) === 0
      ) {
        setComissao("1.5")
      }
    } else {
      setComissao("0")
    }
  }

  const alterarCargoEdicao = (
    novoCargo: CargoFuncionario
  ) => {
    setCargoEdicao(novoCargo)

    if (novoCargo === "vendedor") {
      if (
        comissaoEdicao.trim() === "" ||
        Number(
          comissaoEdicao.replace(",", ".")
        ) === 0
      ) {
        setComissaoEdicao("1.5")
      }
    } else {
      setComissaoEdicao("0")
    }
  }

  const prepararCriacaoAcesso = (
    funcionario: FuncionarioDTO,
    erros: ErrosCampos = {}
  ) => {
    setFuncionarioParaAcesso(funcionario)
    setEmailNovoAcesso(parteLocalEmail(funcionario.email ?? ""))
    setPerfilNovoAcesso(
      funcionario.cargo === "gerente"
        ? "gerente"
        : funcionario.cargo === "vendedor"
          ? "vendedor"
          : administrador
            ? "admin"
            : "vendedor"
    )
    setSenhaNovoAcesso("")
    setConfirmarSenhaNovoAcesso("")
    setErrosNovoAcesso(erros)
  }

  const cadastrarFuncionario = async (
    event: React.FormEvent
  ) => {
    event.preventDefault()
    if (travaCadastro.current || !limites.dados) return
    const origem = geracaoDaSessao()
    const vigente = () => ativo.current && pertenceASessaoAtual(origem)

    const percentualComissao =
      cargo === "vendedor"
        ? Number(comissao.replace(",", "."))
        : 0
    const mensagemNome = erroNome([nome.trim(), sobrenome.trim()].filter(Boolean).join(" "))
    const mensagemComissao = erroComissao(percentualComissao, limites.dados.comercial.comissao_maxima)
    if (mensagemNome || mensagemComissao) {
      setErrosCadastro(atuais => ({ ...atuais, ...(mensagemNome ? { nome: mensagemNome } : {}), ...(mensagemComissao ? { comissao: mensagemComissao } : {}) }))
      return
    }
    const comissaoNegativa = percentualComissao < 0

    if (
      !cpf.trim() ||
      !telefone.trim() ||
      !dataAdmissao ||
      Number.isNaN(percentualComissao) ||
      comissaoNegativa
    ) {
      if (comissaoNegativa) {
        setErrosCadastro(atuais => ({ ...atuais,
          comissao: "A comissão não pode ser negativa.",
        }))
      }

      toast.error(
        "Preencha corretamente os campos obrigatórios."
      )

      return
    }

    if (!cpfValido(cpf)) {
      setErrosCadastro(atuais => ({ ...atuais, cpf: "CPF inválido. Confira os dígitos." }))
      toast.error("CPF inválido. Confira os dígitos.")
      return
    }

    if (criarAcesso) {
      if (!administrador && perfilAcesso === "admin") {
        toast.error(
          "Somente administradores podem criar contas com perfil de Administrador."
        )

        return
      }

      if (!email.trim()) {
        toast.error(
          "Informe o e-mail do funcionário para criar o acesso ao AutoSystem."
        )

        return
      }

      if (senhaInicial.length < 6) {
        toast.error(
          "A senha inicial deve ter pelo menos 6 caracteres."
        )

        return
      }

      if (senhaInicial !== confirmarSenhaInicial) {
        const mensagem = "A confirmação da senha inicial não confere."
        setErrosCadastro(atuais => ({ ...atuais, confirmar_senha: mensagem }))
        toast.error(mensagem)

        return
      }
    }

    const dados: FuncionarioEntrada = {
      nome: [nome.trim(), sobrenome.trim()].filter(Boolean).join(" "),
      cpf: cpf.trim(),
      telefone: telefone.trim(),
      email: emailCorporativo(email) || null,
      cargo,
      comissao: percentualComissao,
      status: statusNovo,
      data_admissao: dataAdmissao,
    }

    travaCadastro.current = true
    setSalvandoCadastro(true)

    try {
      const funcionario = await funcionariosApi.criar(dados)
      if (!vigente()) return

      if (criarAcesso) {
        try {
          await funcionariosApi.criarAcesso(funcionario.id, {
            email: emailCorporativo(email),
            senha: senhaInicial,
            perfil: perfilAcesso,
            ativo: statusNovo === "ativo",
          })

          if (!vigente()) return
          toast.success("Funcionário e acesso cadastrados", {
            description: `${funcionario.nome} já pode entrar no AutoSystem.`,
          })
        } catch (erroAcesso) {
          if (!vigente()) return
          toast.error("Funcionário cadastrado, mas o acesso não foi criado.", {
            description: mensagemDoErro(
              erroAcesso,
              "Tente criar o acesso novamente pelos detalhes do funcionário."
            ),
          })
          prepararCriacaoAcesso(
            funcionario,
            erroAcesso instanceof ApiError ? erroAcesso.campos : {}
          )
        }
      } else {
        toast.success("Funcionário cadastrado", {
          description: `${funcionario.nome} foi adicionado à equipe.`,
        })
      }

      limparFormulario()
      setAberto(false)
      recarregar()
    } catch (erro) {
      if (!vigente()) return
      if (erro instanceof ApiError) setErrosCadastro(atuais => ({ ...atuais, ...erro.campos }))
      toast.error(mensagemDoErro(erro, "Não foi possível cadastrar o funcionário."))
    } finally {
      travaCadastro.current = false
      if (vigente()) setSalvandoCadastro(false)
    }
  }

  const abrirFuncionario = (
    funcionario: FuncionarioDTO
  ) => {
    setFuncionarioSelecionado(funcionario)
    setEditando(false)

    const nomeSeparado = separarNomeCompleto(funcionario.nome)
    setNomeEdicao(nomeSeparado.nome)
    setSobrenomeEdicao(nomeSeparado.sobrenome)
    setCpfEdicao(mascaraCPF(funcionario.cpf))
    setTelefoneEdicao(funcionario.telefone)
    setEmailEdicao(parteLocalEmail(funcionario.email ?? ""))
    setCargoEdicao(funcionario.cargo)
    setComissaoEdicao(
      funcionario.comissao.toString()
    )
    setStatusEdicao(funcionario.status)
    setDataAdmissaoEdicao(
      funcionario.data_admissao
    )
    setErrosEdicao({})
  }

  const fecharFuncionario = () => {
    setGerenciamento(null)
    setConfirmarStatus(false)
    setFuncionarioSelecionado(null)
    setEditando(false)
  }

  const salvarEdicao = async (
    event: React.FormEvent
  ) => {
    event.preventDefault()

    if (!funcionarioSelecionado || travaEdicao.current || !limites.dados) {
      return
    }
    const origem = geracaoDaSessao()
    const vigente = () => ativo.current && pertenceASessaoAtual(origem)

    const percentualComissao =
      cargoEdicao === "vendedor"
        ? Number(
            comissaoEdicao.replace(",", ".")
          )
        : 0
    const mensagemNome = erroNome([nomeEdicao.trim(), sobrenomeEdicao.trim()].filter(Boolean).join(" "))
    const mensagemComissao = erroComissao(percentualComissao, limites.dados.comercial.comissao_maxima, funcionarioSelecionado.comissao)
    if (mensagemNome || mensagemComissao) {
      setErrosEdicao(atuais => ({ ...atuais, ...(mensagemNome ? { nome: mensagemNome } : {}), ...(mensagemComissao ? { comissao: mensagemComissao } : {}) }))
      return
    }
    const comissaoNegativa = percentualComissao < 0

    if (
      !cpfEdicao.trim() ||
      !telefoneEdicao.trim() ||
      !dataAdmissaoEdicao ||
      Number.isNaN(percentualComissao) ||
      comissaoNegativa
    ) {
      if (comissaoNegativa) {
        setErrosEdicao(atuais => ({ ...atuais,
          comissao: "A comissão não pode ser negativa.",
        }))
      }

      toast.error(
        "Preencha corretamente os campos obrigatórios."
      )

      return
    }

    if (cpfEdicao.replace(/\D/g, "") !== funcionarioSelecionado.cpf.replace(/\D/g, "") && !cpfValido(cpfEdicao)) {
      setErrosEdicao(atuais => ({ ...atuais, cpf: "CPF inválido. Confira os dígitos." }))
      toast.error("CPF inválido. Confira os dígitos.")
      return
    }

    const id = funcionarioSelecionado.id
    const nomeCompleto = [nomeEdicao.trim(), sobrenomeEdicao.trim()]
      .filter(Boolean)
      .join(" ")
    travaEdicao.current = true
    setSalvandoEdicao(true)

    try {
      const atualizado = await funcionariosApi.atualizar(id, {
        nome: nomeCompleto,
        cpf: cpfEdicao.trim(),
        telefone: telefoneEdicao.trim(),
        email: emailCorporativo(emailEdicao) || null,
        cargo: cargoEdicao,
        comissao: percentualComissao,
        status: statusEdicao,
        data_admissao: dataAdmissaoEdicao,
      })

      if (!vigente()) return
      setFuncionarioSelecionado((atual) =>
        atual?.id === atualizado.id ? atualizado : atual
      )
      setEditando(false)
      toast.success("Funcionário atualizado", {
        description: `${atualizado.nome} teve os dados atualizados.`,
      })
      recarregar()
    } catch (erro) {
      if (!vigente()) return
      if (erro instanceof ApiError) setErrosEdicao(atuais => ({ ...atuais, ...erro.campos }))
      toast.error(mensagemDoErro(erro, "Não foi possível atualizar o funcionário."))
    } finally {
      travaEdicao.current = false
      if (vigente()) setSalvandoEdicao(false)
    }
  }

  const alternarStatus = async () => {
    if (!funcionarioSelecionado || alterandoStatus) {
      return
    }

    const funcionario = funcionarioSelecionado
    const novoStatus: StatusFuncionario =
      funcionario.status === "ativo"
        ? "inativo"
        : "ativo"

    setAlterandoStatus(true)

    try {
      const atualizado = await funcionariosApi.atualizar(funcionario.id, {
        nome: funcionario.nome,
        cpf: funcionario.cpf,
        telefone: funcionario.telefone,
        email: funcionario.email,
        cargo: funcionario.cargo,
        comissao: funcionario.comissao,
        status: novoStatus,
        data_admissao: funcionario.data_admissao,
      })

      setFuncionarioSelecionado((atual) =>
        atual?.id === atualizado.id ? atualizado : atual
      )
      setStatusEdicao(atualizado.status)

      if (novoStatus === "ativo") {
        toast.success("Funcionário ativado", {
          description: `${funcionario.nome} está ativo novamente. O acesso não foi reativado automaticamente.`,
        })
      } else {
        toast.success("Funcionário inativado", {
          description: `${funcionario.nome} não aparecerá em novas vendas. Sua conta de login também foi desativada.`,
        })
      }

      recarregar()
    } catch (erro) {
      toast.error(mensagemDoErro(erro, "Não foi possível alterar o status do funcionário."))
    } finally {
      setAlterandoStatus(false)
    }
  }

  const criarAcessoExistente = async (event: React.FormEvent) => {
    event.preventDefault()
    if (!funcionarioParaAcesso || salvandoNovoAcesso) return
    setErrosNovoAcesso({})

    if (!emailNovoAcesso.trim()) {
      const mensagem = "Informe o e-mail de acesso."
      setErrosNovoAcesso({ email: mensagem })
      toast.error(mensagem)
      return
    }

    if (senhaNovoAcesso.length < 6) {
      const mensagem = "A senha inicial deve ter pelo menos 6 caracteres."
      setErrosNovoAcesso({ senha: mensagem })
      toast.error(mensagem)
      return
    }

    if (senhaNovoAcesso !== confirmarSenhaNovoAcesso) {
      const mensagem = "A confirmação da senha inicial não confere."
      setErrosNovoAcesso({ confirmar_senha: mensagem })
      toast.error(mensagem)
      return
    }

    if (!administrador && perfilNovoAcesso === "admin") {
      toast.error("Somente administradores podem criar contas com perfil de Administrador.")
      return
    }

    const funcionario = funcionarioParaAcesso
    setSalvandoNovoAcesso(true)

    try {
      await funcionariosApi.criarAcesso(funcionario.id, {
        email: emailCorporativo(emailNovoAcesso),
        senha: senhaNovoAcesso,
        perfil: perfilNovoAcesso,
        ativo: funcionario.status === "ativo",
      })
      toast.success("Acesso criado", {
        description: `${funcionario.nome} já pode entrar no AutoSystem.`,
      })
      setFuncionarioParaAcesso((atual) =>
        atual?.id === funcionario.id ? null : atual
      )
      recarregar()
    } catch (erro) {
      const acessoJaExistente =
        erro instanceof ApiError &&
        erro.conflito &&
        Object.keys(erro.campos).length === 0 &&
        erro.message === "Este funcionário já possui acesso ao sistema."

      if (acessoJaExistente) {
        toast.error(erro.message, {
          description: "A lista será atualizada com os dados mais recentes.",
        })
        setFuncionarioParaAcesso((atual) =>
          atual?.id === funcionario.id ? null : atual
        )
        recarregar()
        return
      }

      if (erro instanceof ApiError) setErrosNovoAcesso(erro.campos)
      toast.error(mensagemDoErro(erro, "Não foi possível criar o acesso."))
    } finally {
      setSalvandoNovoAcesso(false)
    }
  }

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <div className="bg-card shadow-card rounded-xl p-4">
          <div className="flex items-center gap-3">
            <div className="bg-primary/10 text-primary flex size-10 items-center justify-center rounded-xl">
              <Users className="size-5" />
            </div>

            <div>
              <p className="text-muted-foreground text-[12px]">
                Funcionários
              </p>

              <p className="text-[21px] font-semibold">
                {indicadoresIndisponiveis ? "—" : funcionarios.length}
              </p>

              <p className="text-muted-foreground text-[11.5px]">
                {descricaoIndicador ?? "Total cadastrado"}
              </p>
            </div>
          </div>
        </div>

        <div className="bg-card shadow-card rounded-xl p-4">
          <div className="flex items-center gap-3">
            <div className="bg-success/10 text-success-foreground flex size-10 items-center justify-center rounded-xl">
              <UserRound className="size-5" />
            </div>

            <div>
              <p className="text-muted-foreground text-[12px]">
                Ativos
              </p>

              <p className="text-[21px] font-semibold">
                {indicadoresIndisponiveis ? "—" : ativos}
              </p>

              <p className="text-muted-foreground text-[11.5px]">
                {descricaoIndicador ?? "Funcionários ativos"}
              </p>
            </div>
          </div>
        </div>

        <div className="bg-card shadow-card rounded-xl p-4">
          <div className="flex items-center gap-3">
            <div className="bg-secondary text-foreground flex size-10 items-center justify-center rounded-xl">
              <BriefcaseBusiness className="size-5" />
            </div>

            <div>
              <p className="text-muted-foreground text-[12px]">
                Vendedores
              </p>

              <p className="text-[21px] font-semibold">
                {indicadoresIndisponiveis ? "—" : vendedoresAtivos.length}
              </p>

              <p className="text-muted-foreground text-[11.5px]">
                {descricaoIndicador ?? "Vendedores ativos"}
              </p>
            </div>
          </div>
        </div>

        <div className="bg-card shadow-card rounded-xl p-4">
          <div className="flex items-center gap-3">
            <div className="bg-warning/10 text-warning-foreground flex size-10 items-center justify-center rounded-xl">
              <BadgePercent className="size-5" />
            </div>

            <div>
              <p className="text-muted-foreground text-[12px]">
                Comissão média
              </p>

              <p className="text-[21px] font-semibold">
                {indicadoresIndisponiveis ? "—" : percentual(mediaComissao)}
              </p>

              <p className="text-muted-foreground text-[11.5px]">
                {descricaoIndicador ?? "Entre vendedores ativos"}
              </p>
            </div>
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <div className="relative min-w-56 flex-1 sm:max-w-80">
          <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />

          <Input
            value={busca}
            onChange={(event) =>
              setBusca(event.target.value)
            }
            placeholder="Buscar por nome, CPF ou cargo"
            className="bg-card h-8 pl-8 text-[13px]"
          />
        </div>

        <Select
          value={status}
          onValueChange={(valor) =>
            setStatus(
              valor as StatusFuncionario | "todos"
            )
          }
        >
          <SelectTrigger className="bg-card h-8 w-36 text-[13px]">
            <SelectValue />
          </SelectTrigger>

          <SelectContent className="glass shadow-pop">
            <SelectItem value="todos">
              Todos
            </SelectItem>

            <SelectItem value="ativo">
              Ativos
            </SelectItem>

            <SelectItem value="inativo">
              Inativos
            </SelectItem>
          </SelectContent>
        </Select>

        <Button
          className="ml-auto"
          size="sm"
          onClick={() => setAberto(true)}
          disabled={carregando || erroCarregamento !== null}
        >
          <Plus className="size-4" />
          Cadastrar funcionário
        </Button>
      </div>

      <div className="bg-card shadow-card overflow-hidden rounded-xl">
        {carregando ? (
          <EmptyState
            icone={Users}
            titulo="Carregando funcionários"
            descricao="Buscando os dados mais recentes no servidor."
          />
        ) : erroCarregamento ? (
          <EmptyState
            icone={Users}
            titulo="Não foi possível carregar os funcionários"
            descricao={erroCarregamento}
            acao={
              <Button size="sm" variant="outline" onClick={recarregar}>
                <RefreshCw className="size-4" />
                Tentar novamente
              </Button>
            }
          />
        ) : (
          <>
          <div className="flex items-center justify-between px-4 py-3">
          <div>
            <h2 className="text-[14px] font-semibold">
              Equipe
            </h2>

            <p className="text-muted-foreground mt-0.5 text-[12px]">
              Funcionários cadastrados na concessionária
            </p>
          </div>

          <p className="text-muted-foreground text-[12px]">
            {lista.length}{" "}
            {lista.length === 1
              ? "resultado"
              : "resultados"}
          </p>
        </div>

        <div className="scroll-mac overflow-x-auto border-t">
          <Table className="text-[13px]">
            <TableHeader>
              <TableRow className="bg-muted/40 hover:bg-muted/40 dark:bg-white/3 [&>th]:text-muted-foreground [&>th]:h-10 [&>th]:text-[12px] [&>th]:font-medium">
                <TableHead className="pl-4">
                  Funcionário
                </TableHead>

                <TableHead>
                  Contato
                </TableHead>

                <TableHead>
                  Cargo
                </TableHead>

                <TableHead>
                  Admissão
                </TableHead>

                <TableHead className="text-right">
                  Comissão
                </TableHead>

                <TableHead>
                  Status
                </TableHead>

                <TableHead className="pr-4 text-right">
                  Ações
                </TableHead>
              </TableRow>
            </TableHeader>

            <TableBody>
              {lista.map((funcionario) => (
                <TableRow key={funcionario.id}>
                  <TableCell className="py-2.5 pl-4">
                    <div className="flex items-center gap-2.5">
                      <div className="bg-secondary flex size-8 shrink-0 items-center justify-center rounded-full text-[11px] font-semibold">
                        {iniciais(funcionario.nome)}
                      </div>

                      <div className="min-w-0 leading-tight">
                        <p className="truncate font-medium">
                          {funcionario.nome}
                        </p>

                        <p className="text-muted-foreground mt-0.5 text-[11.5px]">
                          {mascaraCPF(funcionario.cpf)}
                        </p>
                      </div>
                    </div>
                  </TableCell>

                  <TableCell>
                    <div className="space-y-1">
                      <p className="flex items-center gap-1.5">
                        <Phone className="text-muted-foreground size-3" />
                        {funcionario.telefone}
                      </p>

                      {funcionario.email && (
                        <p className="text-muted-foreground flex items-center gap-1.5 text-[11.5px]">
                          <Mail className="size-3" />
                          {funcionario.email}
                        </p>
                      )}
                    </div>
                  </TableCell>

                  <TableCell>
                    {ROTULO_CARGO[
                      funcionario.cargo
                    ]}
                  </TableCell>

                  <TableCell className="tabular">
                    {dataBR(
                      funcionario.data_admissao
                    )}
                  </TableCell>

                  <TableCell className="tabular text-right font-medium">
                    {funcionario.cargo === "vendedor"
                      ? percentual(
                          funcionario.comissao
                        )
                      : "—"}
                  </TableCell>

                  <TableCell>
                    <span
                      className={
                        funcionario.status === "ativo"
                          ? "bg-success/10 text-success-foreground inline-flex rounded-full px-2 py-1 text-[11px] font-medium"
                          : "bg-muted text-muted-foreground inline-flex rounded-full px-2 py-1 text-[11px] font-medium"
                      }
                    >
                      {funcionario.status === "ativo"
                        ? "Ativo"
                        : "Inativo"}
                    </span>
                  </TableCell>

                  <TableCell className="pr-4 text-right">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="h-8 text-[12px]"
                      onClick={() =>
                        abrirFuncionario(
                          funcionario
                        )
                      }
                    >
                      Gerenciar
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>

        {lista.length === 0 && (
          <div className="text-muted-foreground px-4 py-10 text-center text-[13px]">
            Nenhum funcionário encontrado.
          </div>
        )}
          </>
        )}
      </div>

      <Sheet
        open={aberto}
        onOpenChange={(novoEstado) => {
          if (!novoEstado && salvandoCadastro) return

          setAberto(novoEstado)

          if (!novoEstado) {
            limparFormulario()
          }
        }}
      >
        <SheetContent className="glass shadow-pop flex w-full flex-col gap-0 border-l-0 p-0 sm:max-w-[520px]">
          <SheetHeader className="border-b px-6 py-5">
            <SheetTitle>
              Cadastrar funcionário
            </SheetTitle>

            <SheetDescription>
              Adicione um novo integrante à equipe da
              concessionária.
            </SheetDescription>
          </SheetHeader>

          <form
            onSubmit={cadastrarFuncionario}
            className="flex min-h-0 flex-1 flex-col"
          >
            <div className="px-6" role="status">{limites.dados ? `Teto vigente de comissão: ${percentual(limites.dados.comercial.comissao_maxima)}. Comissões históricas inalteradas são preservadas.` : limites.erro ?? "Consultando limites administrativos..."}{limites.erro && <Button type="button" onClick={limites.recarregar}>Tentar novamente</Button>}</div>
            <fieldset disabled={salvandoCadastro} className="scroll-mac min-w-0 flex-1 space-y-5 overflow-y-auto px-6 py-5">
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="nome-funcionario">Nome</Label>
                  <Input
                    id="nome-funcionario" aria-invalid={Boolean(errosCadastro.nome)} aria-describedby={errosCadastro.nome ? "nome-funcionario-erro" : undefined}
                    value={nome}
                    onChange={(event) => setNome(event.target.value)}
                    placeholder="Nome"
                    autoComplete="given-name"
                    required
                  />
                  <ErroCampo id="nome-funcionario-erro" mensagem={errosCadastro.nome} />
                </div>

                <div className="space-y-2">
                  <Label htmlFor="sobrenome-funcionario">Sobrenome (opcional)</Label>
                  <Input
                    id="sobrenome-funcionario"
                    value={sobrenome}
                    onChange={(event) => setSobrenome(event.target.value)}
                    placeholder="Sobrenome"
                    autoComplete="family-name"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label htmlFor="cpf-funcionario">
                  CPF
                </Label>

                <Input
                  id="cpf-funcionario" aria-invalid={Boolean(errosCadastro.cpf)} aria-describedby={errosCadastro.cpf ? "cpf-funcionario-erro" : undefined}
                  value={cpf}
                  onChange={(event) =>
                    setCpf(mascaraCPF(event.target.value))
                  }
                  placeholder="000.000.000-00"
                  inputMode="numeric"
                  autoComplete="off"
                  required
                />
                <ErroCampo id="cpf-funcionario-erro" mensagem={errosCadastro.cpf} />
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="telefone-funcionario">
                    Telefone
                  </Label>

                  <Input
                    id="telefone-funcionario" aria-invalid={Boolean(errosCadastro.telefone)} aria-describedby={errosCadastro.telefone ? "telefone-funcionario-erro" : undefined}
                    value={telefone}
                    onChange={(event) =>
                      setTelefone(mascaraTelefone(event.target.value))
                    }
                    placeholder="(00) 00000-0000"
                    inputMode="numeric"
                    autoComplete="tel"
                    required
                  />
                  <ErroCampo id="telefone-funcionario-erro" mensagem={errosCadastro.telefone} />
                </div>

                <Field id="data-admissao" label="Data de admissão" erro={errosCadastro.data_admissao}>
                  {props => (
                  <Input
                    {...props}
                    type="date"
                    value={dataAdmissao}
                    onChange={(event) =>
                      setDataAdmissao(
                        event.target.value
                      )
                    }
                    required
                  />
                  )}
                </Field>
              </div>

              <div className="space-y-2">
                <Label htmlFor="email-funcionario">
                  E-mail

                  <span className="text-muted-foreground ml-1 font-normal">
                    opcional
                  </span>
                </Label>

                <div className="flex">
                  <Input
                    id="email-funcionario" aria-invalid={Boolean(errosCadastro.email)} aria-describedby={errosCadastro.email ? "email-funcionario-erro" : undefined}
                    type="text"
                    value={email}
                    onChange={(event) =>
                      setEmail(parteLocalEmail(event.target.value))
                    }
                    placeholder="nome.sobrenome"
                    autoComplete="off"
                    className="rounded-r-none"
                  />
                  <div className="bg-muted text-muted-foreground flex items-center rounded-r-md border border-l-0 px-3 text-[13px]">
                    {DOMINIO_EMAIL}
                  </div>
                </div>
                <ErroCampo id="email-funcionario-erro" mensagem={errosCadastro.email} />
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label>
                    Cargo
                  </Label>

                  <Select
                    value={cargo}
                    onValueChange={(valor) =>
                      alterarCargo(
                        valor as CargoFuncionario
                      )
                    }
                  >
                    <SelectTrigger>
                      <SelectValue />
                    </SelectTrigger>

                    <SelectContent className="glass shadow-pop">
                      <SelectItem value="gerente">
                        Gerente
                      </SelectItem>

                      <SelectItem value="vendedor">
                        Vendedor(a)
                      </SelectItem>

                      <SelectItem value="financeiro">
                        Financeiro
                      </SelectItem>

                      <SelectItem value="administrativo">
                        Administrativo
                      </SelectItem>

                      <SelectItem value="mecanico">
                        Mecânico
                      </SelectItem>
                    </SelectContent>
                  </Select>
                  <ErroCampo id="cargo-funcionario-erro" mensagem={errosCadastro.cargo} />
                </div>

                <div className="space-y-2">
                  <Label htmlFor="comissao-funcionario">
                    Comissão (%)
                  </Label>

                  <Input
                    id="comissao-funcionario" aria-invalid={Boolean(errosCadastro.comissao)} aria-describedby={errosCadastro.comissao ? "comissao-funcionario-erro" : undefined}
                    inputMode="decimal"
                    value={comissao}
                    onChange={(event) => {
                      setComissao(event.target.value)
                      setErrosCadastro((erros) =>
                        removerErroCampo(erros, "comissao")
                      )
                    }}
                    placeholder="1,50"
                    disabled={
                      cargo !== "vendedor"
                    }
                    required={
                      cargo === "vendedor"
                    }
                  />

                  <p className="text-muted-foreground text-[11.5px]">
                    {cargo === "vendedor"
                      ? "Percentual aplicado sobre as vendas realizadas."
                      : "Este cargo não utiliza comissão de venda."}
                  </p>
                  <ErroCampo id="comissao-funcionario-erro" mensagem={errosCadastro.comissao} />
                </div>
              </div>

              <div className="space-y-2">
                <Label>
                  Status
                </Label>

                <Select
                  value={statusNovo}
                  onValueChange={(valor) =>
                    setStatusNovo(
                      valor as StatusFuncionario
                    )
                  }
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>

                  <SelectContent className="glass shadow-pop">
                    <SelectItem value="ativo">
                      Ativo
                    </SelectItem>

                    <SelectItem value="inativo">
                      Inativo
                    </SelectItem>
                  </SelectContent>
                </Select>
                <ErroCampo id="status-funcionario-erro" mensagem={errosCadastro.status} />
              </div>

              <div className="rounded-xl border border-dashed p-4">
                <div className="flex items-start gap-3">
                  <div className="bg-primary/10 text-primary flex size-9 shrink-0 items-center justify-center rounded-lg">
                    <KeyRound className="size-4" />
                  </div>

                  <div className="min-w-0 flex-1">
                    <p className="text-[13px] font-semibold">
                      Acesso ao AutoSystem
                    </p>

                    <p className="text-muted-foreground mt-0.5 text-[11.5px]">
                      Crie uma conta de login vinculada a este funcionário.
                    </p>
                  </div>
                </div>

                <div className="mt-4 space-y-4">
                  <div className="space-y-2">
                    <Label>
                      Permitir acesso ao sistema
                    </Label>

                    <Select
                      value={criarAcesso ? "sim" : "nao"}
                      onValueChange={(valor) =>
                        setCriarAcesso(valor === "sim")
                      }
                    >
                      <SelectTrigger>
                        <SelectValue />
                      </SelectTrigger>

                      <SelectContent className="glass shadow-pop">
                        <SelectItem value="nao">
                          Não
                        </SelectItem>

                        <SelectItem value="sim">
                          Sim
                        </SelectItem>
                      </SelectContent>
                    </Select>
                  </div>

                  {criarAcesso && (
                    <>
                      <div className="space-y-2">
                        <Label>
                          Perfil de acesso
                        </Label>

                        <Select
                          value={perfilAcesso}
                          onValueChange={(valor) =>
                            setPerfilAcesso(
                              valor as PerfilAcesso
                            )
                          }
                        >
                          <SelectTrigger>
                            <SelectValue />
                          </SelectTrigger>

                          <SelectContent className="glass shadow-pop">
                            {administrador && (
                              <SelectItem value="admin">
                                Administrador
                              </SelectItem>
                            )}

                            <SelectItem value="gerente">
                              Gerente
                            </SelectItem>

                            <SelectItem value="vendedor">
                              Vendedor
                            </SelectItem>
                          </SelectContent>
                        </Select>
                        <ErroCampo mensagem={errosCadastro.perfil} />

                        <p className="text-muted-foreground text-[11.5px]">
                          O perfil controla o nível de acesso e pode ser diferente do cargo.
                        </p>
                      </div>

                      <div className="space-y-2">
                        <Label htmlFor="email-acesso-funcionario">
                          E-mail de acesso
                        </Label>

                        <div className="flex">
                          <Input
                            id="email-acesso-funcionario"
                            type="text"
                            value={email}
                            onChange={(event) =>
                              setEmail(parteLocalEmail(event.target.value))
                            }
                            placeholder="nome.sobrenome"
                            autoComplete="off"
                            className="rounded-r-none"
                            required={criarAcesso}
                          />
                          <div className="bg-muted text-muted-foreground flex items-center rounded-r-md border border-l-0 px-3 text-[13px]">
                            {DOMINIO_EMAIL}
                          </div>
                        </div>
                        <ErroCampo id="email-funcionario-erro" mensagem={errosCadastro.email} />

                        <p className="text-muted-foreground text-[11.5px]">
                          O domínio {DOMINIO_EMAIL} é preenchido automaticamente.
                        </p>
                      </div>

                      <div className="grid gap-4 sm:grid-cols-2">
                        <div className="space-y-2">
                          <Label htmlFor="senha-inicial-funcionario">
                            Senha inicial
                          </Label>

                          <Input
                            id="senha-inicial-funcionario"
                            type="password"
                            value={senhaInicial}
                            onChange={(event) =>
                              setSenhaInicial(
                                event.target.value
                              )
                            }
                            autoComplete="new-password"
                            placeholder="Mínimo 6 caracteres"
                            required={criarAcesso}
                          />
                          <ErroCampo mensagem={errosCadastro.senha} />
                        </div>

                        <div className="space-y-2">
                          <Label htmlFor="confirmar-senha-inicial-funcionario">
                            Confirmar senha
                          </Label>

                          <Input
                            id="confirmar-senha-inicial-funcionario"
                            type="password"
                            value={confirmarSenhaInicial}
                            onChange={(event) => {
                              setConfirmarSenhaInicial(
                                event.target.value
                              )
                              setErrosCadastro((erros) =>
                                removerErroCampo(erros, "confirmar_senha")
                              )
                            }}
                            autoComplete="new-password"
                            required={criarAcesso}
                          />
                          <ErroCampo mensagem={errosCadastro.confirmar_senha} />
                        </div>
                      </div>
                    </>
                  )}
                </div>
              </div>
            </fieldset>

            <SheetFooter className="flex-row items-center justify-end gap-2 border-t px-6 py-4">
              <Button
                type="button"
                variant="outline"
                disabled={salvandoCadastro}
                onClick={() => {
                  limparFormulario()
                  setAberto(false)
                }}
              >
                Cancelar
              </Button>

              <Button type="submit" disabled={salvandoCadastro || !limites.dados}>
                <Plus className="size-4" />
                {salvandoCadastro ? "Cadastrando..." : "Cadastrar funcionário"}
              </Button>
            </SheetFooter>
          </form>
        </SheetContent>
      </Sheet>

      <Sheet
        open={funcionarioSelecionado !== null}
        onOpenChange={(novoEstado) => {
          if (!novoEstado && (salvandoEdicao || alterandoStatus)) return

          if (!novoEstado) {
            fecharFuncionario()
          }
        }}
      >
        <SheetContent className="glass shadow-pop flex w-full flex-col gap-0 border-l-0 p-0 sm:max-w-[520px]">
          {funcionarioSelecionado && (
            <>
              <SheetHeader className="border-b px-6 py-5">
                <div className="flex items-start gap-3">
                  <div className="bg-secondary flex size-11 shrink-0 items-center justify-center rounded-full text-[13px] font-semibold">
                    {iniciais(
                      funcionarioSelecionado.nome
                    )}
                  </div>

                  <div className="min-w-0">
                    <SheetTitle>
                      {editando
                        ? "Editar funcionário"
                        : funcionarioSelecionado.nome}
                    </SheetTitle>

                    <SheetDescription className="mt-1">
                      {editando
                        ? "Atualize os dados do funcionário."
                        : `${ROTULO_CARGO[funcionarioSelecionado.cargo]} · ${
                            funcionarioSelecionado.status ===
                            "ativo"
                              ? "Ativo"
                              : "Inativo"
                          }`}
                    </SheetDescription>
                  </div>
                </div>
              </SheetHeader>

              {editando ? (
                <form
                  onSubmit={salvarEdicao}
                  className="flex min-h-0 flex-1 flex-col"
                >
            <div className="px-6" role="status">{limites.dados ? `Teto vigente de comissão: ${percentual(limites.dados.comercial.comissao_maxima)}. Comissões históricas inalteradas são preservadas.` : limites.erro ?? "Consultando limites administrativos..."}{limites.erro && <Button type="button" onClick={limites.recarregar}>Tentar novamente</Button>}</div>
                  <fieldset disabled={salvandoEdicao} className="scroll-mac min-w-0 flex-1 space-y-5 overflow-y-auto px-6 py-5">
                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-2">
                        <Label htmlFor="nome-edicao">Nome</Label>
                        <Input
                          id="nome-edicao" aria-invalid={Boolean(errosEdicao.nome)} aria-describedby={errosEdicao.nome ? "nome-edicao-erro" : undefined}
                          value={nomeEdicao}
                          onChange={(event) => setNomeEdicao(event.target.value)}
                          placeholder="Nome"
                          autoComplete="given-name"
                          required
                        />
                        <ErroCampo id="nome-edicao-erro" mensagem={errosEdicao.nome} />
                      </div>

                      <div className="space-y-2">
                        <Label htmlFor="sobrenome-edicao">Sobrenome</Label>
                        <Input
                          id="sobrenome-edicao"
                          value={sobrenomeEdicao}
                          onChange={(event) => setSobrenomeEdicao(event.target.value)}
                          placeholder="Sobrenome"
                          autoComplete="family-name"
                        />
                      </div>
                    </div>

                    <div className="space-y-2">
                      <Label htmlFor="cpf-edicao">
                        CPF
                      </Label>

                      <Input
                        id="cpf-edicao" aria-invalid={Boolean(errosEdicao.cpf)} aria-describedby={errosEdicao.cpf ? "cpf-edicao-erro" : undefined}
                        value={cpfEdicao}
                        onChange={(event) =>
                          setCpfEdicao(
                            mascaraCPF(event.target.value)
                          )
                        }
                        required
                      />
                      <ErroCampo id="cpf-edicao-erro" mensagem={errosEdicao.cpf} />
                    </div>

                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-2">
                        <Label htmlFor="telefone-edicao">
                          Telefone
                        </Label>

                        <Input
                          id="telefone-edicao" aria-invalid={Boolean(errosEdicao.telefone)} aria-describedby={errosEdicao.telefone ? "telefone-edicao-erro" : undefined}
                          value={telefoneEdicao}
                          onChange={(event) =>
                            setTelefoneEdicao(
                              mascaraTelefone(event.target.value)
                            )
                          }
                          placeholder="(00) 00000-0000"
                          inputMode="numeric"
                          autoComplete="tel"
                          required
                        />
                        <ErroCampo id="telefone-edicao-erro" mensagem={errosEdicao.telefone} />
                      </div>

                      <Field id="admissao-edicao" label="Data de admissão" erro={errosEdicao.data_admissao}>
                        {props => (
                        <Input
                          {...props}
                          type="date"
                          value={
                            dataAdmissaoEdicao
                          }
                          onChange={(event) =>
                            setDataAdmissaoEdicao(
                              event.target.value
                            )
                          }
                          required
                        />
                        )}
                      </Field>
                    </div>

                    <div className="space-y-2">
                      <Label htmlFor="email-edicao">
                        E-mail

                        <span className="text-muted-foreground ml-1 font-normal">
                          opcional
                        </span>
                      </Label>

                      <div className="flex">
                        <Input
                          id="email-edicao" aria-invalid={Boolean(errosEdicao.email)} aria-describedby={errosEdicao.email ? "email-edicao-erro" : undefined}
                          type="text"
                          value={emailEdicao}
                          onChange={(event) =>
                            setEmailEdicao(
                              parteLocalEmail(event.target.value)
                            )
                          }
                          placeholder="nome.sobrenome"
                          autoComplete="off"
                          className="rounded-r-none"
                        />
                        <div className="bg-muted text-muted-foreground flex items-center rounded-r-md border border-l-0 px-3 text-[13px]">
                          {DOMINIO_EMAIL}
                        </div>
                      </div>
                      <ErroCampo id="email-edicao-erro" mensagem={errosEdicao.email} />
                    </div>

                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-2">
                        <Label>
                          Cargo
                        </Label>

                        <Select
                          value={cargoEdicao}
                          onValueChange={(valor) =>
                            alterarCargoEdicao(
                              valor as CargoFuncionario
                            )
                          }
                        >
                          <SelectTrigger>
                            <SelectValue />
                          </SelectTrigger>

                          <SelectContent className="glass shadow-pop">
                            <SelectItem value="gerente">
                              Gerente
                            </SelectItem>

                            <SelectItem value="vendedor">
                              Vendedor(a)
                            </SelectItem>

                            <SelectItem value="financeiro">
                              Financeiro
                            </SelectItem>

                            <SelectItem value="administrativo">
                              Administrativo
                            </SelectItem>

                            <SelectItem value="mecanico">
                              Mecânico
                            </SelectItem>
                          </SelectContent>
                        </Select>
                        <ErroCampo id="cargo-edicao-erro" mensagem={errosEdicao.cargo} />
                      </div>

                      <div className="space-y-2">
                        <Label htmlFor="comissao-edicao">
                          Comissão (%)
                        </Label>

                        <Input
                          id="comissao-edicao" aria-invalid={Boolean(errosEdicao.comissao)} aria-describedby={errosEdicao.comissao ? "comissao-edicao-erro" : undefined}
                          inputMode="decimal"
                          value={
                            comissaoEdicao
                          }
                          onChange={(event) => {
                            setComissaoEdicao(
                              event.target.value
                            )
                            setErrosEdicao((erros) =>
                              removerErroCampo(erros, "comissao")
                            )
                          }}
                          disabled={
                            cargoEdicao !==
                            "vendedor"
                          }
                          required={
                            cargoEdicao ===
                            "vendedor"
                          }
                        />

                        <p className="text-muted-foreground text-[11.5px]">
                          {cargoEdicao ===
                          "vendedor"
                            ? "Percentual aplicado sobre novas vendas."
                            : "Este cargo não utiliza comissão de venda."}
                        </p>
                        <ErroCampo id="comissao-edicao-erro" mensagem={errosEdicao.comissao} />
                      </div>
                    </div>

                    <div className="space-y-2">
                      <Label>
                        Status
                      </Label>

                      <Select
                        value={statusEdicao}
                        onValueChange={(valor) =>
                          setStatusEdicao(
                            valor as StatusFuncionario
                          )
                        }
                      >
                        <SelectTrigger>
                          <SelectValue />
                        </SelectTrigger>

                        <SelectContent className="glass shadow-pop">
                          <SelectItem value="ativo">
                            Ativo
                          </SelectItem>

                          <SelectItem value="inativo">
                            Inativo
                          </SelectItem>
                        </SelectContent>
                      </Select>
                      <ErroCampo id="status-edicao-erro" mensagem={errosEdicao.status} />
                    </div>
                  </fieldset>

                  <SheetFooter className="flex-row items-center justify-end gap-2 border-t px-6 py-4">
                    <Button
                      type="button"
                      variant="outline"
                      disabled={salvandoEdicao}
                      onClick={() =>
                        setEditando(false)
                      }
                    >
                      Cancelar
                    </Button>

                    <Button type="submit" disabled={salvandoEdicao || !limites.dados}>
                      {salvandoEdicao ? "Salvando..." : "Salvar alterações"}
                    </Button>
                  </SheetFooter>
                </form>
              ) : (
                <>
                  <div className="scroll-mac flex-1 space-y-5 overflow-y-auto px-6 py-5">
                    <div className="grid gap-3 sm:grid-cols-2">
                      <div className="bg-card/60 rounded-xl border p-4">
                        <p className="text-muted-foreground text-[11.5px]">
                          CPF
                        </p>

                        <p className="mt-1 text-[13px] font-medium">
                          {mascaraCPF(funcionarioSelecionado.cpf)}
                        </p>
                      </div>

                      <div className="bg-card/60 rounded-xl border p-4">
                        <p className="text-muted-foreground text-[11.5px]">
                          Admissão
                        </p>

                        <p className="mt-1 text-[13px] font-medium">
                          {dataBR(
                            funcionarioSelecionado.data_admissao
                          )}
                        </p>
                      </div>
                    </div>

                    <div className="bg-card/60 rounded-xl border p-4">
                      <p className="text-muted-foreground text-[11.5px]">
                        Contato
                      </p>

                      <div className="mt-2 space-y-2">
                        <p className="flex items-center gap-2 text-[13px]">
                          <Phone className="text-muted-foreground size-4" />
                          {
                            funcionarioSelecionado.telefone
                          }
                        </p>

                        <p className="flex items-center gap-2 text-[13px]">
                          <Mail className="text-muted-foreground size-4" />

                          {funcionarioSelecionado.email ||
                            "Não informado"}
                        </p>
                      </div>
                    </div>

                    <div className="grid gap-3 sm:grid-cols-2">
                      <div className="bg-card/60 rounded-xl border p-4">
                        <p className="text-muted-foreground text-[11.5px]">
                          Cargo
                        </p>

                        <p className="mt-1 text-[13px] font-medium">
                          {
                            ROTULO_CARGO[
                              funcionarioSelecionado
                                .cargo
                            ]
                          }
                        </p>
                      </div>

                      <div className="bg-card/60 rounded-xl border p-4">
                        <p className="text-muted-foreground text-[11.5px]">
                          Comissão
                        </p>

                        <p className="mt-1 text-[13px] font-medium">
                          {funcionarioSelecionado.cargo ===
                          "vendedor"
                            ? percentual(
                                funcionarioSelecionado.comissao
                              )
                            : "Não se aplica"}
                        </p>
                      </div>
                    </div>

                    <div className="bg-card/60 rounded-xl border p-4">
                      <p className="text-muted-foreground text-[11.5px]">
                        Status atual
                      </p>

                      <div className="mt-2">
                        <span
                          className={
                            funcionarioSelecionado.status ===
                            "ativo"
                              ? "bg-success/10 text-success-foreground inline-flex rounded-full px-2.5 py-1 text-[12px] font-medium"
                              : "bg-muted text-muted-foreground inline-flex rounded-full px-2.5 py-1 text-[12px] font-medium"
                          }
                        >
                          {funcionarioSelecionado.status ===
                          "ativo"
                            ? "Ativo"
                            : "Inativo"}
                        </span>
                      </div>
                    </div>

                    <div className="bg-card/60 rounded-xl border p-4">
                      <div className="flex items-start gap-3">
                        <div className="bg-primary/10 text-primary flex size-9 shrink-0 items-center justify-center rounded-lg">
                          <ShieldCheck className="size-4" />
                        </div>

                        <div className="min-w-0 flex-1">
                          <p className="text-[13px] font-medium">
                            Acesso ao AutoSystem
                          </p>

                          {funcionarioSelecionado.acesso?.perfil === "admin" &&
                          !administrador ? (
                            <p className="text-muted-foreground mt-1 text-[12px]">
                              Conta administrativa protegida. Somente administradores podem visualizar os dados de acesso.
                            </p>
                          ) : funcionarioSelecionado.acesso ? (
                            <div className="mt-2 space-y-1 text-[12px]">
                              <p>
                                <span className="text-muted-foreground">
                                  E-mail:
                                </span>{" "}
                                {funcionarioSelecionado.acesso.email}
                              </p>

                              <p>
                                <span className="text-muted-foreground">
                                  Perfil:
                                </span>{" "}
                                {funcionarioSelecionado.acesso.perfil === "admin"
                                    ? "Administrador"
                                    : funcionarioSelecionado.acesso.perfil === "gerente"
                                      ? "Gerente"
                                      : "Vendedor"}
                              </p>

                              <p>
                                <span className="text-muted-foreground">
                                  Situação:
                                </span>{" "}
                                {funcionarioSelecionado.acesso.ativo
                                    ? "Acesso ativo"
                                    : "Acesso inativo"}
                              </p>
                              <p className="text-muted-foreground">Inativar o funcionário bloqueia o login. Reativar o cadastro não reativa automaticamente o acesso.</p>
                              {podeGerenciarAcesso(usuario?.perfil, funcionarioSelecionado) && <div className="flex flex-wrap gap-2 pt-2">
                                <Button id={`gerenciar-acesso-${funcionarioSelecionado.id}`} type="button" variant="outline" size="sm" onClick={() => setGerenciamento("acesso")}>Gerenciar acesso</Button>
                                {usuario?.funcionarioId !== funcionarioSelecionado.id ? <Button id={`redefinir-senha-${funcionarioSelecionado.id}`} type="button" variant="outline" size="sm" onClick={() => setGerenciamento("senha")}>Redefinir senha</Button> : <p>Para alterar sua senha, use Configurações, na seção da sua conta.</p>}
                              </div>}
                            </div>
                          ) : (
                            <div className="mt-2 space-y-3">
                              <p className="text-muted-foreground text-[12px]">
                                Este funcionário não possui conta de acesso vinculada.
                              </p>
                              <Button
                                type="button"
                                size="sm"
                                variant="outline"
                                onClick={() => {
                                  prepararCriacaoAcesso(funcionarioSelecionado)
                                  fecharFuncionario()
                                }}
                              >
                                <KeyRound className="size-4" />
                                Criar acesso
                              </Button>
                            </div>
                          )}
                        </div>
                      </div>
                    </div>

                    <div className="rounded-xl border border-dashed p-4">
                      <p className="text-[13px] font-medium">
                        Disponibilidade para vendas
                      </p>

                      <p className="text-muted-foreground mt-1 text-[12px] leading-relaxed">
                        {funcionarioSelecionado.cargo !==
                        "vendedor"
                          ? "Este funcionário não possui cargo de vendedor."
                          : funcionarioSelecionado.status ===
                              "ativo"
                            ? "Este vendedor está disponível para novas vendas."
                            : "Este vendedor está inativo e não aparece em novas vendas."}
                      </p>
                    </div>
                  </div>

                  <SheetFooter className="flex-row flex-wrap items-center justify-end gap-2 border-t px-6 py-4">
                    {administrador ||
                    funcionarioSelecionado.acesso?.perfil !== "admin" ? (
                      <>
                        <Button
                          type="button"
                          variant="outline"
                          onClick={() => setConfirmarStatus(true)}
                          disabled={alterandoStatus || usuario?.funcionarioId === funcionarioSelecionado.id}
                        >
                          {funcionarioSelecionado.status === "ativo" ? (
                            <>
                              <UserX className="size-4" />
                              {alterandoStatus ? "Alterando..." : "Inativar"}
                            </>
                          ) : (
                            <>
                              <UserCheck className="size-4" />
                              {alterandoStatus ? "Alterando..." : "Ativar"}
                            </>
                          )}
                        </Button>

                        <Button
                          type="button"
                          onClick={() => setEditando(true)}
                          disabled={alterandoStatus}
                        >
                          <Pencil className="size-4" />
                          Editar funcionário
                        </Button>
                      </>
                    ) : (
                      <p className="text-muted-foreground text-[12px]">
                        Conta administrativa protegida.
                      </p>
                    )}
                  </SheetFooter>
                </>
              )}
            </>
          )}
        </SheetContent>
      </Sheet>

      <Sheet
        open={funcionarioParaAcesso !== null}
        onOpenChange={(novoEstado) => {
          if (!novoEstado && salvandoNovoAcesso) return

          if (!novoEstado) setFuncionarioParaAcesso(null)
        }}
      >
        <SheetContent className="glass shadow-pop flex w-full flex-col gap-0 border-l-0 p-0 sm:max-w-[520px]">
          <SheetHeader className="border-b px-6 py-5">
            <SheetTitle>Criar acesso</SheetTitle>
            <SheetDescription>
              {funcionarioParaAcesso
                ? `Crie uma conta de login para ${funcionarioParaAcesso.nome}.`
                : "Crie uma conta de login vinculada ao funcionário."}
            </SheetDescription>
          </SheetHeader>

          <form
            onSubmit={criarAcessoExistente}
            className="flex min-h-0 flex-1 flex-col"
          >
            <div className="scroll-mac flex-1 space-y-5 overflow-y-auto px-6 py-5">
              <div className="space-y-2">
                <Label>Perfil de acesso</Label>
                <Select
                  value={perfilNovoAcesso}
                  onValueChange={(valor) =>
                    setPerfilNovoAcesso(valor as PerfilAcesso)
                  }
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent className="glass shadow-pop">
                    {administrador && (
                      <SelectItem value="admin">Administrador</SelectItem>
                    )}
                    <SelectItem value="gerente">Gerente</SelectItem>
                    <SelectItem value="vendedor">Vendedor</SelectItem>
                  </SelectContent>
                </Select>
                <ErroCampo mensagem={errosNovoAcesso.perfil} />
              </div>

              <div className="space-y-2">
                <Label htmlFor="email-novo-acesso">E-mail de acesso</Label>
                <div className="flex">
                  <Input
                    id="email-novo-acesso"
                    value={emailNovoAcesso}
                    onChange={(event) =>
                      setEmailNovoAcesso(parteLocalEmail(event.target.value))
                    }
                    placeholder="nome.sobrenome"
                    autoComplete="off"
                    className="rounded-r-none"
                    required
                  />
                  <div className="bg-muted text-muted-foreground flex items-center rounded-r-md border border-l-0 px-3 text-[13px]">
                    {DOMINIO_EMAIL}
                  </div>
                </div>
                <ErroCampo mensagem={errosNovoAcesso.email} />
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="senha-novo-acesso">Senha inicial</Label>
                  <Input
                    id="senha-novo-acesso"
                    type="password"
                    value={senhaNovoAcesso}
                    onChange={(event) => setSenhaNovoAcesso(event.target.value)}
                    placeholder="Mínimo 6 caracteres"
                    autoComplete="new-password"
                    required
                  />
                  <ErroCampo mensagem={errosNovoAcesso.senha} />
                </div>

                <div className="space-y-2">
                  <Label htmlFor="confirmar-novo-acesso">Confirmar senha</Label>
                  <Input
                    id="confirmar-novo-acesso"
                    type="password"
                    value={confirmarSenhaNovoAcesso}
                    onChange={(event) => {
                      setConfirmarSenhaNovoAcesso(event.target.value)
                      setErrosNovoAcesso((erros) =>
                        removerErroCampo(erros, "confirmar_senha")
                      )
                    }}
                    autoComplete="new-password"
                    required
                  />
                  <ErroCampo mensagem={errosNovoAcesso.confirmar_senha} />
                </div>
              </div>

              <p className="text-muted-foreground text-[11.5px]">
                O acesso será criado {funcionarioParaAcesso?.status === "ativo"
                  ? "ativo"
                  : "inativo"} conforme o status atual do funcionário. Inativar o funcionário também bloqueia seu login. Reativar o cadastro não reativa automaticamente o acesso.
              </p>
            </div>

            <SheetFooter className="flex-row items-center justify-end gap-2 border-t px-6 py-4">
              <Button
                type="button"
                variant="outline"
                onClick={() => setFuncionarioParaAcesso(null)}
                disabled={salvandoNovoAcesso}
              >
                Cancelar
              </Button>
              <Button type="submit" disabled={salvandoNovoAcesso}>
                <KeyRound className="size-4" />
                {salvandoNovoAcesso ? "Criando..." : "Criar acesso"}
              </Button>
            </SheetFooter>
          </form>
        </SheetContent>
      </Sheet>
      {funcionarioSelecionado && gerenciamento === "acesso" && <GerenciarAcessoDialog key={`acesso-${funcionarioSelecionado.id}`} funcionario={funcionarioSelecionado} onFechar={() => setGerenciamento(null)} onAtualizar={recarregar} onSalvo={acesso => {
        const id = funcionarioSelecionado.id
        setFuncionarioSelecionado(atual => atual?.id === id ? { ...atual, acesso } : atual)
        setFuncionarios(atuais => atuais.map(item => item.id === id ? { ...item, acesso } : item))
        setGerenciamento(null); recarregar(); toast.success("Acesso atualizado")
      }} />}
      {funcionarioSelecionado && gerenciamento === "senha" && <RedefinirSenhaDialog key={`senha-${funcionarioSelecionado.id}`} funcionario={funcionarioSelecionado} onFechar={() => setGerenciamento(null)} onAtualizar={recarregar} onSalvo={() => {
        setGerenciamento(null); recarregar(); toast.success("Senha redefinida", { description: "As sessões anteriores perderão acesso na próxima requisição." })
      }} />}
      <Dialog open={confirmarStatus && !!funcionarioSelecionado} onOpenChange={setConfirmarStatus}>
        <DialogContent><DialogHeader><DialogTitle>{funcionarioSelecionado?.status === "ativo" ? "Inativar funcionário" : "Reativar funcionário"}</DialogTitle><DialogDescription>{funcionarioSelecionado?.status === "ativo" ? "O funcionário ficará indisponível para novas vendas. Sua conta de login será desativada e as sessões abertas perderão acesso na próxima requisição." : "Reativar o cadastro não reativa automaticamente a conta de login. Gerencie o acesso separadamente."}</DialogDescription></DialogHeader><DialogFooter><Button type="button" variant="outline" onClick={() => setConfirmarStatus(false)}>Cancelar</Button><Button type="button" disabled={alterandoStatus} onClick={() => { setConfirmarStatus(false); void alternarStatus() }}>Confirmar</Button></DialogFooter></DialogContent>
      </Dialog>
    </div>
  )
}
