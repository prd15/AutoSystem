import test from "node:test"
import assert from "node:assert/strict"
import { arvore, carregar, diferida, hooks, texto } from "./helpers/harness.mjs"

const formato = carregar("lib/format.ts")
const opcoes = carregar("lib/opcoes.ts")
const primeira = carregar("lib/primeira-parcela.ts")
const confirmacaoReal = carregar("features/financiamentos/confirmacao-financiamento.ts", {
  "@/api/financeiro": { financeiroApi: { financiamentos: {} } },
  "@/lib/confirmacao-primeira-parcela": { criarConfirmacaoPrimeiraParcela: () => ({}) },
  "./use-financiamentos": { atualizarFinanciamentos() {} },
})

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

function paginaFinanciamentos({ perfil = "admin", dados = [contrato()], financeiroApi = {}, lista = { carregando: false } } = {}) {
  const runtime = hooks(), toasts = [], eventos = []
  const modulo = carregar("features/financiamentos/financiamentos-page.tsx", {
    react: runtime.react, "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "@/lib/opcoes": opcoes, "@/lib/primeira-parcela": primeira, "@/lib/format": formato, "@/lib/utils": { cn: (...p) => p.filter(Boolean).join(" ") },
    "./confirmacao-financiamento": { confirmacaoFinanciamento: "confirmacao", alvoFinanciamento: f => ({ titulo: `#${f.id}` }), avisoLiberacaoFinanciamento: confirmacaoReal.avisoLiberacaoFinanciamento },
    "@/api/financeiro": { financeiroApi: { financiamentos: financeiroApi } },
    "./use-financiamentos": { useFinanciamentos: () => ({ dados, carregando: lista.carregando, erro: "", recarregar() {} }), atualizarFinanciamentos: () => eventos.push("atualizar"), mensagemErro: e => e.message },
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

test("1ª parcela em atraso tem destaque e filtro", async () => {
  const f = paginaFinanciamentos({ dados: [contrato(), contrato({ id: 8, em_atraso: true, dias_em_atraso: 1 }), contrato({ id: 9, em_atraso: true, dias_em_atraso: 5 })] }); await f.flush()
  assert.match(f.texto, /1ª parcela em atraso há 1 dia/)
  assert.match(f.texto, /1ª parcela em atraso há 5 dias/)
  assert.equal(f.nos().filter(no => no?.type === "tr" && no.props.onClick).length, 3)
  const filtro = () => f.botao("1ª parcela em atraso ( 2 )") ?? f.nos().find(no => no?.type === "Button" && texto(no).startsWith("1ª parcela em atraso"))
  assert.equal(filtro().props["aria-pressed"], false)
  filtro().props.onClick(); await f.flush()
  assert.equal(filtro().props["aria-pressed"], true)
  assert.equal(f.nos().filter(no => no?.type === "tr" && no.props.onClick).length, 2)
  f.runtime.unmount()
})

class ApiError extends Error { constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos } }
const STATUS = ["em_analise", "aprovado", "aguardando_primeira_parcela", "primeira_parcela_paga", "cancelado"]

function confirmacao({ enviar, listar, react = { useSyncExternalStore: (_a, instantaneo) => instantaneo() } } = {}) {
  const sessao = carregar("api/sessao.ts"), eventos = [], posts = []
  const modulo = carregar("lib/confirmacao-primeira-parcela.ts", { react, "@/api/client": { ApiError }, "@/api/sessao": sessao })
  const instancia = modulo.criarConfirmacaoPrimeiraParcela({
    enviar: (id, data) => { posts.push([id, data]); return enviar ? enviar(id, data) : Promise.resolve({ id, status: "primeira_parcela_paga", primeira_parcela_desconto: 100 }) },
    listar: listar ?? (async () => [{ id: 7, status: "primeira_parcela_paga" }]),
    atualizar: () => eventos.push("atualizar"),
  })
  return { ...modulo, instancia, sessao, eventos, posts }
}
const aguardando = { id: 7, status: "aguardando_primeira_parcela" }

test("só quem aguarda a 1ª parcela pode ser confirmado", () => {
  const { podeConfirmarPrimeiraParcela } = confirmacao()
  assert.deepEqual(STATUS.map(status => podeConfirmarPrimeiraParcela({ status })), [false, false, true, false, false])
  for (const status of ["ativo", "contemplado", "encerrado"]) assert.equal(podeConfirmarPrimeiraParcela({ status }), false, status)
})

test("não envia POST fora de aguardando e envia a data em aguardando", async () => {
  const c = confirmacao()
  for (const status of STATUS.filter(s => s !== "aguardando_primeira_parcela")) assert.equal(await c.instancia.confirmar({ id: 7, status }, "2030-01-01"), null, status)
  assert.equal(c.posts.length, 0)
  assert.equal((await c.instancia.confirmar(aguardando, "2030-01-01")).status, "primeira_parcela_paga")
  assert.deepEqual(c.posts, [[7, "2030-01-01"]])
  assert.deepEqual(c.eventos, ["atualizar"])
})

test("duplo clique e lista antiga não enviam outra confirmação", async () => {
  const post = diferida(), c = confirmacao({ enviar: () => post.promise })
  const primeira = c.instancia.confirmar(aguardando, "2030-01-01")
  assert.equal(await c.instancia.confirmar(aguardando, "2030-01-01"), null)
  assert.equal(c.posts.length, 1)
  post.resolve({ id: 7, status: "primeira_parcela_paga" }); await primeira
  // A lista ainda não recarregou: o registro continua "aguardando" na tela, mas já foi confirmado.
  assert.equal(await c.instancia.confirmar(aguardando, "2030-01-01"), null)
  assert.equal(c.posts.length, 1)
})

test("confirmação antiga mantém a trava sem anunciar resultado nem consultar na sessão nova", async () => {
  const post = diferida(); let leituras = 0
  const c = confirmacao({ enviar: () => post.promise, listar: async () => { leituras++; return [{ id: 7, status: "primeira_parcela_paga", primeira_parcela_desconto: 100 }] } })
  const envio = c.instancia.confirmar(aguardando, "2030-01-01")
  assert.equal(await c.instancia.confirmar(aguardando, "2030-01-01"), null); assert.equal(c.posts.length, 1)
  c.eventos.length = 0
  c.sessao.iniciarTransicaoDeSessao(); post.resolve({ id: 7, status: "primeira_parcela_paga" })
  assert.equal(await envio, null)
  assert.deepEqual(c.eventos, []); assert.equal(leituras, 0)
  // A sessão nova verifica no servidor, sem repetir um POST que já valeu.
  assert.equal((await c.instancia.verificar(7)).situacao, "confirmada")
  assert.equal(c.posts.length, 1)
})

test("recusa da API (422) libera para corrigir a data; 409 atualiza a lista", async () => {
  let resposta = new ApiError(422, "Data inválida", { data_pagamento: "A data do pagamento não pode ser futura." })
  const c = confirmacao({ enviar: async () => { throw resposta } })
  await assert.rejects(c.instancia.confirmar(aguardando, "2030-01-01"), /Data inválida/)
  assert.equal(c.eventos.length, 0)
  resposta = new ApiError(409, "A 1ª parcela deste contrato já foi confirmada")
  await assert.rejects(c.instancia.confirmar(aguardando, "2030-01-02"), /já foi confirmada/)
  assert.equal(c.posts.length, 2, "a recusa não deixa trava")
  assert.deepEqual(c.eventos, ["atualizar"])
})

test("resposta perdida: consulta acha a confirmação e não reenvia", async () => {
  const c = confirmacao({ enviar: async () => { throw new TypeError("Falha de rede") } })
  assert.equal((await c.instancia.confirmar(aguardando, "2030-01-01")).status, "primeira_parcela_paga")
  assert.equal(c.posts.length, 1)
  assert.equal(await c.instancia.confirmar(aguardando, "2030-01-01"), null)
  assert.equal(c.posts.length, 1)
})

test("erro 500 sem registro no servidor libera nova tentativa; consulta com falha mantém a trava", async () => {
  let situacao = "aguardando_primeira_parcela", consultaFalha = false
  const c = confirmacao({
    enviar: async () => { throw new ApiError(500, "Erro no servidor") },
    listar: async () => { if (consultaFalha) throw new Error("Sem conexão"); return [{ id: 7, status: situacao }] },
  })
  await assert.rejects(c.instancia.confirmar(aguardando, "2030-01-01"), /Erro no servidor/)
  await assert.rejects(c.instancia.confirmar(aguardando, "2030-01-01"), /Erro no servidor/)
  assert.equal(c.posts.length, 2, "ainda aguardando: pode tentar de novo")
  consultaFalha = true
  await assert.rejects(c.instancia.confirmar(aguardando, "2030-01-01"), /Erro no servidor/)
  assert.equal(c.posts.length, 3)
  assert.equal(await c.instancia.confirmar(aguardando, "2030-01-01"), null, "sem saber o resultado, não reenvia")
  assert.equal(c.posts.length, 3)
  await assert.rejects(c.instancia.verificar(7), /Sem conexão/)
  consultaFalha = false; situacao = "primeira_parcela_paga"
  assert.equal((await c.instancia.verificar(7)).situacao, "confirmada")
})

function acao({ perfil = "admin", item = contrato(), confirmar, alvoExtra = {}, focoAoFechar } = {}) {
  const runtime = hooks(), toasts = [], focos = []
  const c = confirmacao({ react: runtime.react, enviar: confirmar })
  const modulo = carregar("components/acao-primeira-parcela.tsx", {
    react: runtime.react, "@/api": { ApiError }, "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "@/lib/confirmacao-primeira-parcela": { podeConfirmarPrimeiraParcela: c.podeConfirmarPrimeiraParcela, useEstadosConfirmacao: c.useEstadosConfirmacao }, "@/lib/format": formato, "@/lib/primeira-parcela": primeira,
    sonner: { toast: { success: (t, o) => toasts.push(["ok", t, o?.description]), error: (t, o) => toasts.push(["erro", t, o?.description]) } },
  }, { document: { getElementById: id => ({ focus: () => focos.push(id) }) } })
  const alvo = { titulo: "Contrato #7", vencimento: "2999-01-10", parcela: 2000, comDesconto: 1900, desconto: 5, ...alvoExtra }
  let raiz, dialogo = null
  runtime.render(() => {
    raiz = modulo.AcaoPrimeiraParcela({ item, confirmacao: c.instancia, alvo, avisoLiberacao: "Libere o contrato para confirmar a 1ª parcela.", focoAoFechar })
    const elemento = arvore(raiz).find(no => typeof no?.type === "function")
    dialogo = elemento ? elemento.type(elemento.props) : null
    return raiz
  })
  const expandir = no => arvore(no).flatMap(n => n?.type === "Field" ? [n, ...expandir(n.props.children({ id: n.props.id }))] : [n])
  return { runtime, toasts, focos, c, get raiz() { return raiz }, get dialogo() { return dialogo }, campo: () => expandir(dialogo).find(n => n?.type === "Field"), entrada: () => expandir(dialogo).find(n => n?.type === "Input"), enviar: () => arvore(dialogo).find(n => n?.type === "form").props.onSubmit({ preventDefault() {} }) }
}
const botaoConfirmar = raiz => arvore(raiz).find(no => no?.type === "Button" && texto(no).includes("Confirmar 1ª parcela"))

for (const perfil of ["admin", "gerente"]) test(`${perfil} confirma e vê se o desconto foi aplicado`, async () => {
  const f = acao({ perfil }); await f.runtime.flush()
  botaoConfirmar(f.raiz).props.onClick(); await f.runtime.flush()
  assert.match(texto(f.dialogo), /Com desconto de 5%/)
  assert.equal(f.entrada().props.max, formato.hojeISO())
  await f.enviar(); await f.runtime.flush()
  assert.deepEqual(f.c.posts, [[7, formato.hojeISO()]])
  assert.deepEqual(f.toasts.at(-1), ["ok", "1ª parcela confirmada", "Desconto de R$ 100,00 aplicado. O subsídio foi lançado no caixa.".replace("R$ ", "R$ ")])
  f.runtime.unmount()
})

test("vendedor não vê a ação de confirmar", async () => {
  const f = acao({ perfil: "vendedor" }); await f.runtime.flush()
  assert.equal(f.raiz, null)
  f.runtime.unmount()
})

test("só em análise e aprovado recebem o aviso de liberar o contrato", () => {
  assert.deepEqual(STATUS.map(status => Boolean(confirmacaoReal.avisoLiberacaoFinanciamento({ status }))), [true, true, false, false, false])
  assert.equal(confirmacaoReal.avisoLiberacaoFinanciamento({ status: "aprovado" }), "Libere o contrato para confirmar a 1ª parcela.")
})

test("botão só em aguardando; fora dele a ação mostra o aviso recebido", async () => {
  for (const status of STATUS) {
    const f = acao({ item: contrato({ status }) }); await f.runtime.flush()
    const aguardando = status === "aguardando_primeira_parcela"
    assert.equal(Boolean(botaoConfirmar(f.raiz)), aguardando, status)
    assert.equal(/Libere o contrato/.test(texto(f.raiz)), !aguardando, status)
    f.runtime.unmount()
  }
})

for (const [status, avisa] of [["em_analise", true], ["aprovado", true], ["aguardando_primeira_parcela", false], ["primeira_parcela_paga", false], ["cancelado", false]]) test(`detalhe do contrato ${status} ${avisa ? "avisa" : "não avisa"} que falta liberar`, async () => {
  const f = paginaFinanciamentos({ dados: [contrato({ status })] }); await f.flush(); await f.abrir()
  const acaoTela = f.nos().find(no => no?.type === "AcaoPrimeiraParcela")
  assert.equal(acaoTela.props.item.status, status)
  assert.equal(Boolean(acaoTela.props.avisoLiberacao), avisa)
  f.runtime.unmount()
})

test("data futura é barrada no campo e erro da API volta para o campo", async () => {
  const mensagem = "A data do pagamento não pode ser anterior ao cadastro do contrato."
  const f = acao({ confirmar: async () => { throw new ApiError(422, "Confira os dados", { data_pagamento: mensagem }) } }); await f.runtime.flush()
  botaoConfirmar(f.raiz).props.onClick(); await f.runtime.flush()
  f.entrada().props.onChange({ target: { value: "2999-12-31" } }); await f.runtime.flush()
  assert.match(texto(f.dialogo), /Sem desconto: pagamento depois do vencimento/)
  await f.enviar(); await f.runtime.flush()
  assert.equal(f.c.posts.length, 0)
  assert.equal(f.campo().props.erro, "A data do pagamento não pode ser futura.")
  f.entrada().props.onChange({ target: { value: formato.hojeISO() } }); await f.runtime.flush()
  await f.enviar(); await f.runtime.flush()
  assert.equal(f.campo().props.erro, mensagem)
  assert.deepEqual(f.toasts.at(-1), ["erro", "Não foi possível confirmar a 1ª parcela", "Confira os dados"])
  assert.equal(f.focos.at(-1), "confirmar-data-pagamento")
  f.runtime.unmount()
})

test("data anterior à adesão da cota é barrada antes do POST", async () => {
  const f = acao({ alvoExtra: { dataMinima: "2026-01-10" } }); await f.runtime.flush()
  botaoConfirmar(f.raiz).props.onClick(); await f.runtime.flush()
  assert.equal(f.entrada().props.min, "2026-01-10")
  f.entrada().props.onChange({ target: { value: "2026-01-09" } }); await f.runtime.flush()
  await f.enviar(); await f.runtime.flush()
  assert.equal(f.c.posts.length, 0)
  assert.equal(f.campo().props.erro, "A data do pagamento não pode ser anterior a 10/01/2026.")
  f.runtime.unmount()
})

test("recarga da lista mantém o detalhe aberto e a primeira carga ainda avisa", async () => {
  const lista = { carregando: false }
  const f = paginaFinanciamentos({ lista }); await f.flush(); await f.abrir()
  const painel = () => f.nos().find(no => no?.type === "div" && no.props?.role === "dialog")
  assert.equal(painel().props.tabIndex, -1)
  lista.carregando = true; f.runtime.render(); await f.flush()
  assert.ok(painel(), "o painel continua montado durante a recarga")
  assert.doesNotMatch(f.texto, /Carregando financiamentos/)
  f.runtime.unmount()
  const vazia = paginaFinanciamentos({ dados: [], lista: { carregando: true } }); await vazia.flush()
  assert.match(vazia.texto, /Carregando financiamentos/)
  vazia.runtime.unmount()
})

test("detalhe do contrato recebe o foco quando o diálogo de confirmação fecha", async () => {
  const f = paginaFinanciamentos(); await f.flush(); await f.abrir()
  const painel = f.nos().find(no => no?.type === "div" && no.props?.role === "dialog")
  assert.equal(f.nos().find(no => no?.type === "AcaoPrimeiraParcela").props.focoAoFechar, painel.props.ref)
  f.runtime.unmount()
})

test("fechar a confirmação leva o foco ao destino informado, sem devolver ao botão", async () => {
  let focos = 0, impedido = 0
  const f = acao({ focoAoFechar: { current: { focus: () => focos++ } } }); await f.runtime.flush()
  botaoConfirmar(f.raiz).props.onClick(); await f.runtime.flush()
  arvore(f.dialogo).find(no => no?.type === "DialogContent").props.onCloseAutoFocus({ preventDefault: () => impedido++ })
  assert.deepEqual([focos, impedido], [1, 1])
  f.runtime.unmount()
  const semDestino = acao(); await semDestino.runtime.flush()
  botaoConfirmar(semDestino.raiz).props.onClick(); await semDestino.runtime.flush()
  assert.equal(arvore(semDestino.dialogo).find(no => no?.type === "DialogContent").props.onCloseAutoFocus, undefined)
  semDestino.runtime.unmount()
})

function resumo(props) {
  const modulo = carregar("components/resumo-primeira-parcela.tsx", { "@/lib/format": formato, "@/lib/primeira-parcela": primeira, "@/lib/utils": { cn: (...p) => p.filter(Boolean).join(" ") } })
  return texto(modulo.ResumoPrimeiraParcela({ primeira: 1900, demais: 2000, desconto: 5, instituicao: "banco", vencimento: "2030-01-10", ...props })).replace(/\s/g, " ")
}

test("1ª parcela vencida mostra o valor cheio e que o prazo do desconto acabou", () => {
  const vencida = resumo({ vencida: true })
  assert.match(vencida, /1ª parcela sem desconto/); assert.match(vencida, /prazo do desconto encerrado em 10\/01\/2030/)
  assert.doesNotMatch(vencida, /1\.900,00|com 5% de desconto|se paga até o vencimento/)
  assert.match(vencida, /2\.000,00/); assert.match(vencida, /pagas direto ao banco/)
  const noPrazo = resumo({})
  assert.match(noPrazo, /com 5% de desconto/); assert.match(noPrazo, /1\.900,00/); assert.doesNotMatch(noPrazo, /prazo do desconto encerrado/)
  assert.doesNotMatch(resumo({ vencida: true, desconto: 0, primeira: 2000 }), /sem desconto|encerrado/)
})

test("valor em aberto da 1ª parcela perde o desconto só com atraso", () => {
  const item = { valor_parcela: 2000, primeira_parcela_com_desconto: 1900 }
  assert.equal(primeira.valorPrimeiraParcela({ ...item, em_atraso: false }), 1900)
  assert.equal(primeira.valorPrimeiraParcela({ ...item, em_atraso: true }), 2000)
})

test("contrato vencido aparece sem desconto na lista e no detalhe", async () => {
  const f = paginaFinanciamentos({ dados: [contrato({ em_atraso: true, dias_em_atraso: 3 })] }); await f.flush()
  const celula = f.nos().find(no => no?.type === "td" && /prazo encerrado/.test(texto(no)))
  assert.match(texto(celula).replace(/\s/g, " "), /2\.000,00/); assert.doesNotMatch(texto(celula), /1\.900,00|com desconto até/)
  await f.abrir()
  assert.equal(f.nos().find(no => no?.type === "ResumoPrimeiraParcela").props.vencida, true)
  f.runtime.unmount()
})
