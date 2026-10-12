import test from "node:test"
import assert from "node:assert/strict"
import { carregar, hooks, arvore, texto, diferida } from "./helpers/harness.mjs"

function fixture(estado = {}) {
  const runtime = hooks(), mensagens = [], pedidos = []
  const auth = { transicaoPendente: false, logoutIncerto: false, entrar: async (email, senha) => { pedidos.push({ email, senha }); return { sucesso: true } }, ...estado }
  const { LoginPage } = carregar("features/auth/login-page.tsx", {
    react: runtime.react, "@/auth-context": { useAuth: () => auth },
    "@/components/autosystem-logo": carregar("components/autosystem-logo.tsx"),
    sonner: { toast: { error: mensagem => mensagens.push(mensagem), success: mensagem => mensagens.push(mensagem) } },
  })
  let tree
  runtime.render(() => tree = LoginPage())
  return { runtime, auth, mensagens, pedidos, get tree() { return tree },
    campo: id => arvore(tree).find(no => no.props?.id === id),
    botao: nome => arvore(tree).find(no => no.props?.children === nome && no.props?.type === "button"),
    enviar: () => arvore(tree).find(no => no.type === "form").props.onSubmit({ preventDefault() {} }),
  }
}

test("orientação de senha acessível abre e fecha sem apagar credenciais nem enviar requisição", async () => {
  const f = fixture()
  for (const [id, valor] of [["login-email", "qa@example.test"], ["login-senha", "senha-teste"]]) f.campo(id).props.onChange({ target: { value: valor } })
  await f.runtime.flush()
  assert.equal(f.campo("login-orientacao-senha").props.hidden, true)
  f.botao("Esqueci minha senha").props.onClick(); await f.runtime.flush()
  assert.equal(f.botao("Esqueci minha senha").props["aria-expanded"], true)
  assert.equal(f.botao("Esqueci minha senha").props["aria-controls"], "login-orientacao-senha")
  assert.equal(f.campo("login-orientacao-senha").props.hidden, false)
  assert.equal(f.campo("login-orientacao-senha").props.role, "status")
  assert.match(texto(f.campo("login-orientacao-senha")), /procure o administrador/)
  assert.equal(f.campo("login-email").props.value, "qa@example.test")
  assert.equal(f.campo("login-senha").props.value, "senha-teste")
  f.botao("Esqueci minha senha").props.onClick(); await f.runtime.flush()
  assert.equal(f.campo("login-orientacao-senha").props.hidden, true)
  assert.deepEqual(f.pedidos, [])
  f.runtime.unmount()
})

test("login Fluxo mantém labels, visualização da senha e submit único com resultado real controlado", async () => {
  const pedido = diferida(), recebidos = []
  const f = fixture({ entrar: (email, senha) => { recebidos.push({ email, senha }); return pedido.promise } })
  for (const id of ["login-email", "login-senha"]) assert.ok(arvore(f.tree).some(no => no.props?.htmlFor === id))
  f.campo("login-email").props.onChange({ target: { value: "qa@example.test" } })
  f.campo("login-senha").props.onChange({ target: { value: "senha-teste" } })
  await f.runtime.flush()
  arvore(f.tree).find(no => no.props?.["aria-label"] === "Mostrar senha").props.onClick(); await f.runtime.flush()
  assert.equal(f.campo("login-senha").props.type, "text")
  arvore(f.tree).find(no => no.props?.["aria-label"] === "Ocultar senha").props.onClick(); await f.runtime.flush()
  assert.equal(f.campo("login-senha").props.type, "password")
  const envio = f.enviar(); await f.enviar(); await f.runtime.flush()
  assert.equal(recebidos.length, 1)
  assert.deepEqual(recebidos[0], { email: "qa@example.test", senha: "senha-teste" })
  assert.equal(arvore(f.tree).find(no => no.props?.type === "submit").props.disabled, true)
  assert.match(texto(f.tree), /Entrando/)
  pedido.resolve({ sucesso: false, mensagem: "Este usuário está inativo." }); await envio; await f.runtime.flush()
  assert.deepEqual(f.mensagens, ["Este usuário está inativo."])
  assert.equal(arvore(f.tree).find(no => no.props?.type === "submit").props.disabled, false)
  assert.match(texto(f.tree), /Entrar na minha conta/)
  f.runtime.unmount()
})

test("nova apresentação preserva avisos e confirmação de logout incerto e conteúdo institucional", async () => {
  let confirmacoes = 0
  const f = fixture({ avisoLogout: "Saída não confirmada", logoutIncerto: true, confirmarSaida: async () => { confirmacoes++ } })
  assert.match(texto(f.tree), /Sua operação automotiva,.*em um só lugar\./)
  for (const titulo of ["Estoque", "Vendas", "Financeiro"]) assert.ok(arvore(f.tree).some(no => no.type === "h2" && no.props.children === titulo))
  assert.match(texto(f.tree), /AUTOSYSTEM · SUA GESTÃO EM MOVIMENTO/)
  assert.equal(arvore(f.tree).filter(no => no.type === "li").length, 3)
  assert.match(texto(f.tree), /Solicite um convite ao administrador/)
  assert.ok(arvore(f.tree).some(no => no.props?.role === "status" && no.props.children === "Saída não confirmada"))
  assert.equal(arvore(f.tree).find(no => no.props?.type === "submit").props.disabled, true)
  await f.enviar(); assert.deepEqual(f.pedidos, [])
  await f.botao("Verificar saída no servidor").props.onClick(); assert.equal(confirmacoes, 1)
  f.botao("Esqueci minha senha").props.onClick(); await f.runtime.flush()
  assert.equal(arvore(f.tree).filter(no => no.type === "li").length, 3)
  assert.match(texto(f.tree), /AUTOSYSTEM · SUA GESTÃO EM MOVIMENTO/)
  assert.ok(f.campo("login-email")); assert.ok(f.campo("login-senha"))
  f.runtime.unmount()
})
