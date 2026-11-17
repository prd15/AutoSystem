import { useCallback, useEffect, useRef, useState } from "react"
import { Check, ChevronsUpDown } from "lucide-react"
import { toast } from "sonner"

import { ApiError, clientesApi, configuracoesApi, funcionariosApi, reservasApi, type ReservaEntrada, type VeiculoDTO } from "@/api"
import { useAuth } from "@/auth-context"
import { Field } from "@/components/field"
import { Button } from "@/components/ui/button"
import { Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList } from "@/components/ui/command"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { VeiculoTile } from "@/components/veiculo-tile"
import { useLeituraVendas } from "@/features/vendas/use-leitura-vendas"
import { dataBR, hojeISO, iniciais, mascaraMoeda, moeda, somenteNumeros } from "@/lib/format"
import { cn } from "@/lib/utils"
import { erroSinalReserva, erroValidadeReserva, somarDiasISO } from "@/lib/validacoes-cadastro"

// Ordem dos campos na tela: o foco vai para o primeiro com erro.
const CAMPOS = ["cliente", "vendedor", "valida_ate", "valor_sinal"] as const
type Campo = (typeof CAMPOS)[number]

/** Chaves de `ApiError.campos` do POST /api/reservas → campo da tela. */
function campoDaApi(chave: string): Campo | "veiculo" | null {
  if (chave === "cliente_id") return "cliente"
  if (chave === "vendedor" || chave === "vendedor_id") return "vendedor"
  if (chave === "valida_ate" || chave === "valor_sinal") return chave
  if (chave === "veiculo_id") return "veiculo"
  return null
}

export function ReservaDialog({
  veiculo,
  onOpenChange,
  onReservado,
}: {
  /** Veículo a reservar; `null` fecha o formulário. */
  veiculo: VeiculoDTO | null
  onOpenChange: (aberto: boolean) => void
  onReservado: () => void
}) {
  return (
    <Dialog open={veiculo !== null} onOpenChange={onOpenChange}>
      {veiculo && <FormularioReserva key={veiculo.id} veiculo={veiculo} onOpenChange={onOpenChange} onReservado={onReservado} />}
    </Dialog>
  )
}

function FormularioReserva({ veiculo, onOpenChange, onReservado }: { veiculo: VeiculoDTO; onOpenChange: (aberto: boolean) => void; onReservado: () => void }) {
  const { usuario } = useAuth()
  const usuarioVendedor = usuario?.perfil === "vendedor"
  const semFuncionario = usuarioVendedor && usuario?.funcionarioId == null

  const carregarClientes = useCallback((signal: AbortSignal) => clientesApi.listar(undefined, signal), [])
  const clientes = useLeituraVendas("clientes-reserva", carregarClientes, !semFuncionario)
  const vendedores = useLeituraVendas("vendedores-reserva", funcionariosApi.listarVendedoresAtivos, !usuarioVendedor)
  const carregarConfiguracao = useCallback((signal: AbortSignal) => configuracoesApi.obter(signal), [])
  const configuracao = useLeituraVendas("configuracao-reserva", carregarConfiguracao, !semFuncionario)
  const prazo = configuracao.dados?.comercial.prazo_reserva_dias

  const [clienteId, setClienteId] = useState<number | null>(null)
  const [vendedorId, setVendedorId] = useState<number | null>(null)
  const [validaAte, setValidaAte] = useState("")
  const [sinal, setSinal] = useState("")
  const [buscaCliente, setBuscaCliente] = useState(false)
  const [buscaVendedor, setBuscaVendedor] = useState(false)
  const [salvando, setSalvando] = useState(false)
  const [erros, setErros] = useErrosFormulario({ cliente: clienteId, vendedor: vendedorId, valida_ate: validaAte, valor_sinal: sinal })
  const trava = useRef(false)
  const validadeTocada = useRef(false)
  // Campo com erro da API que recebe o foco assim que o envio termina.
  // É estado, não ref: um novo pedido dispara o efeito mesmo quando a API responde no mesmo render.
  const [focoPendente, setFocoPendente] = useState<{ campo: string } | null>(null)

  // A validade começa no prazo padrão das Configurações; sem elas, fica vazia e a API aplica o padrão.
  useEffect(() => {
    // eslint-disable-next-line react/set-state-in-effect
    if (prazo !== undefined && !validadeTocada.current) setValidaAte(somarDiasISO(hojeISO(), prazo))
  }, [prazo])

  const listaClientes = clientes.dados ?? []
  const listaVendedores = vendedores.dados ?? []
  const clienteSel = listaClientes.find((c) => c.id === clienteId)
  const vendedorSel = listaVendedores.find((f) => f.id === vendedorId)
  const hoje = hojeISO()

  function focar(campo: string) {
    document.getElementById(`reserva-${campo}`)?.focus()
  }

  const carregandoOpcoes = clientes.carregando || (!usuarioVendedor && vendedores.carregando)
  const erroOpcoes = clientes.erro ?? (!usuarioVendedor ? vendedores.erro : undefined)
  const habilitado = !salvando && !semFuncionario && !carregandoOpcoes && !erroOpcoes

  useEffect(() => {
    if (!habilitado || !focoPendente) return
    focar(focoPendente.campo)
    // eslint-disable-next-line react/set-state-in-effect
    setFocoPendente(null)
  }, [habilitado, focoPendente])

  async function salvar(evento: React.FormEvent) {
    evento.preventDefault()
    if (trava.current || semFuncionario || carregandoOpcoes || erroOpcoes) return
    const centavos = sinal ? Number(somenteNumeros(sinal)) : null
    const faltas: Partial<Record<Campo, string>> = {}
    if (clienteId === null) faltas.cliente = "Selecione o cliente da reserva."
    if (!usuarioVendedor && vendedorId === null) faltas.vendedor = "Selecione um vendedor ativo."
    const erroValidade = prazo !== undefined ? erroValidadeReserva(validaAte, hoje, prazo) : validaAte && validaAte < hoje ? "A validade da reserva não pode estar no passado." : undefined
    if (erroValidade) faltas.valida_ate = erroValidade
    const erroSinal = erroSinalReserva(centavos)
    if (erroSinal) faltas.valor_sinal = erroSinal
    const primeiro = CAMPOS.find((c) => faltas[c])
    if (primeiro) {
      setErros((atual) => ({ ...atual, ...faltas }))
      focar(primeiro)
      return
    }

    const dados: ReservaEntrada = {
      veiculo_id: veiculo.id,
      cliente_id: clienteId!,
      valor_sinal: centavos! / 100,
      ...(usuarioVendedor ? {} : { vendedor_id: vendedorId! }),
      ...(validaAte ? { valida_ate: validaAte } : {}),
    }
    trava.current = true
    setSalvando(true)
    try {
      const reserva = await reservasApi.criar(dados)
      toast.success("Veículo reservado", {
        description: `${reserva.veiculo.marca} ${reserva.veiculo.modelo} para ${reserva.cliente.nome} até ${dataBR(reserva.valida_ate)}.`,
      })
      onReservado()
      onOpenChange(false)
    } catch (erro) {
      const mensagem = erro instanceof Error ? erro.message : "Não foi possível reservar o veículo."
      toast.error("Não foi possível reservar", { description: mensagem })
      if (erro instanceof ApiError) {
        const daApi: Partial<Record<Campo, string>> = {}
        for (const [chave, texto] of Object.entries(erro.campos)) {
          const campo = campoDaApi(chave)
          if (campo && campo !== "veiculo") daApi[campo] = texto
        }
        setErros((atual) => ({ ...atual, ...daApi }))
        const primeiroDaApi = CAMPOS.find((c) => daApi[c])
        if (primeiroDaApi) setFocoPendente({ campo: primeiroDaApi })
        // Veículo vendido, já reservado ou excluído: o Estoque precisa da situação atual.
        if (erro.status === 404 || erro.status === 409) {
          onReservado()
          onOpenChange(false)
        }
      }
    } finally {
      trava.current = false
      setSalvando(false)
    }
  }

  const bloqueado = salvando || semFuncionario

  return (
    <DialogContent
      className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[480px]"
      onInteractOutside={(e) => { if (trava.current) e.preventDefault() }}
      onEscapeKeyDown={(e) => { if (trava.current) e.preventDefault() }}
    >
      <form onSubmit={salvar} noValidate>
        <DialogHeader className="border-b px-6 py-5">
          <DialogTitle className="text-[17px] tracking-[-0.01em]">Reservar veículo</DialogTitle>
          <DialogDescription className="text-[13px]">
            Enquanto a reserva valer, só o cliente da reserva pode comprar este veículo. O sinal não entra no caixa.
          </DialogDescription>
        </DialogHeader>

        <div className="scroll-mac max-h-[65svh] space-y-5 overflow-y-auto px-6 py-5">
          <div className="bg-secondary/60 flex items-center gap-3 rounded-xl p-3">
            <VeiculoTile marca={veiculo.marca} cor={veiculo.cor} />
            <div className="min-w-0">
              <p className="truncate text-[13.5px] font-semibold">{veiculo.marca} {veiculo.modelo}</p>
              <p className="text-muted-foreground tabular text-[12px]">
                {veiculo.ano}{veiculo.placa ? ` · ${veiculo.placa}` : ""} · {moeda(veiculo.preco)}
              </p>
            </div>
          </div>

          {semFuncionario ? (
            <p role="alert" className="text-destructive text-[13px] leading-snug">
              Sua conta de vendedor não está vinculada a um funcionário, por isso não pode reservar veículos. Peça ao administrador para vincular o seu acesso em Funcionários.
            </p>
          ) : (
            <>
              {carregandoOpcoes && <p role="status" className="text-muted-foreground text-sm">Carregando opções…</p>}
              {erroOpcoes && (
                <div role="alert" className="space-y-2 text-sm">
                  <p>{erroOpcoes}</p>
                  <Button type="button" variant="outline" size="sm" onClick={() => { clientes.recarregar(); vendedores.recarregar() }}>Tentar novamente</Button>
                </div>
              )}

              {/* Habilitado durante o carregamento: o foco automático do diálogo cai no Cliente. Só o envio espera. */}
              <fieldset disabled={bloqueado || !!erroOpcoes} className="space-y-5 disabled:opacity-70">
                <Field id="reserva-cliente" label="Cliente" erro={erros.cliente}>
                  {(p) => (
                    <Popover open={buscaCliente} onOpenChange={setBuscaCliente}>
                      <PopoverTrigger asChild>
                        <Button
                          id={p.id}
                          type="button"
                          variant="outline"
                          role="combobox"
                          aria-expanded={buscaCliente}
                          aria-invalid={p["aria-invalid"]}
                          aria-describedby={p["aria-describedby"]}
                          className="bg-card h-10 w-full justify-between px-3 font-normal"
                        >
                          {clienteSel ? (
                            <span className="flex min-w-0 items-center gap-2.5">
                              <span className="bg-secondary flex size-7 items-center justify-center rounded-full text-[11px] font-semibold">{iniciais(clienteSel.nome)}</span>
                              <span className="truncate">{clienteSel.nome}</span>
                              <span className="text-muted-foreground tabular text-[12px]">{clienteSel.cpf}</span>
                            </span>
                          ) : (
                            <span className="text-muted-foreground">Buscar por nome ou CPF</span>
                          )}
                          <ChevronsUpDown className="size-4 shrink-0 opacity-50" />
                        </Button>
                      </PopoverTrigger>
                      <PopoverContent className="glass shadow-pop w-[var(--radix-popover-trigger-width)] rounded-xl border-0 p-0" align="start">
                        <Command>
                          <CommandInput placeholder="Nome ou CPF" />
                          <CommandList className="scroll-mac max-h-56">
                            <CommandEmpty>
                              <p className="text-[13px]">{clientes.carregando ? "Carregando clientes…" : "Nenhum cliente encontrado. Cadastre o cliente em Clientes antes de reservar."}</p>
                            </CommandEmpty>
                            <CommandGroup>
                              {listaClientes.map((c) => (
                                <CommandItem key={c.id} value={`${c.nome} ${c.cpf}`} onSelect={() => { setClienteId(c.id); setBuscaCliente(false) }}>
                                  <span className="bg-secondary flex size-6 items-center justify-center rounded-full text-[10px] font-semibold">{iniciais(c.nome)}</span>
                                  <span className="truncate">{c.nome}</span>
                                  <span className="text-muted-foreground tabular ml-auto text-xs">{c.cpf}</span>
                                  <Check className={cn("size-4", clienteId === c.id ? "opacity-100" : "opacity-0")} />
                                </CommandItem>
                              ))}
                            </CommandGroup>
                          </CommandList>
                        </Command>
                      </PopoverContent>
                    </Popover>
                  )}
                </Field>

                <Field id="reserva-vendedor" label="Vendedor" erro={erros.vendedor} dica={usuarioVendedor ? "A reserva fica no seu nome." : undefined}>
                  {(p) => (
                    <Popover open={buscaVendedor} onOpenChange={setBuscaVendedor}>
                      <PopoverTrigger asChild>
                        <Button
                          id={p.id}
                          type="button"
                          variant="outline"
                          role="combobox"
                          aria-expanded={buscaVendedor}
                          aria-invalid={p["aria-invalid"]}
                          aria-describedby={p["aria-describedby"]}
                          disabled={usuarioVendedor || (!vendedores.carregando && listaVendedores.length === 0)}
                          className="bg-card h-10 w-full justify-between px-3 font-normal"
                        >
                          {usuarioVendedor || vendedorSel ? (
                            <span className="flex min-w-0 items-center gap-2">
                              <span className="bg-secondary flex size-6 shrink-0 items-center justify-center rounded-full text-[9.5px] font-semibold">{iniciais((vendedorSel?.nome ?? usuario?.nome) || "?")}</span>
                              <span className="truncate">{vendedorSel?.nome ?? usuario?.nome ?? "Vendedor autenticado"}</span>
                            </span>
                          ) : (
                            <span className="text-muted-foreground truncate">Selecionar</span>
                          )}
                          {!usuarioVendedor && <ChevronsUpDown className="size-4 shrink-0 opacity-50" />}
                        </Button>
                      </PopoverTrigger>
                      {!usuarioVendedor && (
                        <PopoverContent className="glass shadow-pop w-[var(--radix-popover-trigger-width)] rounded-xl border-0 p-0" align="start">
                          <Command>
                            <CommandInput placeholder="Buscar vendedor" />
                            <CommandList className="scroll-mac max-h-56">
                              <CommandEmpty><p className="text-[13px]">{vendedores.carregando ? "Carregando vendedores…" : "Nenhum vendedor ativo encontrado."}</p></CommandEmpty>
                              <CommandGroup>
                                {listaVendedores.map((f) => (
                                  <CommandItem key={f.id} value={`${f.nome} ${f.id}`} onSelect={() => { setVendedorId(f.id); setBuscaVendedor(false) }}>
                                    <span className="bg-secondary flex size-6 items-center justify-center rounded-full text-[9.5px] font-semibold">{iniciais(f.nome)}</span>
                                    <span className="truncate">{f.nome}</span>
                                    <Check className={cn("ml-auto size-4", vendedorId === f.id ? "opacity-100" : "opacity-0")} />
                                  </CommandItem>
                                ))}
                              </CommandGroup>
                            </CommandList>
                          </Command>
                        </PopoverContent>
                      )}
                    </Popover>
                  )}
                </Field>

                <div className="grid gap-4 sm:grid-cols-2">
                  <Field
                    id="reserva-valida_ate"
                    label="Válida até"
                    erro={erros.valida_ate}
                    dica={prazo !== undefined ? `Prazo padrão: ${prazo} ${prazo === 1 ? "dia" : "dias"} (até ${dataBR(somarDiasISO(hoje, prazo))}).` : "Em branco, vale o prazo padrão das Configurações."}
                  >
                    {(p) => (
                      <Input
                        {...p}
                        type="date"
                        min={hoje}
                        max={prazo !== undefined ? somarDiasISO(hoje, prazo) : undefined}
                        className="bg-card tabular h-10"
                        value={validaAte}
                        onChange={(e) => { validadeTocada.current = true; setValidaAte(e.target.value) }}
                      />
                    )}
                  </Field>

                  <Field id="reserva-valor_sinal" label="Sinal" erro={erros.valor_sinal}>
                    {(p) => (
                      <div className="relative">
                        <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">R$</span>
                        <Input
                          {...p}
                          inputMode="decimal"
                          className="bg-card tabular h-10 pl-9"
                          value={sinal}
                          onChange={(e) => setSinal(mascaraMoeda(e.target.value))}
                          placeholder="0,00"
                        />
                      </div>
                    )}
                  </Field>
                </div>
              </fieldset>
            </>
          )}
        </div>

        <DialogFooter className="border-t px-6 py-4">
          <Button type="button" variant="outline" disabled={salvando} onClick={() => onOpenChange(false)}>
            {semFuncionario ? "Fechar" : "Cancelar"}
          </Button>
          {!semFuncionario && (
            <Button type="submit" className="min-w-32" disabled={bloqueado || carregandoOpcoes || !!erroOpcoes}>
              {salvando ? "Reservando…" : "Reservar"}
            </Button>
          )}
        </DialogFooter>
      </form>
    </DialogContent>
  )
}
