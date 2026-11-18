import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto } from "./helpers/harness.mjs"

const cota = { id: 1, numero_cota: "123", cliente_id: 2, cliente: { id: 2, nome: "Cliente API" }, vendedor: "Funcionário real", administradora: "Administradora", grupo: "G1", status: "aguardando_primeira_parcela", vencimento_primeira_parcela: "2026-10-10", desconto_primeira_parcela: 5, primeira_parcela_com_desconto: 950, primeira_parcela_paga_em: null, primeira_parcela_desconto: null, primeira_parcela_valor_pago: null, em_atraso: false, dias_em_atraso: 0, veiculo_id: null, valor_carta: 90000, valor_total_plano: 100000, valor_parcela: 1000, parcelas: 100, taxa_administracao: 10, fundo_reserva: 1, seguro: 0, tipo_lance: "fixo", valor_lance: 20250, percentual_lance: 22.5, credito_liquido: 90000, data_adesao: "2026-10-01" }

function pagina(perfil, registro, lista = [registro]) {
  const runtime = hooks(), pedidos = []
  const helpers = carregar("features/consorcios/consorcio-helpers.ts")
  const modulo = carregar("features/consorcios/consorcios-page.tsx", {
    react: runtime.react,
    "@/api": { ApiError: Error, consorciosApi: { grupos: async () => [], atualizar: async (id, corpo) => { pedidos.push([id, corpo]); return { ...cota, ...corpo } } }, veiculosApi: {} },
    "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "./use-consorcios": { useConsorcios: () => ({ consorcios: lista, carregando: false, carregado: true, reconciliar: async () => true }) },
    "./consorcio-helpers": helpers, "./consorcio-sheet": { ConsorcioSheet: "ConsorcioSheet" },
    "./resumo-credito-consorcio": { ResumoCreditoConsorcio: "ResumoCreditoConsorcio" },
    "./confirmacao-consorcio": { confirmacaoConsorcio: "instancia", alvoConsorcio: item => ({ cota: item.id }), avisoLiberacaoConsorcio: item => item.status === "em_analise" ? "aviso" : undefined },
    "@/lib/primeira-parcela": carregar("lib/primeira-parcela.ts"), "@/lib/utils": { cn: (...classes) => classes.filter(Boolean).join(" ") },
    "@/api/sessao": carregar("api/sessao.ts"),
    "@/lib/format": { moeda: String, dataBR: String }, sonner: { toast: { success() {}, warning() {}, error() {} } },
  })
  runtime.render(() => modulo.ConsorciosPage())
  const botao = (tree, rotulo) => arvore(tree).find(no => no.type === "Button" && texto(no) === rotulo)
  const abrir = async () => { botao(await runtime.flush(), "Ver detalhes").props.onClick(); return runtime.flush() }
  return { runtime, pedidos, botao, abrir }
}

for (const perfil of ["admin", "gerente", "vendedor"]) test(`Consórcios ${perfil}: editar, status e cancelar permitidos; exclusão somente Admin/Gerente`, async () => {
  const { runtime, pedidos, botao, abrir } = pagina(perfil, cota)
  let tree = await abrir()
  for (const rotulo of ["Editar", "Mudar status", "Cancelar cota"]) assert.ok(botao(tree, rotulo), rotulo)
  assert.equal(Boolean(botao(tree, "Excluir permanentemente")), perfil !== "vendedor")
  botao(tree, "Editar").props.onClick()
  assert.equal(arvore(await runtime.flush()).find(no => no.type === "ConsorcioSheet").props.cota.id, cota.id)
  for (const [rotulo, status] of [["Mudar status", "aguardando_primeira_parcela"], ["Cancelar cota", "cancelado"]]) {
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

for (const perfil of ["admin", "gerente", "vendedor"]) test(`Cota com a 1ª parcela paga (${perfil}): só pode ser contemplada, sem cancelar nem excluir`, async () => {
  const { runtime, botao, abrir } = pagina(perfil, { ...cota, status: "ativo", primeira_parcela_paga_em: "2026-10-05", primeira_parcela_desconto: 50, primeira_parcela_valor_pago: 950 })
  let tree = await abrir()
  assert.ok(botao(tree, "Mudar status"))
  assert.equal(botao(tree, "Cancelar cota"), undefined)
  assert.equal(botao(tree, "Excluir permanentemente"), undefined)
  botao(tree, "Mudar status").props.onClick(); tree = await runtime.flush()
  const select = arvore(tree).find(no => no.props?.id === "status-cota")
  assert.equal(select.props.value, "contemplado")
  assert.deepEqual(arvore(select).filter(no => no.type === "option").map(no => no.props.value), ["ativo", "contemplado"])
  runtime.unmount()
})

test("detalhe da cota entrega a ação de confirmar a 1ª parcela", async () => {
  const { runtime, abrir } = pagina("gerente", cota)
  const acao = arvore(await abrir()).find(no => no.type === "AcaoPrimeiraParcela")
  assert.equal(acao.props.item.id, cota.id); assert.equal(acao.props.confirmacao, "instancia"); assert.deepEqual(acao.props.alvo, { cota: cota.id })
  runtime.unmount()
})

test("1ª parcela em atraso da cota tem destaque e filtro", async () => {
  const atrasada = { ...cota, id: 2, em_atraso: true, dias_em_atraso: 3 }
  const { runtime, botao } = pagina("admin", cota, [cota, atrasada])
  let tree = await runtime.flush()
  const linhas = () => arvore(tree).filter(no => no.type === "tr" && no.props.onClick)
  assert.equal(linhas().length, 2); assert.match(texto(tree), /1ª parcela em atraso há 3 dias/); assert.match(texto(tree), /1 em atraso/)
  assert.match(linhas()[1].props.className, /bg-destructive/); assert.doesNotMatch(linhas()[0].props.className, /bg-destructive/)
  const filtro = () => arvore(tree).find(no => no.type === "Button" && texto(no).startsWith("1ª parcela em atraso"))
  assert.equal(filtro().props["aria-pressed"], false)
  filtro().props.onClick(); tree = await runtime.flush()
  assert.equal(filtro().props["aria-pressed"], true); assert.equal(linhas().length, 1)
  assert.equal(botao(tree, "Ver detalhes") !== undefined, true)
  runtime.unmount()
})

test("cota vencida aparece sem desconto na lista e no detalhe", async () => {
  const vencida = { ...cota, valor_parcela: 1000, em_atraso: true, dias_em_atraso: 2 }
  const { runtime, abrir } = pagina("admin", vencida)
  let tree = await runtime.flush()
  const linha = texto(arvore(tree).find(no => no.type === "tr" && no.props.onClick))
  assert.match(linha, /venceu em 2026-10-10, sem desconto/); assert.doesNotMatch(linha, /vence em/); assert.doesNotMatch(linha, /950/)
  tree = await abrir()
  assert.equal(arvore(tree).find(no => no.type === "ResumoPrimeiraParcela").props.vencida, true)
  runtime.unmount()
})
