import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useLimitesCadastro } from "@/components/use-limites-cadastro"
import { erroPrimeiraParcela, somarDiasISO } from "@/lib/validacoes-cadastro"
import { hojeISO } from "@/lib/format"
import { useEffect, useLayoutEffect, useRef, useState } from "react"
import { Plus, UserPlus, X } from "lucide-react"
import { toast } from "sonner"

import { useAuth } from "@/auth-context"

import {
  ClienteForm,
  clienteVazio,
  type ClienteFormDados,
} from "@/features/clientes/cliente-form"
import { ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
import { Button } from "@/components/ui/button"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { Input } from "@/components/ui/input"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"
import { PARCELAS_FINANCIAMENTO } from "@/lib/opcoes"
import { clientesApi } from "@/api/clientes"
import { financeiroApi } from "@/api/financeiro"
import { ApiError } from "@/api/client"
import type { FinanciamentoEntrada } from "@/api/tipos"
import { taxaMensalContratual } from "@/lib/financeiro"
import { atualizarFinanciamentos, mensagemErro, useOpcoesFinanciamento, useSimulacao } from "./use-financiamentos"
import {
  mascaraMoeda,
  moeda,
  numeroParaMascaraMoeda,
  valorDaMascaraMoeda,
} from "@/lib/format"

type Props = {
  aberto: boolean
  onOpenChange: (aberto: boolean) => void
}

function mascaraTaxa(valor: string) {
  const limpo = valor
    .replace(/[^\d,.]/g, "")
    .replace(/\./g, ",")

  const partes = limpo.split(",")

  if (partes.length <= 1) {
    return partes[0]?.slice(0, 2) ?? ""
  }

  return `${partes[0]?.slice(0, 2) ?? ""},${partes
    .slice(1)
    .join("")}`
}

export function FinanciamentoSheet({
  aberto,
  onOpenChange,
}: Props) {
  const { usuario } = useAuth()
  const limites = useLimitesCadastro(aberto)
  const vendedorAutenticado = usuario?.perfil === "vendedor"
  const { clientes, veiculos, vendedores, bancos, adicionarCliente, carregando, erro, recarregar } = useOpcoesFinanciamento(aberto, !vendedorAutenticado)
  const [salvando, setSalvando] = useState(false)
  const [salvandoCliente, setSalvandoCliente] = useState(false)
  const trava = useRef(false)
  const tentativaContrato = useRef(0)
  useLayoutEffect(() => {
    tentativaContrato.current++
    trava.current = false
    setSalvando(false)
    return () => { tentativaContrato.current++ }
  }, [aberto])
  const travaCliente = useRef(false)
  const [clienteId, setClienteId] =
    useState("")
  const [veiculoId, setVeiculoId] =
    useState("")
  const [vendedorId, setVendedorId] =
    useState("")
  const [bancoId, setBancoId] =
    useState("")
  const [valorVeiculo, setValorVeiculo] =
    useState("")
  const [entrada, setEntrada] =
    useState("")
  const [parcelas, setParcelas] =
    useState("")
  const [taxaMensal, setTaxaMensal] =
    useState("")
  const [inicio, setInicio] =
    useState(somarDiasISO(hojeISO(), 1))
  const [status, setStatus] =
    useState<NonNullable<FinanciamentoEntrada["status"]>>(
      "em_analise"
    )

  const [
    cadastroRapido,
    setCadastroRapido,
  ] = useState(false)

  const [novoCliente, setNovoCliente] =
    useState<ClienteFormDados>(
      clienteVazio
    )

  const [errosCliente, setErrosCliente] = useErrosFormulario({ ...novoCliente, nome: `${novoCliente.nome} ${novoCliente.sobrenome ?? ""}` })
  const clienteAtual = useRef(novoCliente)
  const tentativaCliente = useRef(0)
  useLayoutEffect(() => { clienteAtual.current = novoCliente }, [novoCliente])
  useLayoutEffect(() => {
    tentativaCliente.current++
    travaCliente.current = false
    setSalvandoCliente(false)
    return () => { tentativaCliente.current++ }
  }, [aberto, cadastroRapido])
  const [erros, setErros] = useErrosFormulario({
    cliente_id: clienteId, veiculo_id: veiculoId, vendedor: vendedorId, banco_id: bancoId,
    valor_veiculo: valorVeiculo, entrada, parcelas, taxa_mensal: taxaMensal, inicio, status,
  })

  const valorVeiculoNumero =
    valorDaMascaraMoeda(valorVeiculo)

  const entradaNumero =
    valorDaMascaraMoeda(entrada)

  const parcelasNumero =
    Number(parcelas)

  const taxaMensalDecimal = taxaMensalContratual(taxaMensal)
  const taxaMensalPercentual = taxaMensalDecimal * 100
  const erroTaxa = taxaMensal && !Number.isFinite(taxaMensalDecimal)
    ? "Informe uma taxa válida com até quatro casas decimais no percentual."
    : undefined

  const { sim: simulacao, erro: erroSimulacao, carregando: simulando, recarregar: repetirSimulacao } = useSimulacao(aberto, {
    valor_veiculo: valorVeiculoNumero, entrada: entradaNumero, parcelas: parcelasNumero, taxa_mensal: taxaMensalDecimal,
  }, Boolean(valorVeiculo && parcelas && taxaMensal) && Number.isFinite(taxaMensalDecimal))

  useEffect(() => {
    if (!aberto) return

    setClienteId("")
    setVeiculoId("")
    setVendedorId("")
    setErros({})
    setBancoId("")
    setValorVeiculo("")
    setEntrada("")
    setParcelas("")
    setTaxaMensal("")
    setInicio(somarDiasISO(hojeISO(), 1))
    setStatus("em_analise")
    setCadastroRapido(false)
    setNovoCliente(clienteVazio)
    setErrosCliente({})
  }, [aberto, vendedorAutenticado, setErros, setErrosCliente])

  function escolherVeiculo(id: string) {
    setVeiculoId(id)
    const veiculo = veiculos.find((v) => v.id === Number(id))
    if (veiculo) setValorVeiculo(numeroParaMascaraMoeda(veiculo.preco))
  }

  async function salvarClienteRapido() {
    if (!aberto || !cadastroRapido || travaCliente.current) return
    const origem = geracaoDaSessao()
    const tentativa = ++tentativaCliente.current
    const enviado = novoCliente
    const vigente = () => tentativaCliente.current === tentativa && pertenceASessaoAtual(origem)
    travaCliente.current = true
    setSalvandoCliente(true)
    try {
      const cliente = await clientesApi.criar({
        nome: `${novoCliente.nome.trim()} ${novoCliente.sobrenome?.trim() ?? ""}`.trim(),
        cpf: novoCliente.cpf.trim(), telefone: novoCliente.telefone.trim(), email: novoCliente.email.trim() || null,
      })
      if (!vigente()) return
      adicionarCliente(cliente)
      setClienteId(String(cliente.id))
      setCadastroRapido(false)
      setNovoCliente(clienteVazio)
      toast.success("Cliente cadastrado", { description: `${cliente.nome} foi selecionado no financiamento.` })
    } catch (e) {
      if (!vigente()) return
      if (e instanceof ApiError) {
        const campos = Object.fromEntries(Object.entries(e.campos).filter(([campo]) => {
          const dependencias = campo === "nome" ? ["nome", "sobrenome"] : [campo]
          return dependencias.every(chave => clienteAtual.current[chave as keyof ClienteFormDados] === enviado[chave as keyof ClienteFormDados])
        }))
        setErrosCliente(atuais => ({ ...atuais, ...campos }))
      }
      toast.error(mensagemErro(e))
    } finally { if (vigente()) { travaCliente.current = false; setSalvandoCliente(false) } }
  }

  async function salvar() {
    if (!aberto || trava.current || travaCliente.current || !simulacao || !limites.dados) return
    const origem = geracaoDaSessao()
    const tentativa = ++tentativaContrato.current
    const vigente = () => tentativaContrato.current === tentativa && pertenceASessaoAtual(origem)
    const selecao: Record<string, string> = {}
    if (!clienteId) selecao.cliente_id = "Selecione um cliente."
    if (!veiculoId) selecao.veiculo_id = "Selecione um veículo."
    if (!bancoId) selecao.banco_id = "Selecione o banco parceiro."
    const mensagemInicio = erroPrimeiraParcela(inicio, hojeISO(), limites.dados.financeiro.prazo_primeira_parcela)
    if (mensagemInicio) selecao.inicio = mensagemInicio
    if (Object.keys(selecao).length) { setErros(atuais => ({ ...atuais, ...selecao })); return }
    trava.current = true
    setSalvando(true)
    try {
      const resultado = await financeiroApi.financiamentos.criar({
        cliente_id: Number(clienteId), veiculo_id: Number(veiculoId),
        vendedor: vendedorAutenticado ? null : vendedores.find((v) => v.id === Number(vendedorId))?.nome ?? null,
        banco_id: Number(bancoId), valor_veiculo: valorVeiculoNumero, entrada: entradaNumero,
        valor_financiado: simulacao.financiado, parcelas: parcelasNumero,
        taxa_mensal: taxaMensalDecimal, inicio, status,
      })
      if (!vigente()) return
      atualizarFinanciamentos()
      toast.success("Financiamento cadastrado", { description: `Contrato #${String(resultado.id).padStart(4, "0")} · ${resultado.parcelas}× de ${moeda(resultado.valor_parcela)}` })
      onOpenChange(false)
    } catch (e) {
      if (!vigente()) return
      if (e instanceof ApiError) setErros(atuais => ({ ...atuais, ...e.campos }))
      toast.error(mensagemErro(e))
    } finally { if (vigente()) { trava.current = false; setSalvando(false) } }
  }

  return (
    <Sheet
      open={aberto}
      onOpenChange={(v) => { if (!salvando && !salvandoCliente) onOpenChange(v) }}
    >
      <SheetContent className="w-full overflow-y-auto sm:max-w-xl">
        <SheetHeader>
          <SheetTitle>
            Novo financiamento
          </SheetTitle>

          <SheetDescription>
            Cadastre a proposta e simule
            automaticamente as parcelas pela
            Tabela Price.
          </SheetDescription>
        </SheetHeader>

        <fieldset disabled={salvando || salvandoCliente || carregando} className="space-y-6 px-4 py-6">
          {!limites.dados && !limites.erro && <p role="status">Consultando prazo administrativo...</p>}
          {limites.erro && <div role="alert">{limites.erro}<Button onClick={limites.recarregar}>Tentar novamente</Button></div>}
          {limites.dados && <p>Primeira parcela: depois de hoje e em até {limites.dados.financeiro.prazo_primeira_parcela} dias.</p>}
          {carregando && <p role="status">Carregando clientes, veículos e vendedores...</p>}
          {erro && <div role="alert">{erro}<Button onClick={recarregar}>Tentar novamente</Button></div>}
          {simulando && <p role="status">Simulando no servidor...</p>}
          {(erroSimulacao || Object.keys(erros).length > 0) && <div role="alert" className="text-destructive text-sm">
            {erroSimulacao?.mensagem}
            {erroSimulacao && <Button variant="outline" onClick={repetirSimulacao}>Tentar novamente</Button>}
            {Object.entries({ ...erroSimulacao?.campos, ...erros }).map(([campo, mensagem]) => <p key={campo}>{campo}: {mensagem}</p>)}
          </div>}
          <section className="space-y-4">
            <div>
              <h3 className="text-sm font-semibold">
                Cliente e veículo
              </h3>

              <p className="text-muted-foreground mt-1 text-xs">
                Selecione quem está financiando e
                o veículo vinculado ao contrato.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label htmlFor="fin-cliente_id" className="text-sm font-medium">
                  Cliente
                </label>
                {(erros.cliente_id ?? erroSimulacao?.campos.cliente_id) && <p id="fin-cliente_id-erro" className="text-destructive text-xs">{erros.cliente_id ?? erroSimulacao?.campos.cliente_id}</p>}

                <select
                  id="fin-cliente_id" aria-describedby="fin-cliente_id-erro" aria-invalid={Boolean(erros.cliente_id ?? erroSimulacao?.campos.cliente_id)}
                  value={clienteId}
                  onChange={(e) =>
                    setClienteId(
                      e.target.value
                    )
                  }
                  className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="">
                    Selecione
                  </option>

                  {clientes.map(
                    (cliente) => (
                      <option
                        key={cliente.id}
                        value={cliente.id}
                      >
                        {cliente.nome}
                      </option>
                    )
                  )}
                </select>
              </div>

              <div className="space-y-2">
                <label htmlFor="fin-veiculo_id" className="text-sm font-medium">
                  Veículo
                </label>
                {(erros.veiculo_id ?? erroSimulacao?.campos.veiculo_id) && <p id="fin-veiculo_id-erro" className="text-destructive text-xs">{erros.veiculo_id ?? erroSimulacao?.campos.veiculo_id}</p>}

                <select
                  id="fin-veiculo_id" aria-describedby="fin-veiculo_id-erro" aria-invalid={Boolean(erros.veiculo_id ?? erroSimulacao?.campos.veiculo_id)}
                  value={veiculoId}
                  onChange={(e) =>
                    escolherVeiculo(
                      e.target.value
                    )
                  }
                  className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="">
                    Selecione
                  </option>

                  {veiculos.map(
                    (veiculo) => (
                      <option
                        key={veiculo.id}
                        value={veiculo.id}
                      >
                        {veiculo.marca}{" "}
                        {veiculo.modelo} ·{" "}
                        {veiculo.ano}
                      </option>
                    )
                  )}
                </select>
              </div>
            </div>

            <div className="space-y-2">
              <label htmlFor="fin-vendedor" className="text-sm font-medium">
                Vendedor responsável
              </label>
                {(erros.vendedor ?? erroSimulacao?.campos.vendedor) && <p id="fin-vendedor-erro" className="text-destructive text-xs">{erros.vendedor ?? erroSimulacao?.campos.vendedor}</p>}

              <select
                id="fin-vendedor" aria-describedby="fin-vendedor-erro" aria-invalid={Boolean(erros.vendedor ?? erroSimulacao?.campos.vendedor)}
                  value={vendedorId}
                onChange={(e) =>
                  setVendedorId(
                    e.target.value
                  )
                }
                disabled={vendedorAutenticado}
                className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm disabled:cursor-not-allowed disabled:opacity-70"
              >
                <option value="">
                  Selecione
                </option>

                {vendedores.map(
                  (vendedor) => (
                    <option
                      key={vendedor.id}
                      value={vendedor.id}
                    >
                      {vendedor.nome} ·{" "}
                      {vendedor.comissao.toLocaleString(
                        "pt-BR",
                        {
                          minimumFractionDigits: 1,
                          maximumFractionDigits: 2,
                        }
                      )}
                      %
                    </option>
                  )
                )}
              </select>

              {vendedorAutenticado && (
                <p className="text-muted-foreground text-xs">
                  O responsável é definido automaticamente pela sua conta.
                </p>
              )}
            </div>

            {!cadastroRapido ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="w-full sm:w-auto"
                onClick={() =>
                  setCadastroRapido(
                    true
                  )
                }
              >
                <UserPlus className="size-4" />
                Cadastrar cliente rápido
              </Button>
            ) : (
              <div className="bg-muted/30 space-y-4 rounded-lg border p-4">
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold">
                      Cadastro rápido de cliente
                    </p>

                    <p className="text-muted-foreground mt-0.5 text-xs">
                      O novo cliente será
                      selecionado automaticamente.
                    </p>
                  </div>

                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-sm"
                    aria-label="Fechar cadastro rápido"
                    onClick={() => {
                      setCadastroRapido(
                        false
                      )
                      setNovoCliente(
                        clienteVazio
                      )
                      setErrosCliente({})
                    }}
                  >
                    <X className="size-4" />
                  </Button>
                </div>

                <ClienteForm
                  dados={novoCliente}
                  onChange={(dados) => {
                    setNovoCliente(dados)
                  }}
                  erros={errosCliente}
                  compacto
                />

                <div className="flex justify-end">
                  <Button
                    type="button"
                    size="sm"
                    disabled={salvandoCliente || salvando}
                    onClick={
                      salvarClienteRapido
                    }
                  >
                    <Plus className="size-4" />
                    Salvar cliente
                  </Button>
                </div>
              </div>
            )}
          </section>

          <section className="space-y-4">
            <div>
              <h3 className="text-sm font-semibold">
                Instituição e contrato
              </h3>

              <p className="text-muted-foreground mt-1 text-xs">
                Banco parceiro, vencimento da 1ª
                parcela e situação da proposta.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2 sm:col-span-2">
                <label htmlFor="fin-banco" className="text-sm font-medium">
                  Banco parceiro
                </label>
                {(erros.banco_id ?? erroSimulacao?.campos.banco_id) && <p id="fin-banco-erro" className="text-destructive text-xs">{erros.banco_id ?? erroSimulacao?.campos.banco_id}</p>}
                {!carregando && !erro && bancos.length === 0 && <p className="text-muted-foreground text-xs">Nenhum banco parceiro ativo. Peça ao administrador para cadastrar em Configurações.</p>}

                <select
                  id="fin-banco" aria-describedby="fin-banco-erro" aria-invalid={Boolean(erros.banco_id ?? erroSimulacao?.campos.banco_id)}
                  value={bancoId}
                  onChange={(e) =>
                    setBancoId(
                      e.target.value
                    )
                  }
                  className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="">
                    Selecione um banco
                  </option>

                  {bancos.map(
                    (item) => (
                      <option
                        key={item.id}
                        value={item.id}
                      >
                        {item.nome}
                      </option>
                    )
                  )}
                </select>
              </div>

              <div className="space-y-2">
                <label htmlFor="fin-inicio" className="text-sm font-medium">
                  Vencimento da 1ª parcela
                </label>
                {(erros.inicio ?? erroSimulacao?.campos.inicio) && <p id="fin-inicio-erro" className="text-destructive text-xs">{erros.inicio ?? erroSimulacao?.campos.inicio}</p>}

                <Input
                  type="date"
                  id="fin-inicio" aria-describedby="fin-inicio-erro" aria-invalid={Boolean(erros.inicio ?? erroSimulacao?.campos.inicio)}
                  min={somarDiasISO(hojeISO(), 1)}
                  max={limites.dados ? somarDiasISO(hojeISO(), limites.dados.financeiro.prazo_primeira_parcela) : undefined}
                  value={inicio}
                  onChange={(e) =>
                    setInicio(
                      e.target.value
                    )
                  }
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="fin-status" className="text-sm font-medium">
                  Status
                </label>
                {(erros.status ?? erroSimulacao?.campos.status) && <p id="fin-status-erro" className="text-destructive text-xs">{erros.status ?? erroSimulacao?.campos.status}</p>}

                <select
                  id="fin-status" aria-describedby="fin-status-erro" aria-invalid={Boolean(erros.status ?? erroSimulacao?.campos.status)}
                  value={status}
                  onChange={(e) => {
                    const v = e.target.value
                    if (v === "em_analise" || v === "aprovado" || v === "aguardando_primeira_parcela") setStatus(v)
                  }}
                  className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="em_analise">
                    Em análise
                  </option>

                  <option value="aprovado">
                    Aprovado
                  </option>

                  <option value="aguardando_primeira_parcela">
                    Aguardando 1ª parcela
                  </option>

                </select>
              </div>
            </div>
          </section>

          <section className="space-y-4">
            <div>
              <h3 className="text-sm font-semibold">
                Valores
              </h3>

              <p className="text-muted-foreground mt-1 text-xs">
                O valor financiado é calculado
                automaticamente descontando a
                entrada.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label htmlFor="fin-valor_veiculo" className="text-sm font-medium">
                  Valor do veículo
                </label>
                {(erros.valor_veiculo ?? erroSimulacao?.campos.valor_veiculo) && <p id="fin-valor_veiculo-erro" className="text-destructive text-xs">{erros.valor_veiculo ?? erroSimulacao?.campos.valor_veiculo}</p>}

                <Input
                  inputMode="numeric"
                  id="fin-valor_veiculo" aria-describedby="fin-valor_veiculo-erro" aria-invalid={Boolean(erros.valor_veiculo ?? erroSimulacao?.campos.valor_veiculo)}
                  value={valorVeiculo}
                  onChange={(e) =>
                    setValorVeiculo(
                      mascaraMoeda(
                        e.target.value
                      )
                    )
                  }
                  placeholder="90.000,00"
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="fin-entrada" className="text-sm font-medium">
                  Entrada
                </label>

                <Input
                  inputMode="numeric"
                  id="fin-entrada" aria-describedby="fin-entrada-erro" aria-invalid={Boolean(erros.entrada ?? erroSimulacao?.campos.entrada)}
                  value={entrada}
                  onChange={(e) =>
                    setEntrada(
                      mascaraMoeda(
                        e.target.value
                      )
                    )
                  }
                  placeholder="20.000,00"
                />
                {(erros.entrada ?? erroSimulacao?.campos.entrada) && <p id="fin-entrada-erro" className="text-destructive text-xs">{erros.entrada ?? erroSimulacao?.campos.entrada}</p>}
              </div>
            </div>

            <div className="bg-muted/40 rounded-lg border p-4">
              <p className="text-muted-foreground text-xs">
                Valor financiado
              </p>

              <p className="mt-1 text-xl font-semibold">
                {simulacao ? moeda(simulacao.financiado) : "—"}
              </p>


            </div>
          </section>

          <section className="space-y-4">
            <div>
              <h3 className="text-sm font-semibold">
                Condições do financiamento
              </h3>

              <p className="text-muted-foreground mt-1 text-xs">
                Informe o prazo e a taxa mensal
                para calcular a prestação pela
                Tabela Price.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label htmlFor="fin-parcelas" className="text-sm font-medium">
                  Parcelas
                </label>
                {(erros.parcelas ?? erroSimulacao?.campos.parcelas) && <p id="fin-parcelas-erro" className="text-destructive text-xs">{erros.parcelas ?? erroSimulacao?.campos.parcelas}</p>}

                <select
                  id="fin-parcelas" aria-describedby="fin-parcelas-erro" aria-invalid={Boolean(erros.parcelas ?? erroSimulacao?.campos.parcelas)}
                  value={parcelas}
                  onChange={(e) =>
                    setParcelas(
                      e.target.value
                    )
                  }
                  className="bg-background border-input h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="">
                    Selecione
                  </option>

                  {PARCELAS_FINANCIAMENTO.map(
                    (quantidade) => (
                      <option
                        key={quantidade}
                        value={quantidade}
                      >
                        {quantidade} parcelas
                      </option>
                    )
                  )}
                </select>
              </div>

              <div className="space-y-2">
                <label htmlFor="fin-taxa_mensal" className="text-sm font-medium">
                  Taxa mensal (%)
                </label>
                {(erroTaxa ?? erros.taxa_mensal ?? erroSimulacao?.campos.taxa_mensal) && <p id="fin-taxa_mensal-erro" className="text-destructive text-xs">{erroTaxa ?? erros.taxa_mensal ?? erroSimulacao?.campos.taxa_mensal}</p>}

                <Input
                  inputMode="decimal"
                  id="fin-taxa_mensal" aria-describedby="fin-taxa_mensal-erro" aria-invalid={Boolean(erroTaxa ?? erros.taxa_mensal ?? erroSimulacao?.campos.taxa_mensal)}
                  value={taxaMensal}
                  onChange={(e) =>
                    setTaxaMensal(
                      mascaraTaxa(
                        e.target.value
                      )
                    )
                  }
                  placeholder="1,89"
                />

                <p className="text-muted-foreground text-xs">
                  Ex.: 1,89 para 1,89% ao mês.
                </p>
              </div>
            </div>

            {simulacao && (
              <div className="bg-primary/5 border-primary/10 space-y-3 rounded-lg border p-4">
                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">
                    Valor do veículo
                  </span>

                  <span className="font-medium">
                    {moeda(
                      valorVeiculoNumero
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">
                    Entrada
                  </span>

                  <span className="font-medium">
                    {moeda(
                      entradaNumero
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">
                    Valor financiado
                  </span>

                  <span className="font-medium">
                    {moeda(
                      simulacao.financiado
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">
                    Taxa mensal
                  </span>

                  <span className="font-medium">
                    {taxaMensalPercentual.toLocaleString(
                      "pt-BR",
                      {
                        minimumFractionDigits:
                          2,
                        maximumFractionDigits:
                          4,
                      }
                    )}
                    %
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">
                    Juros da simulação
                  </span>

                  <span className="font-medium">
                    {moeda(
                      simulacao.juros
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <span className="text-muted-foreground text-sm">CET anual</span>
                  <span className="font-medium">{(simulacao.cet_anual * 100).toLocaleString("pt-BR", { maximumFractionDigits: 2 })}%</span>
                </div>

                <div className="border-t pt-3">
                  <div className="flex items-center justify-between gap-4">
                    <span className="text-sm font-semibold">
                      Total das parcelas
                    </span>

                    <span className="text-base font-semibold">
                      {moeda(
                        simulacao.total
                      )}
                    </span>
                  </div>

                  <div className="mt-2 flex items-center justify-between gap-4">
                    <span className="text-muted-foreground text-sm">
                      {parcelasNumero} parcelas
                      de
                    </span>

                    <span className="text-primary font-semibold">
                      {moeda(
                        simulacao.parcela
                      )}
                    </span>
                  </div>
                </div>
              </div>
            )}

            {simulacao && (
              <ResumoPrimeiraParcela
                primeira={simulacao.primeira_parcela_com_desconto}
                demais={simulacao.parcela}
                desconto={simulacao.desconto_primeira_parcela}
                instituicao="banco"
                vencimento={inicio}
              />
            )}
          </section>

          <div className="bg-muted/40 rounded-lg border p-4">
            <p className="text-sm font-medium">
              Cálculo automático
            </p>

            <p className="text-muted-foreground mt-1 text-xs">
              O sistema calcula a prestação e o
              custo total a partir do valor
              financiado, taxa mensal e prazo
              selecionado.
            </p>
          </div>
        </fieldset>

        <SheetFooter className="border-t">
          <Button
            variant="outline"
            disabled={salvando || salvandoCliente}
            onClick={() =>
              onOpenChange(false)
            }
          >
            Cancelar
          </Button>

          <Button disabled={!limites.dados || salvando || salvandoCliente || carregando || !!erro || !simulacao} onClick={salvar}>
            Cadastrar financiamento
          </Button>
        </SheetFooter>
      </SheetContent>
    </Sheet>
  )
}
