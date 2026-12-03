import { erroNome, erroPrimeiraParcela, errosLimitesVenda, somarDiasISO } from "@/lib/validacoes-cadastro"
import { useCallback, useEffect, useRef, useState } from "react"
import {
  BadgePercent,
  Banknote,
  Check,
  ChevronsUpDown,
  Handshake,
  Landmark,
  UserPlus,
} from "lucide-react"
import { toast } from "sonner"

import { useAuth } from "@/auth-context"
import { Field } from "@/components/field"
import { ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
import { StatusDot } from "@/components/status-badge"
import { Button } from "@/components/ui/button"
import {
  Command,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from "@/components/ui/command"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/components/ui/popover"
import { VeiculoTile } from "@/components/veiculo-tile"
import { ApiError, clientesApi, configuracoesApi, consorciosApi, financeiroApi, funcionariosApi, parceirosApi, reservasApi, veiculosApi, vendasApi, type TipoPagamentoVenda, type ClienteDaVenda } from "@/api"
import { textoVencimento } from "@/features/estoque/reserva-helpers"
import { ResumoCreditoConsorcio } from "@/features/consorcios/resumo-credito-consorcio"
import { useSimulacao } from "@/features/financiamentos/use-financiamentos"
import { useLeituraVendas } from "./use-leitura-vendas"
import { useVendas } from "./vendas-context"
import { decimalNormalizado, errosDaVenda } from "./venda-contrato"
import {
  dataBR,
  hojeISO,
  iniciais,
  moeda,
  moedaCampo,
  paraNumero,
} from "@/lib/format"
import { mascaraMoeda } from "@/lib/format"
import { cn } from "@/lib/utils"

import { mascaraCPF, mascaraTelefone } from "@/lib/format"


const PARCELAS_FINANCIAMENTO = [12, 24, 36, 48, 60, 72]
const clienteVazio = { nome: "", cpf: "", telefone: "", email: "" }
type ClienteFormDados = typeof clienteVazio
type Erros = Partial<Record<string, string>>
function percentual(valor: number) { return valor.toFixed(2).replace(".", ",") + "%" }
function taxaParaNumero(valor: string) {
  // Um único separador decimal; entradas ambíguas ficam visíveis e não são enviadas.
  return /^\d+(?:[.,]\d+)?$/.test(valor.trim()) ? Number(valor.trim().replace(",", ".")) : NaN
}
function parcelaPrice(principal: number, taxa: number, n: number) { return taxa === 0 ? principal / n : principal * taxa / (1 - Math.pow(1 + taxa, -n)) }
function EstadoLeitura({ carregando, erro, repetir }: { carregando: boolean; erro?: string; repetir: () => void }) {
  return carregando ? <p role="status" className="text-muted-foreground text-sm">Carregando opções…</p> : erro ? <div role="alert"><p>{erro}</p><Button type="button" variant="outline" size="sm" onClick={repetir}>Tentar novamente</Button></div> : null
}
// Formulário exclusivo de Vendas: mantém máscaras sem mudar ClienteForm compartilhado.
function ClienteDaVendaForm({ dados, onChange, erros }: { dados: ClienteFormDados; onChange: (dados: ClienteFormDados, campo: keyof ClienteFormDados) => void; erros: Erros; compacto?: boolean }) {
  return <div className="grid gap-3 sm:grid-cols-2">{(["nome", "cpf", "telefone", "email"] as const).map((chave) => <Field key={chave} label={{ nome: "Nome completo", cpf: "CPF", telefone: "Telefone com DDD", email: "E-mail (opcional)" }[chave]} erro={erros[chave]}>{p => <Input {...p} value={dados[chave]} maxLength={chave === "telefone" ? 20 : chave === "cpf" ? 14 : 100} onChange={e => onChange({ ...dados, [chave]: chave === "cpf" ? mascaraCPF(e.target.value) : chave === "telefone" ? mascaraTelefone(e.target.value) : e.target.value }, chave)} />}</Field>)}</div>
}
export function VendaDialog(props: { aberto: boolean; onOpenChange: (valor: boolean) => void; veiculoInicialId: number | null }) {
  // Fechar desmonta leituras e estado do formulário; uma reabertura sempre começa sem dados antigos.
  return props.aberto ? <FormularioVenda {...props} /> : null
}
function FormularioVenda({ aberto, onOpenChange, veiculoInicialId }: { aberto: boolean; onOpenChange: (valor: boolean) => void; veiculoInicialId: number | null }) {
  const { usuario } = useAuth()
  const { aplicarVenda, invalidarLeituras, sessaoAtiva } = useVendas()
  const usuarioVendedor = usuario?.perfil === "vendedor"
  const [veiculoId, setVeiculoId] = useState<number | null>(veiculoInicialId)
  const [clienteId, setClienteId] = useState<number | null>(null)
  const [novoCliente, setNovoCliente] = useState(false)
  const [cliente, setCliente] = useState<ClienteFormDados>(clienteVazio)
  const [errosCliente, setErrosCliente] = useState<Erros>({})
  const [vendedorId, setVendedorId] = useState<number | null>(null)
  const [valor, setValor] = useState("")
  const [data, setData] = useState(hojeISO())
  const [formaPagamento, setFormaPagamento] = useState<TipoPagamentoVenda>("avista")
  const [financiamentoId, setFinanciamentoId] = useState<number | null>(null)
  const [modoFinanciamento, setModoFinanciamento] = useState<"existente" | "novo">("novo")
  const [bancoFinanciamento, setBancoFinanciamento] = useState("")
  const [entradaFinanciamento, setEntradaFinanciamento] = useState("")
  const [parcelasFinanciamento, setParcelasFinanciamento] = useState("48")
  const [taxaFinanciamento, setTaxaFinanciamento] = useState("1,89")
  const [inicioFinanciamento, setInicioFinanciamento] = useState("")
  const [consorcioId, setConsorcioId] = useState<number | null>(null)
  const [erros, setErros] = useState<Erros>({})
  const [erroGeral, setErroGeral] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [buscaVeiculo, setBuscaVeiculo] = useState(false)
  const [buscaCliente, setBuscaCliente] = useState(false)
  const [buscaVendedor, setBuscaVendedor] = useState(false)
  const trava = useRef(false)
  const montado = useRef(true)
  const inicialAplicado = useRef(false)
  useEffect(() => { montado.current = true; return () => { montado.current = false } }, [])
  const carregarBase = useCallback(async (signal: AbortSignal) => {
    const [veiculos, vendedores] = await Promise.all([veiculosApi.vendaveis(signal), funcionariosApi.listarVendedoresAtivos(signal)])
    return { veiculos, vendedores }
  }, [])
  const base = useLeituraVendas("referencias-venda", carregarBase)
  const carregarClientes = useCallback((signal: AbortSignal) => clientesApi.listar(undefined, signal), [])
  const leituraClientes = useLeituraVendas("clientes-venda", carregarClientes, !novoCliente)
  const carregarConfiguracao = useCallback((signal: AbortSignal) => configuracoesApi.obter(signal), [])
  const configuracao = useLeituraVendas("configuracao-venda", carregarConfiguracao)
  const existente = formaPagamento === "financiamento" && modoFinanciamento === "existente"
  const contratos = useLeituraVendas("contratos-venda", financeiroApi.financiamentos.listar, existente && !novoCliente)
  const financiamentoNovo = formaPagamento === "financiamento" && modoFinanciamento === "novo"
  const carregarBancos = useCallback((signal: AbortSignal) => parceirosApi.listar({ tipo: "banco", ativo: true }, signal), [])
  const bancos = useLeituraVendas("bancos-venda", carregarBancos, financiamentoNovo)
  const cotas = useLeituraVendas("cotas-venda", consorciosApi.listar, formaPagamento === "consorcio" && !novoCliente)
  const vendaveis = base.dados?.veiculos ?? []
  const clientes = leituraClientes.dados ?? []
  const vendedoresAtivos = base.dados?.vendedores ?? []
  const vendedorAutenticado = vendedoresAtivos.find(f => f.id === usuario?.funcionarioId)
  const vendedorSel = usuarioVendedor ? vendedorAutenticado : vendedoresAtivos.find(f => f.id === vendedorId)
  const veiculo = vendaveis.find(v => v.id === veiculoId)
  const clienteSel = clientes.find(c => c.id === clienteId)
  // Veículo reservado: só o cliente da reserva compra (docs/contrato-de-api.md). O vendedor recebe só as próprias
  // reservas; sem dado, a reserva é de outro vendedor e a API responde 409 para outro cliente.
  const veiculoReservado = veiculo?.status === "reservado"
  const carregarReserva = useCallback((signal: AbortSignal) => reservasApi.listar({ status: "ativa", veiculo_id: veiculoId ?? undefined }, signal), [veiculoId])
  const leituraReserva = useLeituraVendas(`reserva-venda:${veiculoId}`, carregarReserva, veiculoReservado)
  const reservaDoVeiculo = veiculoReservado ? leituraReserva.dados?.[0] : undefined
  // Pré-seleção única por reserva, ajustada no próprio render quando chega uma reserva nova
  // (padrão do React para estado que depende de dado anterior): depois a pessoa pode trocar o cliente.
  const [reservaAplicada, setReservaAplicada] = useState<number | null>(null)
  if (reservaDoVeiculo && reservaAplicada !== reservaDoVeiculo.id) {
    setReservaAplicada(reservaDoVeiculo.id)
    setNovoCliente(false); setClienteId(reservaDoVeiculo.cliente.id); setFinanciamentoId(null); setConsorcioId(null)
  }
  useEffect(() => {
    if (!inicialAplicado.current && veiculo) { inicialAplicado.current = true; setValor(moedaCampo(veiculo.preco)) }
  }, [veiculo])
  const valorNum = paraNumero(valor)
  const entradaFinanciamentoNum = paraNumero(entradaFinanciamento) ?? 0
  const parcelasFinanciamentoNum = Number(parcelasFinanciamento)
  const taxaFinanciamentoDecimal = taxaParaNumero(taxaFinanciamento) / 100
  const valorFinanciadoNovo = Math.max(0, (valorNum ?? 0) - entradaFinanciamentoNum)
  const valorParcelaNovo = valorFinanciadoNovo > 0 ? parcelaPrice(valorFinanciadoNovo, taxaFinanciamentoDecimal, parcelasFinanciamentoNum) : 0
  const totalFinanciamentoNovo = valorParcelaNovo * parcelasFinanciamentoNum
  const jurosEstimadosNovo = Math.max(0, totalFinanciamentoNovo - valorFinanciadoNovo)
  // A 1ª parcela com desconto vem do servidor, com o percentual atual das Configurações.
  const { sim: simulacaoNova } = useSimulacao(aberto, {
    valor_veiculo: valorNum ?? 0, entrada: entradaFinanciamentoNum, parcelas: parcelasFinanciamentoNum, taxa_mensal: taxaFinanciamentoDecimal,
  }, financiamentoNovo && (valorNum ?? 0) > 0 && Number.isFinite(taxaFinanciamentoDecimal))
  // Filtros orientam a UI. Regras comerciais e autorização continuam no servidor.
  const financiamentosCompativeis = (contratos.dados ?? []).filter(f => f.cliente_id === clienteId && f.veiculo_id === veiculoId && (f.status === "aprovado" || f.status === "aguardando_primeira_parcela"))
  const consorciosCompativeis = (cotas.dados ?? []).filter(c => c.cliente_id === clienteId && c.status === "contemplado" && (c.veiculo_id === null || c.veiculo_id === veiculoId))
  const financiamentoSelecionado = financiamentosCompativeis.find(f => f.id === financiamentoId)
  const consorcioSelecionado = consorciosCompativeis.find(c => c.id === consorcioId)
  const diferenca = veiculo && valorNum !== null ? valorNum - veiculo.preco : null
  const bloqueado = configuracao.carregando || !!configuracao.erro || !configuracao.dados || base.carregando || !!base.erro || (!novoCliente && (leituraClientes.carregando || !!leituraClientes.erro)) || (existente && (contratos.carregando || !!contratos.erro)) || (financiamentoNovo && (bancos.carregando || !!bancos.erro)) || (formaPagamento === "consorcio" && (cotas.carregando || !!cotas.erro))
  const salvar = async (evento: React.FormEvent) => {
    evento.preventDefault()
    if (trava.current || bloqueado) return
    const faltas: Erros = {}
    if (!veiculo) faltas.veiculo = "Selecione um veículo da API."
    if (!novoCliente && !clienteSel) faltas.cliente = "Selecione o cliente ou cadastre um novo."
    if (!usuarioVendedor && !vendedorSel) faltas.vendedor = "Selecione um vendedor ativo."
    if (valorNum === null || !Number.isFinite(valorNum)) faltas.valor = "Informe o valor da venda."
    if (financiamentoNovo && !bancoFinanciamento) faltas.banco = "Selecione o banco parceiro."
    if (financiamentoNovo && !Number.isFinite(taxaFinanciamentoDecimal)) faltas.taxa = "Informe uma taxa válida."
    if (!data) faltas.data = "Informe a data da venda."
    if (existente && (novoCliente || !financiamentoSelecionado)) faltas.pagamento = "Selecione um cliente cadastrado e um financiamento da API."
    if (formaPagamento === "consorcio" && (novoCliente || !consorcioSelecionado)) faltas.pagamento = "Selecione um cliente cadastrado e uma cota da API."
    if (configuracao.dados && veiculo) Object.assign(faltas, errosLimitesVenda(data, valorNum, veiculo.preco, hojeISO(), configuracao.dados.comercial.venda_dias_retroativos, configuracao.dados.comercial.venda_acrescimo_maximo))
    if (formaPagamento === "financiamento" && modoFinanciamento === "novo" && configuracao.dados) {
      const mensagem = erroPrimeiraParcela(inicioFinanciamento, hojeISO(), configuracao.dados.financeiro.prazo_primeira_parcela)
      if (mensagem) faltas.inicio = mensagem
    }
    if (novoCliente) {
      const mensagem = erroNome(cliente.nome.trim())
      if (mensagem) { setErrosCliente(atuais => ({ ...atuais, nome: mensagem })); return }
    }
    setErros(atuais => ({ ...atuais, ...faltas })); setErroGeral(null)
    if (Object.keys(faltas).length) return
    trava.current = true
    setSalvando(true)
    setBuscaVeiculo(false)
    setBuscaCliente(false)
    setBuscaVendedor(false)
    const clienteDaVenda: ClienteDaVenda = novoCliente ? { cliente: { ...cliente, nome: cliente.nome.trim(), email: cliente.email.trim() || null } } : { cliente_id: clienteId! }
    const comuns = { veiculo_id: veiculo!.id, ...clienteDaVenda,
      // O nome satisfaz o DTO. O backend resolve a autorização pelo vínculo da sessão.
      vendedor: vendedorSel?.nome ?? usuario?.nome ?? "Vendedor autenticado",
      valor_venda: decimalNormalizado(valorNum!), data_venda: data }
    try {
      const resposta = formaPagamento === "financiamento" && modoFinanciamento === "novo"
        ? await vendasApi.registrarComFinanciamento({ ...comuns, financiamento: { banco_id: Number(bancoFinanciamento), valor_veiculo: comuns.valor_venda, entrada: decimalNormalizado(entradaFinanciamentoNum), parcelas: parcelasFinanciamentoNum, taxa_mensal: decimalNormalizado(taxaFinanciamentoDecimal, 6), inicio: inicioFinanciamento } })
        : await vendasApi.registrar({ ...comuns, forma_pagamento: formaPagamento, financiamento_id: formaPagamento === "financiamento" ? financiamentoId : null, consorcio_id: formaPagamento === "consorcio" ? consorcioId : null })
      if (!sessaoAtiva()) return
      aplicarVenda(resposta)
      toast.success("Venda registrada", { description: resposta.venda.veiculo.marca + " " + resposta.venda.veiculo.modelo + " por " + moeda(resposta.venda.valor_venda) })
      if (montado.current) { setVeiculoId(null); setFinanciamentoId(null); setConsorcioId(null); onOpenChange(false) }
    } catch (erro) {
      if (!montado.current || !sessaoAtiva()) return
      const mensagem = erro instanceof Error ? erro.message : "Não foi possível registrar a venda."
      const cpfDuplicado = novoCliente && erro instanceof ApiError && erro.status === 409 &&
        (Object.hasOwn(erro.campos, "cpf") || Object.hasOwn(erro.campos, "cliente.cpf") || mensagem === "Já existe um cliente com este CPF.")
      setErroGeral(cpfDuplicado ? null : mensagem)
      if (erro instanceof ApiError) {
        const campos = errosDaVenda(erro.campos, novoCliente, cpfDuplicado)
        const errosC: Erros = {}
        for (const [chave, mensagem] of Object.entries(campos)) if (chave.startsWith("cliente.")) errosC[chave.slice(8)] = mensagem
        setErrosCliente(atuais => ({ ...atuais, ...errosC }))
        if (erro.status === 404 || (erro.status === 409 && erro.message === "Este veículo já foi vendido.")) {
          if (erro.status === 409) invalidarLeituras()
          base.recarregar(); contratos.recarregar(); cotas.recarregar(); leituraClientes.recarregar()
          if (erro.message === "Este veículo já foi vendido." || erro.message === "Veículo não encontrado.") { setVeiculoId(null); setFinanciamentoId(null); setConsorcioId(null); campos.veiculo = mensagem }
        }
        setErros(atuais => ({ ...atuais, ...campos }))
      }
      toast.error(cpfDuplicado ? "Não foi possível cadastrar o cliente" : "Não foi possível registrar a venda", { description: mensagem })
    } finally { trava.current = false; if (montado.current) setSalvando(false) }
  }
  return (
    <Dialog
      open={aberto}
      onOpenChange={(valor) => { if (!trava.current) onOpenChange(valor) }}
    >
      <DialogContent className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[560px]">
        <form
          onSubmit={salvar}
          onKeyDown={(evento) => {
            const alvo = evento.target as HTMLElement
            // Bubble: cmdk já trata seleção. Enter no botão continua ativando o submit.
            if (evento.key === "Enter" && !evento.defaultPrevented && !evento.nativeEvent.isComposing &&
                alvo.tagName === "INPUT" && !alvo.closest("[cmdk-root]") &&
                !["submit", "button"].includes(alvo.getAttribute("type") ?? "text")) {
              evento.preventDefault()
            }
          }}
          noValidate
        >
          <DialogHeader className="border-b px-6 py-5">
            <DialogTitle className="text-[17px] tracking-[-0.01em]">
              Registrar venda
            </DialogTitle>

            <DialogDescription className="text-[13px]">
              O veículo passa automaticamente para vendido e
              sai da contagem de estoque.
            </DialogDescription>
          </DialogHeader>

          <div className="scroll-mac max-h-[65svh] space-y-5 overflow-y-auto px-6 py-5">
            <EstadoLeitura carregando={base.carregando} erro={base.erro} repetir={base.recarregar} />
            {configuracao.erro && <p role="alert" className="text-muted-foreground text-xs">Não foi possível consultar os limites administrativos. Atualize para continuar. <button type="button" className="underline" onClick={configuracao.recarregar}>Tentar novamente</button></p>}
            {configuracao.dados && <p className="text-muted-foreground text-xs">Limites vigentes: até {configuracao.dados.comercial.venda_dias_retroativos} dias retroativos e {percentual(configuracao.dados.comercial.venda_acrescimo_maximo)} de acréscimo sobre o preço do veículo.</p>}
            {erroGeral && <p role="alert" className="text-destructive text-sm">{erroGeral}</p>}
            {veiculoInicialId !== null && !base.carregando && !base.erro && !vendaveis.some(v => v.id === veiculoInicialId) && <p className="text-sm">O veículo escolhido no estoque não está mais disponível para venda.</p>}
            <fieldset disabled={salvando || base.carregando || !!base.erro} className="space-y-5 disabled:opacity-70">
            <Field
              label="Veículo"
              erro={erros.veiculo}
              dica={
                vendaveis.length === 0
                  ? "Não há veículos disponíveis para venda."
                  : undefined
              }
            >
              {(p) => (
                <Popover
                  open={buscaVeiculo}
                  onOpenChange={setBuscaVeiculo}
                >
                  <PopoverTrigger asChild>
                    <Button
                      id={p.id}
                      type="button"
                      variant="outline"
                      role="combobox"
                      aria-expanded={buscaVeiculo}
                      aria-invalid={p["aria-invalid"]}
                      aria-describedby={
                        p["aria-describedby"]
                      }
                      disabled={
                        vendaveis.length === 0
                      }
                      className="bg-card h-auto min-h-10 w-full justify-between px-3 py-1.5 font-normal"
                    >
                      {veiculo ? (
                        <span className="flex min-w-0 items-center gap-2.5">
                          <VeiculoTile
                            marca={veiculo.marca}
                            cor={veiculo.cor}
                            size="sm"
                          />

                          <span className="min-w-0 text-left leading-tight">
                            <span className="block truncate font-medium">
                              {veiculo.marca}{" "}
                              {veiculo.modelo}
                            </span>

                            <span className="text-muted-foreground tabular block text-[11.5px]">
                              {veiculo.ano} ·{" "}
                              {veiculo.placa ||
                                "sem placa"}{" "}
                              · tabela{" "}
                              {moeda(
                                veiculo.preco
                              )}
                            </span>
                          </span>
                        </span>
                      ) : (
                        <span className="text-muted-foreground">
                          Escolher veículo
                        </span>
                      )}

                      <ChevronsUpDown className="size-4 shrink-0 opacity-50" />
                    </Button>
                  </PopoverTrigger>

                  <PopoverContent
                    className="glass shadow-pop w-[var(--radix-popover-trigger-width)] rounded-xl border-0 p-0"
                    align="start"
                  >
                    <Command>
                      <CommandInput placeholder="Buscar marca, modelo ou placa" />

                      <CommandList className="scroll-mac max-h-60">
                        <CommandEmpty>
                          Nenhum veículo encontrado.
                        </CommandEmpty>

                        <CommandGroup>
                          {vendaveis.map((v) => (
                            <CommandItem
                              key={v.id}
                              value={`${v.marca} ${v.modelo} ${v.placa} ${v.ano}`}
                              onSelect={() => {
                                setVeiculoId(v.id); setFinanciamentoId(null); setConsorcioId(null)

                                if (
                                  !valor ||
                                  (veiculo &&
                                    paraNumero(
                                      valor
                                    ) ===
                                      veiculo.preco)
                                ) {
                                  setValor(
                                    moedaCampo(
                                      v.preco
                                    )
                                  )
                                }

                                setErros((e) => ({
                                  ...e,
                                  veiculo:
                                    undefined,
                                }))

                                setBuscaVeiculo(
                                  false
                                )
                              }}
                            >
                              <StatusDot
                                status={v.status}
                              />

                              <span className="truncate">
                                {v.marca}{" "}
                                {v.modelo}
                              </span>

                              <span className="text-muted-foreground tabular text-xs">
                                {v.ano}
                              </span>

                              <span className="tabular ml-auto text-xs">
                                {moeda(v.preco)}
                              </span>

                              <Check
                                className={cn(
                                  "size-4",
                                  veiculoId ===
                                    v.id
                                    ? "opacity-100"
                                    : "opacity-0"
                                )}
                              />
                            </CommandItem>
                          ))}
                        </CommandGroup>
                      </CommandList>
                    </Command>
                  </PopoverContent>
                </Popover>
              )}
            </Field>

            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <p className="text-[13px] font-medium">
                  Cliente
                </p>

                <button
                  type="button"
                  onClick={() => {
                    setNovoCliente((v) => !v); setClienteId(null); setFinanciamentoId(null); setConsorcioId(null); setFormaPagamento("avista")

                    setErros((e) => ({
                      ...e,
                      cliente: undefined,
                    }))
                  }}
                  className="text-primary inline-flex items-center gap-1 text-[12.5px] font-medium hover:underline"
                >
                  {novoCliente && erros.cliente && <p role="alert" className="text-destructive text-sm">{erros.cliente}</p>}
              {novoCliente ? (
                    "Escolher existente"
                  ) : (
                    <>
                      <UserPlus className="size-3.5" />
                      Cadastrar novo
                    </>
                  )}
                </button>
              </div>

              {veiculoReservado && (
                <p role="status" className="bg-warning text-warning-foreground rounded-lg px-3 py-2 text-[12.5px] leading-snug">
                  {reservaDoVeiculo
                    ? `Reservado para ${reservaDoVeiculo.cliente.nome} até ${dataBR(reservaDoVeiculo.valida_ate)} (${textoVencimento(reservaDoVeiculo.dias_restantes)}). Enquanto a reserva valer, só este cliente pode comprar.`
                    : leituraReserva.carregando
                      ? "Consultando a reserva do veículo…"
                      : "Este veículo está reservado. Enquanto a reserva valer, só o cliente da reserva pode comprar."}
                </p>
              )}

              {novoCliente ? (
                <div className="bg-card/60 hairline rounded-xl p-4">
                  <ClienteDaVendaForm
                    dados={cliente}
                    onChange={(dados, campo) => {
                      setCliente(dados)
                      setErrosCliente((atuais) => ({ ...atuais, [campo]: undefined }))
                    }}
                    erros={errosCliente}
                    compacto
                  />
                </div>
              ) : (
                <div className="space-y-2"><EstadoLeitura carregando={leituraClientes.carregando} erro={leituraClientes.erro} repetir={leituraClientes.recarregar} /><Field
                  label="Cliente existente"
                  erro={erros.cliente}
                  className="[&>div:first-child]:sr-only"
                >
                  {(p) => (
                    <Popover
                      open={buscaCliente}
                      onOpenChange={
                        setBuscaCliente
                      }
                    >
                      <PopoverTrigger asChild>
                        <Button
                          id={p.id}
                          type="button"
                          variant="outline"
                          role="combobox"
                          aria-expanded={
                            buscaCliente
                          }
                          aria-invalid={
                            p["aria-invalid"]
                          }
                          aria-describedby={
                            p["aria-describedby"]
                          }
                          className="bg-card h-10 w-full justify-between px-3 font-normal"
                        >
                          {clienteSel ? (
                            <span className="flex min-w-0 items-center gap-2.5">
                              <span className="bg-secondary flex size-7 items-center justify-center rounded-full text-[11px] font-semibold">
                                {iniciais(
                                  clienteSel.nome
                                )}
                              </span>

                              <span className="truncate">
                                {
                                  clienteSel.nome
                                }
                              </span>

                              <span className="text-muted-foreground tabular text-[12px]">
                                {
                                  clienteSel.cpf
                                }
                              </span>
                            </span>
                          ) : (
                            <span className="text-muted-foreground">
                              Buscar por nome
                              ou CPF
                            </span>
                          )}

                          <ChevronsUpDown className="size-4 shrink-0 opacity-50" />
                        </Button>
                      </PopoverTrigger>

                      <PopoverContent
                        className="glass shadow-pop w-[var(--radix-popover-trigger-width)] rounded-xl border-0 p-0"
                        align="start"
                      >
                        <Command>
                          <CommandInput placeholder="Nome ou CPF" />

                          <CommandList className="scroll-mac max-h-56">
                            <CommandEmpty>
                              <p className="text-[13px]">
                                Nenhum cliente
                                encontrado.
                              </p>

                              <Button
                                type="button"
                                variant="link"
                                size="sm"
                                className="mt-1"
                                onClick={() => {
                                  setNovoCliente(true); setClienteId(null); setFinanciamentoId(null); setConsorcioId(null); setFormaPagamento("avista")

                                  setBuscaCliente(
                                    false
                                  )
                                }}
                              >
                                Cadastrar novo
                                cliente
                              </Button>
                            </CommandEmpty>

                            <CommandGroup>
                              {clientes.map(
                                (c) => (
                                  <CommandItem
                                    key={c.id}
                                    value={`${c.nome} ${c.cpf}`}
                                    onSelect={() => {
                                      setClienteId(c.id); setFinanciamentoId(null); setConsorcioId(null)

                                      setErros(
                                        (e) => ({
                                          ...e,
                                          cliente:
                                            undefined,
                                        })
                                      )

                                      setBuscaCliente(
                                        false
                                      )
                                    }}
                                  >
                                    <span className="bg-secondary flex size-6 items-center justify-center rounded-full text-[10px] font-semibold">
                                      {iniciais(
                                        c.nome
                                      )}
                                    </span>

                                    <span className="truncate">
                                      {c.nome}
                                    </span>

                                    <span className="text-muted-foreground tabular ml-auto text-xs">
                                      {c.cpf}
                                    </span>

                                    <Check
                                      className={cn(
                                        "size-4",
                                        clienteId ===
                                          c.id
                                          ? "opacity-100"
                                          : "opacity-0"
                                      )}
                                    />
                                  </CommandItem>
                                )
                              )}
                            </CommandGroup>
                          </CommandList>
                        </Command>
                      </PopoverContent>
                    </Popover>
                  )}
                </Field></div>
              )}
            </div>

            <div className="grid gap-4 sm:grid-cols-3">
              <Field
                label="Vendedor"
                erro={erros.vendedor}
                className="sm:col-span-1"
              >
                {(p) => (
                  <Popover
                    open={buscaVendedor}
                    onOpenChange={
                      setBuscaVendedor
                    }
                  >
                    <PopoverTrigger asChild>
                      <Button
                        id={p.id}
                        type="button"
                        variant="outline"
                        role="combobox"
                        aria-expanded={
                          buscaVendedor
                        }
                        aria-invalid={
                          p["aria-invalid"]
                        }
                        aria-describedby={
                          p["aria-describedby"]
                        }
                        disabled={vendedoresAtivos.length === 0 || usuarioVendedor}
                        className="bg-card h-10 w-full justify-between px-3 font-normal"
                      >
                        {vendedorSel ? (
                          <span className="flex min-w-0 items-center gap-2">
                            <span className="bg-secondary flex size-6 shrink-0 items-center justify-center rounded-full text-[9.5px] font-semibold">
                              {iniciais(
                                vendedorSel.nome
                              )}
                            </span>

                            <span className="truncate">
                              {
                                vendedorSel.nome
                              }
                            </span>
                          </span>
                        ) : (
                          <span className="text-muted-foreground truncate">
                            {usuarioVendedor ? usuario?.nome ?? "Vendedor autenticado" : "Selecionar"}
                          </span>
                        )}

                        {!usuarioVendedor && (
                          <ChevronsUpDown className="size-4 shrink-0 opacity-50" />
                        )}
                      </Button>
                    </PopoverTrigger>

                    <PopoverContent
                      className="glass shadow-pop w-[280px] rounded-xl border-0 p-0"
                      align="start"
                    >
                      <Command>
                        <CommandInput placeholder="Buscar vendedor" />

                        <CommandList className="scroll-mac max-h-60">
                          <CommandEmpty>
                            Nenhum vendedor ativo
                            encontrado.
                          </CommandEmpty>

                          <CommandGroup>
                            {vendedoresAtivos.map(
                              (funcionario) => (
                                <CommandItem
                                  key={
                                    funcionario.id
                                  }
                                  value={`${funcionario.nome} ${funcionario.comissao}`}
                                  onSelect={() => {
                                    setVendedorId(funcionario.id)

                                    setErros(
                                      (e) => ({
                                        ...e,
                                        vendedor:
                                          undefined,
                                      })
                                    )

                                    setBuscaVendedor(
                                      false
                                    )
                                  }}
                                  className="gap-2.5 py-2"
                                >
                                  <span className="bg-secondary flex size-8 shrink-0 items-center justify-center rounded-full text-[10px] font-semibold">
                                    {iniciais(
                                      funcionario.nome
                                    )}
                                  </span>

                                  <span className="min-w-0 flex-1">
                                    <span className="block truncate text-[13px] font-medium">
                                      {
                                        funcionario.nome
                                      }
                                    </span>

                                    <span className="text-muted-foreground mt-0.5 flex items-center gap-1 text-[11px]">
                                      <BadgePercent className="size-3" />
                                      Comissão{" "}
                                      {percentual(
                                        funcionario.comissao
                                      )}
                                    </span>
                                  </span>

                                  <Check
                                    className={cn(
                                      "size-4 shrink-0",
                                      vendedorId === funcionario.id
                                        ? "opacity-100"
                                        : "opacity-0"
                                    )}
                                  />
                                </CommandItem>
                              )
                            )}
                          </CommandGroup>
                        </CommandList>
                      </Command>
                    </PopoverContent>
                  </Popover>
                )}
              </Field>

              <Field
                label="Valor da venda"
                erro={erros.valor}
                dica={veiculo ? (diferenca !== null && diferenca > 0 ? 'Acima da tabela em ' + moeda(diferenca) + (configuracao.dados ? '. Acréscimo máximo: ' + percentual(configuracao.dados.comercial.venda_acrescimo_maximo) : '') : configuracao.dados ? 'Limite vigente para desconto à vista: ' + percentual(configuracao.dados.comercial.limite_desconto) + '. O servidor confirma no envio.' : 'Desconto somente à vista. O servidor confirma o limite vigente no envio.') : undefined}
              >
                {(p) => (
                  <div className="relative">
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">
                      R$
                    </span>

                    <Input
                      {...p}
                      inputMode="decimal"
                      className="bg-card tabular h-10 pl-9"
                      value={valor}
                      onChange={(e) => {
                        setValor(
                          mascaraMoeda(e.target.value)
                        )
                        setErros((atual) => ({
                          ...atual,
                          valor: undefined,
                        }))
                      }}
                      placeholder="0,00"
                    />
                  </div>
                )}
              </Field>

              <Field
                label="Data"
                erro={erros.data}
              >
                {(p) => (
                  <Input
                    {...p}
                    type="date"
                    min={configuracao.dados ? somarDiasISO(hojeISO(), -configuracao.dados.comercial.venda_dias_retroativos) : undefined}
                    max={hojeISO()}
                    className="bg-card tabular h-10"
                    value={data}
                    onChange={(e) =>
                      setData(e.target.value)
                    }
                  />
                )}
              </Field>
            </div>

            <div className="space-y-3" role="group" aria-label="Forma de pagamento" aria-invalid={!!erros.pagamento} aria-describedby={erros.pagamento ? "venda-pagamento-erro" : undefined}>
              <div>
                <p className="text-[13px] font-medium">
                  Forma de pagamento
                </p>
                <p className="text-muted-foreground mt-0.5 text-[11.5px]">
                  Escolha como esta venda será concluída.
                </p>
              </div>

              <div className="grid gap-2 sm:grid-cols-3">
                <button
                  type="button"
                  onClick={() => {
                    setFormaPagamento("avista")
                    setFinanciamentoId(null)
                    setModoFinanciamento("novo")
                    setConsorcioId(null)
                    setErros((e) => ({
                      ...e,
                      pagamento: undefined,
                    }))
                  }}
                  className={cn(
                    "bg-card hover:bg-accent flex min-h-20 flex-col items-start gap-2 rounded-xl border p-3 text-left transition-colors",
                    formaPagamento === "avista" &&
                      "border-primary bg-primary/5"
                  )}
                >
                  <Banknote className="size-4" />
                  <span>
                    <span className="block text-[12.5px] font-medium">
                      À vista
                    </span>
                    <span className="text-muted-foreground block text-[10.5px]">
                      Pagamento direto
                    </span>
                  </span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    setFormaPagamento("financiamento")
                    setConsorcioId(null)
                    setModoFinanciamento("novo")
                    setFinanciamentoId(null)
                    setErros((e) => ({
                      ...e,
                      pagamento: undefined,
                    }))
                  }}
                  className={cn(
                    "bg-card hover:bg-accent flex min-h-20 flex-col items-start gap-2 rounded-xl border p-3 text-left transition-colors",
                    formaPagamento === "financiamento" &&
                      "border-primary bg-primary/5"
                  )}
                >
                  <Landmark className="size-4" />
                  <span>
                    <span className="block text-[12.5px] font-medium">
                      Financiamento
                    </span>
                    <span className="text-muted-foreground block text-[10.5px]">
                      Novo ou existente
                    </span>
                  </span>
                </button>

                <button
                  type="button"
                  disabled={novoCliente}
                  onClick={() => {
                    setFormaPagamento("consorcio")
                    setFinanciamentoId(null)
                    setErros((e) => ({
                      ...e,
                      pagamento: undefined,
                    }))
                  }}
                  className={cn(
                    "bg-card hover:bg-accent flex min-h-20 flex-col items-start gap-2 rounded-xl border p-3 text-left transition-colors disabled:opacity-50",
                    formaPagamento === "consorcio" &&
                      "border-primary bg-primary/5"
                  )}
                >
                  <Handshake className="size-4" />
                  <span>
                    <span className="block text-[12.5px] font-medium">
                      Consórcio
                    </span>
                    <span className="text-muted-foreground block text-[10.5px]">
                      Cota contemplada
                    </span>
                  </span>
                </button>
              </div>

              {erros.pagamento && <p id="venda-pagamento-erro" role="alert" className="text-destructive text-[11.5px]">{erros.pagamento}</p>}
              {formaPagamento === "financiamento" && (
                <div className="space-y-3">
                  <div className="bg-muted/40 grid grid-cols-2 gap-1 rounded-xl p-1">
                    <button
                      type="button"
                      onClick={() => {
                        setModoFinanciamento("novo")
                        setFinanciamentoId(null)
                        setErros((e) => ({
                          ...e,
                          pagamento: undefined,
                        }))
                      }}
                      className={cn(
                        "rounded-lg px-3 py-2 text-[12px] font-medium transition-colors",
                        modoFinanciamento === "novo"
                          ? "bg-background shadow-sm"
                          : "text-muted-foreground hover:text-foreground"
                      )}
                    >
                      Criar novo
                    </button>

                    <button
                      type="button"
                      disabled={novoCliente}
                      onClick={() => {
                        setModoFinanciamento("existente")
                        setErros((e) => ({
                          ...e,
                          pagamento: undefined,
                        }))
                      }}
                      className={cn(
                        "rounded-lg px-3 py-2 text-[12px] font-medium transition-colors",
                        modoFinanciamento === "existente"
                          ? "bg-background shadow-sm"
                          : "text-muted-foreground hover:text-foreground"
                      )}
                    >
                      Usar existente
                    </button>
                  </div>

                  {modoFinanciamento === "existente" ? (
                    <>
                      <EstadoLeitura carregando={contratos.carregando} erro={contratos.erro} repetir={contratos.recarregar} />
                      <Field
                        label="Financiamento vinculado"
                        dica={
                          novoCliente
                            ? "Um cliente recém-cadastrado não possui contrato anterior. Use Criar novo."
                            : clienteId === null ||
                                veiculoId === null
                              ? "Selecione primeiro o cliente e o veículo."
                              : financiamentosCompativeis.length === 0
                                ? "Não há contrato aprovado ou ativo para este cliente e veículo. Você pode criar um novo."
                                : undefined
                        }
                      >
                        {(p) => (
                          <select
                            id={p.id}
                            aria-invalid={p["aria-invalid"]}
                            aria-describedby={
                              p["aria-describedby"]
                            }
                            value={financiamentoSelecionado?.id ?? ""}
                            onChange={(e) => {
                              const id = Number(
                                e.target.value
                              )

                              setFinanciamentoId(
                                e.target.value
                                  ? id
                                  : null
                              )

                              setErros((atual) => ({
                                ...atual,
                                pagamento: undefined,
                              }))
                            }}
                            disabled={
                              novoCliente ||
                              financiamentosCompativeis.length ===
                                0
                            }
                            className="border-input bg-card h-10 w-full rounded-md border px-3 text-[13px] outline-none disabled:cursor-not-allowed disabled:opacity-50"
                          >
                            <option value="">
                              Selecione o contrato
                            </option>

                            {financiamentosCompativeis.map(
                              (f) => (
                                <option
                                  key={f.id}
                                  value={f.id}
                                >
                                  #{f.id} · {f.banco} ·{" "}
                                  {f.parcelas}x de{" "}
                                  {moeda(
                                    f.valor_parcela
                                  )}
                                </option>
                              )
                            )}
                          </select>
                        )}
                      </Field>

                      {financiamentoSelecionado && (
                        <div className="bg-card/60 hairline grid gap-2 rounded-xl p-3 text-[11.5px] sm:grid-cols-3">
                          <div>
                            <span className="text-muted-foreground block">
                              Entrada
                            </span>
                            <strong className="tabular">
                              {moeda(
                                financiamentoSelecionado.entrada
                              )}
                            </strong>
                          </div>

                          <div>
                            <span className="text-muted-foreground block">
                              Financiado
                            </span>
                            <strong className="tabular">
                              {moeda(
                                financiamentoSelecionado.valor_financiado
                              )}
                            </strong>
                          </div>

                          <div>
                            <span className="text-muted-foreground block">
                              Parcelamento
                            </span>
                            <strong className="tabular">
                              {
                                financiamentoSelecionado.parcelas
                              }
                              x de{" "}
                              {moeda(
                                financiamentoSelecionado.valor_parcela
                              )}
                            </strong>
                          </div>
                        </div>
                      )}

                      {financiamentoSelecionado && (
                        <ResumoPrimeiraParcela
                          primeira={financiamentoSelecionado.primeira_parcela_com_desconto}
                          demais={financiamentoSelecionado.valor_parcela}
                          desconto={financiamentoSelecionado.desconto_primeira_parcela}
                          instituicao="banco"
                          vencimento={financiamentoSelecionado.inicio}
                          vencida={financiamentoSelecionado.em_atraso}
                        />
                      )}
                    </>
                  ) : (
                    <div className="space-y-3">
                      <EstadoLeitura carregando={bancos.carregando} erro={bancos.erro} repetir={bancos.recarregar} />
                      <div className="grid gap-3 sm:grid-cols-2">
                        <Field
                          label="Banco"
                          erro={erros.banco}
                          dica={bancos.dados?.length === 0 ? "Nenhum banco parceiro ativo. Peça ao administrador para cadastrar em Configurações." : undefined}
                        >
                          {(p) => (
<select id={p.id} aria-invalid={p["aria-invalid"]} aria-describedby={p["aria-describedby"]} value={bancoFinanciamento} onChange={(e) => { setBancoFinanciamento(e.target.value); setErros(atual => ({ ...atual, banco: undefined })) }} className="border-input bg-card h-10 w-full rounded-md border px-3 text-[13px] outline-none">
                              <option value="">Selecione o banco parceiro</option>
                              {(bancos.dados ?? []).map((banco) => <option key={banco.id} value={banco.id}>{banco.nome}</option>)}
                            </select>
                          )}
                        </Field>

                        <Field
                          label="Vencimento da 1ª parcela"
                          erro={erros.inicio}
                          dica={configuracao.dados ? `Depois de hoje e em até ${configuracao.dados.financeiro.prazo_primeira_parcela} dias.` : undefined}
                        >
                          {(p) => (
                            <Input
                              {...p}
                              type="date"
                              className="bg-card tabular h-10"
                              min={somarDiasISO(hojeISO(), 1)}
                              max={configuracao.dados ? somarDiasISO(hojeISO(), configuracao.dados.financeiro.prazo_primeira_parcela) : undefined}
                              value={inicioFinanciamento}
                              onChange={(e) => {
                                setInicioFinanciamento(
                                  e.target.value
                                )
                                setErros((atual) => ({
                                  ...atual,
                                  inicio: undefined,
                                }))
                              }}
                            />
                          )}
                        </Field>
                      </div>

                      <div className="grid gap-3 sm:grid-cols-3">
                        <Field
                          label="Entrada"
                          erro={erros.entrada}
                        >
                          {(p) => (
                            <div className="relative">
                              <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">
                                R$
                              </span>

                              <Input
                                {...p}
                                inputMode="decimal"
                                className="bg-card tabular h-10 pl-9"
                                value={entradaFinanciamento}
                                onChange={(e) => {
                                  setEntradaFinanciamento(
                                    mascaraMoeda(
                                      e.target.value
                                    )
                                  )
                                  setErros((atual) => ({
                                    ...atual,
                                    entrada: undefined,
                                  }))
                                }}
                                placeholder="0,00"
                              />
                            </div>
                          )}
                        </Field>

                        <Field
                          label="Parcelas"
                          erro={erros.parcelas}
                        >
                          {(p) => (
                            <select
                              id={p.id}
                              aria-invalid={p["aria-invalid"]}
                              aria-describedby={
                                p["aria-describedby"]
                              }
                              value={parcelasFinanciamento}
                              onChange={(e) => {
                                setParcelasFinanciamento(
                                  e.target.value
                                )
                                setErros((atual) => ({
                                  ...atual,
                                  parcelas: undefined,
                                }))
                              }}
                              className="border-input bg-card h-10 w-full rounded-md border px-3 text-[13px] outline-none"
                            >
                              {PARCELAS_FINANCIAMENTO.map(
                                (quantidade) => (
                                  <option
                                    key={quantidade}
                                    value={quantidade}
                                  >
                                    {quantidade}x
                                  </option>
                                )
                              )}
                            </select>
                          )}
                        </Field>

                        <Field
                          label="Taxa mensal"
                          erro={erros.taxa}
                        >
                          {(p) => (
                            <div className="relative">
                              <Input
                                {...p}
                                inputMode="decimal"
                                className="bg-card tabular h-10 pr-9"
                                value={taxaFinanciamento}
                                onChange={(e) => {
                                  setTaxaFinanciamento(
                                    e.target.value
                                  )
                                  setErros((atual) => ({
                                    ...atual,
                                    taxa: undefined,
                                  }))
                                }}
                                placeholder="1,89"
                              />

                              <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                                %
                              </span>
                            </div>
                          )}
                        </Field>
                      </div>

                      <div className="bg-primary/5 border-primary/10 rounded-xl border p-3.5">
                        <div className="mb-3 flex items-center justify-between">
                          <div>
                            <p className="text-[12.5px] font-medium">
                              Simulação do financiamento
                            </p>
                            <p className="text-muted-foreground mt-0.5 text-[10.5px]">
                              Estimativa visual. O servidor calcula os valores finais.
                            </p>
                          </div>

                          <Landmark className="text-primary size-4" />
                        </div>

                        <div className="grid gap-2 text-[11.5px] sm:grid-cols-2">
                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Valor negociado
                            </span>
                            <strong className="tabular">
                              {valorNum !== null
                                ? moeda(valorNum)
                                : "—"}
                            </strong>
                          </div>

                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Entrada
                            </span>
                            <strong className="tabular">
                              {moeda(
                                entradaFinanciamentoNum
                              )}
                            </strong>
                          </div>

                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Financiado
                            </span>
                            <strong className="tabular">
                              {moeda(
                                valorFinanciadoNovo
                              )}
                            </strong>
                          </div>

                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Juros estimados
                            </span>
                            <strong className="tabular">
                              {Number.isFinite(jurosEstimadosNovo) ? moeda(jurosEstimadosNovo) : "—"}
                            </strong>
                          </div>

                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Total das parcelas
                            </span>
                            <strong className="tabular">
                              {Number.isFinite(totalFinanciamentoNovo) ? moeda(totalFinanciamentoNovo) : "—"}
                            </strong>
                          </div>

                          <div className="flex justify-between gap-3">
                            <span className="text-muted-foreground">
                              Parcela estimada
                            </span>
                            <strong className="tabular">
                              {valorParcelaNovo > 0
                                ? `${parcelasFinanciamentoNum}x de ${moeda(
                                    valorParcelaNovo
                                  )}`
                                : "—"}
                            </strong>
                          </div>
                        </div>
                      </div>

                      {simulacaoNova && (
                        <ResumoPrimeiraParcela
                          primeira={simulacaoNova.primeira_parcela_com_desconto}
                          demais={simulacaoNova.parcela}
                          desconto={simulacaoNova.desconto_primeira_parcela}
                          instituicao="banco"
                          vencimento={inicioFinanciamento || undefined}
                        />
                      )}
                    </div>
                  )}
                </div>
              )}

              {formaPagamento === "consorcio" && (
                <div className="space-y-2"><EstadoLeitura carregando={cotas.carregando} erro={cotas.erro} repetir={cotas.recarregar} /><Field
                  label="Cota contemplada"
                  dica={
                    novoCliente
                      ? "Um cliente recém-cadastrado ainda não possui cota vinculada."
                      : clienteId === null ||
                          veiculoId === null
                        ? "Selecione primeiro o cliente e o veículo."
                        : consorciosCompativeis.length === 0
                          ? "Não há cota contemplada compatível para este cliente e veículo."
                          : undefined
                  }
                >
                  {(p) => (
                    <select
                      id={p.id}
                      aria-invalid={p["aria-invalid"]}
                      aria-describedby={
                        p["aria-describedby"]
                      }
                      value={consorcioSelecionado?.id ?? ""}
                      onChange={(e) => {
                        const id = Number(
                          e.target.value
                        )

                        setConsorcioId(
                          e.target.value
                            ? id
                            : null
                        )

                        setErros((atual) => ({
                          ...atual,
                          pagamento: undefined,
                        }))
                      }}
                      disabled={
                        novoCliente ||
                        consorciosCompativeis.length ===
                          0
                      }
                      className="border-input bg-card h-10 w-full rounded-md border px-3 text-[13px] outline-none disabled:cursor-not-allowed disabled:opacity-50"
                    >
                      <option value="">
                        Selecione a cota
                      </option>

                      {consorciosCompativeis.map(
                        (c) => (
                          <option
                            key={c.id}
                            value={c.id}
                          >
                            Cota #{c.numero_cota} ·{" "}
                            {c.administradora} ·{" "}
                            Carta {moeda(c.valor_carta)} · Crédito líquido {moeda(c.credito_liquido)}
                          </option>
                        )
                      )}
                    </select>
                  )}
                </Field></div>
              )}

              {formaPagamento ===
                "consorcio" &&
                consorcioSelecionado && (
                  <div className="bg-card/60 hairline grid gap-2 rounded-xl p-3 text-[11.5px] sm:grid-cols-3">
                    <div className="sm:col-span-3"><ResumoCreditoConsorcio cota={consorcioSelecionado} /></div>
                    <div>
                      <span className="text-muted-foreground block">
                        Cota
                      </span>
                      <strong>
                        #
                        {
                          consorcioSelecionado.numero_cota
                        }
                      </strong>
                    </div>

                    <div>
                      <span className="text-muted-foreground block">
                        Parcelamento
                      </span>
                      <strong className="tabular">
                        {
                          consorcioSelecionado.parcelas
                        }
                        x de{" "}
                        {moeda(
                          consorcioSelecionado.valor_parcela
                        )}
                      </strong>
                    </div>
                  </div>
                )}
            </div>

            {vendedorSel && (
              <div className="bg-primary/5 border-primary/10 flex items-center justify-between rounded-xl border px-3.5 py-3">
                <div>
                  <p className="text-[12px] font-medium">
                    Estimativa de comissão
                  </p>

                  <p className="text-muted-foreground mt-0.5 text-[11.5px]">
                    {vendedorSel.nome} recebe{" "}
                    {percentual(
                      vendedorSel.comissao
                    )}{" "}
                    sobre o valor negociado.
                  </p>
                </div>

                <div className="text-right">
                  <p className="text-muted-foreground text-[10.5px]">
                    Previsão
                  </p>

                  <p className="tabular text-[13px] font-semibold">
                    {valorNum !== null &&
                    valorNum > 0
                      ? moeda(
                          valorNum *
                            (vendedorSel.comissao /
                              100)
                        )
                      : "—"}
                  </p>
                </div>
              </div>
            )}
            </fieldset>
          </div>

          <DialogFooter className="border-t px-6 py-4">
            <Button
              type="button"
              variant="outline"
              disabled={salvando}
              onClick={() =>
                onOpenChange(false)
              }
            >
              Cancelar
            </Button>

            <Button
              type="submit"
              className="min-w-32"
              disabled={salvando || bloqueado || vendaveis.length === 0 || (!usuarioVendedor && vendedoresAtivos.length === 0)}
            >
              {salvando ? "Registrando…" : "Registrar venda"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
