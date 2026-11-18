import test from "node:test"
import assert from "node:assert/strict"
import { arvore, carregar, hooks, texto } from "./helpers/harness.mjs"

const formato = carregar("lib/format.ts")
const opcoes = carregar("lib/opcoes.ts")
const primeira = carregar("lib/primeira-parcela.ts")

const contrato = (dados = {}) => ({
  id: 7, cliente_id: 1, veiculo_id: 2, vendedor: "Vendedor QA", banco_id: 3, banco: "Banco QA", status: "aguardando_primeira_parcela",
  valor_veiculo: 100000, entrada: 20000, valor_financiado: 80000, parcelas: 48, taxa_mensal: 0.0189, valor_parcela: 2000,
  valor_total_financiamento: 96000, inicio: "2030-01-10", desconto_primeira_parcela: 5, primeira_parcela_com_desconto: 1900,
  primeira_parcela_paga_em: null, primeira_parcela_desconto: null, primeira_parcela_valor_pago: null, em_atraso: false, dias_em_atraso: 0,
  veiculo: { id: 2, marca: "Fiat", modelo: "Argo", ano: 2022, cor: "Branco", placa: "ABC1D23" }, cliente: { id: 1, nome: "Cliente QA" }, ...dados,
})

test("status do financiamento têm rótulos claros e nenhum vem do modelo antigo", () => {
  assert.deepEqual(opcoes.ORDEM_STATUS_FINANCIAMENTO, ["em_analise", "aprovado", "aguardando_primeira_parcela", "primeira_parcela_paga", "cancelado"])
  assert.equal(opcoes.ROTULO_STATUS_FINANCIAMENTO.aguardando_primeira_parcela, "Aguardando 1ª parcela")
  assert.equal(opcoes.ROTULO_STATUS_FINANCIAMENTO.primeira_parcela_paga, "1ª parcela paga")
  assert.equal(opcoes.ROTULO_STATUS_FINANCIAMENTO.quitado, undefined)
  assert.equal(opcoes.ROTULO_STATUS_FINANCIAMENTO.ativo, undefined)
})

test("aviso das demais parcelas nomeia quem recebe", () => {
  assert.equal(primeira.AVISO_DEMAIS_PARCELAS.banco, "As demais parcelas são pagas direto ao banco.")
  assert.equal(primeira.AVISO_DEMAIS_PARCELAS.administradora, "As demais parcelas são pagas direto à administradora.")
})

function paginaFinanciamentos({ perfil = "admin", dados = [contrato()], financeiroApi = {} } = {}) {
  const runtime = hooks(), toasts = [], eventos = []
  const modulo = carregar("features/financiamentos/financiamentos-page.tsx", {
    react: runtime.react, "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "@/lib/opcoes": opcoes, "@/lib/primeira-parcela": primeira, "@/lib/format": formato,
    "@/api/financeiro": { financeiroApi: { financiamentos: financeiroApi } },
    "./use-financiamentos": { useFinanciamentos: () => ({ dados, carregando: false, erro: "", recarregar() {} }), atualizarFinanciamentos: () => eventos.push("atualizar"), mensagemErro: e => e.message },
    sonner: { toast: { success: t => toasts.push(t), error: t => toasts.push(t) } },
  })
  let tree = runtime.render(() => modulo.FinanciamentosPage())
  const nos = () => arvore(tree)
  return {
    runtime, toasts, eventos, nos,
    async flush() { tree = await runtime.flush() },
    get texto() { return texto(tree) },
    async abrir() { nos().find(no => no?.type === "tr" && no.props.onClick).props.onClick(); tree = await runtime.flush() },
    botao: rotulo => nos().find(no => no?.type === "Button" && texto(no) === rotulo),
  }
}

test("lista de financiamentos mostra a 1ª parcela e não o progresso de parcelas", async () => {
  const f = paginaFinanciamentos(); await f.flush()
  assert.match(f.texto, /Aguardando 1ª parcela/)
  assert.doesNotMatch(f.texto, /Progresso|Saldo em parcelas|pagas|quitad/i)
  assert.match(f.texto.replace(/\s/g, " "), /1\.900,00/)
  f.runtime.unmount()
})

test("contrato com a 1ª parcela paga não oferece mudança de status", async () => {
  const f = paginaFinanciamentos({ dados: [contrato({ status: "primeira_parcela_paga", primeira_parcela_paga_em: "2030-01-05", primeira_parcela_desconto: 100, primeira_parcela_valor_pago: 1900 })] })
  await f.flush(); await f.abrir()
  assert.equal(f.botao("Cancelar contrato"), undefined)
  assert.equal(f.botao("Aguardar 1ª parcela"), undefined)
  f.runtime.unmount()
})

test("contrato aprovado passa a aguardar a 1ª parcela", async () => {
  const chamadas = []
  const f = paginaFinanciamentos({ dados: [contrato({ status: "aprovado" })], financeiroApi: { atualizarStatus: async (id, status) => { chamadas.push([id, status]); return {} } } })
  await f.flush(); await f.abrir()
  await f.botao("Aguardar 1ª parcela").props.onClick(); await f.flush()
  assert.deepEqual(chamadas, [[7, "aguardando_primeira_parcela"]])
  f.runtime.unmount()
})

test("vendedor não muda status do contrato", async () => {
  const f = paginaFinanciamentos({ perfil: "vendedor", dados: [contrato({ status: "aprovado" })] }); await f.flush(); await f.abrir()
  assert.equal(f.botao("Aguardar 1ª parcela"), undefined)
  assert.equal(f.botao("Cancelar contrato"), undefined)
  f.runtime.unmount()
})
