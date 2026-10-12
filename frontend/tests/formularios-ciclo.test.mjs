import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida } from "./helpers/harness.mjs"

class ApiError extends Error {
  constructor(campos, status = 422) { super("Confira os campos"); this.campos = campos; this.status = status }
}

function fixture(tipo) {
  const runtime = hooks(), pedidos = [], eventos = []
  const formato = carregar("lib/format.ts")
  const enviar = payload => { const p = diferida(); pedidos.push({ ...p, payload }); return p.promise }
  const financeiro = { financiamentos: { criar: enviar }, lancamentos: { criar: enviar, atualizar: (_id, payload) => enviar(payload) } }
  const opcoes = {
    useOpcoesFinanciamento: () => ({ clientes: [{ id: 1, nome: "QA" }], veiculos: [{ id: 2, preco: 1000 }], vendedores: [], carregando: false }),
    useSimulacao: () => ({ sim: { financiado: 1000, tabela: [], parcela: 100, cet_anual: 0.25 }, carregando: false }), atualizarFinanciamentos() { eventos.push("atualizar") }, mensagemErro: e => e.message,
  }
  const mocks = {
    "@/lib/utils": { cn: (...partes) => partes.join(" ") },
    react: runtime.react, "@/lib/format": formato, sonner: { toast: { success() { eventos.push("sucesso") }, error() { eventos.push("erro") } } },
    "@/api": { ApiError, financeiroApi: financeiro, veiculosApi: { listar: async () => ({ itens: [] }), criar: enviar, atualizar: (_id, payload) => enviar(payload) } },
    "@/api/client": { ApiError }, "@/api/financeiro": { financeiroApi: financeiro }, "@/api/clientes": { clientesApi: {} },
    "@/auth-context": { useAuth: () => ({ usuario: { perfil: "admin" } }) },
    "@/lib/opcoes": { BANCOS: ["QA", "QA", "QA"], PARCELAS_FINANCIAMENTO: [12] },
    "@/lib/financeiro": carregar("lib/financeiro.ts"),
    "./use-financiamentos": opcoes, "@/features/financiamentos/use-financiamentos": opcoes,
  }
  const arquivos = { estoque: ["estoque/veiculo-sheet", "VeiculoSheet"], lancamento: ["financeiro/lancamento-dialog", "LancamentoDialog"], financiamento: ["financiamentos/financiamento-sheet", "FinanciamentoSheet"], simulador: ["financeiro/simulador-dialog", "SimuladorDialog"] }
  const [arquivo, nome] = arquivos[tipo]
  const modulo = carregar(`features/${arquivo}.tsx`, mocks, { document: { getElementById: () => null } })
  const veiculo = { id: 1, marca: "Fiat", modelo: "Uno", versao: null, ano: 2020, cor: "Branco", quilometragem: 10000, preco: 23456.78, placa: "QAA1D24", status: "disponivel", combustivel: "flex", cambio: "manual" }
  let props = { aberto: true, veiculo: tipo === "estoque" ? veiculo : null, lancamento: null, onOpenChange() { eventos.push("fechar") }, onSalvo() { eventos.push("salvo") } }
  let tree = runtime.render(() => modulo[nome](props))
  const flush = async () => tree = await runtime.flush()
  const field = label => arvore(tree).find(n => n?.type === "Field" && n.props.label === label)
  const controle = label => tipo === "financiamento"
    ? arvore(tree).find(n => n?.props?.id === `fin-${label}`)
    : arvore(field(label).props.children({ id: label })).find(n => ["Input", "Select", "select"].includes(n?.type))
  return { runtime, pedidos, eventos, flush, field, controle,
    async mudar(label, value) { const c = controle(label); if (c.props.onValueChange) c.props.onValueChange(value); else c.props.onChange({ target: { value } }); await flush() },
    async abrir(aberto) { props = { ...props, aberto }; runtime.render(); await flush() },
    enviar() {
      if (tipo === "estoque" || tipo === "lancamento") return arvore(tree).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} })
      return arvore(tree).find(n => n?.type === "Button" && texto(n).includes(tipo === "simulador" ? "Registrar contrato" : "Cadastrar financiamento")).props.onClick()
    },
    erros: () => arvore(tree).filter(n => n?.type === "Field" && n.props.erro).map(n => n.props.erro).concat(arvore(tree).filter(n => typeof n === "string")),
    async preparar() {
      await flush()
      if (tipo === "lancamento") { await this.mudar("Descrição", "QA"); await this.mudar("Valor", "100000") }
      if (tipo === "financiamento") { await this.mudar("cliente_id", "1"); await this.mudar("veiculo_id", "2") }
      if (tipo === "simulador") { await this.mudar("Cliente", "1"); await this.mudar("Veículo", "2") }
    },
  }
}

test("FIN-02 ciclo Estoque: 409 → Marca vazia → submit inválido → correção parcial → nova tentativa válida", async () => {
  const f = fixture("estoque"); await f.preparar()
  const envio = f.enviar(); f.pedidos[0].reject(new ApiError({ placa: "Placa duplicada" }, 409)); await envio; await f.flush()
  await f.mudar("Marca", ""); await f.enviar(); await f.flush()
  assert.equal(f.field("Placa").props.erro, "Placa duplicada"); assert.ok(f.field("Marca").props.erro); assert.equal(f.pedidos.length, 1)
  await f.mudar("Marca", "Ford"); assert.equal(f.field("Marca").props.erro, undefined); assert.equal(f.field("Placa").props.erro, "Placa duplicada")
  await f.mudar("Placa", "QAA1D25"); assert.equal(f.field("Placa").props.erro, undefined)
  const novo = f.enviar(); assert.equal(f.pedidos[1].payload.placa, "QAA1D25"); f.pedidos[1].resolve({}); await novo; await f.flush()
  assert.ok(f.eventos.includes("salvo")); await f.abrir(false); await f.abrir(true); assert.equal(f.field("Placa").props.erro, undefined)
  f.runtime.unmount()
})

for (const tipo of ["lancamento", "financiamento", "simulador"]) {
  test(`FIN-02 ciclo ${tipo}: 422 e novo submit inválido preservam erro independente`, async () => {
    const f = fixture(tipo); await f.preparar()
    const chave = tipo === "lancamento" ? "valor" : "valor_veiculo"
    const envio = f.enviar(); assert.equal(f.pedidos.length, 1)
    f.pedidos[0].reject(new ApiError({ [chave]: "Erro independente" })); await envio; await f.flush()
    await f.mudar(tipo === "lancamento" ? "Descrição" : tipo === "financiamento" ? "cliente_id" : "Cliente", "")
    await f.enviar(); await f.flush(); assert.ok(f.erros().includes("Erro independente")); assert.equal(f.pedidos.length, 1)
    await f.mudar(tipo === "lancamento" ? "Descrição" : tipo === "financiamento" ? "cliente_id" : "Cliente", tipo === "lancamento" ? "Corrigida" : "1")
    assert.ok(f.erros().includes("Erro independente"))
    await f.mudar(tipo === "lancamento" ? "Valor" : tipo === "financiamento" ? "valor_veiculo" : "Valor do veículo", "200000")
    assert.ok(!f.erros().includes("Erro independente"))
    const novo = f.enviar(); assert.equal(f.pedidos.length, 2)
    f.pedidos[1].resolve({ parcelas: 12, valor_parcela: 100, banco: "QA" }); await novo; await f.flush()
    assert.ok(f.eventos.includes("sucesso"))
    await f.abrir(false); await f.abrir(true); assert.ok(!f.erros().includes("Erro independente")); f.runtime.unmount()
  })
  for (const desfecho of ["resolve", "reject"]) test(`FIN-02 ciclo ${tipo}: ${desfecho} tardio não altera formulário reaberto`, async () => {
    const f = fixture(tipo); await f.preparar(); const envio = f.enviar(); await f.flush()
    await f.abrir(false); await f.abrir(true)
    f.pedidos[0][desfecho](desfecho === "reject" ? new ApiError({ valor_veiculo: "Erro antigo", valor: "Erro antigo" }) : { parcelas: 12, valor_parcela: 100, banco: "QA" })
    await envio; await f.flush(); assert.ok(!f.erros().includes("Erro antigo")); assert.deepEqual(f.eventos, [])
    f.runtime.unmount()
  })
}
