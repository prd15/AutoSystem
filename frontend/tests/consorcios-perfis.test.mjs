import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto } from "./helpers/harness.mjs"

const cota = { id: 1, numero_cota: "123", cliente_id: 2, cliente: { id: 2, nome: "Cliente API" }, vendedor: "Funcionário real", administradora: "Administradora", grupo: "G1", status: "ativo", veiculo_id: null, valor_carta: 90000, valor_total_plano: 100000, valor_parcela: 1000, parcelas: 100, taxa_administracao: 10, fundo_reserva: 1, seguro: 0, tipo_lance: "fixo", valor_lance: 20250, percentual_lance: 22.5, credito_liquido: 90000, data_adesao: "2026-10-01" }

for (const perfil of ["admin", "gerente", "vendedor"]) test(`Consórcios ${perfil}: editar, status e cancelar permitidos; exclusão somente Admin/Gerente`, async () => {
  const runtime = hooks(), pedidos = []
  const helpers = carregar("features/consorcios/consorcio-helpers.ts")
  const modulo = carregar("features/consorcios/consorcios-page.tsx", {
    react: runtime.react,
    "@/api": { ApiError: Error, consorciosApi: { grupos: async () => [], atualizar: async (id, corpo) => { pedidos.push([id, corpo]); return { ...cota, ...corpo } } }, veiculosApi: {} },
    "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "./use-consorcios": { useConsorcios: () => ({ consorcios: [cota], carregando: false, carregado: true, reconciliar: async () => true }) },
    "./consorcio-helpers": helpers, "./consorcio-sheet": { ConsorcioSheet: "ConsorcioSheet" },
    "./resumo-credito-consorcio": { ResumoCreditoConsorcio: "ResumoCreditoConsorcio" },
    "@/api/sessao": carregar("api/sessao.ts"),
    "@/lib/format": { moeda: String, dataBR: String }, sonner: { toast: { success() {}, warning() {}, error() {} } },
  })
  runtime.render(() => modulo.ConsorciosPage())
  const botao = (tree, rotulo) => arvore(tree).find(no => no.type === "Button" && texto(no) === rotulo)
  const abrir = async () => { botao(await runtime.flush(), "Ver detalhes").props.onClick(); return runtime.flush() }
  let tree = await abrir()
  for (const rotulo of ["Editar", "Mudar status", "Cancelar cota"]) assert.ok(botao(tree, rotulo), rotulo)
  assert.equal(Boolean(botao(tree, "Excluir permanentemente")), perfil !== "vendedor")
  botao(tree, "Editar").props.onClick()
  assert.equal(arvore(await runtime.flush()).find(no => no.type === "ConsorcioSheet").props.cota.id, cota.id)
  for (const [rotulo, status] of [["Mudar status", "ativo"], ["Cancelar cota", "cancelado"]]) {
    tree = await abrir(); assert.equal(Boolean(botao(tree, rotulo).props.disabled), false)
    botao(tree, rotulo).props.onClick()
    tree = await runtime.flush()
    await botao(tree, rotulo === "Mudar status" ? "Salvar status" : "Confirmar cancelamento").props.onClick()
    assert.equal(pedidos.at(-1)[0], cota.id)
    assert.equal(pedidos.at(-1)[1].status, status)
    assert.equal(pedidos.at(-1)[1].percentual_lance, 22.5)
  }
  runtime.unmount()
})
