import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, diferida } from "./helpers/harness.mjs"

class ApiError extends Error {
  constructor(campos, status = 422) { super("Confira os campos"); this.campos = campos; this.status = status }
}
function fixture() {
  const runtime = hooks(), pedidos = [], eventos = []
  const formato = carregar("lib/format.ts")
  const formulario = carregar("features/clientes/cliente-form.tsx", { "@/lib/format": formato, "@/lib/utils": { cn: () => "" } })
  const modulo = carregar("features/clientes/cliente-dialog.tsx", {
    react: runtime.react, "./cliente-form": formulario, "@/lib/format": formato,
    "@/api": { ApiError, clientesApi: { criar(payload) { const pedido = diferida(); pedidos.push({ ...pedido, payload }); return pedido.promise } } },
    sonner: { toast: { success() { eventos.push("sucesso") }, error() { eventos.push("erro") } } },
  })
  let props = { aberto: true, onOpenChange() { eventos.push("fechar") }, onSalvo() { eventos.push("salvo") } }
  let tree = runtime.render(() => modulo.ClienteDialog(props))
  const flush = async () => tree = await runtime.flush()
  const campos = () => arvore(tree).find(n => n?.type === formulario.ClienteForm).props
  return { runtime, pedidos, eventos, flush, campos,
    botao: () => arvore(tree).find(n => n?.type === "Button" && n.props.type === "submit").props,
    async mudar(dados) { campos().onChange({ ...campos().dados, ...dados }); await flush() },
    enviar() { return arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }) },
    async abrir(aberto) { props = { ...props, aberto }; runtime.render(); await flush() },
    async preencher() { await flush(); await this.mudar({ nome: "Cliente", sobrenome: "Teste", cpf: "529.982.247-25", telefone: "11900000000", email: "qa@example.test" }) },
  }
}

test("Cliente: 409 tardio do CPF anterior é descartado e erro independente permanece", async () => {
  const f = fixture(); await f.preencher(); const envio = f.enviar(); await f.flush()
  await f.mudar({ cpf: "111.444.777-35" })
  f.pedidos[0].reject(new ApiError({ cpf: "CPF duplicado", email: "E-mail recusado" }, 409)); await envio; await f.flush()
  assert.equal(f.campos().erros.cpf, undefined); assert.equal(f.campos().erros.email, "E-mail recusado")
  await f.mudar({ email: "novo@example.test" }); assert.equal(f.campos().erros.email, undefined)
  f.runtime.unmount()
})

test("Cliente: 422 mantém ambos os campos não modificados e limpar um preserva o outro", async () => {
  const f = fixture(); await f.preencher(); const envio = f.enviar(); await f.flush()
  f.pedidos[0].reject(new ApiError({ cpf: "CPF recusado", telefone: "Telefone recusado" })); await envio; await f.flush()
  assert.equal(f.campos().erros.cpf, "CPF recusado"); assert.equal(f.campos().erros.telefone, "Telefone recusado")
  await f.mudar({ cpf: "111.444.777-35" }); assert.equal(f.campos().erros.cpf, undefined); assert.equal(f.campos().erros.telefone, "Telefone recusado")
  f.runtime.unmount()
})

test("Cliente: tentativa mais recente vence resposta anterior fora de ordem", async () => {
  const f = fixture(); await f.preencher(); const antigo = f.enviar(); await f.flush()
  await f.mudar({ cpf: "111.444.777-35" }); const novo = f.enviar(); await f.flush()
  f.pedidos[1].reject(new ApiError({ telefone: "Erro atual" })); await novo; await f.flush()
  f.pedidos[0].reject(new ApiError({ cpf: "Erro antigo" }, 409)); await antigo; await f.flush()
  assert.deepEqual(f.campos().erros, { telefone: "Erro atual" }); assert.deepEqual(f.eventos, ["erro"])
  f.runtime.unmount()
})

for (const desfecho of ["resolve", "reject"]) test(`Cliente: fechar/reabrir ou desmontar descarta resposta tardia (${desfecho})`, async () => {
  for (const desmontar of [false, true]) {
    const f = fixture(); await f.preencher(); const envio = f.enviar(); await f.flush()
    if (desmontar) f.runtime.unmount()
    else { await f.abrir(false); await f.abrir(true) }
    f.pedidos[0][desfecho](desfecho === "reject" ? new ApiError({ cpf: "Erro obsoleto" }, 409) : {})
    await envio; await f.flush()
    assert.deepEqual(f.eventos, [])
    if (!desmontar) { assert.deepEqual(f.campos().erros, {}); f.runtime.unmount() }
  }
})

test("Cliente: alterar e restaurar CPF, ou alterar sobrenome, invalida o erro do envio", async () => {
  const f = fixture(); await f.preencher(); const envio = f.enviar(); await f.flush()
  await f.mudar({ cpf: "111.444.777-35" }); await f.mudar({ cpf: "529.982.247-25", sobrenome: "Corrigido" })
  f.pedidos[0].reject(new ApiError({ cpf: "Erro anterior", nome: "Nome completo recusado" })); await envio; await f.flush()
  assert.deepEqual(f.campos().erros, {}); f.runtime.unmount()
})

test("Cliente: nova tentativa inválida libera o formulário e invalida finally e sucesso anteriores", async () => {
  const f = fixture(); await f.preencher(); const anterior = f.enviar(); await f.flush()
  assert.equal(f.botao().disabled, true)
  await f.mudar({ cpf: "" }); await f.enviar(); await f.flush()
  assert.equal(f.botao().disabled, false); assert.ok(f.campos().erros.cpf)
  f.pedidos[0].resolve({}); await anterior; await f.flush()
  assert.equal(f.botao().disabled, false); assert.ok(f.campos().erros.cpf); assert.deepEqual(f.eventos, [])
  f.runtime.unmount()
})
