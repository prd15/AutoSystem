import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, diferida, janela, texto } from "./helpers/harness.mjs"

const formato = carregar("lib/format.ts")
class ApiError extends Error {
  constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos }
}
const salvo = { id: 17, tipo: "saida", categoria: "outros", descricao: "Despesa QA", valor: 234.56, data: "2026-10-12", status: "pendente", forma: null, veiculo_id: null, venda_id: null }

function lancamentoFixture(inicial = null, falhar = false) {
  const runtime = hooks(), pedidos = []
  let props = { aberto: true, lancamento: inicial, onOpenChange() {}, onSalvo() {} }
  const enviar = async (...args) => {
    pedidos.push(args)
    if (falhar) throw new ApiError(422, "Confira os campos", { valor: "Valor recusado", descricao: "Descrição recusada" })
  }
  const modulo = carregar("features/financeiro/lancamento-dialog.tsx", {
    react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/lib/format": formato,
    "./lancamento-origem": carregar("features/financeiro/lancamento-origem.ts"),
    "@/api": { ApiError, financeiroApi: { lancamentos: { criar: enviar, atualizar: enviar } }, veiculosApi: { listar: async () => ({ itens: [] }) } },
    sonner: { toast: { success() {}, error() {} } },
  })
  let tree
  runtime.render(() => modulo.LancamentoDialog(props))
  const flush = async () => tree = await runtime.flush()
  const field = label => arvore(tree).find(n => n?.type === "Field" && n.props.label === label)
  const input = label => arvore(field(label).props.children({ id: label, "aria-invalid": Boolean(field(label).props.erro) })).find(n => n?.type === "Input")
  return { runtime, pedidos, flush, field, input, get tree() { return tree },
    async mudar(label, value) { input(label).props.onChange({ target: { value } }); await flush() },
    async salvar() { await arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }); await flush() },
    async props(novas) { props = { ...props, ...novas }; runtime.render(); await flush() },
  }
}

test("FIN-01: lançamento real mascara centavos durante digitação, colagem e exclusão; envia número correto", async () => {
  const f = lancamentoFixture(); await f.flush()
  for (const [digitado, esperado] of [["2", "0,02"], ["0,023", "0,23"], ["0,234", "2,34"], ["2,345", "23,45"], ["23,456", "234,56"], ["1.234,56", "1.234,56"], ["", ""]]) {
    await f.mudar("Valor", digitado); assert.equal(f.input("Valor").props.value, esperado)
  }
  await f.mudar("Valor", "23456")
  f.input("Valor").props.onBlur?.(); await f.flush()
  assert.equal(f.input("Valor").props.value, "234,56")
  await f.mudar("Descrição", "Despesa QA"); await f.salvar()
  assert.equal(f.pedidos[0][0].valor, 234.56)
  assert.equal(typeof f.pedidos[0][0].valor, "number")
  f.runtime.unmount()
})

test("FIN-01: edição, centavo mínimo e reabertura preservam valor salvo sem multiplicar por cem", async () => {
  const f = lancamentoFixture(salvo); await f.flush()
  assert.equal(f.input("Valor").props.value, "234,56")
  await f.salvar(); assert.equal(f.pedidos[0][1].valor, 234.56)
  await f.props({ aberto: false }); await f.props({ aberto: true, lancamento: { ...salvo, id: 18, valor: 0.01 } })
  assert.equal(f.input("Valor").props.value, "0,01")
  await f.salvar(); assert.equal(f.pedidos[1][1].valor, 0.01)
  await f.props({ aberto: false }); await f.props({ aberto: true, lancamento: null })
  assert.equal(f.input("Valor").props.value, "")
  f.runtime.unmount()
})

test("FIN-02: corrigir campo local remove só seu erro; demais mensagens e aria-invalid permanecem", async () => {
  const f = lancamentoFixture(); await f.flush(); await f.salvar()
  assert.ok(f.field("Descrição").props.erro); assert.ok(f.field("Valor").props.erro)
  await f.mudar("Descrição", "Corrigida")
  assert.equal(f.field("Descrição").props.erro, undefined)
  assert.equal(f.input("Descrição").props["aria-invalid"], false)
  assert.ok(f.field("Valor").props.erro)
  assert.equal(f.input("Valor").props["aria-invalid"], true)
  f.runtime.unmount()
})

test("FIN-02: erro real de API só desaparece quando o campo muda, sem limpar outros erros", async () => {
  const f = lancamentoFixture(salvo, true); await f.flush(); await f.salvar()
  f.input("Valor").props.onBlur?.(); await f.flush()
  assert.equal(f.field("Valor").props.erro, "Valor recusado")
  await f.mudar("Valor", "12345")
  assert.equal(f.field("Valor").props.erro, undefined)
  assert.equal(f.field("Descrição").props.erro, "Descrição recusada")
  f.runtime.unmount()
})

test("FIN-02: ClienteDialog e ClienteForm reais preservam erro de CPF ao corrigir apenas nome", async () => {
  const runtime = hooks()
  const formulario = carregar("features/clientes/cliente-form.tsx", { "@/lib/format": formato, "@/lib/utils": { cn: (...xs) => xs.join(" ") } })
  const modulo = carregar("features/clientes/cliente-dialog.tsx", {
    react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "./cliente-form": formulario, "@/lib/format": formato,
    "@/api": { ApiError, clientesApi: {} }, sonner: { toast: { success() {}, error() {} } },
  })
  let tree = runtime.render(() => modulo.ClienteDialog({ aberto: true, onOpenChange() {}, onSalvo() {} }))
  tree = await runtime.flush()
  await arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} })
  tree = await runtime.flush()
  const props = () => arvore(tree).find(n => n?.type === formulario.ClienteForm).props
  assert.ok(props().erros.nome); assert.ok(props().erros.cpf)
  const inputNome = arvore(formulario.ClienteForm(props())).find(n => n?.type === "Field" && n.props.label === "Nome")
  assert.ok(inputNome)
  props().onChange({ ...props().dados, nome: "Cliente" })
  tree = await runtime.flush()
  assert.equal(props().erros.nome, undefined); assert.ok(props().erros.cpf); assert.equal(props().erros.sobrenome, undefined)
  runtime.unmount()
})

test("FIN-02: formulário real de consórcio limpa só o grupo, preservando seleções inválidas", async () => {
  const runtime = hooks()
  const modulo = carregar("features/consorcios/consorcio-sheet.tsx", {
    "@/api/sessao": carregar("api/sessao.ts"), "./lance-consorcio": carregar("features/consorcios/lance-consorcio.ts"),
    react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/lib/format": formato,
    "@/auth-context": { useAuth: () => ({ usuario: { perfil: "admin" } }) },
    "./use-consorcios": { useConsorcios: () => ({ consorcios: [], carregando: false, reconciliar: async () => true }) },
    "./consorcio-helpers": carregar("features/consorcios/consorcio-helpers.ts"),
    "@/features/clientes/cliente-form": { clienteVazio: {}, ClienteForm: "ClienteForm" },
    "@/api": { ApiError, parceirosApi: { listar: async () => [] }, configuracoesApi: { obter: async () => ({ consorcio: { lance_fixo_minimo: 20, lance_fixo_maximo: 30, lance_embutido_maximo: 30, desconto_primeira_parcela: 5 }, financeiro: { prazo_primeira_parcela: 30 } }) }, clientesApi: { listar: async () => [] }, consorciosApi: { grupos: async () => [{ codigo: "G1", descricao: "QA", limite_carta: 200000, taxa_administracao: 10, fundo_reserva: 2, seguro: 0, lance_fixo_percentual: 25, lance_embutido_maximo: 30, administradora_id: 1, administradora: "Adm QA", administradora_ativa: true }] }, funcionariosApi: { listarVendedoresAtivos: async () => [] } },
    sonner: { toast: { success() {}, error() {} } },
  })
  const formulario = modulo.ConsorcioSheet({ aberto: true, onOpenChange() {} })
  let tree = runtime.render(() => formulario.type(formulario.props)); tree = await runtime.flush()
  const field = label => arvore(tree).find(n => n?.type === "Field" && n.props.label === label)
  const select = label => arvore(field(label).props.children({ id: label })).find(n => n?.type === "select")
  await arvore(tree).find(n => n?.type === "Button" && n.props.onClick && n.props.children === "Cadastrar consórcio").props.onClick()
  tree = await runtime.flush()
  assert.ok(field("Grupo").props.erro); assert.ok(field("Cliente").props.erro)
  select("Grupo").props.onChange({ target: { value: "G1" } }); tree = await runtime.flush()
  assert.equal(field("Grupo").props.erro, undefined); assert.ok(field("Cliente").props.erro)
  runtime.unmount()
})

function buscaFixture() {
  const runtime = hooks(), pedidos = [], timers = new Map(); let agora = 0, id = 0, tree
  const window = { setTimeout(fn, ms) { timers.set(++id, { fn, quando: agora + ms }); return id }, clearTimeout(id) { timers.delete(id) } }
  const modulo = carregar("features/clientes/clientes-page.tsx", {
    react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/lib/format": formato, "./cliente-dialog": { ClienteDialog: "ClienteDialog" },
    "@/app-context": { useApp: () => ({ novoCliente: false, setNovoCliente() {} }) },
    "@/api": { ApiError, clientesApi: { listar(busca, signal) { const p = diferida(); pedidos.push({ busca, signal, ...p }); return p.promise } } },
  }, { window })
  tree = runtime.render(() => modulo.ClientesPage())
  const flush = async () => tree = await runtime.flush()
  return { runtime, pedidos, timers, flush,
    async mudar(value) { arvore(tree).find(n => n?.props?.["aria-label"] === "Buscar cliente").props.onChange({ target: { value } }); runtime.render(); await flush() },
    async avancar(ms) { agora += ms; for (const [id, t] of [...timers]) if (t.quando <= agora) { timers.delete(id); t.fn() } await flush() },
    texto: () => arvore(tree).filter(n => typeof n === "string").join(" "),
    estadoVazio: () => arvore(tree).find(n => n?.type === "EmptyState")?.props,
  }
}

test("CLI-05: página real espera 300 ms e mantém cancelamento e descarte de respostas fora de ordem", async () => {
  const f = buscaFixture(); await f.avancar(0); assert.equal(f.pedidos.length, 1)
  for (const texto of ["A", "An", "Ana"]) await f.mudar(texto)
  assert.equal(f.pedidos.length, 1); assert.equal(f.pedidos[0].signal.aborted, true)
  await f.avancar(299); assert.equal(f.pedidos.length, 1)
  await f.avancar(1); assert.equal(f.pedidos.length, 2); assert.equal(f.pedidos[1].busca, "Ana")
  await f.mudar("Bia"); await f.avancar(300)
  assert.equal(f.pedidos[1].signal.aborted, true)
  const cliente = nome => ({ ...salvo, nome, cpf: "12345678901", telefone: "11999999999", email: null, compras: 0, total_gasto: 0 })
  f.pedidos[2].resolve([cliente("Bia atual")]); await f.flush()
  f.pedidos[1].resolve([cliente("Ana obsoleta")]); await f.flush()
  assert.match(f.texto(), /Bia atual/); assert.doesNotMatch(f.texto(), /Ana obsoleta/)
  await f.mudar(""); await f.avancar(0); assert.equal(f.pedidos.at(-1).busca, undefined)
  await f.mudar("cancelar"); f.runtime.unmount(); await f.avancar(300)
  assert.equal(f.pedidos.length, 4); assert.equal(f.timers.size, 0)
})

test("CLI-05: falha real da consulta mostra mensagem; desmontagem aborta pedido em voo e ignora erro tardio", async () => {
  const f = buscaFixture(); await f.avancar(0)
  f.pedidos[0].reject(new ApiError(500, "Consulta indisponível")); await f.flush()
  assert.equal(f.estadoVazio()?.descricao, "Consulta indisponível")
  await f.mudar("Ana"); await f.avancar(300)
  f.runtime.unmount(); assert.equal(f.pedidos[1].signal.aborted, true)
  f.pedidos[1].reject(new ApiError(500, "Erro obsoleto")); await f.flush()
  assert.notEqual(f.estadoVazio()?.descricao, "Erro obsoleto")
})

function authFixture(eu) {
  const runtime = hooks(), window = janela(), sessao = carregar("api/sessao.ts"), historico = []
  window.location.hash = "#/financeiro"
  window.history = { replaceState(_s, _t, url) { historico.push(url); window.location.hash = url } }
  const conta = { id: 1, nome: "QA", email: "qa@example.test", perfil: "admin", ativo: true, funcionario_id: null }
  const modulo = carregar("auth-context.tsx", { react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/api/sessao": sessao,
    "@/api": { ApiError, authApi: { eu, login: async () => conta, logout: async () => {} } },
  }, { window })
  runtime.render(() => modulo.AuthProvider({ children: "app" }))
  return { runtime, window, historico, conta, async estado() { return (await runtime.flush())?.props.value } }
}

test("AUTH-01: restauração aguarda /eu; sem sessão normaliza URL e histórico sem montar rota protegida", async () => {
  const eu = diferida(), f = authFixture(() => eu.promise)
  assert.equal(await f.estado(), undefined); assert.equal(f.window.location.hash, "#/financeiro")
  eu.reject(new ApiError(401, "Sem sessão")); assert.equal((await f.estado()).autenticado, false)
  assert.equal(f.window.location.hash, "#/login"); assert.equal(f.historico.length, 1)
  f.window.location.hash = "#/vendas"; f.window.dispatchEvent(new Event("hashchange")); await f.estado()
  assert.equal(f.window.location.hash, "#/login")
  f.window.location.hash = "#/financeiro"; f.window.dispatchEvent(new Event("popstate")); await f.estado()
  assert.equal(f.window.location.hash, "#/login")
  f.runtime.unmount()
})

test("AUTH-01: logout substitui URL antiga e login novo preserva destino Visão geral", async () => {
  const f = authFixture(async () => ({ id: 1, nome: "QA", perfil: "admin", ativo: true, funcionario_id: null }))
  let estado = await f.estado(); assert.equal(f.window.location.hash, "#/financeiro")
  await estado.sair(); estado = await f.estado()
  assert.equal(estado.autenticado, false); assert.equal(f.window.location.hash, "#/login")
  await estado.entrar("qa@example.test", "somente-teste"); await f.estado()
  assert.equal(f.window.location.hash, "/visao-geral")
  f.runtime.unmount()
})

test("subsídio da 1ª parcela abre travado, quita pelo status e não é oferecido em lançamento novo", async () => {
  const subsidio = { ...salvo, id: 30, categoria: "subsidio", descricao: "Subsídio da 1ª parcela · Financiamento #1 · Banco · Cliente", valor: 100 }
  const f = lancamentoFixture(subsidio); await f.flush()
  assert.match(texto(arvore(f.tree).find(n => n?.type === "DialogDescription")), /Gerado pela confirmação da 1ª parcela: só status, forma e data/)
  assert.equal(f.input("Descrição").props.disabled, true); assert.equal(f.input("Valor").props.disabled, true)
  assert.ok(opcoesCategoria(f).includes("subsidio"), "o valor atual aparece no campo travado")
  await f.salvar(); assert.equal(f.pedidos[0][1].categoria, "subsidio")
  f.runtime.unmount()
  const novo = lancamentoFixture(); await novo.flush()
  assert.equal(opcoesCategoria(novo).includes("subsidio"), false)
  await novo.props({ lancamento: null }); novo.runtime.unmount()
})

function opcoesCategoria(f) {
  return arvore(f.field("Categoria").props.children({ id: "categoria" })).filter(n => n?.type === "SelectItem").map(n => n.props.value)
}
