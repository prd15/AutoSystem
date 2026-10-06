import test from "node:test"
import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { setImmediate as proximoTurno } from "node:timers/promises"
import ts from "typescript"

// Harness sem dependências novas: executa os componentes/hooks reais com efeitos e
// promises controlados. Não substitui uma homologação do navegador com o backend.
function hooks() {
  const slots = []
  let indice = 0
  let efeitos = []
  let renderizar
  let resultado
  let sujo = false
  let montado = true
  let publicacoesAposUnmount = 0
  const igual = (a, b) => a && b && a.length === b.length && a.every((v, i) => Object.is(v, b[i]))
  const react = {
    useState(inicial) {
      const i = indice++
      slots[i] ??= { valor: typeof inicial === "function" ? inicial() : inicial }
      return [slots[i].valor, valor => {
        if (!montado) { publicacoesAposUnmount++; return }
        slots[i].valor = typeof valor === "function" ? valor(slots[i].valor) : valor
        sujo = true
      }]
    },
    useRef(inicial) { const i = indice++; slots[i] ??= { current: inicial }; return slots[i] },
    useCallback(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, fn }
      return slots[i].fn
    },
    useMemo(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, valor: fn() }
      return slots[i].valor
    },
    useEffect(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) {
        slots[i]?.limpar?.()
        slots[i] = { deps }
        efeitos.push(() => { slots[i].limpar = fn() })
      }
    },
    createContext: valor => ({ valor, Provider: "Provider" }),
    useContext: contexto => contexto.valor,
  }
  return {
    react,
    publicacoesAposUnmount: () => publicacoesAposUnmount,
    render(fn = renderizar) {
      renderizar = fn; indice = 0; sujo = false
      resultado = fn()
      const pendentes = efeitos; efeitos = []
      pendentes.forEach(fn => fn())
      return resultado
    },
    async flush() {
      for (let i = 0; i < 8; i++) { await proximoTurno(); if (montado && sujo) this.render() }
      return resultado
    },
    unmount() { montado = false; slots.forEach(slot => slot?.limpar?.()); efeitos = [] },
  }
}

const jsx = (type, props) => ({ type, props })
function carregar(arquivo, mocks = {}, globais = {}) {
  // O Node não fornece import.meta.env do Vite. Só a base de ambiente é substituída.
  const fonte = readFileSync(new URL(`../src/${arquivo}`, import.meta.url), "utf8").replace("import.meta.env.VITE_API_BASE", "undefined")
  const codigo = ts.transpileModule(fonte, { fileName: arquivo, compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2023, jsx: ts.JsxEmit.ReactJSX,
  } }).outputText
  const exports = {}
  const require = nome => {
    if (mocks[nome]) return mocks[nome]
    if (nome === "react/jsx-runtime") return { jsx, jsxs: jsx }
    if (nome.startsWith("@/components/") || nome.startsWith("@/features/") || nome === "lucide-react") return new Proxy({}, { get: (_, prop) => prop })
    throw new Error(`Import sem mock: ${nome}`)
  }
  new Function("require", "exports", ...Object.keys(globais), codigo)(require, exports, ...Object.values(globais))
  return exports
}

const formato = carregar("lib/format.ts")
const helpers = carregar("features/visao-geral/visao-geral-helpers.ts")
const utils = { cn: (...args) => args.filter(v => typeof v === "string").join(" ") }
const apresentacao = { ORDEM_STATUS: ["disponivel", "reservado", "vendido"], ROTULO_STATUS: { disponivel: "Disponível", reservado: "Reservado", vendido: "Vendido" } }
const storeProibido = new Proxy(apresentacao, { get(obj, chave) {
  if (chave in obj) return obj[chave]
  throw new Error("Leitura do store proibida: " + String(chave))
} })
function diferida() {
  let resolve, reject
  const promise = new Promise((ok, erro) => { resolve = ok; reject = erro })
  return { promise, resolve, reject }
}
function arvore(no) {
  if (!no || typeof no !== "object") return []
  if (Array.isArray(no)) return no.flatMap(arvore)
  if (typeof no.type === "function") return arvore(no.type(no.props))
  return [no, ...arvore(no.props?.children)]
}
function texto(no) {
  if (Array.isArray(no)) return no.map(texto).join(" ")
  if (typeof no === "string" || typeof no === "number") return String(no)
  if (typeof no?.type === "function") return texto(no.type(no.props))
  return no?.props ? texto(no.props.children) : ""
}
const indicador = { veiculos_em_estoque: 77, disponiveis: 51, reservados: 26, valor_estoque: 9876543, vendas_no_mes: 17, vendas_mes_anterior: 9, faturamento_mes: 432123, faturamento_mes_anterior: 123432 }
const veiculo = (id, status = "disponivel", dias = 60, placa = "ABC1D23") => ({ id, marca: "Marca API", modelo: "Modelo API", cor: "azul", ano: 2026, preco: 876543, status, dias_em_estoque: dias, placa, criado_em: "2099-01-01" })
function dados() {
  return {
    resumo: { ...indicador },
    meses: [{ mes: "2026-09", rotulo: "Rótulo do servidor", faturamento: 765432, vendas: 23 }],
    marcas: [{ marca: "Marca agregada API", quantidade: 19, valor: 3456789 }],
    veiculos: { itens: [veiculo(11), veiculo(12, "vendido")], total: 222, resumo: { por_status: { disponivel: 111, reservado: 22, vendido: 89 } } },
    vendas: Array.from({ length: 7 }, (_, i) => ({ id: 100 - i, data_venda: "2026-10-03", vendedor: "Funcionário com nome diferente da conta", valor_venda: 123456 + i, veiculo: { id: 12, marca: "Marca embutida", modelo: "Modelo embutido" }, cliente: { id: 1, nome: "Cliente embutido" } })),
  }
}
function fixture({ perfil = "admin", funcionario = { id: 8, nome: "Nome real", cargo: "vendedor", comissao: 2.75 }, integrada = false } = {}) {
  const sessao = carregar("api/sessao.ts")
  let usuario = { id: 5, nome: "Conta API", perfil, funcionarioId: funcionario?.id ?? null, funcionario }
  let contexto = { revisao: 0, sessaoAtiva: () => true }
  let fase = "pagina"
  let runtime, modulo, leituraAtual, tree, paginaMontada = true
  const chamadas = [], acoes = []
  const consultar = (tipo, signal, args) => {
    const tarefa = { tipo, signal, args, fase, ...diferida() }
    chamadas.push(tarefa)
    return tarefa.promise
  }
  const api = {
    indicadoresApi: { resumo: signal => consultar("resumo", signal), faturamentoMensal: (meses, signal) => consultar("meses", signal, meses), estoquePorMarca: signal => consultar("marcas", signal) },
    veiculosApi: { listar: (filtro, signal) => consultar("veiculos", signal, filtro) },
    vendasApi: { listar: (filtro, signal) => consultar("vendas", signal, filtro) },
  }
  const auth = { useAuth: () => ({ usuario }) }
  let providerRuntime, provider
  const renderProvider = () => {
    fase = "provider"
    const elemento = providerRuntime.render(() => provider.VendasProvider({ children: null }))
    contexto = elemento.props.value
    fase = "pagina"
  }
  if (integrada) {
    providerRuntime = hooks()
    provider = carregar("features/vendas/vendas-context.tsx", { react: providerRuntime.react, "@/api": api, "@/api/sessao": sessao })
    renderProvider()
  }
  function montar() {
    paginaMontada = true
    runtime = hooks()
    const vendasContext = { useVendas: () => contexto }
    const leitura = carregar("features/vendas/use-leitura-vendas.ts", { react: runtime.react, "./vendas-context": vendasContext })
    const hook = carregar("features/visao-geral/use-visao-geral.ts", { react: runtime.react, "@/api": api, "@/api/sessao": sessao, "@/auth-context": auth, "@/features/vendas/use-leitura-vendas": leitura, "@/features/vendas/vendas-context": vendasContext })
    modulo = carregar("features/visao-geral/visao-geral-page.tsx", {
      "@/auth-context": auth,
      "@/app-context": { useApp: () => ({ navegar: destino => acoes.push(["navegar", destino]), setNovoVeiculo: v => acoes.push(["novo", v]), setVenda: v => acoes.push(["venda", v]), setVendaVeiculoId: v => acoes.push(["veiculo", v]) }) },
      "./use-visao-geral": { useVisaoGeral: () => (leituraAtual = hook.useVisaoGeral()) },
      "./visao-geral-helpers": helpers, "@/data/store": storeProibido, "@/lib/format": formato, "@/lib/utils": utils,
      recharts: new Proxy({}, { get: (_, prop) => prop }),
    })
    runtime.render(() => (tree = modulo.VisaoGeralPage()))
  }
  montar()
  return {
    chamadas, acoes, sessao,
    get runtime() { return runtime },
    get leitura() { return leituraAtual },
    get usuario() { return usuario },
    nos: () => arvore(tree), texto: () => texto(tree),
    lote: () => chamadas.filter(c => c.fase === "pagina").slice(-5),
    resolver(lote = this.lote(), resposta = dados()) { lote.forEach(c => c.resolve(resposta[c.tipo])) },
    async flush() { if (integrada) { await providerRuntime.flush(); contexto = providerRuntime.render().props.value; if (paginaMontada) runtime.render() }; await runtime.flush() },
    retry() { leituraAtual.recarregar(); runtime.render() },
    revisar() { contexto = { ...contexto, revisao: contexto.revisao + 1 }; runtime.render() },
    trocarSessao(mesmaConta = false) { sessao.iniciarTransicaoDeSessao(); usuario = { ...usuario, id: mesmaConta ? usuario.id : 99 }; runtime.render() },
    async vender() { contexto.aplicarVenda({ venda: dados().vendas[0], indicadores: { ...indicador, vendas_no_mes: 18 } }); await this.flush() },
    async conflito() { contexto.invalidarLeituras(); await this.flush() },
    navegarFora() { paginaMontada = false; runtime.unmount() },
    remount() { runtime.unmount(); montar() },
    unmount() { paginaMontada = false; runtime.unmount(); providerRuntime?.unmount() },
  }
}
const kpi = (f, nome) => f.nos().find(n => n.type === "KpiCard" && n.props.rotulo.includes(nome))?.props
const botao = (f, nome) => f.nos().find(n => n.type === "Button" && texto(n).includes(nome))

test("inicia os três indicadores e os dois recursos auxiliares antes de qualquer resolução; loading sem zeros", () => {
  const f = fixture()
  assert.deepEqual(f.lote().map(c => c.tipo), ["resumo", "meses", "marcas", "veiculos", "vendas"])
  assert.equal(f.lote()[1].args, 6)
  assert.ok(f.lote().every(c => c.signal instanceof AbortSignal))
  assert.ok(f.nos().some(n => n.props.role === "status" && n.props["aria-busy"]))
  assert.equal(kpi(f, "Veículos"), undefined)
  assert.ok(!f.texto().includes("Nenhuma venda")); f.unmount()
})
for (const perfil of ["admin", "gerente"]) test(perfil + ": KPIs, série, rótulo, marcas, status, ações e valores reais da API", async () => {
  const f = fixture({ perfil }); f.resolver(); await f.flush()
  assert.equal(kpi(f, "Veículos").valor, 77)
  assert.equal(kpi(f, "Valor em estoque").valor, formato.moedaCompacta(indicador.valor_estoque))
  assert.equal(kpi(f, "Vendas em").valor, 17)
  assert.equal(kpi(f, "Faturamento do").valor, formato.moedaCompacta(indicador.faturamento_mes))
  const chart = f.nos().find(n => n.type === "AreaChart")
  assert.deepEqual(chart.props.data, dados().meses)
  assert.equal(f.nos().find(n => n.type === "XAxis").props.dataKey, "rotulo")
  const tooltip = f.nos().find(n => n.type === "Tooltip").props.content
  assert.ok(texto(tooltip.type({ active: true, payload: [{ payload: chart.props.data[0] }] })).includes("Rótulo do servidor"))
  assert.ok(f.texto().includes("Marca agregada API")); assert.ok(f.texto().includes(formato.moedaCurta(3456789)))
  assert.ok(f.texto().includes(formato.moedaCurta(876543)))
  assert.ok(f.texto().includes("111")) // Resumo do backend, diferente dos dois itens da fixture.
  botao(f, "Registrar venda").props.onClick(); botao(f, "Cadastrar veículo").props.onClick()
  assert.deepEqual(f.acoes, [["veiculo", null], ["venda", true], ["navegar", "estoque"], ["novo", true]])
  assert.equal(f.nos().filter(n => n.type === "VeiculoTile").length, 5)
  assert.ok(f.nos().filter(n => n.type === "VeiculoTile").every(n => n.props.cor === "azul" && n.props.marca === "Marca embutida"))
  assert.ok(f.texto().includes("Cliente embutido")); assert.ok(!f.texto().includes(formato.moedaCurta(123461)))
  f.unmount()
})
test("vendedor: escopo da API sem filtro por nome, ações, ocultações e taxa real da sessão", async () => {
  const f = fixture({ perfil: "vendedor" }); f.resolver(); await f.flush()
  assert.equal(kpi(f, "Minhas vendas").valor, 17)
  assert.equal(kpi(f, "Meu faturamento").valor, formato.moedaCompacta(432123))
  assert.equal(kpi(f, "Meu ticket").valor, formato.moedaCompacta(432123 / 17))
  assert.equal(kpi(f, "Minha comissão").valor, formato.moedaCompacta(432123 * 0.0275))
  assert.equal(kpi(f, "Minha comissão").detalhe, "Taxa cadastrada de 2,75%")
  assert.ok(f.texto().includes("Funcionário com nome diferente da conta"))
  assert.equal(f.nos().filter(n => n.type === "VeiculoTile").length, 5)
  assert.deepEqual(f.nos().find(n => n.type === "AreaChart").props.data, dados().meses)
  assert.ok(f.texto().includes("19 veículos"))
  assert.equal(kpi(f, "Valor em estoque"), undefined)
  assert.equal(botao(f, "Cadastrar veículo"), undefined)
  assert.ok(!f.texto().includes(formato.moedaCurta(3456789)))
  assert.ok(!f.texto().includes(formato.moedaCurta(876543)))
  assert.ok(!f.texto().includes(formato.moedaCompacta(indicador.valor_estoque)))
  botao(f, "Registrar venda").props.onClick(); assert.deepEqual(f.acoes, [["veiculo", null], ["venda", true]])
  f.unmount()
})
for (const funcionario of [null, { id: 8, nome: "Outro cargo", cargo: "gerente", comissao: 8 }]) test("funcionário ausente ou cargo não vendedor não inventa comissão: " + funcionario?.cargo, async () => {
  const f = fixture({ perfil: "vendedor", funcionario }); f.resolver(); await f.flush()
  assert.equal(kpi(f, "Minha comissão").valor, "—")
  assert.equal(kpi(f, "Minha comissão").detalhe, "Comissão não configurada")
  assert.equal(kpi(f, "Minha comissão").tendencia, undefined); f.unmount()
})
test("taxa zero real continua configurada", async () => {
  const f = fixture({ perfil: "vendedor", funcionario: { id: 8, cargo: "vendedor", comissao: 0 } }); f.resolver(); await f.flush()
  assert.equal(kpi(f, "Minha comissão").valor, formato.moedaCompacta(0))
  assert.equal(kpi(f, "Minha comissão").detalhe, "Taxa cadastrada de 0,0%"); f.unmount()
})
for (const tipo of ["resumo", "meses", "marcas", "veiculos", "vendas"]) test("falha em " + tipo + " mostra erro explícito, sem empty, e retry recupera", async () => {
  const f = fixture(); const lote = f.lote()
  lote.find(c => c.tipo === tipo).reject(new Error("Erro API explícito")); await f.flush()
  assert.ok(f.nos().some(n => n.props.role === "alert"))
  assert.ok(f.texto().includes("Erro API explícito")); assert.ok(!f.texto().includes("Nenhuma venda"))
  botao(f, "Tentar novamente").props.onClick(); await f.flush()
  assert.ok(lote.every(c => c.signal.aborted)); assert.equal(f.lote().length, 5)
  f.resolver(); await f.flush(); assert.equal(kpi(f, "Veículos").valor, 77); f.unmount()
})
test("respostas válidas vazias e série zerada exibem empty sem erro", async () => {
  const f = fixture(); const vazio = dados()
  vazio.resumo = Object.fromEntries(Object.keys(indicador).map(k => [k, 0]))
  vazio.meses = [{ mes: "2026-09", rotulo: "Zero API", faturamento: 0, vendas: 0 }]
  vazio.marcas = []; vazio.vendas = []; vazio.veiculos = { itens: [], total: 0, resumo: { por_status: { disponivel: 0, reservado: 0, vendido: 0 } } }
  f.resolver(f.lote(), vazio); await f.flush()
  assert.equal(kpi(f, "Veículos").valor, 0)
  assert.ok(f.texto().includes("Nenhuma venda registrada."))
  assert.ok(f.texto().includes("Nenhuma marca em estoque."))
  assert.ok(f.texto().includes("Nenhuma venda nos últimos 6 meses."))
  assert.ok(f.texto().includes("Tudo em dia no estoque."))
  assert.equal(f.nos().find(n => n.type === "AreaChart").props.data[0].rotulo, "Zero API")
  assert.ok(!f.nos().some(n => n.props.role === "alert")); f.unmount()
})
for (const evento of ["retry", "revisar"]) for (const falha of [false, true]) test(evento + ": resposta/erro antigo não sobrescreve nova leitura (erro=" + falha + ")", async () => {
  const f = fixture(); const antiga = f.lote(); f[evento]()
  assert.ok(antiga.every(c => c.signal.aborted))
  assert.equal(kpi(f, "Veículos"), undefined)
  const novo = dados(); novo.resumo.veiculos_em_estoque = 88
  f.resolver(f.lote(), novo); await f.flush()
  if (falha) antiga[0].reject(new Error("Erro antigo")); else f.resolver(antiga)
  await f.flush(); assert.equal(kpi(f, "Veículos").valor, 88)
  assert.ok(!f.texto().includes("Erro antigo")); f.unmount()
})
test("revisão esconde imediatamente sucesso anterior", async () => {
  const f = fixture(); f.resolver(); await f.flush(); f.revisar()
  assert.equal(kpi(f, "Veículos"), undefined); assert.ok(f.nos().some(n => n.props.role === "status")); f.unmount()
})
for (const falha of [false, true]) test("unmount impede publicação tardia de sucesso/erro (erro=" + falha + ")", async () => {
  const f = fixture(); const antigas = f.lote(); const runtime = f.runtime
  f.unmount()
  assert.ok(antigas.every(c => c.signal.aborted))
  if (falha) antigas[0].reject(new Error("Resposta após unmount")); else f.resolver(antigas)
  await runtime.flush()
  assert.equal(runtime.publicacoesAposUnmount(), 0)
})
test("ações rápidas e permissões permanecem durante loading e erro", async () => {
  const f = fixture({ perfil: "vendedor" })
  assert.equal(botao(f, "Cadastrar veículo"), undefined)
  botao(f, "Registrar venda").props.onClick()
  f.lote()[0].reject(new Error("Falha")); await f.flush()
  botao(f, "Registrar venda").props.onClick()
  assert.deepEqual(f.acoes, [["veiculo", null], ["venda", true], ["veiculo", null], ["venda", true]])
  f.unmount()
})
test("unmount aborta todos os recursos e remount ignora resposta antiga", async () => {
  const f = fixture(); const antiga = f.lote(); f.remount()
  assert.ok(antiga.every(c => c.signal.aborted)); f.resolver(antiga); await f.flush()
  assert.equal(kpi(f, "Veículos"), undefined)
  f.resolver(); await f.flush(); assert.equal(kpi(f, "Veículos").valor, 77); f.unmount()
})
for (const mesmaConta of [false, true]) for (const falha of [false, true]) test("sessão nova (mesma conta=" + mesmaConta + ") rejeita 200/erro antigo (erro=" + falha + ")", async () => {
  const f = fixture(); const antiga = f.lote()
  // Transição começa antes do React receber o novo usuário.
  f.sessao.iniciarTransicaoDeSessao()
  if (falha) antiga[0].reject(new Error("Erro da sessão anterior")); else f.resolver(antiga)
  await f.flush()
  assert.equal(kpi(f, "Veículos"), undefined); assert.ok(!f.texto().includes("Erro da sessão anterior"))
  f.trocarSessao(mesmaConta)
  assert.ok(antiga.every(c => c.signal.aborted))
  const novo = dados(); novo.resumo.veiculos_em_estoque = 99
  f.resolver(f.lote(), novo); await f.flush(); assert.equal(kpi(f, "Veículos").valor, 99); f.unmount()
})
for (const duranteCarga of [false, true]) test("VendasProvider real: venda atualiza página aberta sem F5 (durante carga=" + duranteCarga + ")", async () => {
  const f = fixture({ integrada: true }); const antiga = f.lote()
  if (!duranteCarga) { f.resolver(); await f.flush() }
  await f.vender()
  assert.ok(antiga.every(c => c.signal.aborted)); assert.equal(kpi(f, "Veículos"), undefined)
  const novo = dados(); novo.resumo.vendas_no_mes = 18; novo.resumo.veiculos_em_estoque = 76
  novo.meses[0].vendas = 24; novo.marcas[0].quantidade = 18; novo.veiculos.itens = []; novo.vendas = []
  f.resolver(f.lote(), novo); await f.flush(); f.resolver(antiga); await f.flush()
  assert.equal(kpi(f, "Vendas em").valor, 18); assert.equal(kpi(f, "Veículos").valor, 76)
  assert.equal(f.nos().find(n => n.type === "AreaChart").props.data[0].vendas, 24)
  assert.ok(f.texto().includes("Nenhuma venda registrada.")); f.unmount()
})
test("venda durante navegação e remount consulta APIs novamente", async () => {
  const f = fixture({ integrada: true }); const antiga = f.lote(); f.navegarFora()
  await f.vender(); f.remount()
  const novo = dados(); novo.resumo.vendas_no_mes = 18
  f.resolver(f.lote(), novo); f.resolver(antiga); await f.flush()
  assert.equal(kpi(f, "Vendas em").valor, 18); f.unmount()
})
test("VendasProvider real: conflito sem envelope força GET de todos os recursos", async () => {
  const f = fixture({ integrada: true }); f.resolver(); await f.flush()
  const quantidade = f.chamadas.length; await f.conflito()
  assert.equal(f.chamadas.length, quantidade + 5)
  assert.equal(kpi(f, "Veículos"), undefined)
  const novo = dados(); novo.resumo.veiculos_em_estoque = 76
  f.resolver(f.lote(), novo); await f.flush(); assert.equal(kpi(f, "Veículos").valor, 76); f.unmount()
})
test("alertas usam dias do servidor: limites 29/30 e 59/60, vendido excluído e placa", () => {
  const lista = [veiculo(1, "reservado", 29), veiculo(2, "reservado", 30, null), veiculo(3, "disponivel", 59), veiculo(4, "disponivel", 60, null), veiculo(5, "vendido", 999, null), veiculo(6, "reservado", 0, null)]
  assert.deepEqual(helpers.alertasDeEstoque(lista).map(a => [a.v.id, a.tipo]), [[2, "reserva"], [4, "parado"], [2, "placa"], [4, "placa"], [6, "placa"]])
  assert.equal(helpers.alertasDeEstoque(lista)[0].texto, "Reservado há 30 dias")
  assert.equal(helpers.alertasDeEstoque(lista)[1].texto, "60 dias sem venda")
  // Datas futuras com idade alta e datas passadas com idade baixa: só conta o servidor.
  assert.equal(helpers.alertasDeEstoque([{ ...veiculo(7, "reservado", 29), criado_em: "2000-01-01" }]).length, 0)
  assert.equal(helpers.alertasDeEstoque([{ ...veiculo(7, "reservado", undefined), dias_em_estoque: undefined, criado_em: "2000-01-01" }]).length, 0)
})
test("alertas preservam ordem dos grupos, repetição do veículo e limite final de cinco", () => {
  const lista = [veiculo(1, "disponivel", 60, null), veiculo(2, "reservado", 30, null), veiculo(3, "reservado", 31, null), veiculo(4, "disponivel", 61, null)]
  assert.deepEqual(helpers.alertasDeEstoque(lista).map(a => [a.v.id, a.tipo]), [[2, "reserva"], [3, "reserva"], [1, "parado"], [4, "parado"], [1, "placa"]])
})
test("AuthProvider preserva funcionário real ao restaurar e ao entrar; ausência permanece null", async () => {
  const runtime = hooks(), sessao = carregar("api/sessao.ts")
  const funcionario = { id: 8, nome: "Funcionário da sessão", cargo: "vendedor", comissao: 3.45 }
  let resposta = { id: 5, nome: "Conta", email: "conta@api", perfil: "vendedor", ativo: true, funcionario_id: 8, funcionario }
  const auth = carregar("auth-context.tsx", {
    react: runtime.react, "@/api": { ApiError: Error, authApi: { eu: async () => resposta, login: async () => resposta, logout: async () => {} } },
    "@/api/sessao": sessao, "@/data/store": storeProibido,
  }, { localStorage: { getItem: () => JSON.stringify([{ id: 999, ativo: true }]) } })
  runtime.render(() => auth.AuthProvider({ children: null })); let tree = await runtime.flush()
  assert.deepEqual(tree.props.value.usuario.funcionario, funcionario)
  assert.equal(tree.props.value.usuario.funcionarioId, 8)
  resposta = { ...resposta, funcionario: { ...funcionario, comissao: 4.56 } }
  await tree.props.value.entrar("conta@api", "senha"); tree = await runtime.flush()
  assert.equal(tree.props.value.usuario.funcionario.comissao, 4.56)
  resposta = { ...resposta, funcionario_id: null, funcionario: null }
  await tree.props.value.entrar("conta@api", "senha"); tree = await runtime.flush()
  assert.equal(tree.props.value.usuario.funcionario, null)
  assert.equal(tree.props.value.usuario.funcionarioId, null); runtime.unmount()
})
