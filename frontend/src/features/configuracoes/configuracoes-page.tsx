import { useEffect, useRef, useState } from "react"
import {
  BadgePercent,
  Building2,
  Eye,
  EyeOff,
  KeyRound,
  Monitor,
  Moon,
  Save,
  Sun,
  UserRound,
  WalletCards,
} from "lucide-react"
import { toast } from "sonner"

import { useAuth } from "@/auth-context"
import { ApiError, configuracoesApi, type ConfiguracoesDTO } from "@/api"
import { validarRespostaConfiguracoes } from "@/api/configuracoes-contrato"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { Segmented } from "@/components/segmented"
import {
  useTheme,
  type Tema,
} from "@/components/theme-provider"
import { Button } from "@/components/ui/button"
import { Card } from "@/components/ui/card"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs"
import { InstituicoesParceiras } from "@/features/configuracoes/instituicoes-parceiras"
import { mascaraCNPJ } from "@/lib/format"
import { erroDescontoPrimeiraParcela } from "@/lib/validacoes-cadastro"

type Configuracoes = {
  concessionaria: {
    nome: string
    cnpj: string
    telefone: string
    email: string
    cidade: string
    uf: string
  }

  comercial: {
    comissaoPadrao: string
    limiteDesconto: string
    comissao_maxima: string
    venda_dias_retroativos: string
    venda_acrescimo_maximo: string
    prazo_reserva_dias: string
  }

  financeiro: {
    diaPagamentoComissao: string
    prazoPrimeiraParcela: string
    descontoPrimeiraParcela: string
  }
  consorcio: { lance_fixo_minimo: string; lance_fixo_maximo: string; lance_embutido_maximo: string; desconto_primeira_parcela: string }
}

function formulario(dados: ConfiguracoesDTO): Configuracoes {
  validarRespostaConfiguracoes(dados)
  return {
    concessionaria: { nome: dados.concessionaria.nome, cnpj: dados.concessionaria.cnpj ?? "", telefone: dados.concessionaria.telefone ?? "", email: dados.concessionaria.email ?? "", cidade: dados.concessionaria.cidade ?? "", uf: dados.concessionaria.uf ?? "" },
    comercial: { comissaoPadrao: dados.comercial.comissao_padrao.toFixed(2).replace(".", ","), limiteDesconto: dados.comercial.limite_desconto.toFixed(2).replace(".", ","), comissao_maxima: String(dados.comercial.comissao_maxima).replace(".", ","), venda_dias_retroativos: String(dados.comercial.venda_dias_retroativos), venda_acrescimo_maximo: String(dados.comercial.venda_acrescimo_maximo).replace(".", ","), prazo_reserva_dias: String(dados.comercial.prazo_reserva_dias) },
    financeiro: { diaPagamentoComissao: String(dados.financeiro.dia_pagamento_comissao), prazoPrimeiraParcela: String(dados.financeiro.prazo_primeira_parcela), descontoPrimeiraParcela: String(dados.financeiro.desconto_primeira_parcela).replace(".", ",") },
    consorcio: Object.fromEntries(Object.entries(dados.consorcio).map(([chave, valor]) => [chave, String(valor).replace(".", ",")])) as Configuracoes["consorcio"],
  }
}

const formularioVazio: Configuracoes = {
  concessionaria: { nome: "", cnpj: "", telefone: "", email: "", cidade: "", uf: "" },
  comercial: { comissaoPadrao: "", limiteDesconto: "", comissao_maxima: "", venda_dias_retroativos: "", venda_acrescimo_maximo: "", prazo_reserva_dias: "" },
  financeiro: { diaPagamentoComissao: "", prazoPrimeiraParcela: "", descontoPrimeiraParcela: "" },
  consorcio: { lance_fixo_minimo: "", lance_fixo_maximo: "", lance_embutido_maximo: "", desconto_primeira_parcela: "" },
}

function validarConfiguracoes(configuracoes: Configuracoes) {
  const obrigatorios = [
    ["comercial.comissao_padrao", configuracoes.comercial.comissaoPadrao, "Informe a comissão padrão"],
    ["comercial.limite_desconto", configuracoes.comercial.limiteDesconto, "Informe o limite de desconto"],
    ["financeiro.dia_pagamento_comissao", configuracoes.financeiro.diaPagamentoComissao, "Informe o dia de pagamento da comissão"],
    ["financeiro.prazo_primeira_parcela", configuracoes.financeiro.prazoPrimeiraParcela, "Informe o prazo da primeira parcela"],
  ]
  const erros = Object.fromEntries(obrigatorios.filter(([, valor]) => !valor.trim()).map(([campo, , mensagem]) => [campo, mensagem]))
  for (const campo of ["comissao_maxima", "venda_acrescimo_maximo"] as const) {
    const valor = configuracoes.comercial[campo]
    if (!/^\d{1,3}(?:,\d{1,2})?$/.test(valor) || Number(valor.replace(",", ".")) > 100) erros[`comercial.${campo}`] = "Informe um percentual entre 0 e 100%, com até duas casas decimais."
  }
  const dias = configuracoes.comercial.venda_dias_retroativos
  if (!/^\d+$/.test(dias) || Number(dias) > 365) erros["comercial.venda_dias_retroativos"] = "Informe de 0 a 365 dias inteiros."
  const reserva = configuracoes.comercial.prazo_reserva_dias
  if (!/^\d+$/.test(reserva) || Number(reserva) < 1 || Number(reserva) > 30) erros["comercial.prazo_reserva_dias"] = "Informe de 1 a 30 dias inteiros."
  const prazo = configuracoes.financeiro.prazoPrimeiraParcela
  if (prazo.trim() && (!/^\d+$/.test(prazo) || Number(prazo) < 1 || Number(prazo) > 365)) erros["financeiro.prazo_primeira_parcela"] = "O prazo da primeira parcela deve estar entre 1 e 365 dias."
  if (Number(configuracoes.comercial.comissaoPadrao.replace(",", ".")) > Number(configuracoes.comercial.comissao_maxima.replace(",", "."))) erros["comercial.comissao_padrao"] = "A comissão padrão não pode passar do teto de comissão."
  const descontoFinanciamento = erroDescontoPrimeiraParcela(configuracoes.financeiro.descontoPrimeiraParcela, "financiamento")
  if (descontoFinanciamento) erros["financeiro.desconto_primeira_parcela"] = descontoFinanciamento
  const descontoConsorcio = erroDescontoPrimeiraParcela(configuracoes.consorcio.desconto_primeira_parcela, "consórcio")
  if (descontoConsorcio) erros["consorcio.desconto_primeira_parcela"] = descontoConsorcio
  for (const [campo, valor] of Object.entries(configuracoes.consorcio)) {
    if (campo === "desconto_primeira_parcela") continue
    const numero = Number(valor.replace(",", "."))
    if (!/^\d{1,3}(?:,\d{1,2})?$/.test(valor) || numero <= 0 || numero > 100) erros[`consorcio.${campo}`] = "Informe um percentual maior que zero e até 100%, com até duas casas decimais."
  }
  if (Number(configuracoes.consorcio.lance_fixo_minimo.replace(",", ".")) > Number(configuracoes.consorcio.lance_fixo_maximo.replace(",", "."))) erros["consorcio.lance_fixo_minimo"] = "O mínimo não pode ultrapassar o máximo."
  return erros
}

function mascaraTelefone(
  valor: string
) {
  const numeros = valor
    .replace(/\D/g, "")
    .slice(0, 11)

  if (numeros.length <= 10) {
    return numeros
      .replace(
        /^(\d{2})(\d)/,
        "($1) $2"
      )
      .replace(
        /(\d{4})(\d)/,
        "$1-$2"
      )
  }

  return numeros
    .replace(
      /^(\d{2})(\d)/,
      "($1) $2"
    )
    .replace(
      /(\d{5})(\d)/,
      "$1-$2"
    )
}

function mascaraPercentual(
  valor: string
) {
  const limpo = valor.replace(
    /[^\d,]/g,
    ""
  )

  const partes = limpo.split(",")
  const inteiro = partes[0].slice(0, 3)
  const decimal =
    partes[1]?.slice(0, 2)

  if (limpo.includes(",")) {
    return `${inteiro},${decimal ?? ""}`
  }

  return inteiro
}

function rotuloPerfil(
  perfil:
    | "admin"
    | "gerente"
    | "vendedor"
) {
  switch (perfil) {
    case "admin":
      return "Administrador"

    case "gerente":
      return "Gerente"

    case "vendedor":
      return "Vendedor"
  }
}

export function ConfiguracoesPage() {
  const { tema, setTema } =
    useTheme()

  const {
    usuario,
    atualizarConta,
    alterarSenha,
  } = useAuth()

  const podeAlterarConfiguracoesGerais = usuario?.perfil === "admin"
  const podeConsultarConfiguracoesGerais = usuario?.perfil === "admin" || usuario?.perfil === "gerente"
  const [aba, setAba] = useState("comercial")
  const abaAtiva = podeConsultarConfiguracoesGerais ? aba : "conta"
  const EstruturaConfiguracoes = podeConsultarConfiguracoesGerais ? Tabs : "div"
  const ConteudoConta = podeConsultarConfiguracoesGerais ? TabsContent : "div"

  const [
    configuracoes,
    setConfiguracoes,
  ] = useState<Configuracoes>(
    formularioVazio
  )

  const [negocioAlterado, setNegocioAlterado] = useState(false)
  const [contaAlterada, setContaAlterada] = useState(false)
  const alterado = negocioAlterado || contaAlterada
  const [configuracoesCarregadas, setConfiguracoesCarregadas] = useState(false)
  const [erroLeitura, setErroLeitura] = useState("")
  const [tentativa, setTentativa] = useState(0)
  const [salvando, setSalvando] = useState(false)
  const [salvandoSenha, setSalvandoSenha] = useState(false)
  const [errosServidor, setErrosServidor] = useState<Record<string, string>>({})
  const [validacaoIniciada, setValidacaoIniciada] = useState(false)
  // Erros locais derivam dos valores atuais: revalidam inclusive dependências mínimo/máximo.
  // Erros da API permanecem até edição do campo ou confirmação de sucesso daquele contrato.
  const errosLocais = validacaoIniciada && negocioAlterado && podeAlterarConfiguracoesGerais ? validarConfiguracoes(configuracoes) : {}
  const erros = { ...errosServidor, ...errosLocais }
  const ativo = useRef(false)
  const travaSalvar = useRef(false)
  const travaSenha = useRef(false)
  useEffect(() => {
    ativo.current = true
    return () => { ativo.current = false }
  }, [])
  useEffect(() => {
    if (!podeConsultarConfiguracoesGerais) return
    const controller = new AbortController()
    const origem = geracaoDaSessao()
    configuracoesApi.obter(controller.signal).then(dados => {
      if (controller.signal.aborted || !pertenceASessaoAtual(origem)) return
      setConfiguracoes(formulario(dados))
      setErroLeitura("")
      setConfiguracoesCarregadas(true)
    }).catch((erro: unknown) => {
      if (!controller.signal.aborted && pertenceASessaoAtual(origem)) {
        setConfiguracoesCarregadas(false)
        setErroLeitura(erro instanceof Error ? erro.message : "Não foi possível carregar as configurações.")
      }
    })
    return () => controller.abort()
  }, [tentativa, podeConsultarConfiguracoesGerais])

  const [nomeConta, setNomeConta] =
    useState(usuario?.nome ?? "")

  const [emailConta, setEmailConta] =
    useState(usuario?.email ?? "")

  const [
    alterandoSenha,
    setAlterandoSenha,
  ] = useState(false)

  const [
    senhaAtual,
    setSenhaAtual,
  ] = useState("")

  const [
    novaSenha,
    setNovaSenha,
  ] = useState("")

  const [
    confirmarSenha,
    setConfirmarSenha,
  ] = useState("")

  const [
    mostrarSenhaAtual,
    setMostrarSenhaAtual,
  ] = useState(false)

  const [
    mostrarNovaSenha,
    setMostrarNovaSenha,
  ] = useState(false)

  const [
    mostrarConfirmacao,
    setMostrarConfirmacao,
  ] = useState(false)

  useEffect(() => {
    setNomeConta(
      usuario?.nome ?? ""
    )

    setEmailConta(
      usuario?.email ?? ""
    )
  }, [
    usuario?.nome,
    usuario?.email,
  ])

  useEffect(() => {
    const antesDeSair = (
      evento: BeforeUnloadEvent
    ) => {
      if (!alterado) {
        return
      }

      evento.preventDefault()
    }

    window.addEventListener(
      "beforeunload",
      antesDeSair
    )

    return () =>
      window.removeEventListener(
        "beforeunload",
        antesDeSair
      )
  }, [alterado])

  const limparErro = (campo: string) => setErrosServidor(atual => {
    const restantes = { ...atual }
    delete restantes[campo]
    return restantes
  })
  const limparErrosConfirmados = (...grupos: string[]) => setErrosServidor(atual => Object.fromEntries(
    Object.entries(atual).filter(([campo]) => !grupos.some(grupo => campo === grupo || campo.startsWith(`${grupo}.`)))
  ))
  const validacao = (campo: string) => ({
    "aria-invalid": Boolean(erros[campo]),
    "aria-describedby": erros[campo] ? `erro-${campo}` : undefined,
  })
  const mensagemCampo = (campo: string) => erros[campo] && <p id={`erro-${campo}`} role="alert" className="text-destructive text-xs">{erros[campo]}</p>

  const alterarConcessionaria = <
    K extends keyof Configuracoes["concessionaria"],
  >(
    campo: K,
    valor: Configuracoes["concessionaria"][K]
  ) => {
    limparErro(`concessionaria.${campo}`)
    setConfiguracoes(
      (atual) => ({
        ...atual,
        concessionaria: {
          ...atual.concessionaria,
          [campo]: valor,
        },
      })
    )

    setNegocioAlterado(true)
  }

  const alterarComercial = <
    K extends keyof Configuracoes["comercial"],
  >(
    campo: K,
    valor: Configuracoes["comercial"][K]
  ) => {
    limparErro(campo === "comissaoPadrao" ? "comercial.comissao_padrao" : campo === "limiteDesconto" ? "comercial.limite_desconto" : `comercial.${campo}`)
    setConfiguracoes(
      (atual) => ({
        ...atual,
        comercial: {
          ...atual.comercial,
          [campo]: valor,
        },
      })
    )

    setNegocioAlterado(true)
  }

  const alterarFinanceiro = <
    K extends keyof Configuracoes["financeiro"],
  >(
    campo: K,
    valor: Configuracoes["financeiro"][K]
  ) => {
    limparErro(campo === "diaPagamentoComissao" ? "financeiro.dia_pagamento_comissao" : campo === "descontoPrimeiraParcela" ? "financeiro.desconto_primeira_parcela" : "financeiro.prazo_primeira_parcela")
    setConfiguracoes(
      (atual) => ({
        ...atual,
        financeiro: {
          ...atual.financeiro,
          [campo]: valor,
        },
      })
    )

    setNegocioAlterado(true)
  }

  const alterarNomeConta = (
    valor: string
  ) => {
    limparErro("nome")
    setNomeConta(valor)
    setContaAlterada(true)
  }

  const alterarEmailConta = (
    valor: string
  ) => {
    limparErro("email")
    setEmailConta(valor)
    setContaAlterada(true)
  }

  const salvar = async () => {
    if (!usuario || travaSalvar.current) return
    if (negocioAlterado && podeAlterarConfiguracoesGerais) {
      setValidacaoIniciada(true)
      if (Object.keys(validarConfiguracoes(configuracoes)).length) return
    }
    const origem = geracaoDaSessao()
    const vigente = () => ativo.current && pertenceASessaoAtual(origem)
    travaSalvar.current = true
    setSalvando(true)
    try {
      if (negocioAlterado && podeAlterarConfiguracoesGerais && configuracoesCarregadas) {
        const dados = await configuracoesApi.salvar({
          concessionaria: configuracoes.concessionaria,
          comercial: { comissao_padrao: Number(configuracoes.comercial.comissaoPadrao.replace(",", ".")), limite_desconto: Number(configuracoes.comercial.limiteDesconto.replace(",", ".")), comissao_maxima: Number(configuracoes.comercial.comissao_maxima.replace(",", ".")), venda_dias_retroativos: Number(configuracoes.comercial.venda_dias_retroativos), venda_acrescimo_maximo: Number(configuracoes.comercial.venda_acrescimo_maximo.replace(",", ".")), prazo_reserva_dias: Number(configuracoes.comercial.prazo_reserva_dias) },
          financeiro: { dia_pagamento_comissao: Number(configuracoes.financeiro.diaPagamentoComissao), prazo_primeira_parcela: Number(configuracoes.financeiro.prazoPrimeiraParcela), desconto_primeira_parcela: Number(configuracoes.financeiro.descontoPrimeiraParcela.replace(",", ".")) },
          consorcio: { lance_fixo_minimo: Number(configuracoes.consorcio.lance_fixo_minimo.replace(",", ".")), lance_fixo_maximo: Number(configuracoes.consorcio.lance_fixo_maximo.replace(",", ".")), lance_embutido_maximo: Number(configuracoes.consorcio.lance_embutido_maximo.replace(",", ".")), desconto_primeira_parcela: Number(configuracoes.consorcio.desconto_primeira_parcela.replace(",", ".")) },
        })
        if (!vigente()) return
        setConfiguracoes(formulario(dados))
        setNegocioAlterado(false)
        limparErrosConfirmados("concessionaria", "comercial", "financeiro", "consorcio")
      }
      if (contaAlterada) {
        const resultado = await atualizarConta({ nome: nomeConta, email: emailConta })
        if (!vigente()) return
        if (!resultado.sucesso) {
          setErrosServidor(atuais => ({ ...atuais, ...resultado.campos }))
          toast.error(resultado.mensagem ?? "Não foi possível atualizar a conta.")
          return
        }
        setContaAlterada(false)
        limparErrosConfirmados("nome", "email")
      }
      if (vigente()) toast.success("Alterações salvas")
    } catch (erro) {
      if (vigente()) {
        if (erro instanceof ApiError) setErrosServidor(atuais => ({ ...atuais, ...erro.campos }))
        toast.error(erro instanceof Error ? erro.message : "Não foi possível salvar as configurações.")
      }
    } finally {
      travaSalvar.current = false
      if (vigente()) setSalvando(false)
    }
  }

  const trocarTema = (
    novoTema: Tema
  ) => {
    setTema(novoTema)
  }

  const cancelarAlteracaoSenha =
    () => {
      setAlterandoSenha(false)
      setSenhaAtual("")
      setNovaSenha("")
      setConfirmarSenha("")
      setMostrarSenhaAtual(false)
      setMostrarNovaSenha(false)
      setMostrarConfirmacao(false)
      limparErrosConfirmados("senha_atual", "nova_senha")
    }

  const salvarNovaSenha = async () => {
    if (travaSenha.current) return
    if (!senhaAtual) {
      toast.error(
        "Informe sua senha atual."
      )
      return
    }

    if (!novaSenha) {
      toast.error(
        "Informe a nova senha."
      )
      return
    }

    if (
      novaSenha !==
      confirmarSenha
    ) {
      toast.error(
        "A confirmação da nova senha não confere."
      )
      return
    }

    const origem = geracaoDaSessao()
    travaSenha.current = true
    setSalvandoSenha(true)
    const resultado = await alterarSenha(senhaAtual, novaSenha)
    travaSenha.current = false
    if (!ativo.current || !pertenceASessaoAtual(origem)) return
    setSalvandoSenha(false)
    if (!resultado.sucesso) {
      setErrosServidor(atuais => ({ ...atuais, ...resultado.campos }))
      toast.error(resultado.mensagem ?? "Não foi possível alterar a senha.")
      return
    }
    cancelarAlteracaoSenha()
    toast.success("Senha alterada com sucesso.")
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-[15px] font-semibold tracking-[-0.01em]">
            Preferências do
            AutoSystem
          </h2>

          <p className="text-muted-foreground mt-0.5 text-[12px]">
            Dados da empresa,
            parâmetros comerciais
            e preferências do
            sistema
          </p>
        </div>

        <Button
          size="sm"
          onClick={salvar}
          disabled={!alterado || salvando}
        >
          <Save className="size-4" />
          {salvando ? "Salvando..." : "Salvar alterações"}
        </Button>
      </div>

      <p className="text-muted-foreground text-xs" aria-live="polite">
        {podeAlterarConfiguracoesGerais ? "Salvar alterações grava os dados comerciais e da conta que foram editados, em operações separadas." : "Salvar alterações grava os dados editados da sua conta."} O tema é salvo automaticamente.
        {negocioAlterado && " Há alterações comerciais não salvas."}{contaAlterada && " Há alterações da conta não salvas."}
      </p>
      {podeConsultarConfiguracoesGerais && !configuracoesCarregadas && !erroLeitura && <p role="status">Carregando configurações...</p>}
      {podeConsultarConfiguracoesGerais && erroLeitura && <div role="alert"><p>{erroLeitura}</p><Button onClick={() => { setErroLeitura(""); setTentativa(atual => atual + 1) }}>Tentar novamente</Button></div>}
      {usuario?.perfil === "gerente" && <p className="text-muted-foreground text-sm">Configurações de negócio em modo somente leitura. Apenas administradores podem alterá-las.</p>}
      {Object.keys(erros).length > 0 && <div role="alert" className="space-y-1 text-sm">{Object.entries(erros).map(([campo, mensagem]) => <p key={campo}>{mensagem} <button type="button" className="text-primary underline underline-offset-2" onClick={() => setAba(campo.includes(".") ? "comercial" : "conta")}>Ver em {campo.includes(".") ? "Comercial" : "Minha conta"}</button></p>)}</div>}
      <EstruturaConfiguracoes {...(podeConsultarConfiguracoesGerais ? { value: abaAtiva, onValueChange: setAba } : {})} className="gap-4">
        {podeConsultarConfiguracoesGerais && <TabsList aria-label="Seções de configurações" className="h-auto max-w-full self-start">
          {podeConsultarConfiguracoesGerais && <TabsTrigger value="comercial" className="h-8 text-[13px]">Comercial</TabsTrigger>}
          <TabsTrigger value="parceiros" className="h-8 text-[13px]">Instituições parceiras</TabsTrigger>
          <TabsTrigger value="conta" className="h-8 text-[13px]">Minha conta e aparência</TabsTrigger>
        </TabsList>}
        {podeConsultarConfiguracoesGerais && <TabsContent value="comercial" forceMount hidden={abaAtiva !== "comercial"} className="min-w-0 data-[state=inactive]:hidden">
          <div className="grid items-start gap-4 lg:grid-cols-2">
            <div className="min-w-0 space-y-4">
        {podeConsultarConfiguracoesGerais && configuracoesCarregadas && (
          <fieldset className="min-w-0" disabled={!podeAlterarConfiguracoesGerais || salvando}>
          <Card className="gap-4 p-4">
          <div className="flex items-start gap-3">
            <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
              <Building2 className="text-muted-foreground size-4" />
            </div>

            <div>
              <h3 className="text-[14px] font-semibold">
                Concessionária
              </h3>

              <p className="text-muted-foreground mt-0.5 text-[12px]">
                Dados institucionais
                utilizados pelo
                sistema
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5 sm:col-span-2">
              <Label htmlFor="config-nome-empresa">
                Nome da
                concessionária
              </Label>
              {mensagemCampo("concessionaria.nome")}

              <Input
                id="config-nome-empresa"
                {...validacao("concessionaria.nome")}
                value={
                  configuracoes
                    .concessionaria
                    .nome
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "nome",
                    e.target.value
                  )
                }
                placeholder="Nome da concessionária"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-cnpj">
                CNPJ
              </Label>
              {mensagemCampo("concessionaria.cnpj")}

              <Input
                id="config-cnpj"
                {...validacao("concessionaria.cnpj")}
                value={
                  configuracoes
                    .concessionaria
                    .cnpj
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "cnpj",
                    mascaraCNPJ(
                      e.target.value
                    )
                  )
                }
                placeholder="00.000.000/0000-00"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-telefone">
                Telefone
              </Label>
              {mensagemCampo("concessionaria.telefone")}

              <Input
                id="config-telefone"
                {...validacao("concessionaria.telefone")}
                value={
                  configuracoes
                    .concessionaria
                    .telefone
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "telefone",
                    mascaraTelefone(
                      e.target.value
                    )
                  )
                }
                placeholder="(00) 00000-0000"
              />
            </div>

            <div className="space-y-1.5 sm:col-span-2">
              <Label htmlFor="config-email-empresa">
                E-mail
              </Label>
              {mensagemCampo("concessionaria.email")}

              <Input
                id="config-email-empresa"
                {...validacao("concessionaria.email")}
                type="email"
                value={
                  configuracoes
                    .concessionaria
                    .email
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "email",
                    e.target.value
                  )
                }
                placeholder="contato@empresa.com.br"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-cidade">
                Cidade
              </Label>
              {mensagemCampo("concessionaria.cidade")}

              <Input
                id="config-cidade"
                {...validacao("concessionaria.cidade")}
                value={
                  configuracoes
                    .concessionaria
                    .cidade
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "cidade",
                    e.target.value
                  )
                }
                placeholder="Cidade"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-uf">
                UF
              </Label>
              {mensagemCampo("concessionaria.uf")}

              <Input
                id="config-uf"
                {...validacao("concessionaria.uf")}
                value={
                  configuracoes
                    .concessionaria
                    .uf
                }
                onChange={(e) =>
                  alterarConcessionaria(
                    "uf",
                    e.target.value
                      .replace(
                        /[^A-Za-z]/g,
                        ""
                      )
                      .toUpperCase()
                      .slice(0, 2)
                  )
                }
                placeholder="MG"
                maxLength={2}
              />
            </div>
          </div>
        </Card>
        </fieldset>
        )}
        {podeConsultarConfiguracoesGerais && configuracoesCarregadas && (
          <fieldset className="min-w-0" disabled={!podeAlterarConfiguracoesGerais || salvando}>
          <Card className="gap-4 p-4">
          <div className="flex items-start gap-3">
            <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
              <WalletCards className="text-muted-foreground size-4" />
            </div>

            <div>
              <h3 className="text-[14px] font-semibold">
                Financeiro
              </h3>

              <p className="text-muted-foreground mt-0.5 text-[12px]">
                Parâmetros usados em
                comissões e
                financiamentos
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="config-dia-comissao">
                Dia de pagamento das
                comissões
              </Label>
              {mensagemCampo("financeiro.dia_pagamento_comissao")}

              <Input
                id="config-dia-comissao"
                {...validacao("financeiro.dia_pagamento_comissao")}
                type="number"
                min={1}
                max={31}
                value={
                  configuracoes
                    .financeiro
                    .diaPagamentoComissao
                }
                onChange={(e) =>
                  alterarFinanceiro(
                    "diaPagamentoComissao",
                    e.target.value
                  )
                }
              />

              <p className="text-muted-foreground text-[11px]">
                Dia padrão para
                vencimento das
                comissões.
              </p>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-prazo-parcela">
                Primeira parcela
              </Label>
              {mensagemCampo("financeiro.prazo_primeira_parcela")}

              <div className="relative">
                <Input
                  id="config-prazo-parcela"
                  {...validacao("financeiro.prazo_primeira_parcela")}
                  type="number"
                  min={1}
                  max={365}
                  value={
                    configuracoes
                      .financeiro
                      .prazoPrimeiraParcela
                  }
                  onChange={(e) =>
                    alterarFinanceiro(
                      "prazoPrimeiraParcela",
                      e.target.value
                    )
                  }
                  className="pr-14"
                />

                <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                  dias
                </span>
              </div>

              <p className="text-muted-foreground text-[11px]">
                Prazo máximo de 1 a 365 dias para a primeira parcela, sempre depois de hoje.
              </p>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-desconto-parcela">
                Desconto na 1ª parcela
              </Label>
              {mensagemCampo("financeiro.desconto_primeira_parcela")}

              <div className="relative">
                <Input
                  id="config-desconto-parcela"
                  {...validacao("financeiro.desconto_primeira_parcela")}
                  inputMode="decimal"
                  value={configuracoes.financeiro.descontoPrimeiraParcela}
                  onChange={(e) =>
                    alterarFinanceiro(
                      "descontoPrimeiraParcela",
                      mascaraPercentual(e.target.value)
                    )
                  }
                  className="pr-8"
                />

                <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                  %
                </span>
              </div>

              <p className="text-muted-foreground text-[11px]">
                De 0% a 10%, custeado pela loja. Vale para os novos financiamentos.
              </p>
            </div>
          </div>
        </Card>
        </fieldset>
        )}
            </div>
            <div className="min-w-0 space-y-4">
        {podeConsultarConfiguracoesGerais && configuracoesCarregadas && (
          <fieldset className="min-w-0" disabled={!podeAlterarConfiguracoesGerais || salvando}>
          <Card className="gap-4 p-4">
          <div className="flex items-start gap-3">
            <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
              <BadgePercent className="text-muted-foreground size-4" />
            </div>

            <div>
              <h3 className="text-[14px] font-semibold">
                Preferências
                comerciais
              </h3>

              <p className="text-muted-foreground mt-0.5 text-[12px]">
                Parâmetros padrão
                utilizados nas
                negociações
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="config-comissao">
                Comissão padrão
              </Label>
              {mensagemCampo("comercial.comissao_padrao")}

              <div className="relative">
                <Input
                  id="config-comissao"
                  {...validacao("comercial.comissao_padrao")}
                  value={
                    configuracoes
                      .comercial
                      .comissaoPadrao
                  }
                  onChange={(e) =>
                    alterarComercial(
                      "comissaoPadrao",
                      mascaraPercentual(
                        e.target.value
                      )
                    )
                  }
                  className="pr-8"
                  inputMode="decimal"
                  disabled={!podeAlterarConfiguracoesGerais}
                />

                <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                  %
                </span>
              </div>

              <p className="text-muted-foreground text-[11px]">
                Aplicada como
                sugestão ao cadastrar
                novos vendedores.
              </p>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-desconto">
                Limite de desconto
              </Label>
              {mensagemCampo("comercial.limite_desconto")}

              <div className="relative">
                <Input
                  id="config-desconto"
                  {...validacao("comercial.limite_desconto")}
                  value={
                    configuracoes
                      .comercial
                      .limiteDesconto
                  }
                  onChange={(e) =>
                    alterarComercial(
                      "limiteDesconto",
                      mascaraPercentual(
                        e.target.value
                      )
                    )
                  }
                  className="pr-8"
                  inputMode="decimal"
                />

                <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                  %
                </span>
              </div>

              <p className="text-muted-foreground text-[11px]">
                Limite máximo permitido em vendas à vista.
                Somente administradores podem alterar este valor.
              </p>
            </div>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            {([ ["comissao_maxima", "Comissão máxima (%)"], ["venda_dias_retroativos", "Dias permitidos para venda retroativa"], ["venda_acrescimo_maximo", "Acréscimo máximo sobre o veículo (%)"], ["prazo_reserva_dias", "Prazo padrão da reserva (dias)"] ] as const).map(([campo, rotulo]) => <div key={campo} className="space-y-1.5">
              <Label htmlFor={`config-${campo}`}>{rotulo}</Label>
              <Input id={`config-${campo}`} {...validacao(`comercial.${campo}`)} value={configuracoes.comercial[campo]} inputMode={campo === "venda_dias_retroativos" || campo === "prazo_reserva_dias" ? "numeric" : "decimal"} onChange={e => alterarComercial(campo, e.target.value)} />
              {mensagemCampo(`comercial.${campo}`)}
            </div>)}
          </div>
        </Card>
        </fieldset>
        )}
        {podeConsultarConfiguracoesGerais && configuracoesCarregadas && <fieldset className="min-w-0" disabled={!podeAlterarConfiguracoesGerais || salvando || !configuracoesCarregadas}><Card className="gap-4 p-4">
          <h3 className="text-[14px] font-semibold">Limites de consórcio</h3>
          <p className="text-muted-foreground text-[12px]">Percentuais sobre a carta. Somente administradores podem alterar. Os novos limites serão validados pelo servidor nas próximas operações.</p>
          {([ ["lance_fixo_minimo", "Lance fixo mínimo (%)"], ["lance_fixo_maximo", "Lance fixo máximo (%)"], ["lance_embutido_maximo", "Lance embutido máximo (%)"], ["desconto_primeira_parcela", "Desconto na 1ª parcela (%)"] ] as const).map(([campo, rotulo]) => <div key={campo} className="space-y-2"><Label htmlFor={`consorcio-${campo}`}>{rotulo}</Label><Input id={`consorcio-${campo}`} inputMode="decimal" {...validacao(`consorcio.${campo}`)} value={configuracoes.consorcio[campo]} onChange={event => {
            limparErro(`consorcio.${campo}`)
            setConfiguracoes(atual => ({ ...atual, consorcio: { ...atual.consorcio, [campo]: mascaraPercentual(event.target.value) } }))
            setNegocioAlterado(true)
          }} />{mensagemCampo(`consorcio.${campo}`)}{campo === "desconto_primeira_parcela" && <p className="text-muted-foreground text-[11px]">De 0% a 10%, custeado pela loja. Vale para as novas cotas.</p>}</div>)}
        </Card></fieldset>}
            </div>
          </div>
        </TabsContent>}
        {podeConsultarConfiguracoesGerais && <TabsContent value="parceiros" className="min-w-0"><InstituicoesParceiras podeEditar={podeAlterarConfiguracoesGerais} /></TabsContent>}
        <ConteudoConta value="conta" {...(podeConsultarConfiguracoesGerais ? { forceMount: true, hidden: abaAtiva !== "conta" } : {})} className="min-w-0 data-[state=inactive]:hidden">
          <div className="grid items-start gap-4 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <fieldset className="min-w-0" disabled={salvando || salvandoSenha}><Card className="gap-4 p-4">
          <div className="flex items-start gap-3">
            <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
              <UserRound className="text-muted-foreground size-4" />
            </div>

            <div>
              <h3 className="text-[14px] font-semibold">
                Minha conta
              </h3>

              <p className="text-muted-foreground mt-0.5 text-[12px]">
                Dados do usuário
                autenticado no
                AutoSystem
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="config-conta-nome">
                Nome de exibição
              </Label>
              {mensagemCampo("nome")}

              <Input
                id="config-conta-nome"
                {...validacao("nome")}
                value={nomeConta}
                onChange={(e) =>
                  alterarNomeConta(
                    e.target.value
                  )
                }
                placeholder="Nome do usuário"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="config-conta-email">
                E-mail
              </Label>
              {mensagemCampo("email")}

              <Input
                id="config-conta-email"
                {...validacao("email")}
                type="email"
                value={emailConta}
                onChange={(e) =>
                  alterarEmailConta(
                    e.target.value
                  )
                }
                placeholder="usuario@empresa.com.br"
              />
            </div>

            <div className="space-y-1.5 sm:col-span-2">
              <Label>
                Perfil de acesso
              </Label>

              <div className="bg-muted/50 flex h-9 items-center rounded-md border px-3">
                <span className="text-[13px] font-medium">
                  {usuario
                    ? rotuloPerfil(
                        usuario.perfil
                      )
                    : "—"}
                </span>
              </div>

              <p className="text-muted-foreground text-[11px]">
                O perfil de acesso é
                definido pelo
                cadastro do usuário
                e não pode ser
                alterado pela própria
                conta.
              </p>
            </div>

            <div className="sm:col-span-2">
              {!alterandoSenha ? (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() =>
                    setAlterandoSenha(
                      true
                    )
                  }
                >
                  <KeyRound className="size-4" />
                  Alterar senha
                </Button>
              ) : (
                <div className="space-y-4 rounded-lg border p-4">
                  <div>
                    <p className="text-[13px] font-semibold">
                      Alterar senha
                    </p>

                    <p className="text-muted-foreground mt-0.5 text-[11px]">
                      Informe a senha
                      atual e escolha
                      uma nova senha
                      com pelo menos 6
                      caracteres.
                    </p>
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="senha-atual">
                      Senha atual
                    </Label>
                    {mensagemCampo("senha_atual")}

                    <div className="relative">
                      <Input
                        id="senha-atual"
                        {...validacao("senha_atual")}
                        type={
                          mostrarSenhaAtual
                            ? "text"
                            : "password"
                        }
                        value={
                          senhaAtual
                        }
                        onChange={(e) => { setSenhaAtual(e.target.value); limparErro("senha_atual") }}
                        autoComplete="current-password"
                        className="pr-10"
                      />

                      <button
                        type="button"
                        aria-label={
                          mostrarSenhaAtual
                            ? "Ocultar senha"
                            : "Mostrar senha"
                        }
                        onClick={() =>
                          setMostrarSenhaAtual(
                            (atual) =>
                              !atual
                          )
                        }
                        className="text-muted-foreground hover:text-foreground absolute top-1/2 right-3 -translate-y-1/2"
                      >
                        {mostrarSenhaAtual ? (
                          <EyeOff className="size-4" />
                        ) : (
                          <Eye className="size-4" />
                        )}
                      </button>
                    </div>
                  </div>

                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="space-y-1.5">
                      <Label htmlFor="nova-senha">
                        Nova senha
                      </Label>
                      {mensagemCampo("nova_senha")}

                      <div className="relative">
                        <Input
                          id="nova-senha"
                          {...validacao("nova_senha")}
                          type={
                            mostrarNovaSenha
                              ? "text"
                              : "password"
                          }
                          value={
                            novaSenha
                          }
                          onChange={(e) => { setNovaSenha(e.target.value); limparErro("nova_senha") }}
                          autoComplete="new-password"
                          className="pr-10"
                        />

                        <button
                          type="button"
                          aria-label={
                            mostrarNovaSenha
                              ? "Ocultar senha"
                              : "Mostrar senha"
                          }
                          onClick={() =>
                            setMostrarNovaSenha(
                              (atual) =>
                                !atual
                            )
                          }
                          className="text-muted-foreground hover:text-foreground absolute top-1/2 right-3 -translate-y-1/2"
                        >
                          {mostrarNovaSenha ? (
                            <EyeOff className="size-4" />
                          ) : (
                            <Eye className="size-4" />
                          )}
                        </button>
                      </div>
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="confirmar-senha">
                        Confirmar nova
                        senha
                      </Label>

                      <div className="relative">
                        <Input
                          id="confirmar-senha"
                          type={
                            mostrarConfirmacao
                              ? "text"
                              : "password"
                          }
                          value={
                            confirmarSenha
                          }
                          onChange={(e) =>
                            setConfirmarSenha(
                              e.target
                                .value
                            )
                          }
                          autoComplete="new-password"
                          className="pr-10"
                        />

                        <button
                          type="button"
                          aria-label={
                            mostrarConfirmacao
                              ? "Ocultar senha"
                              : "Mostrar senha"
                          }
                          onClick={() =>
                            setMostrarConfirmacao(
                              (atual) =>
                                !atual
                            )
                          }
                          className="text-muted-foreground hover:text-foreground absolute top-1/2 right-3 -translate-y-1/2"
                        >
                          {mostrarConfirmacao ? (
                            <EyeOff className="size-4" />
                          ) : (
                            <Eye className="size-4" />
                          )}
                        </button>
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <Button
                      type="button"
                      size="sm"
                      onClick={
                        salvarNovaSenha
                      }
                    >
                      <KeyRound className="size-4" />
                      Salvar nova
                      senha
                    </Button>

                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={
                        cancelarAlteracaoSenha
                      }
                    >
                      Cancelar
                    </Button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </Card></fieldset>
        <Card className="min-w-0 p-4">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="flex items-start gap-3">
              <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
                <Monitor className="text-muted-foreground size-4" />
              </div>

              <div>
                <h3 className="text-[14px] font-semibold">
                  Aparência
                </h3>

                <p className="text-muted-foreground mt-0.5 text-[12px]">
                  Aparência da
                  interface neste
                  dispositivo
                </p>
              </div>
            </div>

            <Segmented
              aria-label="Tema da aplicação"
              valor={tema}
              onChange={trocarTema}
              opcoes={[
                {
                  valor: "light",
                  rotulo: "Claro",
                  icone: Sun,
                },
                {
                  valor: "dark",
                  rotulo: "Escuro",
                  icone: Moon,
                },
                {
                  valor: "system",
                  rotulo: "Sistema",
                  icone: Monitor,
                },
              ]}
            />
          </div>

          <div className="rounded-lg border p-3">
            <p className="text-[13px] font-medium">
              Tema da interface
            </p>

            <p className="text-muted-foreground mt-1 text-[11px]">
              Esta preferência já é
              salva automaticamente
              no navegador e é a
              mesma utilizada pelo
              seletor da barra
              lateral.
            </p>
          </div>
        </Card>
          </div>
          {!podeConsultarConfiguracoesGerais && <div className="mt-4"><InstituicoesParceiras podeEditar={false} /></div>}
        </ConteudoConta>
      </EstruturaConfiguracoes>

    </div>
  )
}
