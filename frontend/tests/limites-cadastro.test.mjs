import test from "node:test"
import assert from "node:assert/strict"
import { carregar, hooks, diferida } from "./helpers/harness.mjs"

test("consulta de limites: sem defaults, aborto, reabertura, sessão e retry", async () => {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), pedidos = []
  const modulo = carregar("components/use-limites-cadastro.ts", {
    react: runtime.react, "@/api/sessao": sessao,
    "@/api": { configuracoesApi: { obter(signal) { const p = diferida(); pedidos.push({ ...p, signal }); return p.promise } } },
  })
  let aberto = true, resultado
  runtime.render(() => resultado = modulo.useLimitesCadastro(aberto))
  assert.equal(resultado.dados, null)
  aberto = false; runtime.render(); await runtime.flush()
  assert.equal(pedidos[0].signal.aborted, true)
  pedidos[0].resolve({ comercial: { comissao_maxima: 50 } }); await runtime.flush()
  assert.equal(resultado.dados, null)
  aberto = true; runtime.render(); await runtime.flush()
  pedidos.at(-1).reject(new Error("Sem permissão")); await runtime.flush()
  assert.equal(resultado.erro, "Sem permissão")
  resultado.recarregar(); await runtime.flush()
  pedidos.at(-1).resolve({ comercial: { comissao_maxima: 2.75 } }); await runtime.flush()
  assert.equal(resultado.dados.comercial.comissao_maxima, 2.75)
  runtime.unmount()
  assert.equal(pedidos.at(-1).signal.aborted, true)
})
