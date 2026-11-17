import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida } from "./helpers/harness.mjs"

const formato = carregar("lib/format.ts")
const validacoes = carregar("lib/validacoes-cadastro.ts")
const helpers = carregar("features/estoque/reserva-helpers.ts")

class ApiError extends Error { constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos } }

test("reservasApi usa as rotas do contrato e cancela sem motivo com corpo vazio", async () => {
  const chamadas = []
  const api = {
    get: async (rota, query) => { chamadas.push(["GET", rota, query]); return [] },
    post: async (rota, corpo) => { chamadas.push(["POST", rota, corpo]); return { id: 9 } },
  }
  const sessao = carregar("api/sessao.ts")
  const { reservasApi } = carregar("api/reservas.ts", { "./client": { api }, "./veiculos": { EVENTO_VEICULOS_ATUALIZADOS: "x" }, "./sessao": sessao })
  await reservasApi.listar({ status: "ativa" })
  await reservasApi.doVeiculo(4)
  await reservasApi.criar({ veiculo_id: 4, cliente_id: 5, valor_sinal: 1500 })
  await reservasApi.cancelar(9)
  await reservasApi.cancelar(9, "cliente desistiu")
  assert.deepEqual(chamadas, [
    ["GET", "/reservas", { status: "ativa" }],
    ["GET", "/veiculos/4/reserva", undefined],
    ["POST", "/reservas", { veiculo_id: 4, cliente_id: 5, valor_sinal: 1500 }],
    ["POST", "/reservas/9/cancelar", {}],
    ["POST", "/reservas/9/cancelar", { motivo: "cliente desistiu" }],
  ])
})

test("vencimento da reserva e aviso do quadro usam dias_restantes, não dias em estoque", () => {
  assert.equal(helpers.textoVencimento(0), "vence hoje")
  assert.equal(helpers.textoVencimento(1), "vence amanhã")
  assert.equal(helpers.textoVencimento(6), "vence em 6 dias")
  assert.equal(helpers.reservaPertoDeVencer({ dias_restantes: 1 }), true)
  assert.equal(helpers.reservaPertoDeVencer({ dias_restantes: 2 }), false)
  assert.equal(helpers.reservaPertoDeVencer({ dias_restantes: null }), false)
})

test("validações da reserva repetem as frases da API", () => {
  assert.equal(validacoes.erroSinalReserva(null), "Informe o valor do sinal.")
  assert.equal(validacoes.erroSinalReserva(0), "O sinal deve ser maior que zero.")
  assert.equal(validacoes.erroSinalReserva(1), undefined)
  assert.equal(validacoes.erroValidadeReserva("", "2026-11-17", 7), undefined)
  assert.equal(validacoes.erroValidadeReserva("2026-11-16", "2026-11-17", 7), "A validade da reserva não pode estar no passado.")
  assert.equal(validacoes.erroValidadeReserva("2026-11-24", "2026-11-17", 7), undefined)
  assert.equal(validacoes.erroValidadeReserva("2026-11-25", "2026-11-17", 7), "A reserva pode valer no máximo 7 dias (até 24/11/2026).")
})

const veiculo = { id: 101, marca: "Honda", modelo: "Civic", ano: 2021, cor: "prata", preco: 100000, placa: "ABC1D23", status: "disponivel" }

function fixtureReserva({ usuario = { id: 1, perfil: "admin", funcionarioId: null, nome: "Admin" }, criar } = {}) {
  const runtime = hooks(), chamadas = [], toasts = [], focos = [], eventos = []
  const post = diferida()
  const api = {
    ApiError,
    clientesApi: { listar: async () => [{ id: 202, nome: "Cliente API", cpf: "52998224725" }] },
    funcionariosApi: { listarVendedoresAtivos: async () => [{ id: 303, nome: "Vendedor API" }] },
    configuracoesApi: { obter: async () => ({ comercial: { prazo_reserva_dias: 7 } }) },
    reservasApi: { criar: dados => { chamadas.push(dados); return criar ? criar(dados) : post.promise } },
  }
  const leitura = carregar("features/vendas/use-leitura-vendas.ts", { react: runtime.react, "./vendas-context": { useVendas: () => ({ revisao: 0 }) } })
  const modulo = carregar("features/estoque/reserva-dialog.tsx", {
    react: runtime.react, "@/api": api, "@/auth-context": { useAuth: () => ({ usuario }) },
    "@/features/vendas/use-leitura-vendas": leitura, "@/lib/format": formato, "@/lib/utils": { cn: (...p) => p.filter(v => typeof v === "string").join(" ") },
    sonner: { toast: { success: (titulo) => toasts.push({ titulo }), error: (titulo, opcoes) => toasts.push({ titulo, ...opcoes }) } },
  }, { document: { getElementById: id => ({ focus: () => focos.push(id) }) } })
  let tree
  runtime.render(() => {
    const dialog = modulo.ReservaDialog({ veiculo, onOpenChange: v => eventos.push(`aberto:${v}`), onReservado: () => eventos.push("reservado") })
    const formulario = arvore(dialog).find(no => typeof no.type === "function")
    tree = formulario.type(formulario.props)
    return tree
  })
  // Field recebe o controle como função: expande para alcançar Input, Button e CommandItem.
  const expandir = no => arvore(no).flatMap(n => n?.type === "Field" && typeof n.props.children === "function"
    ? [n, ...expandir(n.props.children({ id: n.props.id, "aria-invalid": Boolean(n.props.erro) }))]
    : [n])
  const nos = () => expandir(tree)
  const field = rotulo => nos().find(no => no.type === "Field" && no.props.label === rotulo)
  const controle = rotulo => expandir(field(rotulo).props.children({ id: rotulo })).find(no => no.type === "Input" || no.type === "Button")
  return {
    runtime, chamadas, toasts, focos, eventos, post, nos, field, controle,
    submit: () => nos().find(no => no.type === "form").props.onSubmit({ preventDefault() {} }),
    async escolher(valor) { nos().find(no => no.type === "CommandItem" && no.props.value === valor).props.onSelect(); await runtime.flush() },
  }
}

test("formulário de reserva: validade vem com o prazo padrão e o sinal é obrigatório e maior que zero", async () => {
  const f = fixtureReserva(); await f.runtime.flush()
  const hoje = formato.hojeISO()
  assert.equal(f.controle("Válida até").props.value, validacoes.somarDiasISO(hoje, 7))
  assert.equal(f.controle("Válida até").props.max, validacoes.somarDiasISO(hoje, 7))
  assert.equal(f.controle("Válida até").props.min, hoje)

  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0)
  assert.equal(f.field("Cliente").props.erro, "Selecione o cliente da reserva.")
  assert.equal(f.field("Vendedor").props.erro, "Selecione um vendedor ativo.")
  assert.equal(f.field("Sinal").props.erro, "Informe o valor do sinal.")
  assert.equal(f.focos[0], "reserva-cliente", "foco no primeiro campo com erro")

  await f.escolher("Cliente API 52998224725")
  await f.escolher("Vendedor API 303")
  f.controle("Sinal").props.onChange({ target: { value: "000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0)
  assert.equal(f.field("Sinal").props.erro, "O sinal deve ser maior que zero.")
  assert.equal(f.focos.at(-1), "reserva-valor_sinal")

  f.controle("Sinal").props.onChange({ target: { value: "150000" } }); await f.runtime.flush()
  assert.equal(f.controle("Sinal").props.value, "1.500,00")
  f.submit(); await f.runtime.flush()
  assert.deepEqual(f.chamadas, [{ veiculo_id: 101, cliente_id: 202, valor_sinal: 1500, vendedor_id: 303, valida_ate: validacoes.somarDiasISO(hoje, 7) }])
  f.runtime.unmount()
})

test("formulário de reserva: validade escolhida pela pessoa vale sobre o prazo padrão, inclusive em branco", async () => {
  const f = fixtureReserva({ criar: async d => ({ ...d, veiculo, cliente: { nome: "Cliente API" } }) }); await f.runtime.flush()
  const amanha = validacoes.somarDiasISO(formato.hojeISO(), 1)
  f.controle("Válida até").props.onChange({ target: { value: amanha } }); await f.runtime.flush()
  assert.equal(f.controle("Válida até").props.value, amanha)
  f.controle("Válida até").props.onChange({ target: { value: "" } }); await f.runtime.flush()
  assert.equal(f.controle("Válida até").props.value, "", "apagar não volta para o padrão")

  await f.escolher("Cliente API 52998224725")
  await f.escolher("Vendedor API 303")
  f.controle("Sinal").props.onChange({ target: { value: "100000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(Object.hasOwn(f.chamadas[0], "valida_ate"), false, "em branco, a API aplica o prazo padrão")
  f.runtime.unmount()
})

test("formulário de reserva: erro de campo da API (sinal acima do preço) aparece no campo e no toast", async () => {
  const mensagem = "O sinal não pode passar do preço do veículo (R$ 100.000,00)."
  const f = fixtureReserva({ criar: async () => { throw new ApiError(422, "Confira os dados", { valor_sinal: mensagem }) } }); await f.runtime.flush()
  await f.escolher("Cliente API 52998224725")
  await f.escolher("Vendedor API 303")
  f.controle("Sinal").props.onChange({ target: { value: "20000000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.field("Sinal").props.erro, mensagem)
  assert.equal(f.toasts.at(-1).titulo, "Não foi possível reservar")
  assert.equal(f.focos.at(-1), "reserva-valor_sinal")
  assert.deepEqual(f.eventos, [], "422 mantém o formulário aberto")
  f.runtime.unmount()
})

test("formulário de reserva: vendedor reserva em nome próprio, sem seletor e sem vendedor_id", async () => {
  const f = fixtureReserva({ usuario: { id: 7, perfil: "vendedor", funcionarioId: 303, nome: "Patrícia" }, criar: async d => ({ ...d, veiculo, cliente: { nome: "Cliente API" }, valida_ate: d.valida_ate }) })
  await f.runtime.flush()
  assert.equal(f.controle("Vendedor").props.disabled, true)
  assert.equal(f.field("Vendedor").props.dica, "A reserva fica no seu nome.")
  await f.escolher("Cliente API 52998224725")
  f.controle("Sinal").props.onChange({ target: { value: "100000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 1)
  assert.equal(Object.hasOwn(f.chamadas[0], "vendedor_id"), false)
  assert.deepEqual(f.eventos, ["reservado", "aberto:false"])
  f.runtime.unmount()
})

test("vendedor sem funcionário vinculado vê mensagem clara e não consegue reservar", async () => {
  const f = fixtureReserva({ usuario: { id: 8, perfil: "vendedor", funcionarioId: null, nome: "Sem vínculo" } }); await f.runtime.flush()
  const alerta = f.nos().find(no => no.type === "p" && no.props.role === "alert")
  assert.match(texto(alerta), /não está vinculada a um funcionário/)
  assert.equal(f.field("Sinal"), undefined)
  assert.equal(f.nos().some(no => no.type === "Button" && no.props.type === "submit"), false)
  await f.submit(); assert.equal(f.chamadas.length, 0)
  f.runtime.unmount()
})

for (const [cenario, status, esperado, bloqueado] of [
  ["cadastro", null, ["disponivel", "vendido"], false],
  ["edição de disponível", "disponivel", ["disponivel", "vendido"], false],
  ["edição de reservado", "reservado", ["reservado"], true],
]) test(`formulário do veículo não oferece "reservado" (${cenario})`, async () => {
  const runtime = hooks()
  const modulo = carregar("features/estoque/veiculo-sheet.tsx", {
    react: runtime.react, "@/lib/opcoes": carregar("lib/opcoes.ts"), "@/lib/format": formato,
    "@/api": { ApiError, veiculosApi: {} }, "@/api/sessao": carregar("api/sessao.ts"), sonner: { toast: {} },
  }, { document: { getElementById: () => null } })
  const veiculoBase = status && { ...veiculo, versao: null, quilometragem: 1, combustivel: null, cambio: null, status }
  let tree
  runtime.render(() => (tree = modulo.VeiculoSheet({ aberto: true, veiculo: veiculoBase, statusInicial: "reservado", onOpenChange() {}, onSalvo() {} })))
  await runtime.flush()
  const campo = arvore(tree).find(no => no.type === "Field" && no.props.label === "Status")
  const select = arvore(campo.props.children({ id: "campo-status" })).find(no => no.type === "Select")
  assert.deepEqual(arvore(select).filter(no => no.type === "SelectItem").map(no => no.props.value), esperado)
  assert.equal(Boolean(select.props.disabled), bloqueado)
  assert.equal(campo.props.dica, bloqueado ? "Cancele a reserva para mudar o status." : undefined)
  // O "+" da coluna Reservado do quadro também não abre o cadastro como reservado.
  if (!status) assert.equal(select.props.value, "disponivel")
  runtime.unmount()
})
