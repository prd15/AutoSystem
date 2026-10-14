import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida, janela } from "./helpers/harness.mjs"

const dados = {
  concessionaria: { nome: "Loja do servidor", cnpj: null, telefone: "31999999999", email: null, cidade: "Belo Horizonte", uf: "MG" },
  comercial: { comissao_padrao: 2.75, limite_desconto: 4.5 },
  financeiro: { dia_pagamento_comissao: 21, prazo_primeira_parcela: 365 },
  consorcio: { lance_fixo_minimo: 20, lance_fixo_maximo: 30, lance_embutido_maximo: 30 },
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
    "@/components/theme-provider": { useTheme: () => ({ tema, setTema: valor => { tema = valor } }) },
    sonner: { toast: { success: msg => toasts.push(["success", msg]), error: msg => toasts.push(["error", msg]) } },
  }, { window, localStorage: { getItem() { assert.fail("Configurações não podem ler storage") }, setItem() { assert.fail("Configurações não podem salvar storage") } } })
  runtime.render(() => modulo.ConfiguracoesPage())
  return { runtime, sessao, chamadas, toasts, ApiError, configuracoesApi, contexto, tema: () => tema, async tree() { return runtime.flush() } }
}
const input = (tree, id) => arvore(tree).find(no => no.props?.id === id)
const botao = (tree, rotulo) => arvore(tree).find(no => no.type === "Button" && texto(no) === rotulo)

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
  for (const id of ["config-comissao", "config-desconto", "config-prazo-parcela"]) input(await f.tree(), id).props.onChange({ target: { value: "0" } })
  const pedido = botao(await f.tree(), "Salvar alterações").props.onClick()
  assert.equal(f.chamadas.length, 1)
  assert.deepEqual(f.chamadas[0].comercial, { comissao_padrao: 0, limite_desconto: 0 })
  assert.equal(f.chamadas[0].financeiro.prazo_primeira_parcela, 0)
  assert.equal(f.toasts.length, 0)
  persistencia.resolve({ ...dados, comercial: { comissao_padrao: 0, limite_desconto: 0 }, financeiro: { ...dados.financeiro, prazo_primeira_parcela: 0 } })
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
  assert.deepEqual(f.chamadas, [["configuracoes", { concessionaria: { ...dados.concessionaria, cnpj: "", email: "" }, comercial: { comissao_padrao: 2.75, limite_desconto: 3.25 }, financeiro: dados.financeiro, consorcio: dados.consorcio }]])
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

test("layout separa Concessionária à esquerda, comerciais/financeiro à direita e conta/sistema abaixo", async () => {
  const f = fixture(), tree = await f.tree()
  const superior = arvore(tree).find(no => no.props?.className?.includes("xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]"))
  const blocos = superior.props.children.filter(Boolean)
  assert.equal(blocos.length, 3)
  assert.match(texto(blocos[0]), /Concessionária/)
  assert.match(blocos[0].props.className, /min-w-0.*xl:row-span-2/)
  assert.match(texto(blocos[1]), /Preferências comerciais/)
  assert.match(texto(blocos[2]), /Financeiro/)
  const inferior = arvore(tree).find(no => no.props?.className === "grid gap-4 xl:grid-cols-2")
  assert.match(texto(inferior.props.children[0]), /Limites de consórcio/)
  assert.match(texto(inferior.props.children[1]), /Minha conta/)
  assert.match(texto(inferior.props.children[2]), /Sistema/)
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
