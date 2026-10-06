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
      if (sujo) return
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
    render(fn = renderizar) {
      renderizar = fn; indice = 0; sujo = false
      do { indice = 0; sujo = false; resultado = fn() } while (sujo)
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

function diferida() {
  let resolve, reject
  const promise = new Promise((ok, erro) => { resolve = ok; reject = erro })
  return { promise, resolve, reject }
}
function arvore(no) {
  if (!no || typeof no !== "object") return []
  if (Array.isArray(no)) return no.flatMap(arvore)
  return [no, ...arvore(no.props?.children)]
}
const formato = carregar("lib/format.ts")
const sessao = carregar("api/sessao.ts")
const contrato = {
  vendas: 4, faturamento: 123456.78, ticket_medio: 30864.2,
  veiculos_em_estoque: 17, valor_estoque: 987654.32,
  ranking: Array.from({ length: 6 }, (_, i) => ({ vendedor_id: i + 10, nome: `Servidor ${i}`, quantidade: 2, total: 43210.12 + i, comissao: 1.75 })),
  por_pagamento: [
    { forma: "avista", quantidade: 1 },
    { forma: "financiamento", quantidade: 3 },
    { forma: "consorcio", quantidade: 0 },
  ],
}
function fixture(instante = "2026-10-01T01:30:00Z") {
  const runtime = hooks()
  const chamadas = []
  class ApiError extends Error { constructor(status, mensagem) { super(mensagem); this.status = status } }
  class Relogio extends Date { constructor(...args) { super(...(args.length ? args : [instante])) } }
  const modulo = carregar("features/relatorios/relatorios-page.tsx", {
    react: runtime.react,
    "@/api/client": { ApiError },
    "@/api/relatorios": { relatoriosApi: { obter: (query, signal) => {
      const pendente = diferida()
      chamadas.push({ query, signal, ...pendente })
      return pendente.promise
    } } },
    "@/lib/format": formato,
  }, { Date: Relogio })
  let tree
  runtime.render(() => { tree = modulo.RelatoriosPage(); return tree })
  const nos = () => arvore(tree)
  const texto = () => {
    const ler = no => Array.isArray(no) ? no.map(ler).join("") : typeof no === "object" && no ? ler(no.props?.children) : no ?? ""
    return ler(tree)
  }
  return {
    runtime, chamadas, ApiError, nos, texto,
    async periodo(valor) { nos().find(no => no.type === "Segmented").props.onChange(valor); await runtime.flush() },
    async data(id, valor) { nos().find(no => no.props?.id === id).props.onChange({ target: { value: valor } }); await runtime.flush() },
    async responder(dados = contrato) { chamadas.at(-1).resolve(dados); await runtime.flush() },
  }
}

test("cliente usa HTTP compartilhado, sessão, query civil e AbortSignal; preserva snake_case", async () => {
  const chamadas = []
  const client = carregar("api/client.ts", { "./sessao": sessao }, {
    fetch: async (url, opcoes) => { chamadas.push({ url, opcoes }); return new Response(JSON.stringify(contrato)) },
  })
  const { relatoriosApi } = carregar("api/relatorios.ts", { "./client": client })
  const controller = new AbortController()
  assert.deepEqual(await relatoriosApi.obter({ de: "2026-09-01", ate: "2026-09-30" }, controller.signal), contrato)
  assert.equal(chamadas[0].url, "/api/relatorios?de=2026-09-01&ate=2026-09-30")
  assert.equal(chamadas[0].opcoes.signal, controller.signal)
  assert.equal(chamadas[0].opcoes.credentials, "same-origin")
  await relatoriosApi.obter()
  assert.equal(chamadas[1].url, "/api/relatorios")
})

test("filtros inclusivos usam hoje em São Paulo na virada UTC, mês e ano bissexto", async () => {
  const f = fixture()
  assert.deepEqual(f.chamadas[0].query, { de: "2026-09-01", ate: "2026-09-30" })
  await f.periodo("30")
  assert.deepEqual(f.chamadas.at(-1).query, { de: "2026-09-01", ate: "2026-09-30" })
  await f.periodo("90")
  assert.deepEqual(f.chamadas.at(-1).query, { de: "2026-07-03", ate: "2026-09-30" })
  await f.periodo("tudo")
  assert.deepEqual(f.chamadas.at(-1).query, { de: undefined, ate: undefined })
  await f.periodo("personalizado")
  assert.equal(f.nos().find(no => no.props?.id === "rel-ate").props.value, "2026-09-30")
  await f.data("rel-de", "2026-09-30")
  assert.deepEqual(f.chamadas.at(-1).query, { de: "2026-09-30", ate: "2026-09-30" })
  await f.data("rel-ate", "")
  assert.deepEqual(f.chamadas.at(-1).query, { de: "2026-09-30", ate: undefined })
  const bissexto = fixture("2024-03-01T01:00:00Z")
  assert.deepEqual(bissexto.chamadas[0].query, { de: "2024-02-01", ate: "2024-02-29" })
  await bissexto.periodo("30")
  assert.deepEqual(bissexto.chamadas.at(-1).query, { de: "2024-01-31", ate: "2024-02-29" })
})

test("período inválido bloqueia requisição, esconde dados e oferece feedback; correção consulta", async () => {
  const f = fixture()
  await f.periodo("personalizado")
  await f.responder()
  const anterior = f.chamadas.at(-1)
  const total = f.chamadas.length
  await f.data("rel-de", "2026-10-02")
  assert.equal(f.chamadas.length, total)
  assert.equal(anterior.signal.aborted, true)
  assert.match(f.texto(), /data inicial deve ser anterior ou igual/)
  assert.ok(!f.texto().includes(formato.moeda(contrato.faturamento)))
  await f.data("rel-ate", "2026-10-02")
  assert.equal(f.chamadas.length, total + 1)
})

test("cards e cinco primeiros vendedores vêm do servidor; somente percentuais são calculados", async () => {
  const f = fixture()
  assert.match(f.texto(), /Carregando relatórios/)
  await f.responder()
  for (const valor of [contrato.faturamento, contrato.ticket_medio, contrato.valor_estoque, contrato.ranking[0].total]) {
    assert.ok(f.texto().includes(formato.moeda(valor)))
  }
  assert.match(f.texto(), /17/)
  assert.match(f.texto(), /1.75/)
  assert.match(f.texto(), /25% das/)
  assert.match(f.texto(), /75% das/)
  assert.match(f.texto(), /Servidor 4/)
  assert.ok(!f.texto().includes("Servidor 5"))
  assert.ok(f.nos().some(no => no.props?.className?.includes("text-xl") && no.props.children === "Financiamento"))
})

test("sem vendas apresenta empty e três formas a 0%, mantendo estoque atual", async () => {
  const f = fixture()
  await f.responder({ ...contrato, vendas: 0, faturamento: 0, ticket_medio: 0,
    ranking: contrato.ranking.map(item => ({ ...item, quantidade: 0, total: 0 })),
    por_pagamento: contrato.por_pagamento.map(item => ({ ...item, quantidade: 0 })),
  })
  assert.match(f.texto(), /Sem vendas/)
  assert.match(f.texto(), /Nenhuma venda/)
  assert.equal((f.texto().match(/0% das/g) ?? []).length, 3)
  assert.ok(!/NaN|Infinity/.test(f.texto()))
  assert.ok(f.texto().includes(formato.moeda(contrato.valor_estoque)))
})

test("respostas antigas não sobrescrevem a nova; A → B → A não reutiliza dados; desmontagem aborta", async () => {
  const f = fixture()
  const primeira = f.chamadas[0]
  await f.periodo("90")
  assert.equal(primeira.signal.aborted, true)
  await f.responder()
  primeira.resolve({ ...contrato, faturamento: 1 })
  await f.runtime.flush()
  assert.ok(f.texto().includes(formato.moeda(contrato.faturamento)))
  await f.periodo("mes")
  assert.match(f.texto(), /Carregando/)
  assert.ok(!f.texto().includes(formato.moeda(contrato.faturamento)))
  const ultima = f.chamadas.at(-1)
  const texto = f.texto()
  f.runtime.unmount()
  assert.equal(ultima.signal.aborted, true)
  ultima.resolve(contrato)
  await f.runtime.flush()
  assert.equal(f.texto(), texto)
})

test("falhas de rede, 401, 403 e inesperadas mostram erro e permitem retry sem relatório zerado", async () => {
  for (const status of [0, 401, 403, 500, null]) {
    const f = fixture()
    const mensagem = status === 0 ? "Verifique a conexão." : status === 403 ? "Você não tem permissão." : "Falha do servidor."
    f.chamadas[0].reject(status === null ? new Error("interno") : new f.ApiError(status, mensagem))
    await f.runtime.flush()
    assert.ok(f.nos().some(no => no.props?.role === "alert"))
    assert.ok(!f.texto().includes(formato.moeda(0)))
    assert.match(f.texto(), status === 401 ? /sessão expirou/ : status === null ? /Não foi possível carregar/ : new RegExp(mensagem))
    f.nos().find(no => no.type === "Button" && no.props.children === "Tentar novamente").props.onClick()
    await f.runtime.flush()
    assert.match(f.texto(), /Carregando/)
    assert.equal(f.chamadas.length, 2)
    await f.responder()
    assert.ok(f.texto().includes(formato.moeda(contrato.faturamento)))
  }
})
