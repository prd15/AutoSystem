import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida } from "./helpers/harness.mjs"

class ApiError extends Error {
  constructor(campos) { super("Confira os campos"); this.campos = campos; this.status = 422 }
}

function fixture() {
  const runtime = hooks(), pedidos = [], eventos = []
  const formato = carregar("lib/format.ts")
  const formulario = carregar("features/clientes/cliente-form.tsx", { "@/lib/format": formato, "@/lib/utils": { cn: () => "" } })
  const modulo = carregar("features/financiamentos/financiamento-sheet.tsx", {
    react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/auth-context": { useAuth: () => ({ usuario: { perfil: "admin" } }) },
    "@/features/clientes/cliente-form": formulario, "@/lib/opcoes": { BANCOS: [], PARCELAS_FINANCIAMENTO: [] },
    "@/api/clientes": { clientesApi: { criar(payload) { const p = diferida(); pedidos.push({ ...p, payload }); return p.promise } } },
    "@/api/financeiro": { financeiroApi: {} }, "@/api/client": { ApiError },
    "@/lib/financeiro": { taxaMensalContratual: () => 0 }, "@/lib/format": formato,
    "./use-financiamentos": {
      useOpcoesFinanciamento: () => ({ clientes: [], veiculos: [], vendedores: [], adicionarCliente() { eventos.push("adicionar") }, carregando: false }),
      useSimulacao: () => ({ sim: null }), mensagemErro: e => e.message,
    },
    sonner: { toast: { error() { eventos.push("erro") }, success() { eventos.push("sucesso") } } },
  })
  let aberto = true, tree = runtime.render(() => modulo.FinanciamentoSheet({ aberto, onOpenChange() {} }))
  const flush = async () => tree = await runtime.flush()
  const botao = rotulo => arvore(tree).find(n => n?.type === "Button" && (texto(n).includes(rotulo) || n.props["aria-label"] === rotulo))
  const campos = () => arvore(tree).find(n => n?.type === formulario.ClienteForm)?.props
  return { runtime, pedidos, eventos, campos, flush,
    async abrirRapido() { botao("Cadastrar cliente rápido").props.onClick(); await flush() },
    async fecharRapido() { botao("Fechar cadastro rápido").props.onClick(); await flush() },
    async abrirSheet(valor) { aberto = valor; runtime.render(); await flush() },
    async mudar(dados) { campos().onChange({ ...campos().dados, ...dados }); await flush() },
    enviar() { return botao("Salvar cliente").props.onClick() },
  }
}

test("Financiamentos: 422 em CPF/E-mail preserva erros independentes ao editar Nome, CPF e E-mail", async () => {
  const f = fixture(); await f.flush(); await f.abrirRapido()
  const envio = f.enviar(); f.pedidos[0].reject(new ApiError({ cpf: "CPF recusado", email: "E-mail recusado" })); await envio; await f.flush()
  assert.deepEqual(f.campos().erros, { cpf: "CPF recusado", email: "E-mail recusado" })
  await f.mudar({ nome: "Corrigido" }); assert.deepEqual(f.campos().erros, { cpf: "CPF recusado", email: "E-mail recusado" })
  await f.mudar({ cpf: "529.982.247-25" }); assert.deepEqual(f.campos().erros, { email: "E-mail recusado" })
  await f.mudar({ email: "qa@example.test" }); assert.deepEqual(f.campos().erros, {})
  f.runtime.unmount()
})

test("Financiamentos: fechar/reabrir cadastro rápido e sheet limpa valores e erros", async () => {
  const f = fixture(); await f.flush(); await f.abrirRapido(); await f.mudar({ nome: "Anterior" })
  const envio = f.enviar(); f.pedidos[0].reject(new ApiError({ cpf: "CPF recusado" })); await envio; await f.flush()
  await f.fecharRapido(); await f.abrirRapido(); assert.deepEqual(f.campos().erros, {}); assert.equal(f.campos().dados.nome, "")
  await f.abrirSheet(false); await f.abrirSheet(true); await f.abrirRapido(); assert.deepEqual(f.campos().erros, {})
  f.runtime.unmount()
})

for (const desfecho of ["resolve", "reject"]) test(`Financiamentos: resposta antiga após reabrir/desmontar é descartada (${desfecho})`, async () => {
  for (const desmontar of [false, true]) {
    const f = fixture(); await f.flush(); await f.abrirRapido(); const antigo = f.enviar(); await f.flush()
    if (desmontar) f.runtime.unmount()
    else {
      await f.abrirSheet(false); await f.abrirSheet(true); await f.abrirRapido()
      const atual = f.enviar(); f.pedidos[1].reject(new ApiError({ email: "Erro atual" })); await atual; await f.flush()
    }
    const antes = [...f.eventos]
    f.pedidos[0][desfecho](desfecho === "reject" ? new ApiError({ cpf: "Erro antigo" }) : { id: 7, nome: "Antigo" })
    await antigo; await f.flush(); assert.deepEqual(f.eventos, antes)
    if (!desmontar) { assert.deepEqual(f.campos().erros, { email: "Erro atual" }); f.runtime.unmount() }
  }
})

test("Financiamentos: resposta pendente não associa erro ao campo já modificado", async () => {
  const f = fixture(); await f.flush(); await f.abrirRapido(); const envio = f.enviar(); await f.flush()
  // UI bloqueia edição pelo fieldset; invocação controlada também testa a associação dos valores.
  await f.mudar({ cpf: "529.982.247-25" })
  f.pedidos[0].reject(new ApiError({ cpf: "CPF anterior", email: "E-mail recusado" })); await envio; await f.flush()
  assert.deepEqual(f.campos().erros, { email: "E-mail recusado" }); f.runtime.unmount()
})

test("Estoque: editar Marca preserva erro de placa duplicada até a própria Placa mudar", async () => {
  const runtime = hooks()
  const modulo = carregar("features/estoque/veiculo-sheet.tsx", {
    react: runtime.react,
    "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) },
    "@/lib/opcoes": carregar("lib/opcoes.ts"),
    "@/lib/format": carregar("lib/format.ts"),
    "@/api": { ApiError, veiculosApi: { atualizar: async () => { throw new ApiError({ placa: "Placa duplicada" }) } } },
    sonner: { toast: { error() {}, success() {} } },
  }, { document: { getElementById: () => null } })
  const veiculo = { id: 1, marca: "Fiat", modelo: "Uno", versao: null, ano: 2020, cor: "Branco", quilometragem: 10000, preco: 23456.78, placa: "QAA1D24", status: "disponivel", combustivel: "flex", cambio: "manual" }
  let tree = runtime.render(() => modulo.VeiculoSheet({ aberto: true, veiculo, onOpenChange() {}, onSalvo() {} })); tree = await runtime.flush()
  const campo = label => arvore(tree).find(n => n?.type === "Field" && n.props.label === label)
  const mudar = async (label, value) => { arvore(campo(label).props.children({ id: label })).find(n => n?.type === "Input").props.onChange({ target: { value } }); tree = await runtime.flush() }
  await arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }); tree = await runtime.flush()
  assert.equal(campo("Placa").props.erro, "Placa duplicada")
  await mudar("Marca", "Ford"); assert.equal(campo("Placa").props.erro, "Placa duplicada")
  await mudar("Placa", "QAA1D25"); assert.equal(campo("Placa").props.erro, undefined)
  runtime.unmount()
})

test("Estoque: 422 atrasado de formulário fechado não invalida a reabertura", async () => {
  const runtime = hooks(), pedido = diferida(), eventos = []
  const modulo = carregar("features/estoque/veiculo-sheet.tsx", {
    react: runtime.react,
    "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) },
    "@/lib/opcoes": carregar("lib/opcoes.ts"),
    "@/lib/format": carregar("lib/format.ts"),
    "@/api": { ApiError, veiculosApi: { atualizar: () => pedido.promise } },
    sonner: { toast: { error() { eventos.push("erro") }, success() { eventos.push("sucesso") } } },
  }, { document: { getElementById: () => null } })
  const veiculo = { id: 1, marca: "Fiat", modelo: "Uno", versao: null, ano: 2020, cor: "Branco", quilometragem: 10000, preco: 23456.78, placa: "QAA1D24", status: "disponivel", combustivel: "flex", cambio: "manual" }
  let aberto = true, tree = runtime.render(() => modulo.VeiculoSheet({ aberto, veiculo, onOpenChange() {}, onSalvo() {} })); tree = await runtime.flush()
  const envio = arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }); await runtime.flush()
  aberto = false; runtime.render(); await runtime.flush(); aberto = true; runtime.render(); await runtime.flush()
  pedido.reject(new ApiError({ placa: "Erro antigo" })); await envio; tree = await runtime.flush()
  assert.equal(arvore(tree).find(n => n?.type === "Field" && n.props.label === "Placa").props.erro, undefined)
  assert.deepEqual(eventos, []); runtime.unmount()
})
