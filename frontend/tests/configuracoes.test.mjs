import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida, janela } from "./helpers/harness.mjs"

const dados = {
  concessionaria: { nome: "Loja do servidor", cnpj: null, telefone: "31999999999", email: null, cidade: "Belo Horizonte", uf: "MG" },
  comercial: { comissao_padrao: 2.75, limite_desconto: 4.5, comissao_maxima: 10, venda_dias_retroativos: 30, venda_acrescimo_maximo: 15, prazo_reserva_dias: 7 },
  financeiro: { dia_pagamento_comissao: 21, prazo_primeira_parcela: 365, desconto_primeira_parcela: 4.5 },
  consorcio: { lance_fixo_minimo: 20, lance_fixo_maximo: 30, lance_embutido_maximo: 30, desconto_primeira_parcela: 6 },
}
function fixture(perfil = "admin", api = {}, auth = {}) {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), window = janela(), chamadas = [], toasts = []
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const configuracoesApi = { obter: async () => dados, salvar: async corpo => { chamadas.push(["configuracoes", corpo]); return corpo }, ...api }
  const usuario = { id: 1, perfil, nome: "Nome servidor", email: "conta@api" }
  const contexto = { usuario, atualizarConta: async corpo => { chamadas.push(["conta", corpo]); return { sucesso: true } }, alterarSenha: async (...senhas) => { chamadas.push(["senha", ...senhas]); return { sucesso: true } }, ...auth }
  let tema = "light"
  const modulo = carregar("features/configuracoes/configuracoes-page.tsx", {
    react: runtime.react, "@/auth-context": { useAuth: () => contexto }, "@/api": { configuracoesApi, ApiError }, "@/api/sessao": sessao,
    "@/components/theme-provider": { useTheme: () => ({ tema, setTema: valor => { tema = valor } }) }, "@/lib/format": carregar("lib/format.ts"),
    sonner: { toast: { success: msg => toasts.push(["success", msg]), error: msg => toasts.push(["error", msg]) } },
  }, { window, localStorage: { getItem() { assert.fail("Configurações não podem ler storage") }, setItem() { assert.fail("Configurações não podem salvar storage") } } })
  runtime.render(() => modulo.ConfiguracoesPage())
  return { runtime, sessao, chamadas, toasts, ApiError, configuracoesApi, contexto, tema: () => tema, async tree() { return runtime.flush() } }
}
const input = (tree, id) => arvore(tree).find(no => no.props?.id === id)
const botao = (tree, rotulo) => arvore(tree).find(no => no.type === "Button" && texto(no) === rotulo)

test("vendedor exibe cartões pessoais diretamente, sem navegação ou painel de abas", async () => {
  const f = fixture("vendedor"), tree = await f.tree()
  assert.equal(arvore(tree).some(no => ["Tabs", "TabsList", "TabsTrigger", "TabsContent"].includes(no.type)), false)
  assert.match(texto(tree), /Preferências do AutoSystem/)
  assert.match(texto(tree), /Salvar alterações grava os dados editados da sua conta/)
  assert.match(texto(tree), /Minha conta/)
  assert.match(texto(tree), /Aparência/)
  assert.ok(botao(tree, "Alterar senha"))
  assert.equal(input(tree, "config-comissao"), undefined)
  input(tree, "config-conta-nome").props.onChange({ target: { value: "Vendedor atualizado" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.deepEqual(f.chamadas, [["conta", { nome: "Vendedor atualizado", email: "conta@api" }]])
  arvore(await f.tree()).find(no => no.type === "Segmented").props.onChange("dark")
  assert.equal(f.tema(), "dark")
  botao(await f.tree(), "Alterar senha").props.onClick()
  assert.ok(input(await f.tree(), "senha-atual"))
  f.runtime.unmount()
})

for (const perfil of ["admin", "gerente"]) test(`${perfil} mantém navegação entre as duas abas e preserva o rascunho pessoal`, async () => {
  const f = fixture(perfil), tree = await f.tree()
  assert.equal(arvore(tree).filter(no => no.type === "TabsList").length, 1)
  assert.deepEqual(arvore(tree).filter(no => no.type === "TabsTrigger").map(no => [no.props.value, texto(no)]), [["comercial", "Comercial"], ["parceiros", "Instituições parceiras"], ["conta", "Minha conta e aparência"]])
  const navegar = async valor => { arvore(await f.tree()).find(no => no.type === "Tabs").props.onValueChange(valor); return f.tree() }
  await navegar("conta")
  input(await f.tree(), "config-conta-nome").props.onChange({ target: { value: "Rascunho pessoal" } })
  await navegar("comercial"); const volta = await navegar("conta")
  assert.equal(input(volta, "config-conta-nome").props.value, "Rascunho pessoal")
  assert.equal(arvore(volta).find(no => no.type === "TabsContent" && no.props.value === "conta").props.hidden, false)
  assert.equal(arvore(volta).filter(no => no.type === "fieldset")[0].props.disabled, perfil === "gerente")
  f.runtime.unmount()
})

test("prazo zero é bloqueado conforme decisão do Card 129; um dia é enviado", async () => {
  const f = fixture()
  input(await f.tree(), "config-prazo-parcela").props.onChange({ target: { value: "0" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 0)
  assert.equal(input(await f.tree(), "config-prazo-parcela").props["aria-invalid"], true)
  assert.match(texto(await f.tree()), /entre 1 e 365/)
  input(await f.tree(), "config-prazo-parcela").props.onChange({ target: { value: "1" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas[0][1].financeiro.prazo_primeira_parcela, 1)
})

test("limites comerciais vêm da API, validam e preservam todos os blocos no PUT", async () => {
  const f = fixture()
  assert.equal(input(await f.tree(), "config-comissao_maxima").props.value, "10")
  input(await f.tree(), "config-venda_dias_retroativos").props.onChange({ target: { value: "366" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 0)
  input(await f.tree(), "config-venda_dias_retroativos").props.onChange({ target: { value: "0" } })
  input(await f.tree(), "config-venda_acrescimo_maximo").props.onChange({ target: { value: "2,75" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas[0][1].comercial.venda_dias_retroativos, 0)
  assert.equal(f.chamadas[0][1].comercial.venda_acrescimo_maximo, 2.75)
  assert.deepEqual(f.chamadas[0][1].consorcio, dados.consorcio)
  assert.deepEqual(f.chamadas[0][1].financeiro, dados.financeiro)
})

test("prazo padrão da reserva aceita só de 1 a 30 dias inteiros e vai no PUT", async () => {
  const f = fixture()
  assert.equal(input(await f.tree(), "config-prazo_reserva_dias").props.value, "7")
  for (const invalido of ["0", "31", "2,5", ""]) {
    input(await f.tree(), "config-prazo_reserva_dias").props.onChange({ target: { value: invalido } })
    await botao(await f.tree(), "Salvar alterações").props.onClick()
    assert.equal(f.chamadas.length, 0, `não envia com ${JSON.stringify(invalido)}`)
  }
  input(await f.tree(), "config-prazo_reserva_dias").props.onChange({ target: { value: "3" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas[0][1].comercial.prazo_reserva_dias, 3)
})

test("descontos da 1ª parcela: admin edita de 0 a 10% e envia os dois percentuais no PUT", async () => {
  const f = fixture()
  assert.equal(input(await f.tree(), "config-desconto-parcela").props.value, "4,5")
  assert.equal(input(await f.tree(), "consorcio-desconto_primeira_parcela").props.value, "6")
  input(await f.tree(), "config-desconto-parcela").props.onChange({ target: { value: "10,01" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 0)
  assert.match(texto(await f.tree()), /desconto da 1ª parcela do financiamento deve ficar entre 0% e 10%/)
  input(await f.tree(), "config-desconto-parcela").props.onChange({ target: { value: "0" } })
  input(await f.tree(), "consorcio-desconto_primeira_parcela").props.onChange({ target: { value: "10" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas[0][1].financeiro.desconto_primeira_parcela, 0)
  assert.equal(f.chamadas[0][1].consorcio.desconto_primeira_parcela, 10)
  f.runtime.unmount()
})

test("gerente vê os descontos da 1ª parcela desabilitados e a aba de parceiros sem edição", async () => {
  const f = fixture("gerente"), tree = await f.tree()
  for (const id of ["config-desconto-parcela", "consorcio-desconto_primeira_parcela"]) {
    assert.ok(arvore(tree).some(no => no.type === "fieldset" && no.props.disabled === true && arvore(no).includes(input(tree, id))), id)
  }
  assert.equal(arvore(tree).find(no => no.type === "InstituicoesParceiras").props.podeEditar, false)
  f.runtime.unmount()
})

test("parceiros: admin edita na aba própria e vendedor só lê abaixo de Minha conta", async () => {
  const admin = fixture("admin"), arvoreAdmin = await admin.tree()
  const aba = arvore(arvoreAdmin).find(no => no.type === "TabsContent" && no.props.value === "parceiros")
  assert.equal(arvore(aba).find(no => no.type === "InstituicoesParceiras").props.podeEditar, true)
  admin.runtime.unmount()
  const vendedor = fixture("vendedor"), arvoreVendedor = await vendedor.tree()
  assert.equal(arvore(arvoreVendedor).find(no => no.type === "InstituicoesParceiras").props.podeEditar, false)
  vendedor.runtime.unmount()
})

test("gerente vê o prazo padrão da reserva, mas não altera", async () => {
  const f = fixture("gerente")
  const arvoreGerente = await f.tree()
  assert.equal(input(arvoreGerente, "config-prazo_reserva_dias").props.value, "7")
  assert.ok(arvore(arvoreGerente).some(no => no.type === "fieldset" && no.props.disabled === true && arvore(no).includes(input(arvoreGerente, "config-prazo_reserva_dias"))))
})

for (const [id, campo] of [["config-comissao", "comercial.comissao_padrao"], ["config-desconto", "comercial.limite_desconto"], ["config-dia-comissao", "financeiro.dia_pagamento_comissao"], ["config-prazo-parcela", "financeiro.prazo_primeira_parcela"]]) test(`${campo} vazio é obrigatório: não envia PUT nem anuncia sucesso`, async () => {
  const f = fixture()
  input(await f.tree(), id).props.onChange({ target: { value: "" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 0)
  assert.equal(f.toasts.some(([tipo]) => tipo === "success"), false)
  assert.match(texto(await f.tree()), /Informe/)
  assert.equal(input(await f.tree(), id).props.value, "")
  assert.equal(input(await f.tree(), id).props["aria-invalid"], true)
  const mensagemId = input(await f.tree(), id).props["aria-describedby"]
  assert.match(texto(input(await f.tree(), mensagemId)), /Informe/)
  input(await f.tree(), id).props.onChange({ target: { value: "1" } })
  assert.equal(input(await f.tree(), id).props["aria-invalid"], false)
  assert.equal(input(await f.tree(), mensagemId), undefined)
})

test("zero explícito é enviado para campos que o backend permite; sucesso aguarda resposta persistida", async () => {
  const persistencia = diferida(), f = fixture("admin", { salvar: corpo => { f.chamadas.push(corpo); return persistencia.promise } })
  for (const id of ["config-comissao", "config-desconto"]) input(await f.tree(), id).props.onChange({ target: { value: "0" } })
  const pedido = botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 1)
  assert.deepEqual(f.chamadas[0].comercial, { ...dados.comercial, comissao_padrao: 0, limite_desconto: 0 })
  assert.equal(f.chamadas[0].financeiro.prazo_primeira_parcela, 365)
  assert.equal(f.toasts.length, 0)
  persistencia.resolve({ ...dados, comercial: { ...dados.comercial, comissao_padrao: 0, limite_desconto: 0 }, financeiro: { ...dados.financeiro, prazo_primeira_parcela: 365 } })
  await pedido; assert.deepEqual(f.toasts, [["success", "Alterações salvas"]])
  assert.equal(input(await f.tree(), "config-comissao").props.value, "0,00")
})

test("dia zero explícito segue ao backend e mantém sua mensagem de validação", async () => {
  const f = fixture("admin", { salvar: async corpo => { f.chamadas.push(corpo); throw new f.ApiError(422, "Dia inválido", { "financeiro.dia_pagamento_comissao": "O dia de pagamento deve estar entre 1 e 31" }) } })
  input(await f.tree(), "config-dia-comissao").props.onChange({ target: { value: "0" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas[0].financeiro.dia_pagamento_comissao, 0)
  assert.match(texto(await f.tree()), /entre 1 e 31/)
  assert.equal(f.toasts.some(([tipo]) => tipo === "success"), false)
})

test("GET preenche contrato real e nulls; loading não apresenta defaults de negócio; PUT envia números snake_case", async () => {
  const pendente = diferida(), f = fixture("admin", { obter: () => pendente.promise })
  assert.match(texto(await f.tree()), /Carregando configurações/)
  assert.equal(input(await f.tree(), "config-nome-empresa"), undefined)
  pendente.resolve(dados); let tree = await f.tree()
  assert.equal(input(tree, "config-nome-empresa").props.value, "Loja do servidor")
  assert.equal(input(tree, "config-cnpj").props.value, "")
  assert.equal(input(tree, "config-comissao").props.value, "2,75")
  assert.equal(input(tree, "config-prazo-parcela").props.max, 365)
  input(tree, "config-desconto").props.onChange({ target: { value: "3,25" } }); tree = await f.tree()
  await botao(tree, "Salvar alterações").props.onClick()
  assert.deepEqual(f.chamadas, [["configuracoes", { concessionaria: { ...dados.concessionaria, cnpj: "", email: "" }, comercial: { ...dados.comercial, comissao_padrao: 2.75, limite_desconto: 3.25 }, financeiro: dados.financeiro, consorcio: dados.consorcio }]])
  assert.equal(botao(await f.tree(), "Salvar alterações").props.disabled, true)
})

for (const perfil of ["admin", "gerente", "vendedor"]) test(`${perfil}: seções e edição de negócio respeitam perfil; própria conta permanece editável`, async () => {
  let leituras = 0
  const f = fixture(perfil, { obter: async () => { leituras++; return dados } }), tree = await f.tree(), campos = arvore(tree).filter(no => no.type === "fieldset")
  assert.equal(campos.length, perfil === "vendedor" ? 1 : 5)
  assert.equal(campos.at(-1).props.disabled, false)
  if (perfil === "vendedor") {
    assert.equal(leituras, 0)
    for (const id of ["config-nome-empresa", "config-comissao", "config-dia-comissao"]) assert.equal(input(tree, id), undefined)
    assert.doesNotMatch(texto(tree), /Concessionária|Preferências comerciais|Financeiro|Carregando configurações/)
    assert.ok(arvore(tree).find(no => no.type === "Segmented"))
  } else {
    assert.equal(leituras, 1)
    assert.deepEqual(campos.slice(0, 4).map(c => c.props.disabled), Array(4).fill(perfil !== "admin"))
    assert.equal(input(tree, "config-nome-empresa").props.value, "Loja do servidor")
    if (perfil === "gerente") assert.match(texto(tree), /modo somente leitura/)
  }
  input(tree, "config-conta-nome").props.onChange({ target: { value: "Minha conta" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.deepEqual(f.chamadas, [["conta", { nome: "Minha conta", email: "conta@api" }]])
})

test("GET falho mostra erro/retry; conta e tema permanecem disponíveis", async () => {
  let pedidos = 0
  const f = fixture("admin", { obter: async () => { if (++pedidos === 1) throw new Error("Servidor indisponível"); return dados } })
  let tree = await f.tree(); assert.match(texto(tree), /Servidor indisponível/)
  assert.ok(input(tree, "config-conta-nome"))
  arvore(tree).find(no => no.type === "Segmented").props.onChange("dark")
  assert.equal(f.tema(), "dark")
  botao(tree, "Tentar novamente").props.onClick(); tree = await f.tree()
  assert.equal(input(tree, "config-nome-empresa").props.value, dados.concessionaria.nome)
})

test("PUT e conta preservam mensagens/campos do backend e não anunciam sucesso em falha", async () => {
  const f = fixture(); let tree = await f.tree()
  f.configuracoesApi.salvar = async () => { throw new f.ApiError(422, "Dados inválidos", { "comercial.limite_desconto": "O limite não pode passar de 10%" }) }
  input(tree, "config-desconto").props.onChange({ target: { value: "20" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.match(texto(await f.tree()), /limite não pode/); assert.equal(f.toasts.some(([tipo]) => tipo === "success"), false)
  const g = fixture("gerente", {}, { atualizarConta: async () => ({ sucesso: false, mensagem: "Email duplicado", campos: { email: "Já cadastrado" } }) })
  input(await g.tree(), "config-conta-email").props.onChange({ target: { value: "outro@api" } })
  await botao(await g.tree(), "Salvar alterações").props.onClick()
  assert.match(texto(await g.tree()), /Já cadastrado/)
})

test("salvamento tem trava e resultado de sessão anterior não publica toast ou campos", async () => {
  const pendente = diferida(), f = fixture("admin", { salvar: corpo => { f.chamadas.push(corpo); return pendente.promise } })
  input(await f.tree(), "config-desconto").props.onChange({ target: { value: "5" } })
  const salvar = botao(await f.tree(), "Salvar alterações").props.onClick, pedido = salvar()
  await salvar(); assert.equal(f.chamadas.length, 1)
  f.sessao.iniciarTransicaoDeSessao(); pendente.resolve(dados); await pedido
  assert.equal(f.toasts.length, 0)
  f.runtime.unmount()
})

test("senha chama operação assíncrona e limpa campos temporários após sucesso", async () => {
  const f = fixture(), tree = await f.tree()
  botao(tree, "Alterar senha").props.onClick()
  for (const [id, valor] of [["senha-atual", "atual"], ["nova-senha", "nova-segura"], ["confirmar-senha", "nova-segura"]]) input(await f.tree(), id).props.onChange({ target: { value: valor } })
  await botao(await f.tree(), "Salvar nova senha").props.onClick()
  assert.deepEqual(f.chamadas, [["senha", "atual", "nova-segura"]])
  assert.equal(input(await f.tree(), "senha-atual"), undefined)
  assert.deepEqual(f.toasts, [["success", "Senha alterada com sucesso."]])
})

test("cliente de configurações usa apenas GET/PUT existentes e mantém o payload", async () => {
  const pedidos = [], api = { get: (...args) => { pedidos.push(["GET", ...args]); return Promise.resolve(dados) }, put: (...args) => { pedidos.push(["PUT", ...args]); return Promise.resolve(dados) } }
  const { configuracoesApi } = carregar("api/configuracoes.ts", { "./client": { api } }), signal = new AbortController().signal
  assert.deepEqual(await configuracoesApi.obter(signal), dados); await configuracoesApi.salvar(dados)
  assert.deepEqual(pedidos, [["GET", "/configuracoes", undefined, signal], ["PUT", "/configuracoes", dados]])
})

test("senha atual incorreta destaca o campo com erro do servidor e permite corrigir e reenviar", async () => {
  let tentativas = 0
  const f = fixture("vendedor", {}, { alterarSenha: async (...senhas) => {
    f.chamadas.push(["senha", ...senhas])
    return ++tentativas === 1 ? { sucesso: false, mensagem: "Verifique os campos destacados e tente novamente", campos: { senha_atual: "A senha atual está incorreta." } } : { sucesso: true }
  } })
  botao(await f.tree(), "Alterar senha").props.onClick()
  for (const [id, valor] of [["senha-atual", "errada"], ["nova-senha", "nova-segura"], ["confirmar-senha", "nova-segura"]]) input(await f.tree(), id).props.onChange({ target: { value: valor } })
  await botao(await f.tree(), "Salvar nova senha").props.onClick()
  let tree = await f.tree()
  assert.equal(input(tree, "senha-atual").props["aria-invalid"], true)
  assert.equal(texto(input(tree, input(tree, "senha-atual").props["aria-describedby"])), "A senha atual está incorreta.")
  assert.equal(f.toasts.some(([tipo]) => tipo === "success"), false)
  input(tree, "senha-atual").props.onChange({ target: { value: "correta" } })
  tree = await f.tree()
  assert.equal(input(tree, "senha-atual").props["aria-invalid"], false)
  assert.equal(input(tree, "erro-senha_atual"), undefined)
  await botao(tree, "Salvar nova senha").props.onClick()
  assert.deepEqual(f.chamadas.at(-1), ["senha", "correta", "nova-segura"])
  assert.equal(input(await f.tree(), "senha-atual"), undefined)
  assert.deepEqual(f.toasts.at(-1), ["success", "Senha alterada com sucesso."])
})

test("abas agrupam os seis cartões sem esticar a Concessionária", async () => {
  const f = fixture(), tree = await f.tree()
  const comercial = arvore(tree).find(no => no.type === "TabsContent" && no.props.value === "comercial")
  const pessoal = arvore(tree).find(no => no.type === "TabsContent" && no.props.value === "conta")
  assert.equal(comercial.props.hidden, false); assert.equal(pessoal.props.hidden, true)
  for (const rotulo of ["Concessionária", "Preferências comerciais", "Financeiro", "Limites de consórcio"]) assert.match(texto(comercial), new RegExp(rotulo))
  assert.match(texto(pessoal), /Minha conta/); assert.match(texto(pessoal), /Aparência/)
  assert.doesNotMatch(texto(comercial), /Nome de exibição/)
  const grid = arvore(comercial).find(no => no.props?.className?.includes("grid items-start"))
  assert.equal(grid.props.children.filter(Boolean).length, 2)
  for (const no of arvore(comercial)) assert.doesNotMatch(no.props?.className ?? "", /h-full|row-span/)
  f.runtime.unmount()
})

test("limites de consórcio vêm da API, salvam em snake_case e preservam demais blocos", async () => {
  const f = fixture(); let tree = await f.tree()
  assert.equal(input(tree, "consorcio-lance_fixo_minimo").props.value, "20")
  input(tree, "consorcio-lance_fixo_minimo").props.onChange({ target: { value: "22,50" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  const payload = f.chamadas[0][1]
  assert.deepEqual(payload.consorcio, { ...dados.consorcio, lance_fixo_minimo: 22.5 })
  assert.deepEqual(payload.comercial, dados.comercial); assert.deepEqual(payload.financeiro, dados.financeiro)
  f.runtime.unmount()
})

test("limites incoerentes são recusados sem PUT e erro fica associado ao campo", async () => {
  const f = fixture(); input(await f.tree(), "consorcio-lance_fixo_minimo").props.onChange({ target: { value: "31" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 0); assert.equal(input(await f.tree(), "consorcio-lance_fixo_minimo").props["aria-invalid"], true)
  f.runtime.unmount()
})

test("erro remoto no nome sobrevive à validação local do lance; correções parciais preservam somente erros aplicáveis", async () => {
  const f = fixture(); let tentativas = 0
  f.configuracoesApi.salvar = async corpo => {
    f.chamadas.push(["configuracoes", corpo])
    if (++tentativas === 1) throw new f.ApiError(422, "Confira o nome", { "concessionaria.nome": "Informe o nome da concessionária" })
    return corpo
  }
  const editar = async (id, valor) => { input(await f.tree(), id).props.onChange({ target: { value: valor } }) }
  const salvar = async () => botao(await f.tree(), "Salvar alterações").props.onClick()
  await editar("config-nome-empresa", ""); await salvar()
  assert.equal(input(await f.tree(), "config-nome-empresa").props["aria-invalid"], true)
  await editar("consorcio-lance_fixo_minimo", "31"); await salvar()
  let tree = await f.tree()
  assert.equal(f.chamadas.length, 1)
  for (const id of ["config-nome-empresa", "consorcio-lance_fixo_minimo"]) {
    assert.equal(input(tree, id).props["aria-invalid"], true)
    assert.ok(input(tree, input(tree, id).props["aria-describedby"]))
  }
  await editar("config-nome-empresa", "Loja corrigida"); tree = await f.tree()
  assert.equal(input(tree, "config-nome-empresa").props["aria-invalid"], false)
  assert.equal(input(tree, "consorcio-lance_fixo_minimo").props["aria-invalid"], true)
  await editar("consorcio-lance_fixo_minimo", "32"); tree = await f.tree()
  assert.equal(input(tree, "consorcio-lance_fixo_minimo").props["aria-invalid"], true)
  await editar("consorcio-lance_fixo_minimo", "22,50"); tree = await f.tree()
  assert.equal(input(tree, "consorcio-lance_fixo_minimo").props["aria-invalid"], false)
  await salvar(); tree = await f.tree()
  assert.equal(f.chamadas.length, 2)
  assert.equal(f.chamadas[1][1].consorcio.lance_fixo_minimo, 22.5)
  assert.doesNotMatch(texto(tree), /Informe o nome da concessionária|mínimo não pode ultrapassar/)
  assert.equal(arvore(tree).some(n => n?.props?.["aria-invalid"] === true), false)
  assert.deepEqual(f.toasts.at(-1), ["success", "Alterações salvas"])
  f.runtime.unmount()
})

test("corrigir o máximo revalida o erro local do mínimo sem apagar erro remoto independente", async () => {
  const f = fixture()
  f.configuracoesApi.salvar = async () => { throw new f.ApiError(422, "Nome recusado", { "concessionaria.nome": "Nome recusado pelo servidor" }) }
  input(await f.tree(), "config-nome-empresa").props.onChange({ target: { value: "" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  input(await f.tree(), "consorcio-lance_fixo_minimo").props.onChange({ target: { value: "31" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(input(await f.tree(), "consorcio-lance_fixo_minimo").props["aria-invalid"], true)
  input(await f.tree(), "consorcio-lance_fixo_maximo").props.onChange({ target: { value: "35" } })
  const tree = await f.tree()
  assert.equal(input(tree, "consorcio-lance_fixo_minimo").props["aria-invalid"], false)
  assert.equal(input(tree, "config-nome-empresa").props["aria-invalid"], true)
  assert.match(texto(tree), /Nome recusado pelo servidor/)
  f.runtime.unmount()
})

test("falha transitória não elimina erro remoto de campo não corrigido; sucesso confirmado encerra seu ciclo", async () => {
  const f = fixture(); let tentativas = 0
  f.configuracoesApi.salvar = async corpo => {
    if (++tentativas === 1) throw new f.ApiError(422, "Nome recusado", { "concessionaria.nome": "Nome recusado pelo servidor" })
    if (tentativas === 2) throw new Error("Rede indisponível")
    return corpo
  }
  input(await f.tree(), "config-nome-empresa").props.onChange({ target: { value: "Loja enviada" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(input(await f.tree(), "config-nome-empresa").props["aria-invalid"], true)
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(input(await f.tree(), "config-nome-empresa").props["aria-invalid"], false)
  assert.doesNotMatch(texto(await f.tree()), /Nome recusado pelo servidor/)
  f.runtime.unmount()
})

for (const resposta of [null, { ...dados, consorcio: null }, { ...dados, consorcio: undefined }, { ...dados, comercial: { comissao_padrao: 2, limite_desconto: 5 } }]) test("resposta incompleta tem erro de contrato, sem valores inventados; retry recupera", async () => {
  let pedidos = 0
  const f = fixture("admin", { obter: async () => ++pedidos === 1 ? resposta : dados })
  let tree = await f.tree()
  assert.match(texto(tree), /API/); assert.doesNotMatch(texto(tree), /Cannot convert|Carregando configurações/)
  assert.equal(input(tree, "config-nome-empresa"), undefined)
  assert.equal(input(tree, "consorcio-lance_fixo_minimo"), undefined)
  arvore(tree).find(no => no.type === "Tabs").props.onValueChange("conta"); tree = await f.tree()
  assert.equal(arvore(tree).find(no => no.type === "TabsContent" && no.props.value === "conta").props.hidden, false)
  botao(tree, "Tentar novamente").props.onClick(); tree = await f.tree()
  assert.equal(input(tree, "config-comissao_maxima").props.value, "10")
  assert.doesNotMatch(texto(tree), /Resposta de configurações incompatível/)
  f.runtime.unmount()
})

test("alternar abas preserva valores, erros e semântica global dos dois contratos", async () => {
  const f = fixture()
  const tabs = async () => arvore(await f.tree()).find(no => no.type === "Tabs")
  input(await f.tree(), "config-prazo-parcela").props.onChange({ target: { value: "0" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  ;(await tabs()).props.onValueChange("conta")
  input(await f.tree(), "config-conta-nome").props.onChange({ target: { value: "Conta editada" } })
  assert.equal(input(await f.tree(), "config-prazo-parcela").props.value, "0")
  assert.equal(input(await f.tree(), "config-prazo-parcela").props["aria-invalid"], true)
  assert.match(texto(await f.tree()), /operações separadas/)
  const link = arvore(await f.tree()).find(no => no.type === "button" && texto(no) === "Ver em Comercial")
  link.props.onClick(); assert.equal((await tabs()).props.value, "comercial")
  input(await f.tree(), "config-prazo-parcela").props.onChange({ target: { value: "1" } })
  await botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.deepEqual(f.chamadas.map(c => c[0]), ["configuracoes", "conta"])
  assert.equal(f.chamadas[1][1].nome, "Conta editada")
  f.runtime.unmount()
})

test("API valida GET e PUT sem mascarar respostas nulas ou incompatíveis", async () => {
  const { configuracoesApi } = carregar("api/configuracoes.ts", { "./client": { api: { get: async () => ({ ...dados, consorcio: null }), put: async () => null } } })
  await assert.rejects(configuracoesApi.obter(), /incompatível.*consorcio/)
  await assert.rejects(configuracoesApi.salvar(dados), /não retornou/)
  const { validarRespostaConfiguracoes } = carregar("api/configuracoes-contrato.ts")
  const historico = { ...dados, financeiro: { ...dados.financeiro, prazo_primeira_parcela: 0 } }
  assert.equal(validarRespostaConfiguracoes(historico).financeiro.prazo_primeira_parcela, 0)
  assert.equal(validarRespostaConfiguracoes(dados), dados)
})
