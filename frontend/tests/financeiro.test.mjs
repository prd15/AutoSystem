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
  const igual = (a, b) => a && b && a.length === b.length && a.every((v, i) => Object.is(v, b[i]))
  const react = {
    useState(inicial) {
      const i = indice++
      slots[i] ??= { valor: typeof inicial === "function" ? inicial() : inicial }
      return [slots[i].valor, valor => {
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
    useLayoutEffect(fn, deps) { return react.useEffect(fn, deps) },
    createContext: valor => ({ valor, Provider: "Provider" }),
    useContext: contexto => contexto.valor,
  }
  return {
    react,
    render(fn = renderizar) {
      renderizar = fn; indice = 0; sujo = false
      resultado = fn()
      const pendentes = efeitos; efeitos = []
      pendentes.forEach(fn => fn())
      return resultado
    },
    async flush() {
      for (let i = 0; i < 8; i++) { await proximoTurno(); if (sujo) this.render() }
      return resultado
    },
    unmount() { slots.forEach(slot => slot?.limpar?.()); efeitos = [] },
  }
}

const jsx = (type, props, key) => ({ type, props, key })
function carregar(arquivo, mocks = {}, globais = {}) {
  // O Node não fornece import.meta.env do Vite. Só a base de ambiente é substituída.
  const fonte = readFileSync(new URL(`../src/${arquivo}`, import.meta.url), "utf8").replace("import.meta.env.VITE_API_BASE", "undefined")
  const codigo = ts.transpileModule(fonte, { fileName: arquivo, compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2023, jsx: ts.JsxEmit.ReactJSX,
  } }).outputText
  const exports = {}
  const require = nome => {
    if (mocks[nome]) return mocks[nome]
    if (nome === "@/api/veiculos") return { EVENTO_VEICULOS_ATUALIZADOS: "autosystem:veiculos-atualizados" }
    if (nome === "react/jsx-runtime") return { jsx, jsxs: jsx }
    if (nome.startsWith("@/components/") || nome.startsWith("@/features/") || nome === "lucide-react") return new Proxy({}, { get: (_, prop) => prop })
    throw new Error(`Import sem mock: ${nome}`)
  }
  new Function("require", "exports", ...Object.keys(globais), codigo)(require, exports, ...Object.values(globais))
  return exports
}
const sessao = carregar("api/sessao.ts")
const formato = carregar("lib/format.ts")
function diferida() { let resolve, reject; const promise = new Promise((ok, erro) => { resolve = ok; reject = erro }); return { promise, resolve, reject } }
function arvore(no) { if (!no || typeof no !== "object") return []; if (Array.isArray(no)) return no.flatMap(arvore); return [no, ...arvore(no.props?.children)] }
function expandir(no) { if (!no || typeof no !== "object") return no; if (Array.isArray(no)) return no.map(expandir); if (typeof no.type === "function") return expandir(no.type(no.props)); return { ...no, props: { ...no.props, children: expandir(no.props?.children) } } }
const textoBruto = no => typeof no === "string" || typeof no === "number" ? String(no) : Array.isArray(no) ? no.map(textoBruto).join(" ") : no?.props ? textoBruto(no.props.children) + " " + (no.props.titulo ?? "") : ""
const texto = no => textoBruto(no).replace(/\s+/g, " ").trim()
const leituraModulo = runtime => carregar("features/financeiro/use-leitura-financeira.ts", { react: runtime.react, "@/api/sessao": sessao })
const pronta = dados => ({ dados, carregando: false, erro: null, recarregar: async () => true })
const l = { id: 11, vendedor: "Vendedor API", valor: 987.65, data: "2026-08-31", status: "pendente", categoria: "comissao", tipo: "saida", forma: null, venda_id: 7, veiculo_id: 9, descricao: "Comissão real" }
const grupo = { vendedor: l.vendedor, vendas: 1, faturamento: 12345.67, gerada: 987.65, paga: 0, pendente: 987.65, itens: [l] }
const cota = { id: 8, numero_cota: 12345, cliente_id: 3, cliente: { id: 3, nome: "Cliente embutido API" }, vendedor: l.vendedor, administradora: "Administradora", grupo: "G1", valor_carta: 1000, valor_total_plano: 1199.99, parcelas: 36, valor_parcela: 33.33, data_adesao: "2026-08-01", status: "ativo", veiculo_id: 9 }

test("clientes reais mantêm endpoints, filtros e payloads financeiros", async () => {
  const pedidos = []
  const api = Object.fromEntries(["get", "post", "patch"].map(metodo => [metodo, (...args) => { pedidos.push([metodo, ...args]); return Promise.resolve({}) }]))
  const financeiro = carregar("api/financeiro.ts", { "./client": { api } }).financeiroApi
  const funcionarios = carregar("api/funcionarios.ts", { "./client": { api } }).funcionariosApi
  const veiculos = carregar("api/veiculos.ts", { "./client": { api }, "./sessao": sessao }).veiculosApi
  const consorcios = carregar("api/consorcios.ts", { "./client": { api } }).consorciosApi
  const signal = new AbortController().signal
  await financeiro.comissoes.listar({ de: "2026-10-01", ate: "2026-10-31" }, signal)
  await financeiro.lancamentos.listar({ categoria: "comissao", status: "pendente" }, signal)
  await financeiro.comissoes.pagar("Nome real", "pix")
  await financeiro.lancamentos.quitar(42, "dinheiro")
  await financeiro.resumo({}, signal)
  await funcionarios.listarVendedoresAtivos(signal)
  await veiculos.obter(9)
  await consorcios.listar(signal)
  assert.deepEqual(pedidos, [
    ["get", "/comissoes", { de: "2026-10-01", ate: "2026-10-31" }, signal],
    ["get", "/lancamentos", { categoria: "comissao", status: "pendente" }, signal],
    ["post", "/comissoes/pagar", { vendedor: "Nome real", forma: "pix" }],
    ["patch", "/lancamentos/42/quitar", { forma: "dinheiro" }],
    ["get", "/financeiro/resumo", {}, signal],
    ["get", "/funcionarios/vendedores-ativos", undefined, signal],
    ["get", "/veiculos/9"], ["get", "/consorcios", undefined, signal],
  ])
})

test("leitura distingue loading, vazio, atualização, erro e retry sem usar resultado de outro período", async () => {
  const runtime = hooks(), modulo = leituraModulo(runtime), pedidos = []
  const ler = signal => { const p = diferida(); pedidos.push({ ...p, signal }); return p.promise }
  let chave = "outubro", estado
  runtime.render(() => estado = modulo.useLeituraFinanceira(chave, ler))
  assert.equal(estado.carregando, true); assert.equal(estado.dados, null)
  await runtime.flush(); pedidos[0].resolve([]); await runtime.flush()
  assert.deepEqual(estado.dados, []); assert.equal(estado.carregando, false)
  const antigoReload = estado.recarregar()
  runtime.render(); assert.equal(estado.carregando, true)
  chave = "novembro"; runtime.render()
  assert.equal(estado.dados, null)
  await runtime.flush(); pedidos[2].resolve(["novembro"]); await runtime.flush()
  pedidos[1].resolve(["outubro antigo"]); assert.equal(await antigoReload, false); await runtime.flush()
  assert.deepEqual(estado.dados, ["novembro"])
  const falha = estado.recarregar(); pedidos[3].reject(new Error("offline")); assert.equal(await falha, false); await runtime.flush()
  assert.equal(estado.erro, "offline"); assert.deepEqual(estado.dados, ["novembro"])
  const retry = estado.recarregar(); pedidos[4].resolve(["atual"]); assert.equal(await retry, true); await runtime.flush()
  assert.equal(estado.erro, null); assert.deepEqual(estado.dados, ["atual"])
  runtime.unmount()
})

test("callback de reload capturado antes da troca de período consulta a configuração atual", async () => {
  const runtime = hooks(), modulo = leituraModulo(runtime), chamadas = []
  let chave = "A", estado
  const a = async () => { chamadas.push("A"); return ["A"] }, b = async () => { chamadas.push("B"); return ["B"] }
  runtime.render(() => estado = modulo.useLeituraFinanceira(chave, chave === "A" ? a : b)); await runtime.flush()
  const recarregarAntigo = estado.recarregar
  chave = "B"; runtime.render(); await runtime.flush()
  await recarregarAntigo(); await runtime.flush()
  assert.deepEqual(chamadas, ["A", "B", "B"]); assert.deepEqual(estado.dados, ["B"])
})

test("leitura descarta respostas após desmontagem e transição de sessão", async () => {
  for (const encerrar of ["unmount", "sessao"]) {
    const runtime = hooks(), modulo = leituraModulo(runtime), pedido = diferida(); let estado
    const ler = () => pedido.promise
    runtime.render(() => estado = modulo.useLeituraFinanceira("sessao", ler)); await runtime.flush()
    if (encerrar === "unmount") runtime.unmount(); else sessao.iniciarTransicaoDeSessao()
    pedido.resolve(["dados privados antigos"]); await runtime.flush()
    assert.equal(estado.dados, null)
    assert.equal(await estado.recarregar(), false)
    runtime.unmount()
  }
})

function fixtureResumo(perfil = "admin") {
  const runtime = hooks(), leitura = leituraModulo(runtime), pedidos = [], vendas = { revisao: 0, sessaoAtiva: () => true }
  const modulo = carregar("features/financeiro/resumo-financeiro-context.tsx", {
    react: runtime.react, "./use-leitura-financeira": leitura,
    "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "@/features/vendas/vendas-context": { useVendas: () => vendas },
    "@/api": { financeiroApi: { resumo: (params, signal) => { const p = diferida(); pedidos.push({ ...p, params, signal }); return p.promise } } },
  })
  let estado
  runtime.render(() => { const el = modulo.ResumoFinanceiroProvider({ children: null }); estado = el.props.value; return el })
  return { runtime, pedidos, vendas, estado: () => estado }
}

for (const perfil of ["admin", "gerente", "vendedor"]) test(`resumo global: perfil ${perfil} e invalidação por venda`, async () => {
  const f = fixtureResumo(perfil); await f.runtime.flush()
  assert.equal(f.pedidos.length, perfil === "vendedor" ? 0 : 1)
  if (perfil !== "vendedor") {
    assert.deepEqual(f.pedidos[0].params, {})
    f.pedidos[0].resolve({ pendentes: 7 }); await f.runtime.flush(); assert.equal(f.estado().dados.pendentes, 7)
    const atualizar = f.estado().invalidar(); f.runtime.render(); assert.equal(f.estado().carregando, true)
    f.pedidos[1].reject(new Error("offline")); assert.equal(await atualizar, false); await f.runtime.flush()
    assert.equal(f.estado().erro, "offline")
    const retry = f.estado().recarregar(); f.pedidos[2].resolve({ pendentes: 5 }); await retry; await f.runtime.flush()
    f.vendas.revisao++; f.runtime.render(); assert.equal(f.estado().dados, null); await f.runtime.flush()
    assert.equal(f.pedidos.length, 4); f.pedidos[3].resolve({ pendentes: 6 }); await f.runtime.flush()
    assert.equal(f.estado().dados.pendentes, 6)
  } else { await f.estado().invalidar(); assert.equal(f.pedidos.length, 0) }
  f.runtime.unmount()
})

test("trava compartilhada impede pagamentos até finalizar e respeita sessão", async () => {
  const f = fixtureResumo("admin"); await f.runtime.flush()
  f.pedidos[0].resolve({ pendentes: 1 }); await f.runtime.flush()
  assert.equal(f.estado().iniciarPagamento(), true)
  assert.equal(f.estado().iniciarPagamento(), false)
  await f.runtime.flush(); assert.equal(f.estado().pagando, true)
  f.estado().finalizarPagamento(); await f.runtime.flush(); assert.equal(f.estado().pagando, false)
  f.vendas.sessaoAtiva = () => false; f.runtime.render(); assert.equal(f.estado().iniciarPagamento(), false)
})

function fixtureComissoes(opcoes = {}) {
  const runtime = hooks(), pagamentos = [], toasts = [], mutacao = diferida()
  let travado = false, reloads = 0, reloadOk = opcoes.reloadOk ?? true
  const grupos = opcoes.grupos ?? pronta([grupo]), pendencias = opcoes.pendencias ?? pronta([l])
  const contexto = { pagando: false, iniciarPagamento() { if (travado) return false; travado = true; return true }, finalizarPagamento() { travado = false } }
  const modulo = carregar("features/financeiro/comissoes.tsx", {
    react: runtime.react, "@/api/sessao": sessao,
    "@/api": { financeiroApi: { comissoes: { pagar: (...args) => { pagamentos.push(["lote", ...args]); return mutacao.promise } }, lancamentos: { quitar: (...args) => { pagamentos.push(["individual", ...args]); return mutacao.promise } } }, funcionariosApi: {} },
    "./use-leitura-financeira": { useLeituraFinanceira: () => opcoes.vendedores ?? pronta([{ comissao: 1.5 }]) },
    "./use-veiculos-financeiros": { useVeiculosFinanceiros: () => opcoes.veiculos ?? pronta({ 9: { veiculo: { marca: "Honda API", modelo: "Civic API", cor: "prata" } } }) },
    "./resumo-financeiro-context": { useResumoFinanceiro: () => contexto },
    "./lancamento-status": { LancamentoStatusBadge: "LancamentoStatusBadge" }, "@/lib/format": formato, "@/lib/utils": { cn: () => "" },
    sonner: { toast: Object.fromEntries(["success", "warning", "error"].map(tipo => [tipo, (...args) => toasts.push([tipo, ...args])])) },
  })
  let tree
  runtime.render(() => tree = expandir(modulo.Comissoes({ grupos, pendencias, periodoInvalido: opcoes.periodoInvalido ?? false, rotuloPeriodo: "no mês", onDadosAlterados: async () => { reloads++; return reloadOk } })))
  const itens = () => arvore(tree).filter(no => no.type === "DropdownMenuItem")
  return { runtime, pagamentos, mutacao, toasts, grupos, pendencias, itens, tree: () => tree, reloads: () => reloads, setReloadOk: v => { reloadOk = v }, buttons: () => arvore(tree).filter(no => no.type === "Button") }
}

test("comissões exibem dados do servidor e pendências globais, com legenda de vencimento", () => {
  const f = fixtureComissoes({ grupos: pronta([]) })
  assert.match(texto(f.tree()), /Nenhuma comissão no período/)
  assert.match(texto(f.tree()), /Honda API Civic API/)
  assert.match(texto(f.tree()), /vencimento em/)
  assert.doesNotMatch(texto(f.tree()), /venda em/)
  assert.match(texto(f.tree()), /Pendências de todos os períodos/)
  assert.equal(f.itens().length, 3)
})

test("comissões distinguem loading, erro/retry e vazio confirmado", async () => {
  let retries = 0
  const loading = fixtureComissoes({ grupos: { dados: null, carregando: true, erro: null }, pendencias: { dados: null, carregando: true, erro: null } })
  assert.match(texto(loading.tree()), /Carregando comissões/)
  assert.doesNotMatch(texto(loading.tree()), /Nenhuma comissão no período|Todas as comissões estão pagas/)
  const falha = fixtureComissoes({ grupos: { dados: null, carregando: false, erro: "offline", recarregar: async () => { retries++ } } })
  assert.match(texto(falha.tree()), /offline/)
  await falha.buttons().find(no => texto(no) === "Tentar novamente: comissões do período").props.onClick()
  assert.equal(retries, 1)
  const vazio = fixtureComissoes({ grupos: pronta([]), pendencias: pronta([]) })
  assert.match(texto(vazio.tree()), /Nenhuma comissão no período/); assert.match(texto(vazio.tree()), /Todas as comissões estão pagas/)
})

test("lote envia vendedor/forma, bloqueia clique repetido e quitação concorrente, usa total_pago", async () => {
  const f = fixtureComissoes()
  assert.match(texto(f.tree()), /inclusive fora do período/)
  f.itens()[0].props.onClick(); f.itens()[0].props.onClick(); f.itens()[3].props.onClick()
  assert.deepEqual(f.pagamentos, [["lote", l.vendedor, "pix"]])
  f.mutacao.resolve({ total_pago: 4567.89 }); await f.runtime.flush()
  assert.equal(f.reloads(), 1); assert.equal(f.toasts[0][0], "success")
  assert.match(f.toasts[0][2].description, /4.567,89/)
})

test("quitação individual envia ID/forma e falha no reload não repete pagamento", async () => {
  const f = fixtureComissoes({ reloadOk: false })
  f.itens()[3].props.onClick(); f.mutacao.resolve({ ...l, status: "pago" }); await f.runtime.flush()
  assert.deepEqual(f.pagamentos, [["individual", 11, "pix"]]); assert.equal(f.reloads(), 1)
  assert.deepEqual(f.toasts.map(t => t[0]), ["success", "warning"])
  assert.match(texto(f.tree()), /Pagamento concluído, mas os dados podem estar desatualizados/)
  f.itens()[0].props.onClick(); assert.equal(f.pagamentos.length, 1)
  f.setReloadOk(true); f.buttons().find(no => texto(no) === "Atualizar dados financeiros").props.onClick(); await f.runtime.flush()
  assert.equal(f.reloads(), 2); assert.equal(f.pagamentos.length, 1)
})

test("erro de mutação não anuncia sucesso nem dispara reload", async () => {
  const f = fixtureComissoes(); f.itens()[0].props.onClick(); f.mutacao.reject(new Error("Pagamento rejeitado")); await f.runtime.flush()
  assert.equal(f.reloads(), 0); assert.deepEqual(f.toasts.map(t => t[0]), ["error"]); assert.match(texto(f.tree()), /Pagamento rejeitado/)
})

test("lote não é oferecido para comissão sem vendedor, mas quitação individual permanece", () => {
  const semVendedor = { ...l, vendedor: null }
  const f = fixtureComissoes({ grupos: pronta([{ ...grupo, vendedor: "—", itens: [semVendedor] }]), pendencias: pronta([semVendedor]) })
  assert.equal(f.itens().length, 3); assert.match(texto(f.tree()), /Sem vendedor vinculado/)
})

test("pagamento da sessão anterior não publica sucesso nem recarrega dados", async () => {
  const f = fixtureComissoes(); f.itens()[0].props.onClick(); sessao.iniciarTransicaoDeSessao()
  f.mutacao.resolve({ total_pago: 1 }); await f.runtime.flush()
  assert.equal(f.reloads(), 0); assert.equal(f.toasts.length, 0)
})

test("pagamento após desmontar a aba atualiza leituras sem toast obsoleto", async () => {
  const f = fixtureComissoes(); f.itens()[0].props.onClick(); f.runtime.unmount()
  f.mutacao.resolve({ total_pago: 1 }); await f.runtime.flush()
  assert.equal(f.reloads(), 1); assert.equal(f.toasts.length, 0)
})

test("falhas auxiliares não escondem comissões nem impedem pagamentos", () => {
  const f = fixtureComissoes({ vendedores: { ...pronta(null), erro: "Funcionários offline" }, veiculos: pronta({ 9: { erro: "Veículo offline" } }) })
  assert.match(texto(f.tree()), /Funcionários offline/); assert.match(texto(f.tree()), /Veículo #9: Veículo offline/)
  assert.equal(f.itens().length, 6); assert.equal(f.itens()[0].props.disabled, false)
})

test("mapa de veículos consulta IDs distintos, isola erro e permite retry", async () => {
  const runtime = hooks(), chamadas = [], leitura = leituraModulo(runtime)
  let falhar = true, estado
  const modulo = carregar("features/financeiro/use-veiculos-financeiros.ts", {
    react: runtime.react, "./use-leitura-financeira": leitura,
    "@/api": { veiculosApi: { obter: async id => { chamadas.push(id); if (id === 9 && falhar) throw new Error("offline"); return { id, marca: "Veículo API" } } } },
  })
  runtime.render(() => estado = modulo.useVeiculosFinanceiros([9, 10, 9])); await runtime.flush()
  assert.deepEqual(chamadas, [9, 10]); assert.equal(estado.dados[9].erro, "offline"); assert.equal(estado.dados[10].veiculo.id, 10)
  falhar = false; await estado.recarregar(); await runtime.flush(); assert.equal(estado.dados[9].veiculo.id, 9)
})

function fixtureConsorcios(estado, veiculos = pronta({ 9: { veiculo: { marca: "Honda", modelo: "Civic", placa: "API1234" } } })) {
  const runtime = hooks()
  const modulo = carregar("features/financeiro/consorcios.tsx", {
    react: runtime.react, "@/features/consorcios/use-consorcios": { useConsorcios: () => estado },
    "./use-veiculos-financeiros": { useVeiculosFinanceiros: () => veiculos }, "@/lib/format": formato,
    "@/lib/primeira-parcela": carregar("lib/primeira-parcela.ts"), "@/lib/utils": { cn: (...classes) => classes.filter(Boolean).join(" ") },
    "@/features/consorcios/consorcio-helpers": carregar("features/consorcios/consorcio-helpers.ts"),
    "@/features/consorcios/confirmacao-consorcio": { confirmacaoConsorcio: "instancia", alvoConsorcio: item => ({ cota: item.id }), avisoLiberacaoConsorcio: () => undefined },
  })
  fixtureConsorcios.runtime = runtime
  return runtime.render(() => modulo.Consorcios())
}

test("consórcios financeiros usam cliente embutido, veículo API e total contratual sem reconstrução", () => {
  const tree = fixtureConsorcios({ consorcios: [cota], carregado: true, carregando: false, erro: null })
  assert.match(texto(tree), /Cliente embutido API/); assert.match(texto(tree), /Honda Civic/)
  assert.match(texto(tree), /1.199,99/); assert.doesNotMatch(texto(tree), /1.199,88/)
  const falha = fixtureConsorcios({ consorcios: [cota], carregado: true, carregando: false, erro: "Lista offline" }, pronta({ 9: { erro: "Veículo offline" } }))
  assert.match(texto(falha), /dados exibidos podem estar desatualizados/)
  assert.match(texto(falha), /Veículo #9: Veículo offline/); assert.doesNotMatch(texto(falha), /Não vinculado/)
  assert.match(texto(falha), /Cliente embutido API/)
})

test("consórcios distinguem loading, erro e vazio, com retry do contexto", async () => {
  let retries = 0
  for (const estado of [
    { carregado: false, carregando: true, erro: null },
    { carregado: false, carregando: false, erro: "offline" },
  ]) {
    const tree = fixtureConsorcios({ ...estado, consorcios: [], recarregar: async () => { retries++ } })
    assert.doesNotMatch(texto(tree), /Nenhum consórcio cadastrado/)
    if (estado.erro) { assert.match(texto(tree), /offline/); await arvore(tree).find(no => no.type === "Button").props.onClick() }
    else assert.match(texto(tree), /Carregando consórcios/)
  }
  assert.equal(retries, 1)
  assert.match(texto(fixtureConsorcios({ consorcios: [], carregado: true, carregando: false, erro: null })), /Nenhum consórcio cadastrado/)
})

test("Gestão Financeira mostra a 1ª parcela da cota, a ação de confirmar e o filtro de atraso", async () => {
  const base = { ...cota, status: "aguardando_primeira_parcela", primeira_parcela_com_desconto: 950, primeira_parcela_valor_pago: null, primeira_parcela_paga_em: null, vencimento_primeira_parcela: "2026-10-10", em_atraso: false, dias_em_atraso: 0 }
  let tree = fixtureConsorcios({ consorcios: [base, { ...base, id: 77, em_atraso: true, dias_em_atraso: 2 }], carregado: true, carregando: false, erro: null })
  const runtime = fixtureConsorcios.runtime
  assert.match(texto(tree), /vence em 10\/10\/2026/); assert.match(texto(tree), /1ª parcela em atraso há 2 dias/)
  assert.match(texto(tree), /venceu em 10\/10\/2026, sem desconto/)
  assert.deepEqual(arvore(tree).filter(no => no.type === "AcaoPrimeiraParcela").map(no => no.props.alvo.cota), [base.id, 77])
  const filtro = () => arvore(tree).find(no => no.type === "Button" && texto(no).startsWith("1ª parcela em atraso"))
  assert.equal(filtro().props["aria-pressed"], false)
  filtro().props.onClick(); tree = await runtime.flush()
  assert.equal(filtro().props["aria-pressed"], true)
  assert.deepEqual(arvore(tree).filter(no => no.type === "AcaoPrimeiraParcela").map(no => no.props.alvo.cota), [77])
  runtime.unmount()
})

test("contexto recarrega as cotas quando a confirmação da 1ª parcela avisa", async () => {
  const runtime = hooks(), pedidos = [], ouvintes = new Set()
  const modulo = carregar("features/consorcios/consorcios-context.tsx", {
    react: runtime.react, "@/api/sessao": sessao,
    "./use-consorcios": { ConsorciosContext: { Provider: "ConsorciosProvider" }, assinarAtualizacaoConsorcios: ouvinte => { ouvintes.add(ouvinte); return () => ouvintes.delete(ouvinte) } },
    "@/features/vendas/vendas-context": { useVendas: () => ({ revisao: 0 }) },
    "@/api": { consorciosApi: { listar: async () => { pedidos.push("listar"); return [cota] } } },
  })
  runtime.render(() => modulo.ConsorciosProvider({ children: null })); await runtime.flush()
  assert.equal(pedidos.length, 1); assert.equal(ouvintes.size, 1)
  for (const ouvinte of ouvintes) ouvinte()
  await runtime.flush(); assert.equal(pedidos.length, 2)
  runtime.unmount(); assert.equal(ouvintes.size, 0)
})

test("contexto compartilhado reconcilia cota e atualiza por revisão de venda sem duplicar montagem", async () => {
  const runtime = hooks(), pedidos = [], vendas = { revisao: 0 }, contexto = { Provider: "ConsorciosProvider" }
  const modulo = carregar("features/consorcios/consorcios-context.tsx", {
    react: runtime.react, "@/api/sessao": sessao,
    "./use-consorcios": { ConsorciosContext: contexto, assinarAtualizacaoConsorcios: () => () => {} },
    "@/features/vendas/vendas-context": { useVendas: () => vendas },
    "@/api": { consorciosApi: { listar: signal => { const p = diferida(); pedidos.push({ ...p, signal }); return p.promise } } },
  })
  let estado
  runtime.render(() => { const tree = modulo.ConsorciosProvider({ children: null }); estado = tree.props.value; return tree }); await runtime.flush()
  assert.equal(pedidos.length, 1); pedidos[0].resolve([cota]); await runtime.flush()
  const atualizada = { ...cota, status: "contemplado" }
  const reconciliacao = estado.reconciliar(atualizada); runtime.render()
  assert.equal(estado.consorcios[0].status, "contemplado")
  pedidos[1].resolve([atualizada]); assert.equal(await reconciliacao, true); await runtime.flush()
  vendas.revisao++; runtime.render(); await runtime.flush()
  assert.equal(pedidos.length, 3)
  pedidos[2].resolve([{ ...atualizada, status: "encerrado", veiculo_id: 12 }]); await runtime.flush()
  assert.equal(estado.consorcios[0].status, "encerrado"); assert.equal(estado.consorcios[0].veiculo_id, 12)
  const antiga = estado.recarregar(); sessao.iniciarTransicaoDeSessao(); pedidos[3].resolve([cota]); assert.equal(await antiga, false); await runtime.flush()
  assert.equal(estado.consorcios[0].status, "encerrado"); runtime.unmount()
})

function fixturePagina() {
  const runtime = hooks(), leitura = leituraModulo(runtime), chamadas = [], vendas = { revisao: 0 }
  let lista = [l], grupos = [grupo], invalidacoes = 0
  const resumo = { ...pronta({ pendentes: 13 }), revisao: 0, revisaoFinanceira: 0, invalidar: async () => { invalidacoes++; resumo.revisao++; resumo.revisaoFinanceira++; queueMicrotask(() => runtime.render()); return true } }
  const cotas = { consorcios: [cota, { ...cota, id: 9 }], carregado: true, carregando: false, erro: null }
  const api = { financeiroApi: {
    lancamentos: { listar: async (filtro, signal) => { chamadas.push(["pendencias", filtro, signal]); return lista } },
    comissoes: { listar: async (filtro, signal) => { chamadas.push(["grupos", filtro, signal]); return grupos } },
  } }
  const modulo = carregar("features/financeiro/financeiro-page.tsx", {
    react: runtime.react, "@/api": api, "@/api/sessao": sessao,
    "@/app-context": { useApp: () => ({ novoLancamento: false, simulador: false }) },
    "@/features/consorcios/use-consorcios": { useConsorcios: () => cotas }, "@/features/vendas/vendas-context": { useVendas: () => vendas },
    "./use-leitura-financeira": leitura, "./resumo-financeiro-context": { useResumoFinanceiro: () => resumo },
    "./comissoes": { Comissoes: "Comissoes" }, "./consorcios": { Consorcios: "Consorcios" }, "./financiamentos": { Financiamentos: "Financiamentos" },
    "./fluxo-caixa": { FluxoCaixa: "FluxoCaixa" }, "./lancamento-dialog": { LancamentoDialog: "LancamentoDialog" }, "./simulador-dialog": { SimuladorDialog: "SimuladorDialog" }, "./lancamento-status": { hojeFinanceiroISO: () => "2026-10-06" },
  })
  let tree
  runtime.render(() => tree = modulo.FinanceiroPage())
  const area = () => arvore(tree).find(no => no.props?.["aria-label"] === "Área da gestão financeira")
  return { runtime, chamadas, vendas, resumo, cotas, area, tree: () => tree, definirLista: valor => { lista = valor }, definirGrupos: valor => { grupos = valor }, invalidacoes: () => invalidacoes }
}

test("container carrega API por período, compartilha pendências globais e atualiza contadores após mutação", async () => {
  const f = fixturePagina(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 1); assert.deepEqual(f.chamadas[0][1], { categoria: "comissao", status: "pendente" })
  assert.equal(f.area().props.opcoes.find(o => o.valor === "comissoes").contagem, 1)
  assert.equal(f.area().props.opcoes.find(o => o.valor === "consorcios").contagem, 2)
  assert.equal(f.area().props.opcoes.find(o => o.valor === "fluxo").contagem, 13)
  f.area().props.onChange("comissoes"); f.runtime.render(); await f.runtime.flush()
  assert.deepEqual(f.chamadas[1][1], { de: "2026-10-01", ate: "2026-10-31" })
  assert.equal(f.chamadas.filter(c => c[0] === "pendencias").length, 1)
  let aba = arvore(f.tree()).find(no => no.type === "Comissoes")
  assert.strictEqual(aba.props.pendencias.dados[0], l)
  f.definirLista([]); f.definirGrupos([{ ...grupo, paga: 987.65, pendente: 0 }])
  const atualizacao = aba.props.onDadosAlterados(); await f.runtime.flush(); await atualizacao
  assert.equal(f.invalidacoes(), 1)
  assert.equal(f.area().props.opcoes.find(o => o.valor === "comissoes").contagem, undefined)
  aba = arvore(f.tree()).find(no => no.type === "Comissoes"); assert.equal(aba.props.grupos.dados[0].paga, 987.65)
  f.vendas.revisao++; f.runtime.render(); await f.runtime.flush()
  assert.equal(f.chamadas.filter(c => c[0] === "pendencias").length, 3)
  const periodo = arvore(f.tree()).find(no => no.props?.["aria-label"] === "Período")
  periodo.props.onChange("tudo"); f.runtime.render(); await f.runtime.flush()
  assert.deepEqual(f.chamadas.at(-1)[1], { de: null, ate: null })
  f.runtime.unmount()
})

test("container omite contagens desconhecidas e diálogos/fluxo invalidam leituras", async () => {
  const f = fixturePagina(); await f.runtime.flush()
  f.resumo.carregando = true; f.cotas.erro = "offline"; f.runtime.render()
  assert.equal(f.area().props.opcoes.find(o => o.valor === "fluxo").contagem, undefined)
  assert.equal(f.area().props.opcoes.find(o => o.valor === "consorcios").contagem, undefined)
  const fluxo = arvore(f.tree()).find(no => no.type === "FluxoCaixa")
  fluxo.props.onDadosAlterados(); await f.runtime.flush()
  assert.equal(f.invalidacoes(), 1)
  const dialogo = arvore(f.tree()).find(no => no.type === "LancamentoDialog")
  dialogo.props.onSalvo(); await f.runtime.flush(); assert.equal(f.invalidacoes(), 2)
  const fluxoAtual = arvore(f.tree()).find(no => no.type === "FluxoCaixa")
  assert.equal(fluxoAtual.props.versaoDados, 2)
})

test("app-shell usa resumo API e omite badge financeiro em loading/erro", async () => {
  const runtime = hooks(), resumo = pronta({ pendentes: 17 }); let retries = 0
  resumo.recarregar = async () => { retries++ }
  const modulo = carregar("components/app-shell.tsx", {
    react: runtime.react, "@/app-context": { ROTAS: { financeiro: { titulo: "Gestão financeira", icone: "Wallet" } }, useApp: () => ({ rota: "financeiro", rotasPermitidas: ["financeiro"] }) },
    "@/auth-context": { useAuth: () => ({ usuario: { id: 1, perfil: "admin", nome: "Administrador", funcionarioId: 2 } }) },
    "@/components/theme-provider": { useTheme: () => ({ tema: "light" }) },
    "@/features/financiamentos/use-financiamentos": { FinanciamentosProvider: "FinanciamentosProvider", useFinanciamentos: () => ({ dados: [], carregando: false }) },
    "@/features/financeiro/resumo-financeiro-context": { ResumoFinanceiroProvider: "ResumoFinanceiroProvider", useResumoFinanceiro: () => resumo },
    "@/features/consorcios/use-consorcios": { useConsorcios: () => ({ consorcios: [], carregado: true }) },
    "@/features/vendas/vendas-context": { useVendas: () => ({ indicadores: null }) },
    "./use-contagem-clientes": { useContagemClientes: () => ({ total: undefined }) },
    "@/lib/utils": { cn: () => "" }, "@/lib/plataforma": { teclaMod: () => "Ctrl" }, sonner: { toast: {} },
  })
  let tree
  runtime.render(() => {
    const wrapper = modulo.AppShell({ children: "Página" })
    assert.equal(wrapper.key, "1:admin:2")
    const conteudo = wrapper.props.children.props.children
    return tree = conteudo.type(conteudo.props)
  })
  const badge = () => arvore(tree).find(no => no.props?.rota === "financeiro")
  assert.equal(badge().props.contagem, 17)
  resumo.carregando = true; runtime.render(); assert.equal(badge().props.contagem, undefined)
  resumo.carregando = false; resumo.erro = "offline"; runtime.render(); assert.equal(badge().props.contagem, undefined)
  const repetir = arvore(tree).find(no => no.type === "Button" && texto(no) === "Atualizar contador financeiro")
  await repetir.props.onClick(); assert.equal(retries, 1)
  resumo.erro = null; resumo.dados = { pendentes: 0 }; runtime.render(); assert.equal(badge().props.contagem, 0)
})

test("módulos migrados não importam store nem reconstroem valores contratuais", () => {
  for (const nome of ["comissoes", "consorcios", "financeiro-page"]) {
    const fonte = readFileSync(new URL(`../src/features/financeiro/${nome}.tsx`, import.meta.url), "utf8")
    assert.doesNotMatch(fonte, /@\/data\/store|\bstore\.|\buseEstado\(/)
    assert.doesNotMatch(fonte, /valor_total_plano\s*\?\?/)
  }
  const shell = readFileSync(new URL("../src/components/app-shell.tsx", import.meta.url), "utf8")
  assert.doesNotMatch(shell, /store\.resumoFinanceiro\(/)
})

test("novo provider de sessão não reutiliza resumo privado nem aceita resposta anterior", async () => {
  const antiga = fixtureResumo("admin"); await antiga.runtime.flush()
  sessao.iniciarTransicaoDeSessao()
  const atual = fixtureResumo("gerente"); await atual.runtime.flush()
  antiga.pedidos[0].resolve({ pendentes: 99 }); await antiga.runtime.flush()
  assert.equal(antiga.estado().dados, null); assert.equal(atual.estado().dados, null)
  atual.pedidos[0].resolve({ pendentes: 3 }); await atual.runtime.flush()
  assert.equal(atual.estado().dados.pendentes, 3)
  assert.equal(await antiga.estado().recarregar(), false)
  antiga.runtime.unmount(); atual.runtime.unmount()
})

test("período inválido impede consulta dos grupos, preservando pendências globais", async () => {
  const f = fixturePagina(); await f.runtime.flush()
  f.area().props.onChange("comissoes"); f.runtime.render(); await f.runtime.flush()
  const periodo = arvore(f.tree()).find(no => no.props?.["aria-label"] === "Período")
  periodo.props.onChange("personalizado"); f.runtime.render(); await f.runtime.flush()
  arvore(f.tree()).find(no => no.props?.id === "fin-de").props.onChange({ target: { value: "2026-11-01" } })
  f.runtime.render(); await f.runtime.flush()
  const quantidade = f.chamadas.length
  const aba = arvore(f.tree()).find(no => no.type === "Comissoes")
  assert.equal(aba.props.periodoInvalido, true)
  assert.equal(aba.props.grupos.dados, null); assert.equal(aba.props.pendencias.dados.length, 1)
  const atualizacao = aba.props.onDadosAlterados(); await f.runtime.flush(); await atualizacao
  assert.equal(f.chamadas.length, quantidade + 1)
  assert.equal(f.chamadas.at(-1)[0], "pendencias")
})

// Cada componente tem seus próprios slots; somente o provider e a API são
// compartilhados. Montar novamente a página cria um ciclo de hooks novo.
function financeiroIntegrado({ extras = [] } = {}) {
  const origem = sessao.geracaoDaSessao(), providerRuntime = hooks()
  providerRuntime.react.createContext = valor => { const contexto = { valor }; contexto.Provider = contexto; return contexto }
  const mutacao = diferida(), chamadas = [], paginas = [], filhos = []
  let pago = false, contexto, falharLeitura = false
  const toasts = []
  const vendas = { revisao: 0, sessaoAtiva: () => sessao.pertenceASessaoAtual(origem) }
  const resumo = () => ({ pendentes: pago ? 0 : 1, entradas: 0, saidas: 0, saldo: 0, previsto_entradas: 0, previsto_saidas: 0, a_pagar: pago ? 0 : l.valor, a_receber: 0, atrasados: 0 })
  const api = {
    ApiError: class extends Error {},
    financeiroApi: {
      resumo: async () => { chamadas.push(["resumo"]); return resumo() },
      fluxoMensal: async () => [], saidasPorCategoria: async () => [],
      lancamentos: {
        listar: async filtro => { chamadas.push(["lista", filtro]); if (falharLeitura) throw new Error("Leitura offline"); return pago ? [] : [l, { ...l, id: 12, categoria: "outros", descricao: "Outra saída" }, ...extras].filter(item => !filtro.categoria || item.categoria === filtro.categoria) },
        quitar: (id, forma) => { chamadas.push(["PATCH", id, forma]); return mutacao.promise },
      },
      comissoes: {
        listar: async filtro => { chamadas.push(["grupos", filtro]); return [{ ...grupo, paga: pago ? l.valor : 0, pendente: pago ? 0 : l.valor, itens: [{ ...l, status: pago ? "pago" : "pendente" }] }] },
        pagar: (vendedor, forma) => { chamadas.push(["POST", vendedor, forma]); return mutacao.promise },
      },
    },
    funcionariosApi: { listarVendedoresAtivos: async () => [{ comissao: 1.5 }] },
    veiculosApi: { obter: async () => ({ id: 9, marca: "Honda", modelo: "Civic", cor: "prata" }), listar: async () => ({ itens: [] }) },
  }
  const provider = carregar("features/financeiro/resumo-financeiro-context.tsx", {
    react: providerRuntime.react, "./use-leitura-financeira": leituraModulo(providerRuntime), "@/api": api,
    "@/auth-context": { useAuth: () => ({ usuario: { perfil: "admin" } }) },
    "@/features/vendas/vendas-context": { useVendas: () => vendas },
  })
  providerRuntime.render(() => {
    const el = provider.ResumoFinanceiroProvider({ children: null })
    contexto = el.props.value
    el.type.valor = contexto
    return el
  })
  const comuns = runtime => ({ react: runtime.react, "@/api": api, "@/api/sessao": sessao,
    "./resumo-financeiro-context": provider, "./use-leitura-financeira": leituraModulo(runtime),
    "@/lib/format": formato, "@/lib/utils": { cn: () => "" }, sonner: { toast: Object.fromEntries(["success", "warning", "error"].map(tipo => [tipo, (...args) => toasts.push([tipo, ...args])])) },
  })
  const montarPagina = () => {
    const runtime = hooks()
    const modulo = carregar("features/financeiro/financeiro-page.tsx", {
      ...comuns(runtime), "@/app-context": { useApp: () => ({ novoLancamento: false, simulador: false }) },
      "@/features/consorcios/use-consorcios": { useConsorcios: () => ({ consorcios: [], carregado: true }) },
      "@/features/vendas/vendas-context": { useVendas: () => vendas },
      "./comissoes": { Comissoes: "Comissoes" }, "./consorcios": { Consorcios: "Consorcios" }, "./financiamentos": { Financiamentos: "Financiamentos" },
      "./fluxo-caixa": { FluxoCaixa: "FluxoCaixa" }, "./lancamento-dialog": { LancamentoDialog: "LancamentoDialog" }, "./simulador-dialog": { SimuladorDialog: "SimuladorDialog" }, "./lancamento-status": { hojeFinanceiroISO: () => "2026-10-06" },
    })
    const pagina = { runtime, montada: true, tree: null }
    runtime.render(() => pagina.tree = modulo.FinanceiroPage())
    pagina.area = () => arvore(pagina.tree).find(no => no.props?.["aria-label"] === "Área da gestão financeira")
    pagina.comissoes = () => arvore(pagina.tree).find(no => no.type === "Comissoes")
    pagina.abrirComissoes = () => { pagina.area().props.onChange("comissoes"); runtime.render() }
    pagina.desmontar = () => { pagina.montada = false; runtime.unmount() }
    paginas.push(pagina)
    return pagina
  }
  const montarComissoes = pagina => {
    const runtime = hooks()
    const veiculos = carregar("features/financeiro/use-veiculos-financeiros.ts", { ...comuns(runtime) })
    const modulo = carregar("features/financeiro/comissoes.tsx", { ...comuns(runtime), "./use-veiculos-financeiros": veiculos,
      "./lancamento-status": { LancamentoStatusBadge: "LancamentoStatusBadge" },
    })
    const filho = { runtime, montado: true, tree: null }
    runtime.render(() => filho.tree = expandir(modulo.Comissoes(pagina.comissoes().props)))
    filho.itens = () => arvore(filho.tree).filter(no => no.type === "DropdownMenuItem")
    filho.desmontar = () => { filho.montado = false; runtime.unmount() }
    filhos.push(filho)
    return filho
  }
  const montarFluxo = () => {
    const runtime = hooks()
    const modulo = carregar("features/financeiro/fluxo-caixa.tsx", { ...comuns(runtime),
      recharts: new Proxy({}, { get: (_, prop) => prop }),
      "./lancamento-status": { LancamentoStatusBadge: "LancamentoStatusBadge", estadoLancamento: item => item.status },
      "./lancamento-origem": carregar("features/financeiro/lancamento-origem.ts"),
    })
    const filho = { runtime, montado: true, tree: null }
    const props = { faixa: { de: null, ate: null }, rotuloPeriodo: "no total", onNovo() {}, onEditar() {}, versaoDados: 0, periodoInvalido: false, onDadosAlterados: () => { void contexto.invalidar() } }
    runtime.render(() => filho.tree = modulo.FluxoCaixa(props))
    filho.itens = () => arvore(filho.tree).filter(no => no.type === "DropdownMenuItem" && texto(no) === "Pix")
    filho.desmontar = () => { filho.montado = false; runtime.unmount() }
    filhos.push(filho)
    return filho
  }
  const flush = async () => {
    for (let i = 0; i < 5; i++) {
      await providerRuntime.flush(); providerRuntime.render()
      for (const pagina of paginas.filter(p => p.montada)) { pagina.runtime.render(); await pagina.runtime.flush() }
      for (const filho of filhos.filter(f => f.montado)) { filho.runtime.render(); await filho.runtime.flush() }
    }
  }
  return { montarPagina, montarComissoes, montarFluxo, chamadas, flush, toasts, estado: () => contexto,
    falharLeitura: valor => { falharLeitura = valor },
    concluir: () => { pago = true; mutacao.resolve({ ...l, status: "pago", total_pago: l.valor }) },
    encerrar: () => { filhos.filter(f => f.montado).forEach(f => f.desmontar()); paginas.filter(p => p.montada).forEach(p => p.desmontar()); providerRuntime.unmount() },
  }
}

test("trava real: lote em Comissões impede PATCH pelo Fluxo, inclusive antes do render", async () => {
  const f = financeiroIntegrado(), pagina = f.montarPagina()
  pagina.abrirComissoes(); await f.flush()
  const comissoes = f.montarComissoes(pagina), fluxo = f.montarFluxo(); await f.flush()
  comissoes.itens()[0].props.onClick()
  comissoes.desmontar(); pagina.area().props.onChange("fluxo"); pagina.runtime.render()
  fluxo.itens()[0].props.onClick(); fluxo.itens()[0].props.onClick()
  assert.equal(f.chamadas.filter(c => c[0] === "POST").length, 1)
  assert.equal(f.chamadas.filter(c => c[0] === "PATCH").length, 0)
  await f.flush(); assert.equal(fluxo.itens()[0].props.disabled, true)
  assert.equal(fluxo.itens()[1].props.disabled, false)
  f.concluir(); await f.flush(); assert.equal(f.estado().pagando, false)
  f.encerrar()
})

test("trava real: PATCH pelo Fluxo impede lote e outra quitação de comissão", async () => {
  const f = financeiroIntegrado(), pagina = f.montarPagina()
  pagina.abrirComissoes(); await f.flush()
  const comissoes = f.montarComissoes(pagina), fluxo = f.montarFluxo(); await f.flush()
  const quitar = fluxo.itens()[0].props.onClick
  quitar(); quitar(); comissoes.itens()[0].props.onClick(); comissoes.itens()[3].props.onClick()
  assert.deepEqual(f.chamadas.filter(c => c[0] === "PATCH"), [["PATCH", 11, "pix"]])
  assert.equal(f.chamadas.filter(c => c[0] === "POST").length, 0)
  fluxo.desmontar(); await f.flush()
  comissoes.itens()[0].props.onClick()
  assert.equal(f.chamadas.filter(c => c[0] === "POST").length, 0)
  f.concluir(); await f.flush(); assert.equal(f.estado().pagando, false)
  f.encerrar()
})

test("pagamento antigo invalida a NOVA FinanceiroPage por revisão persistente, sem loop", async () => {
  const f = financeiroIntegrado(), antiga = f.montarPagina()
  antiga.abrirComissoes(); await f.flush()
  const comissoes = f.montarComissoes(antiga); await f.flush()
  comissoes.itens()[0].props.onClick(); comissoes.desmontar(); antiga.desmontar()
  const atual = f.montarPagina(); atual.abrirComissoes(); await f.flush()
  assert.equal(atual.comissoes().props.pendencias.dados.length, 1)
  assert.equal(atual.area().props.opcoes.find(o => o.valor === "comissoes").contagem, 1)
  assert.equal(f.chamadas.filter(c => c[0] === "lista").length, 2)
  assert.equal(f.chamadas.filter(c => c[0] === "grupos").length, 2)
  const antes = f.chamadas.length
  f.concluir(); await f.flush()
  assert.equal(f.estado().revisaoFinanceira, 1)
  assert.equal(atual.comissoes().props.pendencias.dados.length, 0)
  assert.equal(atual.area().props.opcoes.find(o => o.valor === "comissoes").contagem, undefined)
  assert.equal(atual.comissoes().props.grupos.dados[0].paga, l.valor)
  assert.equal(atual.comissoes().props.grupos.dados[0].pendente, 0)
  assert.deepEqual(f.chamadas.slice(antes).map(c => c[0]).sort(), ["grupos", "lista", "resumo"])
  assert.equal(f.chamadas.filter(c => c[0] === "POST").length, 1)
  const depois = f.chamadas.length; await f.flush(); assert.equal(f.chamadas.length, depois)
  f.encerrar()
})

test("mutação de sessão anterior não invalida a revisão da nova sessão", async () => {
  const antiga = financeiroIntegrado(), pagina = antiga.montarPagina()
  pagina.abrirComissoes(); await antiga.flush()
  const comissoes = antiga.montarComissoes(pagina); await antiga.flush()
  comissoes.itens()[0].props.onClick(); antiga.encerrar(); sessao.iniciarTransicaoDeSessao()
  const atual = financeiroIntegrado(), novaPagina = atual.montarPagina()
  novaPagina.abrirComissoes(); await atual.flush()
  const chamadas = atual.chamadas.length
  antiga.concluir(); await proximoTurno(); await atual.flush()
  assert.equal(atual.estado().revisaoFinanceira, 0)
  assert.equal(atual.chamadas.length, chamadas)
  assert.equal(novaPagina.comissoes().props.pendencias.dados.length, 1)
  assert.equal(antiga.chamadas.filter(c => c[0] === "POST").length, 1)
  assert.equal(atual.chamadas.filter(c => c[0] === "POST" || c[0] === "PATCH").length, 0)
  atual.encerrar()
})

test("revisão persistente preserva sucesso seguido de falha de leitura e retry sem novo POST", async () => {
  const f = financeiroIntegrado(), pagina = f.montarPagina()
  pagina.abrirComissoes(); await f.flush()
  const comissoes = f.montarComissoes(pagina); await f.flush()
  comissoes.itens()[0].props.onClick(); f.falharLeitura(true); f.concluir(); await f.flush()
  assert.deepEqual(f.toasts.map(t => t[0]), ["success", "warning"])
  assert.match(texto(comissoes.tree), /Pagamento concluído, mas os dados podem estar desatualizados/)
  assert.equal(pagina.comissoes().props.pendencias.erro, "Leitura offline")
  f.falharLeitura(false)
  arvore(comissoes.tree).find(no => no.type === "Button" && texto(no) === "Atualizar dados financeiros").props.onClick()
  await f.flush()
  assert.equal(pagina.comissoes().props.pendencias.dados.length, 0)
  assert.equal(f.estado().revisaoFinanceira, 2)
  assert.equal(f.chamadas.filter(c => c[0] === "POST").length, 1)
  f.encerrar()
})

test("PATCH pelo Fluxo de sessão anterior não publica invalidação na sessão nova", async () => {
  const antiga = financeiroIntegrado(), fluxo = antiga.montarFluxo(); await antiga.flush()
  fluxo.itens()[0].props.onClick(); antiga.encerrar(); sessao.iniciarTransicaoDeSessao()
  const atual = financeiroIntegrado(), pagina = atual.montarPagina()
  pagina.abrirComissoes(); await atual.flush()
  const chamadas = atual.chamadas.length
  antiga.concluir(); await proximoTurno(); await atual.flush()
  assert.equal(atual.estado().revisaoFinanceira, 0)
  assert.equal(atual.chamadas.length, chamadas)
  assert.equal(pagina.comissoes().props.pendencias.dados.length, 1)
  assert.equal(antiga.toasts.length, 0)
  assert.deepEqual(antiga.chamadas.filter(c => c[0] === "PATCH"), [["PATCH", 11, "pix"]])
  atual.encerrar()
})

test("subsídio da 1ª parcela aparece no fluxo com rótulo próprio e sem exclusão", async () => {
  const subsidio = { ...l, id: 99, categoria: "subsidio", descricao: "Subsídio da 1ª parcela · Cota 123", venda_id: null, veiculo_id: null, vendedor: null }
  const f = financeiroIntegrado({ extras: [subsidio] }), fluxo = f.montarFluxo(); await f.flush()
  const linha = () => arvore(fluxo.tree).find(no => no.type === "TableRow" && texto(no).includes(subsidio.descricao))
  assert.match(texto(linha()), /Subsídio da 1ª parcela/)
  assert.equal(arvore(linha()).find(no => no.type === "Lock").props["aria-label"], "Gerado pela confirmação da 1ª parcela")
  arvore(linha()).find(no => no.type === "DropdownMenuItem" && texto(no).includes("Excluir")).props.onClick(); await f.flush()
  assert.match(texto(fluxo.tree), /não pode ser excluído/); assert.match(texto(fluxo.tree), /confirmação da 1ª parcela e fica registrado/)
  assert.equal(arvore(fluxo.tree).some(no => no.type === "AlertDialogAction"), false)
  f.encerrar()
})
