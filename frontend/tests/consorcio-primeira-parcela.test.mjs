import test from "node:test"
import assert from "node:assert/strict"
import { carregar } from "./helpers/harness.mjs"

class ApiError extends Error { constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos } }

const cota = { id: 4, numero_cota: 321, administradora: "Adm QA", cliente: { nome: "Cliente QA" }, status: "aguardando_primeira_parcela", vencimento_primeira_parcela: "2026-11-10", valor_parcela: 1000, primeira_parcela_com_desconto: 950, desconto_primeira_parcela: 5, data_adesao: "2026-10-10", primeira_parcela_desconto: null }

function fixture({ enviar, lista = [{ ...cota, status: "ativo" }] } = {}) {
  const sessao = carregar("api/sessao.ts"), posts = [], eventos = []
  const biblioteca = carregar("lib/confirmacao-primeira-parcela.ts", { react: { useSyncExternalStore: (_a, b) => b() }, "@/api/client": { ApiError }, "@/api/sessao": sessao })
  const modulo = carregar("features/consorcios/confirmacao-consorcio.ts", {
    "@/api/consorcios": { consorciosApi: {
      confirmarPrimeiraParcela: async (id, data) => { posts.push([id, data]); return enviar ? enviar() : { ...cota, status: "ativo", primeira_parcela_desconto: 50 } },
      listar: async () => { eventos.push("listar"); return lista },
    } },
    "@/lib/confirmacao-primeira-parcela": biblioteca,
    "./use-consorcios": { atualizarConsorcios: () => eventos.push("atualizar") },
  })
  return { ...modulo, posts, eventos, sessao }
}

test("consorciosApi confirma a 1ª parcela na rota do contrato", async () => {
  const chamadas = []
  const { consorciosApi } = carregar("api/consorcios.ts", { "./client": { api: { post: async (rota, corpo) => { chamadas.push([rota, corpo]); return {} } } } })
  await consorciosApi.confirmarPrimeiraParcela(4, "2026-11-01")
  assert.deepEqual(chamadas, [["/consorcios/4/primeira-parcela", { data_pagamento: "2026-11-01" }]])
})

test("alvo da cota usa vencimento, valores gravados e a adesão como data mínima", () => {
  const { alvoConsorcio } = fixture()
  assert.deepEqual({ ...alvoConsorcio(cota) }, { titulo: "Cota #321 · Adm QA · Cliente QA", vencimento: "2026-11-10", parcela: 1000, comDesconto: 950, desconto: 5, dataMinima: "2026-10-10" })
})

test("só cota em análise recebe o aviso de que falta aguardar a 1ª parcela", () => {
  const { avisoLiberacaoConsorcio } = fixture()
  assert.match(avisoLiberacaoConsorcio({ status: "em_analise" }), /Aguardando 1ª parcela/)
  for (const status of ["aguardando_primeira_parcela", "ativo", "contemplado", "cancelado", "encerrado"]) assert.equal(avisoLiberacaoConsorcio({ status }), undefined, status)
})

test("duplo clique envia uma confirmação e atualiza a lista de cotas", async () => {
  const { confirmacaoConsorcio, posts, eventos } = fixture()
  const [primeira, segunda] = await Promise.all([confirmacaoConsorcio.confirmar(cota, "2026-11-01"), confirmacaoConsorcio.confirmar(cota, "2026-11-01")])
  assert.equal(primeira.status, "ativo"); assert.equal(segunda, null)
  assert.deepEqual(posts, [[4, "2026-11-01"]]); assert.ok(eventos.includes("atualizar"))
})

test("resposta perdida consulta as cotas e não repete o POST", async () => {
  const { confirmacaoConsorcio, posts, eventos } = fixture({ enviar: () => { throw new TypeError("rede") } })
  const resultado = await confirmacaoConsorcio.confirmar(cota, "2026-11-01")
  assert.equal(resultado.status, "ativo"); assert.equal(posts.length, 1); assert.ok(eventos.includes("listar"))
})

test("cota de outra sessão mantém a trava sem consultar nem anunciar", async () => {
  let liberar
  const { confirmacaoConsorcio, eventos, sessao } = fixture({ enviar: () => new Promise(resolve => { liberar = resolve }) })
  const pendente = confirmacaoConsorcio.confirmar(cota, "2026-11-01")
  await Promise.resolve(); sessao.iniciarTransicaoDeSessao(); liberar({ ...cota, status: "ativo" })
  assert.equal(await pendente, null); assert.deepEqual(eventos, [])
  assert.equal(confirmacaoConsorcio.instantaneo().get(4).fase, "incerto")
})
