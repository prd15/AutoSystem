import test from "node:test"
import assert from "node:assert/strict"
import { carregar, hooks, janela, diferida, texto } from "./helpers/harness.mjs"

const evento = "autosystem:permissao-negada"
const conta = (perfil = "gerente", id = 1) => ({ id, nome: "Pessoa Teste", email: "qa@example.test", perfil, ativo: true, funcionario_id: 10, funcionario: null })

function fixture() {
  const runtime = hooks(), window = janela(), document = new EventTarget(), timers = new Map()
  document.visibilityState = "visible"
  let clock = 100000, timerId = 0, pedidos = 0
  window.setInterval = (callback, delay) => { timers.set(++timerId, { callback, delay, at: clock + delay, interval: true }); return timerId }
  window.setTimeout = (callback, delay) => { timers.set(++timerId, { callback, delay, at: clock + delay }); return timerId }
  window.clearInterval = window.clearTimeout = id => timers.delete(id)
  const sessao = carregar("api/sessao.ts")
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const authApi = { eu: async () => { pedidos++; return conta() }, login: async () => conta(), logout: async () => {} }
  const modulo = carregar("auth-context.tsx", { react: runtime.react, "@/api": { ApiError, authApi, EVENTO_PERMISSAO_NEGADA: evento }, "@/api/sessao": sessao }, { window, document, Date: { now: () => clock } })
  runtime.render(() => modulo.AuthProvider({ children: "Aplicação" }))
  return { runtime, window, document, timers, sessao, authApi, ApiError,
    get pedidos() { return pedidos },
    async estado() { return (await runtime.flush()).props.value },
    tick(delay) { clock += delay; for (const [id, timer] of [...timers]) if (timer.at <= clock) { if (!timer.interval) timers.delete(id); else timer.at = clock + timer.delay; timer.callback() } },
    negar() { window.dispatchEvent(new Event(evento)) },
  }
}

test("403 real do cliente HTTP notifica somente a sessão vigente e não cria loop em /eu ou login", async () => {
  const window = janela(), sessao = carregar("api/sessao.ts")
  let eventos = 0
  window.addEventListener(evento, () => eventos++)
  const resposta = () => new Response(JSON.stringify({ erro: "Sem permissão" }), { status: 403 })
  const { api } = carregar("api/client.ts", { "./sessao": sessao }, { window, document: { cookie: "" }, fetch: async () => resposta() })
  await assert.rejects(api.get("/funcionarios")); assert.equal(eventos, 1)
  for (const path of ["/auth/eu", "/auth/login", "/auth/logout"]) await assert.rejects(api.get(path))
  assert.equal(eventos, 1)
  const late = diferida(), client = carregar("api/client.ts", { "./sessao": sessao }, { window, document: { cookie: "" }, fetch: () => late.promise })
  const pedido = client.api.get("/funcionarios")
  sessao.iniciarTransicaoDeSessao(); late.resolve(resposta()); await assert.rejects(pedido)
  assert.equal(eventos, 1)
  const controller = new AbortController(); controller.abort()
  await assert.rejects(api.get("/funcionarios", undefined, controller.signal)); assert.equal(eventos, 1)
})

test("403 atualiza AuthProvider, menus e guard da rota com os componentes de produção", async () => {
  const f = fixture(); let auth = await f.estado()
  f.window.location.hash = "#/funcionarios"
  const app = hooks(), moduloApp = carregar("app-context.tsx", { react: app.react, "@/auth-context": { useAuth: () => auth } }, { window: f.window })
  app.render(() => moduloApp.AppProvider({ children: "Conteúdo" }))
  f.authApi.eu = async () => conta("vendedor")
  f.negar(); auth = await f.estado()
  assert.equal(auth.usuario.perfil, "vendedor")
  app.render(); const contexto = (await app.flush()).props.value
  assert.equal(contexto.rota, "visao-geral")
  assert.equal(contexto.rotasPermitidas.includes("funcionarios"), false)
  assert.match(f.window.location.hash, /visao-geral/)
  const shell = hooks()
  const { AppShell } = carregar("components/app-shell.tsx", { react: shell.react,
    "@/app-context": { ROTAS: moduloApp.ROTAS, useApp: () => ({ ...contexto, navegar() {} }) },
    "@/auth-context": { useAuth: () => ({ ...auth, sair() {} }) },
    "@/components/theme-provider": { useTheme: () => ({ tema: "light", temaResolvido: "light", setTema() {} }) },
    "./use-contagem-clientes": { useContagemClientes: () => ({ total: 0 }) },
    "@/features/financiamentos/use-financiamentos": { FinanciamentosProvider: "Provider", useFinanciamentos: () => ({ dados: [], carregando: false }) },
    "@/features/financeiro/resumo-financeiro-context": { ResumoFinanceiroProvider: "Provider", useResumoFinanceiro: () => ({}) },
    "@/features/consorcios/use-consorcios": { useConsorcios: () => ({ consorcios: [], carregado: false }) },
    "@/features/vendas/vendas-context": { useVendas: () => ({ indicadores: null }) },
    "@/lib/utils": { cn: (...classes) => classes.filter(Boolean).join(" ") },
    "@/lib/plataforma": { teclaMod: () => "Ctrl" },
  }, { window: f.window })
  const tree = shell.render(() => {
    const wrapper = AppShell({ children: "Página" })
    const conteudo = wrapper.props.children.props.children
    return conteudo.type(conteudo.props)
  })
  assert.match(texto(tree), /Estoque/)
  assert.doesNotMatch(texto(tree), /Funcionários/)
  assert.match(texto(tree), /Vendedor/)
  shell.unmount(); app.unmount(); f.runtime.unmount()
})

test("revalidação agrupa eventos e limita consultas, sem pedidos paralelos", async () => {
  const f = fixture(); await f.estado(); const pending = diferida(); let calls = 0
  f.authApi.eu = () => { calls++; return pending.promise }
  f.negar(); f.negar(); f.window.dispatchEvent(new Event("focus"))
  assert.equal(calls, 1)
  pending.resolve(conta()); await f.estado()
  f.negar(); f.negar(); assert.equal(calls, 1)
  f.tick(5000); await f.estado(); assert.equal(calls, 2)
  f.runtime.unmount(); assert.equal(f.timers.size, 0)
})

test("polling visível e retorno à aba detectam perfil novo sem exigir 403", async () => {
  const f = fixture(); await f.estado(); let calls = 0
  f.authApi.eu = async () => { calls++; return conta("vendedor") }
  f.document.visibilityState = "hidden"; f.tick(60000); await f.estado(); assert.equal(calls, 0)
  f.document.visibilityState = "visible"; f.document.dispatchEvent(new Event("visibilitychange"))
  assert.equal((await f.estado()).usuario.perfil, "vendedor"); assert.equal(calls, 1)
  f.tick(60000); await f.estado(); assert.equal(calls, 2)
  f.runtime.unmount()
})

test("resposta antiga de /eu não sobrescreve login mais recente", async () => {
  const f = fixture(); let auth = await f.estado(); const old = diferida(); let calls = 0
  f.authApi.eu = () => { calls++; return old.promise }; f.negar(); assert.equal(calls, 1)
  await auth.sair(); auth = await f.estado()
  f.authApi.login = async () => conta("admin", 2)
  await auth.entrar("novo@example.test", "senha")
  old.resolve(conta("vendedor")); assert.equal((await f.estado()).usuario.id, 2)
  f.runtime.unmount()
})

test("falha de rede mantém sessão; 401 de revalidação encerra sessão pelo fluxo existente", async () => {
  const f = fixture(); await f.estado()
  f.authApi.eu = async () => { throw new Error("offline") }; f.negar()
  assert.equal((await f.estado()).autenticado, true)
  f.authApi.eu = async () => { throw new f.ApiError(401, "Sem sessão") }
  f.tick(60000); assert.equal((await f.estado()).autenticado, false)
  assert.equal(f.window.location.hash, "#/login")
  f.runtime.unmount()
})

test("desmontagem aborta /eu, remove timers e descarta resposta tardia", async () => {
  const f = fixture(); await f.estado(); const pending = diferida(); let signal, calls = 0
  f.authApi.eu = abort => { signal = abort; calls++; return pending.promise }; f.negar()
  f.runtime.unmount(); assert.equal(signal.aborted, true); assert.equal(f.timers.size, 0)
  f.negar(); assert.equal(calls, 1); pending.resolve(conta("vendedor"))
  await f.runtime.flush()
})

test("/eu que nunca responde expira em 10 s, preserva sessão e permite recuperação", async () => {
  const f = fixture(); await f.estado(); let signal, calls = 0
  f.authApi.eu = abort => { signal = abort; calls++; return new Promise(() => {}) }
  f.negar(); f.tick(9999); await f.estado()
  assert.equal(signal.aborted, false); assert.equal(calls, 1)
  f.tick(1); assert.equal((await f.estado()).usuario.perfil, "gerente")
  assert.equal(signal.aborted, true)
  f.authApi.eu = async abort => { calls++; assert.equal(abort.aborted, false); return conta("vendedor") }
  f.window.dispatchEvent(new Event("focus"))
  assert.equal((await f.estado()).usuario.perfil, "vendedor"); assert.equal(calls, 2)
  f.runtime.unmount(); assert.equal(f.timers.size, 0)
})

test("resposta expirada não altera usuário nem libera outra consulta ainda pendente", async () => {
  const f = fixture(); await f.estado(); const old = diferida(), current = diferida(); let calls = 0
  f.authApi.eu = () => { calls++; return calls === 1 ? old.promise : current.promise }
  f.negar(); f.tick(10000); await f.estado(); f.negar()
  assert.equal(calls, 2)
  old.resolve(conta("admin")); assert.equal((await f.estado()).usuario.perfil, "gerente")
  for (let i = 0; i < 100; i++) f.negar()
  assert.equal(calls, 2)
  current.resolve(conta("vendedor")); assert.equal((await f.estado()).usuario.perfil, "vendedor")
  f.runtime.unmount()
})

test("401 tardio após timeout não encerra login de outro usuário", async () => {
  const f = fixture(); let auth = await f.estado(); const old = diferida()
  f.authApi.eu = () => old.promise; f.negar(); f.tick(10000); auth = await f.estado()
  assert.equal(auth.autenticado, true)
  await auth.sair(); auth = await f.estado()
  f.authApi.login = async () => conta("admin", 2)
  await auth.entrar("novo@example.test", "senha"); await f.estado()
  old.reject(new f.ApiError(401, "Sessão anterior"))
  assert.equal((await f.estado()).usuario.id, 2)
  f.runtime.unmount()
})

test("logout durante /eu pendente aborta e limpa seu timeout sem restaurar sessão", async () => {
  const f = fixture(); const auth = await f.estado(); const pending = diferida(); let signal
  f.authApi.eu = abort => { signal = abort; return pending.promise }; f.negar()
  await auth.sair(); assert.equal((await f.estado()).autenticado, false)
  assert.equal(signal.aborted, true); assert.equal(f.timers.size, 0)
  pending.resolve(conta()); assert.equal((await f.estado()).autenticado, false)
  f.runtime.unmount()
})

test("rede temporariamente indisponível recupera na próxima consulta e rajadas não criam paralelismo", async () => {
  const f = fixture(); await f.estado(); const pending = diferida(); let calls = 0
  f.authApi.eu = () => { calls++; return pending.promise }; f.negar()
  for (let i = 0; i < 100; i++) { f.negar(); f.window.dispatchEvent(new Event("focus")) }
  assert.equal(calls, 1)
  pending.reject(new Error("offline")); assert.equal((await f.estado()).autenticado, true)
  f.authApi.eu = async () => { calls++; return conta("vendedor") }
  f.negar(); assert.equal(calls, 1); f.tick(5000)
  assert.equal((await f.estado()).usuario.perfil, "vendedor"); assert.equal(calls, 2)
  f.runtime.unmount(); assert.equal(f.timers.size, 0)
})
