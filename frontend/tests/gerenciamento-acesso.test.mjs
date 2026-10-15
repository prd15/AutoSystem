import test from "node:test"
import assert from "node:assert/strict"
import { carregar, hooks, arvore, texto, diferida } from "./helpers/harness.mjs"

const funcionario = { id: 10, nome: "Pessoa QA", status: "ativo", acesso: { email: "pessoa@example.test", perfil: "vendedor", ativo: true } }
function fixture({ perfil = "admin", propria = false, alvo = funcionario, senha = false } = {}) {
  const runtime = hooks(), sessao = carregar("api/sessao.ts")
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const calls = [], salvos = []; let atualizacoes = 0, fechados = 0
  const api = { atualizarAcesso: async (id, dados) => { calls.push({ id, dados }); return dados }, redefinirSenha: async (id, dados) => { calls.push({ id, dados }) } }
  const auth = { usuario: { perfil, funcionarioId: propria ? 10 : 99 } }
  const common = { react: runtime.react, "@/api": { ApiError, funcionariosApi: api }, "@/api/sessao": sessao }
  const operacao = carregar("features/funcionarios/use-operacao-acesso.ts", common)
  const modulo = carregar(`features/funcionarios/${senha ? "redefinir-senha" : "gerenciar-acesso"}-dialog.tsx`, {
    ...common, "@/auth-context": { useAuth: () => auth }, "./use-operacao-acesso": operacao,
  })
  let tree
  const render = () => tree = runtime.render(() => (senha ? modulo.RedefinirSenhaDialog : modulo.GerenciarAcessoDialog)({ funcionario: alvo,
    onFechar: () => fechados++, onAtualizar: () => atualizacoes++, onSalvo: dados => salvos.push(dados) }))
  render()
  const find = predicate => arvore(tree).find(predicate)
  return { runtime, sessao, ApiError, api, calls, salvos, auth, render,
    get tree() { return tree }, get atualizacoes() { return atualizacoes }, get fechados() { return fechados },
    input(id) { return find(n => n?.props?.id === id) },
    async editar(id, value) { this.input(id).props.onChange({ target: { value } }); tree = await runtime.flush() },
    async submit() { await find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }); tree = await runtime.flush() },
    enviar() { return find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }) },
    async flush() { tree = await runtime.flush() },
  }
}

test("cliente de produção envia PUT completo e senha separada, sem confirmação no payload", async () => {
  const calls = []
  const { funcionariosApi } = carregar("api/funcionarios.ts", { "./client": { api: { put: async (...args) => calls.push(args) } } })
  await funcionariosApi.atualizarAcesso(10, { email: "novo@example.test", perfil: "gerente", ativo: false })
  await funcionariosApi.redefinirSenha(10, { nova_senha: "Sintetica!123" })
  assert.deepEqual(calls, [["/funcionarios/10/acesso", { email: "novo@example.test", perfil: "gerente", ativo: false }], ["/funcionarios/10/acesso/senha", { nova_senha: "Sintetica!123" }]])
})

test("e-mail isolado salva sem confirmação; perfil e situação exigem confirmação", async () => {
  const f = fixture(); await f.editar("acesso-email", "novo@example.test"); await f.submit()
  assert.equal(f.calls.length, 1); assert.equal(f.salvos[0].email, "novo@example.test"); f.runtime.unmount()
  const g = fixture(); await g.editar("acesso-perfil", "gerente"); await g.editar("acesso-ativo", "false"); await g.submit()
  assert.equal(g.calls.length, 0); assert.match(texto(g.tree), /Confirme a alteração/)
  await g.submit(); assert.deepEqual(g.calls[0].dados, { email: funcionario.acesso.email, perfil: "gerente", ativo: false }); g.runtime.unmount()
})

for (const perfil of ["gerente", "vendedor"]) test(`${perfil}: restrições de perfil e conta administrativa`, async () => {
  const f = fixture({ perfil }); assert.equal(arvore(f.tree).some(n => n?.type === "option" && n.props.value === "admin"), false)
  if (perfil === "vendedor") { await f.submit(); assert.equal(f.calls.length, 0) }
  f.runtime.unmount()
  const g = fixture({ perfil, alvo: { ...funcionario, acesso: { ...funcionario.acesso, perfil: "admin" } } })
  await g.submit(); assert.equal(g.calls.length, 0); assert.match(texto(g.tree), /não tem permissão/); g.runtime.unmount()
})

test("admin gerencia outro admin; própria conta somente e-mail e sem redefinição administrativa", async () => {
  const f = fixture({ alvo: { ...funcionario, acesso: { ...funcionario.acesso, perfil: "admin" } } }); await f.submit(); assert.equal(f.calls.length, 1); f.runtime.unmount()
  const g = fixture({ propria: true }); assert.equal(g.input("acesso-perfil").props.disabled, true); assert.equal(g.input("acesso-ativo").props.disabled, true)
  await g.editar("acesso-email", "propria@example.test"); await g.submit(); assert.equal(g.calls.length, 1); g.runtime.unmount()
  const h = fixture({ propria: true, senha: true }); await h.submit(); assert.equal(h.calls.length, 0); assert.match(texto(h.tree), /Configurações/); h.runtime.unmount()
})

test("inativo não pode ativar acesso e reativação cadastral não altera credenciais", async () => {
  const alvo = { ...funcionario, status: "inativo", acesso: { ...funcionario.acesso, ativo: false } }
  const f = fixture({ alvo }); assert.equal(arvore(f.tree).find(n => n?.type === "option" && n.props.value === "true").props.disabled, true)
  await f.editar("acesso-ativo", "true"); await f.submit(); assert.equal(f.calls.length, 0); assert.match(texto(f.tree), /Reative o funcionário/); f.runtime.unmount()
  const g = fixture({ alvo: { ...alvo, status: "ativo" } }); assert.equal(g.input("acesso-ativo").props.value, "false"); g.runtime.unmount()
})

test("409/422 preservam campos digitados e erros independentes com associação acessível", async () => {
  const f = fixture(); f.api.atualizarAcesso = async () => { throw new f.ApiError(409, "E-mail em uso", { email: "Duplicado", perfil: "Perfil recusado" }) }
  await f.submit(); assert.equal(f.salvos.length, 0); assert.equal(f.input("acesso-email").props["aria-invalid"], true)
  assert.equal(f.input("acesso-email").props["aria-describedby"], "acesso-erro-email")
  await f.editar("acesso-email", "livre@example.test"); assert.equal(f.input("acesso-email").props["aria-invalid"], false); assert.equal(f.input("acesso-perfil").props["aria-invalid"], true)
  assert.doesNotMatch(texto(f.tree), /Duplicado|E-mail em uso/)
  assert.equal(f.input("acesso-email").props.value, "livre@example.test"); f.runtime.unmount()
})

test("403 tardio atualiza dados, apresenta erro e nunca anuncia sucesso", async () => {
  const f = fixture(); const pending = diferida(); f.api.atualizarAcesso = () => pending.promise
  const envio = f.enviar(); await f.flush(); pending.reject(new f.ApiError(403, "Permissão alterada")); await envio; await f.flush()
  assert.equal(f.atualizacoes, 1); assert.equal(f.salvos.length, 0); assert.match(texto(f.tree), /Permissão alterada/); f.runtime.unmount()
})

test("duplo envio na mesma tarefa produz um PUT e desabilita os campos", async () => {
  const f = fixture(); const pending = diferida(); let calls = 0
  f.api.atualizarAcesso = () => { calls++; return pending.promise }
  const a = f.enviar(), b = f.enviar(); await f.flush()
  assert.equal(calls, 1); assert.equal(arvore(f.tree).find(n => n?.type === "fieldset").props.disabled, true)
  pending.resolve(funcionario.acesso); await Promise.all([a, b]); await f.flush(); assert.equal(f.salvos.length, 1); f.runtime.unmount()
})

for (const erro of [false, true]) test(`resposta antiga após desmontagem forçada pelo pai é descartada (erro=${erro})`, async () => {
  const f = fixture(); const pending = diferida(); f.api.atualizarAcesso = () => pending.promise
  const envio = f.enviar(); f.runtime.unmount()
  if (erro) pending.reject(new f.ApiError(403, "Tardia")); else pending.resolve(funcionario.acesso)
  await envio; assert.equal(f.salvos.length, 0); assert.equal(f.atualizacoes, 0)
})

for (const senha of [false, true]) test(`${senha ? "redefinir senha" : "gerenciar acesso"}: Esc/X/Cancelar não fecham durante o envio e o sucesso chega à tela`, async () => {
  const f = fixture({ senha }); const pending = diferida()
  f.api[senha ? "redefinirSenha" : "atualizarAcesso"] = () => pending.promise
  const dialogo = () => arvore(f.tree).find(n => n?.type === "Dialog")
  const cancelar = () => arvore(f.tree).find(n => n?.type === "Button" && texto(n) === "Cancelar")
  if (senha) { await f.editar("nova-senha-acesso", "Sintetica!123"); await f.editar("confirmar-senha-acesso", "Sintetica!123"); await f.submit() }
  assert.equal(cancelar().props.disabled, false)
  const envio = f.enviar(); await f.flush()
  assert.equal(cancelar().props.disabled, true)
  dialogo().props.onOpenChange(false); cancelar().props.onClick(); await f.flush()
  assert.equal(f.fechados, 0); assert.equal(f.salvos.length, 0)
  pending.resolve(funcionario.acesso); await envio; await f.flush()
  assert.equal(f.salvos.length, 1); assert.equal(cancelar().props.disabled, false)
  dialogo().props.onOpenChange(false); assert.equal(f.fechados, 1); f.runtime.unmount()
})

test("falha durante o envio libera o fechamento e o Cancelar", async () => {
  const f = fixture(); const pending = diferida(); f.api.atualizarAcesso = () => pending.promise
  const envio = f.enviar(); await f.flush(); arvore(f.tree).find(n => n?.type === "Dialog").props.onOpenChange(false); assert.equal(f.fechados, 0)
  pending.reject(new f.ApiError(500, "Falhou")); await envio; await f.flush()
  assert.equal(arvore(f.tree).find(n => n?.type === "Button" && texto(n) === "Cancelar").props.disabled, false)
  arvore(f.tree).find(n => n?.type === "Dialog").props.onOpenChange(false); assert.equal(f.fechados, 1); f.runtime.unmount()
})

test("salvando volta a false se a sessão mudar com o diálogo ainda montado", async () => {
  const f = fixture(); const pending = diferida(); f.api.atualizarAcesso = () => pending.promise
  const campos = () => arvore(f.tree).find(n => n?.type === "fieldset").props.disabled
  const envio = f.enviar(); await f.flush(); assert.equal(campos(), true)
  f.sessao.iniciarTransicaoDeSessao(); pending.resolve(funcionario.acesso); await envio; await f.flush()
  assert.equal(f.salvos.length, 0); assert.equal(campos(), false); f.runtime.unmount()
})

test("resposta de sessão anterior não altera interface após troca de usuário", async () => {
  const f = fixture(); const pending = diferida(); f.api.atualizarAcesso = () => pending.promise
  const envio = f.enviar(); f.sessao.iniciarTransicaoDeSessao(); pending.resolve(funcionario.acesso); await envio
  assert.equal(f.salvos.length, 0); f.runtime.unmount()
})

for (const tamanho of [5, 73]) test(`redefinição rejeita senha com ${tamanho} caracteres`, async () => {
  const f = fixture({ senha: true }); await f.editar("nova-senha-acesso", "x".repeat(tamanho)); await f.editar("confirmar-senha-acesso", "x".repeat(tamanho)); await f.submit()
  assert.equal(f.calls.length, 0); assert.equal(f.input("nova-senha-acesso").props["aria-invalid"], true); f.runtime.unmount()
})

test("senha exige confirmação, envia somente nova_senha, trata 422 e limpa ao fechar/reabrir", async () => {
  const f = fixture({ senha: true }); await f.editar("nova-senha-acesso", "Sintetica!123"); await f.editar("confirmar-senha-acesso", "diferente"); await f.submit(); assert.equal(f.calls.length, 0)
  await f.editar("confirmar-senha-acesso", "Sintetica!123"); await f.submit(); assert.equal(f.calls.length, 0); assert.match(texto(f.tree), /Confirmar redefinição/)
  f.api.redefinirSenha = async () => { throw new f.ApiError(422, "Recusada", { nova_senha: "Senha inválida" }) }; await f.submit()
  assert.equal(f.input("nova-senha-acesso").props.value, "Sintetica!123"); assert.equal(f.input("nova-senha-acesso").props["aria-invalid"], true)
  f.api.redefinirSenha = async (id, dados) => f.calls.push({ id, dados }); await f.submit()
  assert.deepEqual(f.calls[0].dados, { nova_senha: "Sintetica!123" }); assert.equal(f.salvos.length, 1); assert.equal(f.input("nova-senha-acesso").props.value, "")
  f.runtime.unmount(); const g = fixture({ senha: true }); assert.equal(g.input("nova-senha-acesso").props.value, ""); g.runtime.unmount()
})
