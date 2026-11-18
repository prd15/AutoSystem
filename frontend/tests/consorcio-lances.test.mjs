import test from "node:test"
import assert from "node:assert/strict"
import { carregar, hooks, arvore, texto, diferida } from "./helpers/harness.mjs"

const limites = { lance_fixo_minimo: 20, lance_fixo_maximo: 30, lance_embutido_maximo: 30, desconto_primeira_parcela: 5 }
const grupo = { codigo: "G1", descricao: "QA", limite_carta: 200000, taxa_administracao: 10, fundo_reserva: 2, seguro: 0, lance_fixo_percentual: 25, lance_embutido_maximo: 30, administradora_id: 5, administradora: "Adm QA", administradora_ativa: true }
const cota = { id: 1, numero_cota: 12345, cliente_id: 2, cliente: { id: 2, nome: "QA" }, vendedor: "QA", administradora: "QA", grupo: "G1", valor_carta: 100000, parcelas: 80, data_adesao: "2026-10-13", status: "ativo", tipo_lance: "fixo", valor_lance: 22500, percentual_lance: 22.5, credito_liquido: 100000, veiculo_id: null }
const helpers = carregar("features/consorcios/consorcio-helpers.ts")
const lance = carregar("features/consorcios/lance-consorcio.ts")

function fixture({ registro = cota, perfil = "admin", regras = limites, catalogo = grupo, catalogos } = {}) {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), pedidos = [], eventos = []
  class ApiError extends Error { constructor(status, campos = {}) { super(`HTTP ${status}`); this.status = status; this.campos = campos } }
  const api = { criar: async dados => { pedidos.push(dados); return { ...cota, ...dados } }, atualizar: async (_id, dados) => { pedidos.push(dados); return { ...cota, ...dados } }, grupos: async () => catalogos ?? [catalogo] }
  const modulo = carregar("features/consorcios/consorcio-sheet.tsx", {
    react: runtime.react, "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) }, "@/api/sessao": sessao,
    "@/api": { ApiError, consorciosApi: api, parceirosApi: { listar: async () => [{ id: 5, nome: "Adm QA", tipo: "administradora", ativo: true }, { id: 6, nome: "Adm Dois", tipo: "administradora", ativo: true }] }, configuracoesApi: { obter: async () => ({ consorcio: regras, financeiro: { prazo_primeira_parcela: 30 } }) }, clientesApi: { listar: async () => [cota.cliente] }, funcionariosApi: { listarVendedoresAtivos: async () => [{ id: 3, nome: "QA" }] } },
    "@/lib/format": carregar("lib/format.ts"), "./consorcio-helpers": helpers, "./lance-consorcio": lance,
    "./use-consorcios": { useConsorcios: () => ({ consorcios: registro ? [registro] : [], carregando: false, reconciliar: async () => { eventos.push("reconciliar"); return true } }) },
    sonner: { toast: { success() { eventos.push("sucesso") }, warning() {} } },
  })
  let tree
  runtime.render(() => { const componente = modulo.ConsorcioSheet({ aberto: true, cota: registro, onOpenChange: () => eventos.push("fechar") }); return componente.type(componente.props) })
  const flush = async () => tree = await runtime.flush()
  const field = label => arvore(tree).find(n => n?.type === "Field" && n.props.label === label)
  return { runtime, sessao, pedidos, eventos, api, ApiError, flush, field, get tree() { return tree },
    opcoes: label => arvore(field(label).props.children({ id: label })).filter(n => n?.type === "option").map(n => String(n.props.value)),
    async editar(label, value) { field(label).props.children({ id: label }).props.onChange({ target: { value } }); await flush() },
    enviar() { return arvore(tree).find(n => n?.type === "Button" && /^(Cadastrar consórcio|Salvar alterações)$/.test(texto(n))).props.onClick() },
  }
}

for (const percentual of [20, 22.5, 25, 30]) test(`fixo ${percentual}%: componente envia percentual e prévia em reais, sem valor substituto`, async () => {
  const f = fixture(); await f.flush(); await f.editar("Percentual do lance fixo (%)", String(percentual).replace(".", ",")); await f.enviar()
  assert.equal(f.pedidos[0].percentual_lance, percentual); assert.equal(f.pedidos[0].valor_lance, null)
  assert.ok(f.eventos.includes("sucesso")); f.runtime.unmount()
})

for (const percentual of ["19,99", "30,01", "", "22,555"]) test(`fixo inválido '${percentual}': erro contextual e nenhum PUT`, async () => {
  const f = fixture(); await f.flush(); await f.editar("Percentual do lance fixo (%)", percentual); await f.enviar(); await f.flush()
  assert.equal(f.pedidos.length, 0); assert.match(f.field("Percentual do lance fixo (%)").props.erro, /percentual/); f.runtime.unmount()
})

for (const [tipo, valor, permitido] of [["livre", "10000000", true], ["livre", "10000001", false], ["livre", "0", false], ["embutido", "3000000", true], ["embutido", "3000001", false]]) test(`${tipo}: valor ${valor} centavos, aceito=${permitido}`, async () => {
  const f = fixture(); await f.flush(); await f.editar("Tipo de lance", tipo); await f.editar("Valor do lance", valor); await f.enviar(); await f.flush()
  assert.equal(f.pedidos.length, permitido ? 1 : 0)
  if (!permitido) assert.ok(f.field("Valor do lance").props.erro)
  if (tipo === "embutido") assert.match(texto(f.tree), /crédito líquido|líquido/)
  f.runtime.unmount()
})

test("menor teto entre grupo e Configurações; limites reais distintos dos iniciais", async () => {
  const f = fixture({ regras: { ...limites, lance_fixo_minimo: 23, lance_embutido_maximo: 20 } }); await f.flush()
  await f.enviar(); await f.flush(); assert.equal(f.pedidos.length, 0); assert.match(texto(f.tree), /fora da faixa vigente/)
  assert.equal(f.field("Percentual do lance fixo (%)").props.children({}).props.value, "22,5")
  await f.editar("Tipo de lance", "embutido"); await f.editar("Valor do lance", "2000001"); await f.enviar(); await f.flush(); assert.equal(f.pedidos.length, 0)
  assert.match(texto(f.tree), /Teto efetivo: 20/); f.runtime.unmount()
  assert.ok(lance.validarLance("embutido", 100000, 20000.01, NaN, limites, 20).valor_lance)
})

test("criação usa POST e percentual; vendedor não envia nome de outro vendedor", async () => {
  const g = fixture({ registro: null, perfil: "vendedor" }); await g.flush()
  for (const [campo, valor] of [["Cliente", "2"], ["Grupo", "G1"], ["Valor da carta", "10000000"], ["Parcelas", "80"], ["Tipo de lance", "fixo"], ["Percentual do lance fixo (%)", "22,50"]]) await g.editar(campo, valor)
  await g.enviar(); assert.equal(g.pedidos.length, 1); assert.equal(g.pedidos[0].percentual_lance, 22.5); assert.equal(Object.hasOwn(g.pedidos[0], "vendedor"), false); g.runtime.unmount()
})

test("arredondamento HALF_UP em centavos; percentual não aceita casas excedentes", () => {
  assert.equal(lance.previaPercentual(0.02, 25), 0.01)
  assert.equal(lance.previaPercentual(123456.78, 22.5), 27777.78)
  assert.equal(lance.percentualDoCampo("22,50"), 22.5)
  assert.ok(Number.isNaN(lance.percentualDoCampo("22.555")))
})

for (const status of ["contemplado", "cancelado"]) test(`payload de ${status} preserva 22,50% e não envia crédito derivado`, () => {
  const payload = helpers.entradaDaCota(cota, status)
  assert.equal(payload.percentual_lance, 22.5); assert.equal(payload.status, status); assert.equal(Object.hasOwn(payload, "credito_liquido"), false)
})
test("cota sem percentual registrado nunca cai silenciosamente no padrão do grupo", () => {
  const dados = helpers.entradaDaCota({ ...cota, percentual_lance: null }, "ativo")
  assert.equal(dados.percentual_lance, null)
  assert.equal(dados.valor_lance, 22500)
})

for (const [valor, permitido] of [["800000", true], ["900000", false], ["1000000", true]]) test(`carta histórica 8000 alterada para ${valor} centavos: ${permitido}`, async () => {
  const f = fixture({ registro: { ...cota, valor_carta: 8000, valor_lance: 1800, percentual_lance: 22.5 } }); await f.flush()
  await f.editar("Valor da carta", valor); await f.enviar(); await f.flush()
  assert.equal(f.pedidos.length, permitido ? 1 : 0)
  if (!permitido) assert.match(f.field("Valor da carta").props.erro, /10.000/)
  f.runtime.unmount()
})

for (const [valor, permitido] of [["999999", false], ["1000000", true]]) test(`criação com carta ${valor} centavos: ${permitido}`, async () => {
  const f = fixture({ registro: null, perfil: "vendedor" }); await f.flush()
  for (const [campo, entrada] of [["Cliente", "2"], ["Grupo", "G1"], ["Valor da carta", valor], ["Parcelas", "80"]]) await f.editar(campo, entrada)
  await f.enviar(); await f.flush(); assert.equal(f.pedidos.length, permitido ? 1 : 0); f.runtime.unmount()
})

test("plano histórico registrado aparece sem aplicar taxas atuais do grupo", async () => {
  const f = fixture({ registro: { ...cota, valor_carta: 8000, valor_total_plano: 8880, valor_parcela: 111 } }); await f.flush()
  assert.match(texto(f.tree), /Plano registrado/); assert.match(texto(f.tree), /8.880,00/)
  await f.editar("Status", "cancelado"); assert.match(texto(f.tree), /8.880,00/)
  await f.editar("Valor da carta", "1000000"); assert.match(texto(f.tree), /Prévia estimada do plano/)
  f.runtime.unmount()
})

test("histórico sem percentual mantém lance; alteração financeira exige percentual explícito", async () => {
  const f = fixture({ registro: { ...cota, valor_carta: 8000, valor_lance: 1999.99, percentual_lance: null } }); await f.flush()
  await f.editar("Status", "cancelado"); await f.enviar(); await f.flush()
  assert.equal(f.pedidos[0].valor_lance, 1999.99); assert.equal(f.pedidos[0].percentual_lance, null)
  await f.editar("Valor da carta", "1000000"); await f.enviar(); await f.flush()
  assert.equal(f.pedidos.length, 1); assert.match(f.field("Percentual do lance fixo (%)").props.erro, /explicitamente/)
  await f.editar("Percentual do lance fixo (%)", "25"); await f.enviar()
  assert.equal(f.pedidos[1].percentual_lance, 25); f.runtime.unmount()
})

for (const status of [401, 403, 409, 422]) test(`HTTP ${status}: erro sem sucesso, dados preservados`, async () => {
  const f = fixture(); await f.flush(); f.api.atualizar = async () => { throw new f.ApiError(status, status === 422 ? { percentual_lance: "Faixa alterada" } : {}) }
  await f.enviar(); await f.flush(); assert.equal(f.eventos.includes("sucesso"), false); assert.match(texto(f.tree), new RegExp(`HTTP ${status}`))
  assert.equal(f.field("Percentual do lance fixo (%)").props.children({}).props.value, "22,5"); f.runtime.unmount()
})

for (const invalidar of ["fechar", "sessao"]) test(`duplo envio e resposta tardia após ${invalidar}`, async () => {
  const f = fixture(); await f.flush(); const p = diferida(); let chamadas = 0
  f.api.atualizar = () => { chamadas++; return p.promise }
  const a = f.enviar(), b = f.enviar(); assert.equal(chamadas, 1)
  if (invalidar === "fechar") f.runtime.unmount(); else f.sessao.iniciarTransicaoDeSessao()
  p.resolve(cota); await Promise.all([a, b]); assert.deepEqual(f.eventos, []); f.runtime.unmount()
})

test("resumo de produção usa crédito líquido do servidor e explica embutido", () => {
  const { ResumoCreditoConsorcio } = carregar("features/consorcios/resumo-credito-consorcio.tsx", { "@/lib/format": { moeda: String }, "./consorcio-helpers": helpers })
  const tree = ResumoCreditoConsorcio({ cota: { ...cota, tipo_lance: "embutido", valor_lance: 30000, credito_liquido: 70000 } })
  assert.match(texto(tree), /70000/); assert.match(texto(tree), /Lance embutido/); assert.match(texto(tree), /plano permanecem sobre a carta integral/)
})

const novoCadastro = async g => { for (const [campo, valor] of [["Cliente", "2"], ["Vendedor", "QA"], ["Valor da carta", "10000000"], ["Parcelas", "80"]]) await g.editar(campo, valor) }

test("administradora ativa filtra os grupos e não vai para a API", async () => {
  const catalogos = [grupo, { ...grupo, codigo: "G2", administradora_id: 6, administradora: "Adm Dois" }, { ...grupo, codigo: "G3", administradora_id: null, administradora: null, administradora_ativa: null }, { ...grupo, codigo: "G4", administradora_id: 7, administradora: "Antiga", administradora_ativa: false }]
  const g = fixture({ registro: null, catalogos }); await g.flush()
  assert.deepEqual(g.opcoes("Administradora"), ["", "5", "6"])
  assert.deepEqual(g.opcoes("Grupo"), ["", "G1", "G2"], "grupo sem administradora ativa não aceita cota")
  await g.editar("Grupo", "G1")
  assert.equal(g.field("Administradora").props.children({ id: "x" }).props.value, "5", "o grupo define a administradora")
  await g.editar("Administradora", "6")
  assert.deepEqual(g.opcoes("Grupo"), ["", "G2"])
  assert.equal(g.field("Grupo").props.children({ id: "x" }).props.value, "", "grupo de outra administradora sai da seleção")
  await g.editar("Grupo", "G2"); await novoCadastro(g); await g.enviar()
  assert.equal(g.pedidos.length, 1); assert.equal(g.pedidos[0].grupo, "G2")
  assert.equal(Object.hasOwn(g.pedidos[0], "administradora"), false)
  assert.equal(Object.hasOwn(g.pedidos[0], "administradora_id"), false)
  g.runtime.unmount()
})

test("cota nova mostra a 1ª parcela em estimativa, com o plano já calculado no formulário", async () => {
  const g = fixture({ registro: null }); await g.flush()
  await g.editar("Grupo", "G1"); await novoCadastro(g)
  const resumo = arvore(g.tree).find(n => n?.type === "ResumoPrimeiraParcela")
  assert.deepEqual([resumo.props.primeira, resumo.props.demais, resumo.props.desconto, resumo.props.estimativa, resumo.props.instituicao], [1330, 1400, 5, true, "administradora"])
  g.runtime.unmount()
})

test("cota salva mostra os valores da API, não a estimativa", async () => {
  const registro = { ...cota, status: "aguardando_primeira_parcela", valor_parcela: 123.45, valor_total_plano: 9876, administradora_id: 5, vencimento_primeira_parcela: "2026-10-20", desconto_primeira_parcela: 3, primeira_parcela_com_desconto: 111.11 }
  const g = fixture({ registro }); await g.flush()
  const resumo = arvore(g.tree).find(n => n?.type === "ResumoPrimeiraParcela")
  assert.deepEqual([resumo.props.primeira, resumo.props.demais, resumo.props.desconto, resumo.props.estimativa], [111.11, registro.valor_parcela, 3, false])
  await g.enviar(); assert.equal(Object.hasOwn(g.pedidos[0], "vencimento_primeira_parcela"), false, "vencimento sem mudança não vai no PUT")
  g.runtime.unmount()
})

test("vencimento da 1ª parcela respeita a adesão e o prazo das Configurações", async () => {
  const g = fixture({ registro: null }); await g.flush()
  await g.editar("Grupo", "G1"); await novoCadastro(g)
  const adesao = g.field("Data de adesão").props.children({ id: "x" }).props.value
  const dias = n => { const d = new Date(`${adesao}T12:00:00Z`); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10) }
  await g.editar("Vencimento da 1ª parcela", dias(31)); await g.enviar(); await g.flush()
  assert.equal(g.pedidos.length, 0); assert.match(g.field("Vencimento da 1ª parcela").props.erro, /em até 30 dias/)
  await g.editar("Vencimento da 1ª parcela", dias(30)); await g.enviar()
  assert.equal(g.pedidos[0].vencimento_primeira_parcela, dias(30))
  g.runtime.unmount()
})
