import test from "node:test"
import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { carregar } from "./helpers/harness.mjs"

const STATUS = ["em_analise", "aprovado", "ativo", "quitado", "cancelado"]

function modulo(patches) {
  const sessao = carregar("api/sessao.ts")
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  return carregar("features/financiamentos/pagamento-parcela.ts", {
    react: {}, "@/api/client": { ApiError }, "@/api/sessao": sessao,
    "@/api/financeiro": { financeiroApi: { financiamentos: {
      registrarParcela: async (id) => { patches.push(id); return { id, status: "ativo", parcelas: 12, parcelas_pagas: 1 } },
      listar: async () => [{ id: 7, status: "ativo", parcelas: 12, parcelas_pagas: 1 }],
    } } },
    "./use-financiamentos": { atualizarFinanciamentos: () => {}, mensagemErro: (e) => e.message },
  })
}

test("só contrato ativo com parcela pendente aceita registrar parcela", () => {
  const { podeRegistrarParcela } = modulo([])
  const contrato = (status, pagas = 0) => ({ status, parcelas: 12, parcelas_pagas: pagas })
  assert.deepEqual(STATUS.map((s) => podeRegistrarParcela(contrato(s))), [false, false, true, false, false])
  assert.equal(podeRegistrarParcela(contrato("ativo", 11)), true)
  assert.equal(podeRegistrarParcela(contrato("ativo", 12)), false)
})

test("só em análise e aprovado aguardam ativação", () => {
  const { aguardaAtivacao } = modulo([])
  assert.deepEqual(STATUS.map((status) => aguardaAtivacao({ status })), [true, true, false, false, false])
})

test("pagarParcela não envia PATCH fora do contrato ativo e envia no ativo", async () => {
  const patches = []
  const { pagarParcela } = modulo(patches)
  for (const status of STATUS.filter((s) => s !== "ativo")) {
    assert.equal(await pagarParcela({ id: 7, status, parcelas: 12, parcelas_pagas: 0 }), null, status)
  }
  assert.equal(patches.length, 0)
  const pago = await pagarParcela({ id: 7, status: "ativo", parcelas: 12, parcelas_pagas: 0 })
  assert.equal(pago.parcelas_pagas, 1)
  assert.deepEqual(patches, [7])
})

test("a tela mostra o botão só pela regra do contrato ativo e avisa em análise e aprovado", () => {
  const fonte = readFileSync(new URL("../src/features/financeiro/financiamentos.tsx", import.meta.url), "utf8")
  assert.match(fonte, /podePagar && podeRegistrarParcela\(f\) && \(\s*<Button/)
  assert.match(fonte, /podePagar && aguardaAtivacao\(f\) && \(\s*<span[^>]*>Ative o contrato para registrar parcelas<\/span>/)
  assert.equal((fonte.match(/Ative o contrato para registrar parcelas/g) ?? []).length, 1)
})
