import test from "node:test"
import assert from "node:assert/strict"
import { carregar } from "./helpers/harness.mjs"

test("parceirosApi usa as rotas do contrato", async () => {
  const chamadas = []
  const api = {
    get: async (rota, query) => { chamadas.push(["GET", rota, query]); return [] },
    post: async (rota, corpo) => { chamadas.push(["POST", rota, corpo]); return { id: 1 } },
    put: async (rota, corpo) => { chamadas.push(["PUT", rota, corpo]); return { id: 1 } },
  }
  const { parceirosApi } = carregar("api/parceiros.ts", { "./client": { api } })
  const dados = { nome: "Banco QA", tipo: "banco", cnpj: null, ativo: true }
  await parceirosApi.listar({ tipo: "banco", ativo: true })
  await parceirosApi.criar(dados)
  await parceirosApi.atualizar(7, { ...dados, ativo: false })
  assert.deepEqual(chamadas, [
    ["GET", "/parceiros", { tipo: "banco", ativo: true }],
    ["POST", "/parceiros", dados],
    ["PUT", "/parceiros/7", { ...dados, ativo: false }],
  ])
})
