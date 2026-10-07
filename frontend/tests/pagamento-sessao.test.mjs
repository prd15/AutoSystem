import test from "node:test"
import assert from "node:assert/strict"
import { carregar, diferida } from "./helpers/harness.mjs"

test("PATCH de financiamento antigo preserva trava sem anunciar pagamento nem invalidar sessão nova", async () => {
  const sessao = carregar("api/sessao.ts"), patch = diferida()
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  let eventos = 0, patches = 0, leituras = 0
  const contrato = { id: 9, status: "ativo", parcelas: 12, parcelas_pagas: 0 }
  const modulo = carregar("features/financiamentos/pagamento-parcela.ts", {
    react: {}, "@/api/client": { ApiError }, "@/api/sessao": sessao,
    "@/api/financeiro": { financeiroApi: { financiamentos: { registrarParcela: () => { patches++; return patch.promise }, listar: async () => { leituras++; return [{ ...contrato, parcelas_pagas: 1 }] } } } },
    "./use-financiamentos": { atualizarFinanciamentos: () => eventos++, mensagemErro: e => e.message },
  })
  const pagamento = modulo.pagarParcela(contrato)
  assert.equal(await modulo.pagarParcela(contrato), null); assert.equal(patches, 1)
  eventos = 0; sessao.iniciarTransicaoDeSessao(); patch.resolve({ ...contrato, parcelas_pagas: 1 })
  assert.equal(await pagamento, null)
  assert.equal(eventos, 0); assert.equal(leituras, 0)
  // A nova sessão pode verificar o servidor, sem repetir um PATCH confirmado.
  assert.equal((await modulo.reconciliarPagamento(contrato.id)).parcelas_pagas, 1)
  assert.equal(patches, 1)
})
