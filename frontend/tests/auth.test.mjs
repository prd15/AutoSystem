import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida, janela } from "./helpers/harness.mjs"

const conta = (id = 1, perfil = "admin") => ({ id, nome: `Conta ${id}`, email: `${id}@api.test`, perfil, ativo: true, funcionario_id: 40 + id, funcionario: { id: 40 + id, nome: "Funcionário real", cargo: "vendedor", comissao: 3.45 } })
function fixture(api = {}, globais = {}) {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), window = janela()
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const chamadas = []
  const authApi = {
    eu: async () => conta(), login: async () => conta(2), logout: async () => {},
    atualizarConta: async dados => { chamadas.push(["conta", dados]); return { ...conta(), ...dados } },
    alterarSenha: async dados => { chamadas.push(["senha", dados]) }, ...api,
  }
  const modulo = carregar("auth-context.tsx", { react: runtime.react, "@/api": { authApi, ApiError }, "@/api/sessao": sessao }, { window, ...globais })
  runtime.render(() => modulo.AuthProvider({ children: "Aplicação" }))
  return { runtime, sessao, window, ApiError, chamadas, authApi, async estado() { return (await runtime.flush())?.props.value } }
}

test("/eu restaura identidade, perfil e funcionário reais sem acessar credenciais legadas ou alterar storages", async () => {
  const dadosIniciais = [
    ["autosystem.usuarios", "credencial adulterada"],
    ["autosystem.configuracoes", "config adulterada"],
    ["autosystem.sessao", "admin"],
    ["autosystem.tema", "dark"],
  ]

  const storage = () => ({
    dados: new Map(dadosIniciais),
    getItem() { assert.fail("Auth não pode ler storage") },
    setItem() { assert.fail("Auth não pode persistir credenciais") },
    removeItem() { assert.fail("Auth não deve remover dados do storage") },
  })

  const window = janela()
  window.localStorage = storage()
  window.sessionStorage = storage()

  const f = fixture({}, { window })
  const estado = await f.estado()

  assert.equal(estado.usuario.perfil, "admin")
  assert.equal(estado.usuario.funcionarioId, 41)
  assert.deepEqual(estado.usuario.funcionario, conta().funcionario)
  assert.equal("senha" in estado.usuario, false)

  for (const store of [window.localStorage, window.sessionStorage]) {
    assert.deepEqual([...store.dados], dadosIniciais)
  }

  f.runtime.unmount()
})

test("/eu 401 apresenta login; falha de conexão oferece retry que restaura pelo servidor", async () => {
  const f = fixture(); await f.estado()
  const pedidoEu = diferida(), semSessao = fixture({ eu: () => pedidoEu.promise })
  pedidoEu.reject(new semSessao.ApiError(401, "Autenticação necessária"))
  assert.equal((await semSessao.estado()).autenticado, false)
  let pedidos = 0
  const offline = fixture({ eu: async () => { if (++pedidos === 1) throw new Error("offline"); return conta() } })
  const tree = await offline.runtime.flush()
  assert.match(texto(tree), /Não foi possível falar/)
  arvore(tree).find(no => no.type === "button").props.onClick()
  assert.equal((await offline.estado()).usuario.id, 1); assert.equal(pedidos, 2)
})

test("login usa servidor e não conserva a senha; erros e usuário inativo não autenticam", async () => {
  const f = fixture({ login: async (email, senha) => { assert.equal(email, "real@api"); assert.equal(senha, "somente-envio"); return conta(9, "vendedor") } })
  let estado = await f.estado(); assert.equal((await estado.entrar("real@api", "somente-envio")).sucesso, true)
  estado = await f.estado(); assert.equal(estado.usuario.id, 9); assert.equal("senha" in estado.usuario, false)
  f.authApi.login = async () => { throw new f.ApiError(401, "E-mail ou senha incorretos.") }
  assert.match((await estado.entrar("errado", "errada")).mensagem, /incorretos/)
  assert.equal((await f.estado()).autenticado, false)
  f.authApi.login = async () => { throw new f.ApiError(403, "Este usuário está inativo.") }
  assert.match((await estado.entrar("inativo", "senha")).mensagem, /inativo/)
})

test("restauração preserva hash permitido; somente login novo confirmado inicia em Visão Geral", async () => {
  const window = janela(); window.location.hash = "#/estoque"
  const login = diferida(), f = fixture({ login: () => login.promise }, { window })
  let estado = await f.estado()
  assert.equal(window.location.hash, "#/estoque")
  const app = hooks(), moduloApp = carregar("app-context.tsx", { react: app.react, "@/auth-context": { useAuth: () => estado } }, { window })
  assert.equal(app.render(() => moduloApp.AppProvider({ children: "Conteúdo permitido" })).props.value.rota, "estoque")
  app.unmount()
  const saida = estado.sair(); await saida; estado = await f.estado()
  const entrada = estado.entrar("nova@api", "senha")
  assert.equal(window.location.hash, "#/login")
  login.resolve(conta(2, "vendedor")); await entrada
  assert.equal((await f.estado()).usuario.id, 2)
  assert.equal(window.location.hash, "/visao-geral")
  f.runtime.unmount()
  const refresh = fixture({}, { window }); await refresh.estado()
  assert.equal(window.location.hash, "/visao-geral")
  refresh.runtime.unmount()
})

test("login concorrente é rejeitado antes de HTTP; unmount descarta resposta", async () => {
  const eu = diferida(), antigo = diferida()
  const f = fixture({ eu: () => eu.promise, login: () => antigo.promise })
  eu.resolve(conta()); let estado = await f.estado()
  const primeiro = estado.entrar("a", "senha")
  f.authApi.login = async () => conta(3)
  assert.equal((await estado.entrar("b", "senha")).sucesso, false)
  antigo.resolve(conta(2)); assert.equal((await primeiro).sucesso, true)
  assert.equal((await f.estado()).usuario.id, 2)
  await (await f.estado()).entrar("b", "senha")
  assert.equal((await f.estado()).usuario.id, 3)
  const tardia = diferida(); f.authApi.login = () => tardia.promise
  f.window.location.hash = "/clientes"
  const pedido = (await f.estado()).entrar("c", "senha"); f.runtime.unmount(); tardia.resolve(conta(4))
  assert.equal((await pedido).sucesso, false)
  assert.equal(f.window.location.hash, "/clientes")
})

test("conta persiste pelo servidor; resposta real atualiza identidade e erros por campo são preservados", async () => {
  const f = fixture(), estado = await f.estado()
  const dados = { nome: "Nome atualizado", email: "novo@api.test" }
  assert.equal((await estado.atualizarConta(dados)).sucesso, true)
  assert.deepEqual(f.chamadas, [["conta", dados]])
  assert.equal((await f.estado()).usuario.email, dados.email)
  f.authApi.atualizarConta = async () => { throw new f.ApiError(409, "Email em uso", { email: "Já utilizado" }) }
  assert.deepEqual((await (await f.estado()).atualizarConta(dados)).campos, { email: "Já utilizado" })
})

test("conta antiga ou simultânea não vence a resposta mais nova", async () => {
  const antiga = diferida(), f = fixture({ atualizarConta: () => antiga.promise })
  let estado = await f.estado(); const pedido = estado.atualizarConta({ nome: "Antigo", email: "a@api" })
  f.authApi.atualizarConta = async () => ({ ...conta(), nome: "Atual" })
  await estado.atualizarConta({ nome: "Atual", email: "b@api" }); antiga.resolve({ ...conta(), nome: "Antigo" })
  assert.equal((await pedido).sucesso, false); assert.equal((await f.estado()).usuario.nome, "Atual")
  const outra = diferida(); f.authApi.atualizarConta = () => outra.promise
  estado = await f.estado(); const pendente = estado.atualizarConta({ nome: "A", email: "a@api" })
  await estado.entrar("b", "senha"); outra.resolve(conta())
  assert.equal((await pendente).sucesso, false); assert.equal((await f.estado()).usuario.id, 2)
})

test("senha é enviada ao endpoint sem comparação local, sem persistência e com validação do backend", async () => {
  const f = fixture(), estado = await f.estado()
  assert.equal((await estado.alterarSenha("atual", "nova-segura")).sucesso, true)
  assert.deepEqual(f.chamadas, [["senha", { senha_atual: "atual", nova_senha: "nova-segura" }]])
  assert.equal("senha" in (await f.estado()).usuario, false)
  f.authApi.alterarSenha = async () => { throw new f.ApiError(422, "Senha incorreta", { senha_atual: "A senha atual está incorreta." }) }
  assert.equal((await estado.alterarSenha("errada", "nova")).campos.senha_atual, "A senha atual está incorreta.")
  const pendente = diferida(); f.authApi.alterarSenha = () => pendente.promise
  const pedido = estado.alterarSenha("a", "b"); await estado.entrar("outra", "senha"); pendente.resolve()
  assert.equal((await pedido).sucesso, false)
})

test("logout limpa UI imediatamente, confirma sucesso e comunica falha sem revogação fictícia", async () => {
  const pedido = diferida(), f = fixture({ logout: () => pedido.promise })
  const estado = await f.estado(), saida = estado.sair()
  assert.equal((await f.estado()).autenticado, false)
  assert.match((await f.estado()).avisoLogout, /Aguardando confirmação/)
  pedido.resolve(); await saida; assert.equal((await f.estado()).avisoLogout, null)
  await estado.entrar("b", "senha")
  f.authApi.logout = async () => { throw new Error("offline") }
  await (await f.estado()).sair()
  assert.match((await f.estado()).avisoLogout, /não foi possível confirmar/)
})

test("logout com timeout mantém login bloqueado até logout confirmado e /eu 401", async () => {
  let timeout
  const f = fixture({ logout: signal => new Promise((_, reject) => signal.addEventListener("abort", () => reject(new Error("tempo esgotado")))) }, { setTimeout: fn => { timeout = fn; return 1 }, clearTimeout() {} })
  const estado = await f.estado(), saida = estado.sair(); timeout(); await saida
  assert.equal((await f.estado()).autenticado, false); assert.match((await f.estado()).avisoLogout, /não foi possível confirmar/)
  assert.equal((await estado.entrar("b", "senha")).sucesso, false)
  f.authApi.logout = async () => {}
  f.authApi.eu = async () => { throw new f.ApiError(401, "Sem sessão") }
  await (await f.estado()).confirmarSaida()
  assert.equal((await estado.entrar("b", "senha")).sucesso, true)
  assert.equal((await f.estado()).usuario.id, 2)
})

test("cliente auth preserva URLs, corpo real e AbortSignal do logout", async () => {
  const pedidos = [], api = { post: (...args) => { pedidos.push(["POST", ...args]); return Promise.resolve() }, put: (...args) => { pedidos.push(["PUT", ...args]); return Promise.resolve() }, get: (...args) => { pedidos.push(["GET", ...args]); return Promise.resolve(conta()) } }
  const { authApi } = carregar("api/auth.ts", { "./client": { api } }), signal = new AbortController().signal
  await authApi.eu(); await authApi.login("a", "b"); await authApi.logout(signal)
  await authApi.atualizarConta({ nome: "Nome", email: "n@api" }); await authApi.alterarSenha({ senha_atual: "atual", nova_senha: "nova" })
  assert.deepEqual(pedidos, [["GET", "/auth/eu", undefined, undefined], ["POST", "/auth/login", { email: "a", senha: "b" }], ["POST", "/auth/logout", undefined, signal], ["PUT", "/auth/conta", { nome: "Nome", email: "n@api" }], ["PUT", "/auth/senha", { senha_atual: "atual", nova_senha: "nova" }]])
})

test("sessão compartilhada: login concorrente e login durante logout não chegam ao servidor", async () => {
  const login = diferida(), logout = diferida()
  let servidor = conta(), logins = 0, logouts = 0
  const f = fixture({
    eu: async () => servidor,
    login: async () => { logins++; await login.promise; servidor = conta(2); return servidor },
    logout: async () => { logouts++; await logout.promise; servidor = null },
  })
  let estado = await f.estado()
  const entrada = estado.entrar("a", "senha")
  assert.equal((await estado.entrar("b", "senha")).sucesso, false)
  assert.equal(logins, 1)
  login.resolve(); await entrada; assert.equal((await f.estado()).usuario.id, servidor.id)
  estado = await f.estado(); const saida = estado.sair()
  await estado.sair(); assert.equal(logouts, 1)
  assert.equal((await estado.entrar("b", "senha")).sucesso, false)
  assert.equal(logins, 1)
  logout.resolve(); await saida; assert.equal(servidor, null)
  assert.equal((await f.estado()).usuario, null)
  assert.equal((await estado.entrar("b", "senha")).sucesso, true)
  assert.equal(logins, 2); assert.equal((await f.estado()).usuario.id, servidor.id)
  f.runtime.unmount()
})

test("timeout não cancela efeito Spring: recuperação fecha cookie antigo antes de permitir sessão nova", async () => {
  const antigo = diferida(), sessoes = new Map([["cookie-A", conta()]])
  let cookie = "cookie-A", timeout, logouts = 0, logins = 0
  const f = fixture({
    eu: async () => { const usuario = sessoes.get(cookie); if (!usuario) throw new f.ApiError(401, "Sem sessão"); return usuario },
    login: async () => { logins++; cookie = "cookie-B"; sessoes.set(cookie, conta(2)); return sessoes.get(cookie) },
    logout: async signal => {
      const cookieEnviado = cookie
      if (++logouts === 1) {
        // O browser aborta; o controller antigo ainda pode executar no servidor.
        antigo.promise.then(() => sessoes.delete(cookieEnviado))
        await new Promise((_, reject) => signal.addEventListener("abort", () => reject(new DOMException("timeout", "AbortError"))))
      } else sessoes.delete(cookieEnviado)
    },
  }, { setTimeout: fn => { timeout = fn; return 1 }, clearTimeout() {} })
  let estado = await f.estado(); const saida = estado.sair(); timeout(); await saida
  estado = await f.estado(); assert.equal(estado.logoutIncerto, true)
  assert.equal((await estado.entrar("b", "senha")).sucesso, false); assert.equal(logins, 0)
  await estado.confirmarSaida(); assert.equal((await f.estado()).logoutIncerto, false)
  assert.equal(sessoes.has("cookie-A"), false)
  await (await f.estado()).entrar("b", "senha")
  antigo.resolve(); await f.runtime.flush()
  assert.equal(cookie, "cookie-B"); assert.equal(sessoes.get(cookie).id, 2)
  assert.equal((await f.estado()).usuario.id, sessoes.get(cookie).id)
  f.runtime.unmount()
})

test("saída offline permite retry limitado, mas /eu ativo ou falho não libera login", async () => {
  let logins = 0
  const f = fixture({ logout: async () => { throw new Error("offline") }, login: async () => { logins++; return conta(2) } })
  await (await f.estado()).sair(); await (await f.estado()).confirmarSaida()
  assert.equal((await f.estado()).logoutIncerto, true)
  assert.equal((await (await f.estado()).entrar("b", "senha")).sucesso, false)
  f.authApi.logout = async () => {}
  await (await f.estado()).confirmarSaida() // /eu ainda retorna sessão ativa.
  assert.equal((await f.estado()).logoutIncerto, true)
  f.authApi.eu = async () => { throw new Error("offline") }
  await (await f.estado()).confirmarSaida(); assert.equal((await f.estado()).logoutIncerto, true)
  const eu = diferida(); f.authApi.eu = () => eu.promise
  const verificacao = (await f.estado()).confirmarSaida(); await f.runtime.flush()
  assert.equal((await (await f.estado()).entrar("b", "senha")).sucesso, false)
  eu.reject(new f.ApiError(401, "Sem sessão")); await verificacao
  await (await f.estado()).entrar("b", "senha"); assert.equal(logins, 1)
  f.runtime.unmount()
})

test("restauração /eu pendente não oferece login; resposta desmontada não publica identidade", async () => {
  const eu = diferida(); let logins = 0
  const f = fixture({ eu: () => eu.promise, login: async () => { logins++; return conta(2) } })
  assert.equal(await f.estado(), undefined); assert.equal(logins, 0)
  f.runtime.unmount(); eu.resolve(conta()); assert.equal(await f.estado(), undefined)
})

test("login sem confirmação também exige saída verificada antes de nova tentativa", async () => {
  const f = fixture()
  f.authApi.login = async () => { throw new f.ApiError(0, "Conexão perdida") }
  assert.equal((await (await f.estado()).entrar("a", "senha")).sucesso, false)
  assert.equal((await f.estado()).logoutIncerto, true)
  let tentativas = 0
  f.authApi.login = async () => { tentativas++; return conta(2) }
  await (await f.estado()).entrar("b", "senha"); assert.equal(tentativas, 0)
  f.authApi.eu = async () => { throw new f.ApiError(401, "Sem sessão") }
  await (await f.estado()).confirmarSaida()
  await (await f.estado()).entrar("b", "senha"); assert.equal(tentativas, 1)
  assert.equal((await f.estado()).usuario.id, 2); f.runtime.unmount()
})

test("formulário bloqueia duplo submit na mesma tarefa e mostra recuperação de logout incerto", async () => {
  const runtime = hooks(), pedido = diferida(), toasts = []
  let entradas = 0, verificacoes = 0, incerto = false
  const modulo = carregar("features/auth/login-page.tsx", {
    react: runtime.react,
    "@/components/theme-provider": { useTheme: () => ({ temaResolvido: "light" }) },
    "@/auth-context": { useAuth: () => ({ entrar: async () => { entradas++; return pedido.promise }, avisoLogout: "Saída não confirmada", transicaoPendente: false, logoutIncerto: incerto, confirmarSaida: async () => { verificacoes++ } }) },
    sonner: { toast: { success: msg => toasts.push(msg), error: msg => toasts.push(msg) } },
  })
  runtime.render(() => modulo.LoginPage()); let tree = await runtime.flush()
  for (const [id, value] of [["login-email", "a@api.test"], ["login-senha", "senha"]]) arvore(tree).find(n => n.props?.id === id).props.onChange({ target: { value } })
  tree = await runtime.flush(); const submit = arvore(tree).find(n => n.type === "form").props.onSubmit
  const primeira = submit({ preventDefault() {} }); await submit({ preventDefault() {} })
  assert.equal(entradas, 1); pedido.resolve({ sucesso: true }); await primeira
  incerto = true; tree = runtime.render()
  assert.equal(arvore(tree).find(n => n.type === "Button" && n.props.type === "submit").props.disabled, true)
  arvore(tree).find(n => n.type === "Button" && texto(n) === "Verificar saída no servidor").props.onClick()
  assert.equal(verificacoes, 1); assert.equal(toasts.length, 1)
  runtime.unmount()
})
