import test from "node:test"
import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { setImmediate as proximoTurno } from "node:timers/promises"
import ts from "typescript"

// Harness sem dependências novas: executa os componentes/hooks reais com efeitos e
// promises controlados. Não substitui uma homologação do navegador com o backend.
function hooks() {
  const slots = []
  let indice = 0
  let efeitos = []
  let renderizar
  let resultado
  let sujo = false
  const igual = (a, b) => a && b && a.length === b.length && a.every((v, i) => Object.is(v, b[i]))
  const react = {
    useState(inicial) {
      const i = indice++
      slots[i] ??= { valor: typeof inicial === "function" ? inicial() : inicial }
      return [slots[i].valor, valor => {
        slots[i].valor = typeof valor === "function" ? valor(slots[i].valor) : valor
        sujo = true
      }]
    },
    useRef(inicial) { const i = indice++; slots[i] ??= { current: inicial }; return slots[i] },
    useCallback(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, fn }
      return slots[i].fn
    },
    useMemo(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, valor: fn() }
      return slots[i].valor
    },
    useEffect(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) {
        slots[i]?.limpar?.()
        slots[i] = { deps }
        efeitos.push(() => { slots[i].limpar = fn() })
      }
    },
    useLayoutEffect(fn, deps) { return react.useEffect(fn, deps) },
    createContext: valor => ({ valor, Provider: "Provider" }),
    useContext: contexto => contexto.valor,
  }
  return {
    react,
    render(fn = renderizar) {
      renderizar = fn; indice = 0; sujo = false
      resultado = fn()
      const pendentes = efeitos; efeitos = []
      pendentes.forEach(fn => fn())
      return resultado
    },
    async flush() {
      for (let i = 0; i < 8; i++) { await proximoTurno(); if (sujo) this.render() }
      return resultado
    },
    unmount() { slots.forEach(slot => slot?.limpar?.()); efeitos = [] },
  }
}

const jsx = (type, props) => ({ type, props })
function carregar(arquivo, mocks = {}, globais = {}) {
  // O Node não fornece import.meta.env do Vite. Só a base de ambiente é substituída.
  const fonte = readFileSync(new URL(`../src/${arquivo}`, import.meta.url), "utf8").replace("import.meta.env.VITE_API_BASE", "undefined")
  const codigo = ts.transpileModule(fonte, { fileName: arquivo, compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2023, jsx: ts.JsxEmit.ReactJSX,
  } }).outputText
  const exports = {}
  const require = nome => {
    if (mocks[nome]) return mocks[nome]
    if (nome === "@/api/veiculos") return { EVENTO_VEICULOS_ATUALIZADOS: "autosystem:veiculos-atualizados" }
    if (nome === "@/lib/validacoes-cadastro") return carregar("lib/validacoes-cadastro.ts")
    if (nome === "@/api/sessao") return carregar("api/sessao.ts")
    if (nome === "react/jsx-runtime") return { jsx, jsxs: jsx }
    if (nome.startsWith("@/components/") || nome.startsWith("@/features/") || nome === "lucide-react") return new Proxy({}, { get: (_, prop) => prop })
    throw new Error(`Import sem mock: ${nome}`)
  }
  new Function("require", "exports", ...Object.keys(globais), codigo)(require, exports, ...Object.values(globais))
  return exports
}
const contrato = carregar("features/vendas/venda-contrato.ts")
const formato = carregar("lib/format.ts")
const sessao = carregar("api/sessao.ts")
function diferida() {
  let resolve, reject
  const promise = new Promise((ok, erro) => { resolve = ok; reject = erro })
  return { promise, resolve, reject }
}
function arvore(no) {
  if (!no || typeof no !== "object") return []
  if (Array.isArray(no)) return no.flatMap(arvore)
  const filhos = typeof no.props?.children === "function" ? no.props.children({ id: "campo" }) : no.props?.children
  return [no, ...arvore(filhos)]
}
const configuracoesValidas = {
  concessionaria: { nome: "Loja API", cnpj: null, telefone: null, email: null, cidade: null, uf: null },
  comercial: { comissao_padrao: 1.5, comissao_maxima: 10, limite_desconto: 5, venda_dias_retroativos: 365, venda_acrescimo_maximo: 15, prazo_reserva_dias: 7 },
  financeiro: { dia_pagamento_comissao: 30, prazo_primeira_parcela: 365, desconto_primeira_parcela: 5 },
  consorcio: { lance_fixo_minimo: 20, lance_fixo_maximo: 30, lance_embutido_maximo: 30, desconto_primeira_parcela: 5 },
}
function fixtureFormulario(opcoes = {}) {
  const runtime = hooks()
  const chamadas = []
  const toasts = []
  const post = diferida()
  let ativa = true
  let aplicacoes = 0
  let invalidacoes = 0
  const resposta = { venda: { veiculo: { marca: "Honda", modelo: "Civic" }, valor_venda: 100000 }, indicadores: { vendas_no_mes: 5 } }
  class ApiError extends Error { constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos } }
  const leiturasConfiguracao = []
  const leiturasReserva = []
  const leiturasParceiros = []
  const simulacoes = []
  const api = {
    ApiError,
    api: { get: async (_rota, _query, signal) => {
      leiturasConfiguracao.push(signal)
      if (opcoes.obterConfiguracoes) return opcoes.obterConfiguracoes(signal)
      if (Object.hasOwn(opcoes, "respostaConfiguracoes")) return opcoes.respostaConfiguracoes
      return { ...configuracoesValidas, comercial: { ...configuracoesValidas.comercial, ...opcoes.configuracoes?.comercial }, financeiro: { ...configuracoesValidas.financeiro, ...opcoes.configuracoes?.financeiro } }
    } },
    veiculosApi: { vendaveis: async () => [{ id: 101, marca: "Honda", modelo: "Civic", preco: 100000, ano: 2021, status: opcoes.statusVeiculo ?? "disponivel", cor: "prata" }] },
    reservasApi: { listar: async filtro => { leiturasReserva.push(filtro); return opcoes.reservas ?? [] } },
    clientesApi: { listar: async () => [{ id: 202, nome: "Cliente API", cpf: "52998224725" }, ...(opcoes.outrosClientes ?? [])] },
    parceirosApi: { listar: async filtro => { leiturasParceiros.push(filtro); return [{ id: 8, nome: "Banco Parceiro", tipo: "banco", cnpj: null, ativo: true }] } },
    funcionariosApi: { listarVendedoresAtivos: async () => [{ id: 303, nome: "Vendedor API", comissao: 1.5 }] },
    financeiroApi: { financiamentos: { listar: async () => [{ id: 404, cliente_id: 202, veiculo_id: 101, banco: "Banco API", status: "aprovado", valor_financiado: 80000 }] } },
    consorciosApi: { listar: async () => opcoes.cotas ?? [{ id: 505, numero_cota: 999, cliente_id: 202, veiculo_id: null, status: "contemplado", valor_carta: 120000 }] },
    vendasApi: {
      registrar: dados => { chamadas.push({ rota: "/vendas", dados }); return opcoes.enviar ? opcoes.enviar(dados) : post.promise },
      registrarComFinanciamento: dados => { chamadas.push({ rota: "/vendas/com-financiamento", dados }); return opcoes.enviar ? opcoes.enviar(dados) : post.promise },
    },
  }
  api.configuracoesApi = carregar("api/configuracoes.ts", {
    "./client": { api: api.api }, "./configuracoes-contrato": carregar("api/configuracoes-contrato.ts"),
  }).configuracoesApi
  const contexto = { revisao: 0, aplicarVenda: () => aplicacoes++, invalidarLeituras: () => { invalidacoes++; contexto.revisao++ }, sessaoAtiva: () => ativa }
  const leitura = carregar("features/vendas/use-leitura-vendas.ts", { react: runtime.react, "./vendas-context": { useVendas: () => contexto } })
  const modulo = carregar("features/vendas/venda-dialog.tsx", {
    react: runtime.react, "@/api": api,
    "@/auth-context": { useAuth: () => ({ usuario: { id: 1, perfil: "vendedor", funcionarioId: 303, nome: "Nome da conta diferente" } }) },
    "./vendas-context": { useVendas: () => contexto }, "./use-leitura-vendas": leitura,
    "@/features/estoque/reserva-helpers": carregar("features/estoque/reserva-helpers.ts"),
    "@/features/financiamentos/use-financiamentos": { useSimulacao: (_aberto, entrada, preenchido) => { simulacoes.push({ entrada, preenchido }); return { sim: preenchido ? opcoes.simulacao ?? null : null } } },
    "./venda-contrato": contrato, "@/lib/format": formato, "@/lib/utils": { cn: (...args) => args.filter(v => typeof v === "string").join(" ") },
    sonner: { toast: { success() {}, error: (titulo, opcoes) => toasts.push({ titulo, ...opcoes }) } },
  })
  let tree
  runtime.render(() => {
    const elemento = modulo.VendaDialog({ aberto: true, veiculoInicialId: 101, onOpenChange() {} })
    tree = elemento.type(elemento.props)
    return tree
  })
  const nos = () => arvore(tree)
  const botao = texto => nos().find(no => no.type === "button" && no.props.children === texto)
  const field = rotulo => nos().find(no => no.type === "Field" && no.props.label === rotulo)
  const controle = rotulo => arvore(field(rotulo)).find(no => no.type === "Input" || no.type === "select")
  return {
    runtime, chamadas, post, resposta, ApiError, toasts, leiturasConfiguracao, leiturasReserva, leiturasParceiros, simulacoes,
    nos, botao, field, controle,
    async preparar() {
      await runtime.flush()
      const item = nos().find(no => no.type === "CommandItem" && no.props.value === "Cliente API 52998224725")
      item.props.onSelect()
      await runtime.flush()
    },
    submit: () => nos().find(no => no.type === "form").props.onSubmit({ preventDefault() {} }),
    trocarSessao: () => { ativa = false; runtime.unmount() },
    aplicacoes: () => aplicacoes,
    invalidacoes: () => invalidacoes,
  }
}

for (const [cenario, respostaConfiguracoes] of [
  ["objeto vazio", {}], ["null", null],
  ["comercial ausente", { ...configuracoesValidas, comercial: undefined }],
  ["financeiro parcial", { ...configuracoesValidas, financeiro: { dia_pagamento_comissao: 30 } }],
  ["consorcio ausente", { ...configuracoesValidas, consorcio: undefined }],
]) test(`P1: ${cenario} preserva interface e bloqueia submissões financeiras`, async () => {
  const f = fixtureFormulario({ respostaConfiguracoes }); await f.preparar()
  assert.ok(f.nos().some(no => no.type === "Dialog"))
  assert.ok(f.nos().some(no => no.type === "p" && no.props.role === "alert"))
  assert.ok(f.botao("Tentar novamente"))
  assert.equal(f.nos().find(no => no.type === "Button" && no.props.children === "Registrar venda").props.disabled, true)
  await f.submit(); assert.equal(f.chamadas.length, 0)
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick(); await f.runtime.flush()
  await f.submit(); assert.equal(f.chamadas.length, 0)
  f.runtime.unmount()
})

for (const respostaInicial of [{}, null, new Error("API temporariamente indisponível")]) test("P1: retry recupera contrato válido sem perder rascunho e libera venda", async () => {
  let tentativas = 0
  const f = fixtureFormulario({ obterConfiguracoes: async () => {
    if (++tentativas === 1) { if (respostaInicial instanceof Error) throw respostaInicial; return respostaInicial }
    return configuracoesValidas
  } }); await f.preparar()
  f.controle("Valor da venda").props.onChange({ target: { value: "10100000" } }); await f.runtime.flush()
  await f.submit(); assert.equal(f.chamadas.length, 0)
  f.botao("Tentar novamente").props.onClick(); await f.runtime.flush()
  assert.equal(f.controle("Valor da venda").props.value, "101.000,00")
  assert.equal(f.botao("Tentar novamente"), undefined)
  const envio = f.submit(); assert.equal(f.chamadas.length, 1)
  f.post.resolve(f.resposta); await envio; f.runtime.unmount()
})

for (const rejeitar of [false, true]) test(`P1: resposta tardia de configuração após troca de sessão (${rejeitar ? "erro" : "sucesso"}) é descartada`, async () => {
  const pendente = diferida(), antigo = fixtureFormulario({ obterConfiguracoes: () => pendente.promise }); await antigo.preparar()
  antigo.trocarSessao(); assert.equal(antigo.leiturasConfiguracao[0].aborted, true)
  const novo = fixtureFormulario(); await novo.preparar()
  if (rejeitar) pendente.reject(new Error("Erro da sessão antiga")); else pendente.resolve({})
  await antigo.runtime.flush(); await novo.runtime.flush()
  await antigo.submit(); assert.equal(antigo.chamadas.length, 0)
  assert.equal(novo.botao("Tentar novamente"), undefined)
  const envio = novo.submit(); assert.equal(novo.chamadas.length, 1)
  novo.post.resolve(novo.resposta); await envio; novo.runtime.unmount()
})

test("datas de calendário e decimais sem resíduos no JSON", () => {
  const data = new Date(2026, 9, 3, 23, 59)
  assert.equal(contrato.dataCalendario(data), "2026-10-03")
  assert.equal(contrato.decimalNormalizado(0.1 + 0.2), 0.3)
  assert.equal(contrato.decimalNormalizado(1.89 / 100, 6), 0.0189)
})
test("todos os caminhos de erros, incluindo CPF sem prefixo", () => {
  const campos = { veiculo_id: "v", cliente_id: "c", vendedor: "s", valor_venda: "valor", data_venda: "data", forma_pagamento: "forma", financiamento_id: "f", consorcio_id: "co", "cliente.nome": "nome", cpf: "duplicado", "cliente.telefone": "telefone", "cliente.email": "email", "financiamento.banco_id": "banco", "financiamento.valor_veiculo": "veiculo", "financiamento.entrada": "entrada", "financiamento.parcelas": "parcelas", "financiamento.taxa_mensal": "taxa", "financiamento.inicio": "inicio" }
  const erros = contrato.errosDaVenda(campos, true)
  assert.equal(erros["cliente.cpf"], "duplicado")
  assert.equal(erros.valor, "veiculo")
  assert.equal(erros.pagamento, "co")
  for (const chave of ["veiculo", "cliente", "vendedor", "data", "cliente.nome", "cliente.telefone", "cliente.email", "banco", "entrada", "parcelas", "taxa", "inicio"]) assert.ok(erros[chave])
})
test("à vista usa IDs reais e trava dois submits na mesma tarefa", async () => {
  const f = fixtureFormulario(); await f.preparar()
  const primeiro = f.submit(); const segundo = f.submit()
  assert.equal(f.chamadas.length, 1)
  assert.equal(f.chamadas[0].dados.veiculo_id, 101)
  assert.equal(f.chamadas[0].dados.cliente_id, 202)
  assert.equal(f.chamadas[0].dados.vendedor, "Vendedor API")
  assert.equal(f.chamadas[0].dados.forma_pagamento, "avista")
  assert.equal(f.chamadas[0].dados.financiamento_id, null)
  assert.equal(f.chamadas[0].dados.consorcio_id, null)
  f.post.resolve(f.resposta); await Promise.all([primeiro, segundo])
  assert.equal(f.aplicacoes(), 1); f.runtime.unmount()
})
test("cliente embutido aceita nome único e conflito CPF aparece somente no toast", async () => {
  const f = fixtureFormulario(); await f.preparar()
  const botao = f.nos().find(no => no.type === "button" && typeof no.props.onClick === "function" && no.props.className?.includes("hover:underline"))
  botao.props.onClick(); await f.runtime.flush()
  const formulario = f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm")
  formulario.props.onChange({ nome: "Ana", cpf: "529.982.247-25", telefone: "34999990000", email: "" }, "nome"); await f.runtime.flush()
  const enviado = f.submit()
  assert.equal(f.chamadas[0].dados.cliente.nome, "Ana")
  assert.ok(!("cliente_id" in f.chamadas[0].dados))
  f.post.reject(new f.ApiError(409, "Já existe um cliente com este CPF.", { cpf: "CPF duplicado" }))
  await enviado; await f.runtime.flush()
  assert.equal(f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm").props.erros.cpf, undefined)
  assert.deepEqual(f.toasts, [{ titulo: "Não foi possível cadastrar o cliente", description: "Já existe um cliente com este CPF." }])
  assert.ok(!f.nos().some(no => no.type === "p" && no.props.children === "Já existe um cliente com este CPF."))
  f.runtime.unmount()
})
for (const forma of ["financiamento", "consorcio"]) test(`${forma} existente envia exclusivamente ID da API`, async () => {
  const f = fixtureFormulario(); await f.preparar()
  const icone = forma === "financiamento" ? "Landmark" : "Handshake"
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === icone)).props.onClick()
  await f.runtime.flush()
  if (forma === "financiamento") { f.botao("Usar existente").props.onClick(); await f.runtime.flush() }
  const select = f.controle(forma === "financiamento" ? "Financiamento vinculado" : "Cota contemplada")
  select.props.onChange({ target: { value: forma === "financiamento" ? "404" : "505" } }); await f.runtime.flush()
  const envio = f.submit()
  assert.equal(f.chamadas[0].dados.forma_pagamento, forma)
  assert.equal(f.chamadas[0].dados.financiamento_id, forma === "financiamento" ? 404 : null)
  assert.equal(f.chamadas[0].dados.consorcio_id, forma === "consorcio" ? 505 : null)
  f.post.resolve(f.resposta); await envio; f.runtime.unmount()
})
test("financiamento novo envia fração normalizada, sem forma ou valores derivados", async () => {
  const f = fixtureFormulario(); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick(); await f.runtime.flush()
  f.controle("Banco").props.onChange({ target: { value: "8" } })
  f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: formato.hojeISO(new Date(Date.now() + 86400000)) } }); await f.runtime.flush()
  const envio = f.submit()
  assert.equal(f.chamadas[0].rota, "/vendas/com-financiamento")
  assert.ok(!("forma_pagamento" in f.chamadas[0].dados))
  assert.equal(f.chamadas[0].dados.financiamento.taxa_mensal, 0.0189)
  assert.equal(f.chamadas[0].dados.financiamento.valor_veiculo, 100000)
  assert.equal(f.chamadas[0].dados.financiamento.banco_id, 8)
  assert.ok(!("banco" in f.chamadas[0].dados.financiamento))
  assert.ok(!("valor_parcela" in f.chamadas[0].dados.financiamento))
  f.post.resolve(f.resposta); await envio; f.runtime.unmount()
})
test("sucesso de POST da sessão anterior não publica dados nem indicadores", async () => {
  const f = fixtureFormulario(); await f.preparar()
  const envio = f.submit(); f.trocarSessao(); f.post.resolve(f.resposta); await envio
  assert.equal(f.aplicacoes(), 0)
})
test("GET antigo não vence filtro novo, retry ou invalidação após venda", async () => {
  const runtime = hooks(); const contexto = { revisao: 0 }; const pedidos = []
  const modulo = carregar("features/vendas/use-leitura-vendas.ts", { react: runtime.react, "./vendas-context": { useVendas: () => contexto } })
  const fetch = signal => { const pedido = { ...diferida(), signal }; pedidos.push(pedido); return pedido.promise }
  let chave = "primeiro"
  runtime.render(() => modulo.useLeituraVendas(chave, fetch))
  chave = "segundo"; runtime.render()
  assert.ok(pedidos[0].signal.aborted)
  pedidos[1].resolve(["novo"]); let estado = await runtime.flush()
  pedidos[0].resolve(["antigo"]); estado = await runtime.flush()
  assert.deepEqual(estado.dados, ["novo"])
  contexto.revisao++; estado = runtime.render()
  assert.equal(estado.dados, undefined)
  pedidos[2].reject(new Error("offline")); estado = await runtime.flush()
  assert.equal(estado.erro, "offline")
  estado.recarregar(); runtime.render(); pedidos[3].resolve(["retry"])
  assert.deepEqual((await runtime.flush()).dados, ["retry"])
  runtime.unmount(); assert.ok(pedidos[3].signal.aborted)
})
test("envelope cancela GET de indicadores sem repetir chamada e expira no logout", async () => {
  const runtime = hooks(); const pedido = diferida(); let quantidade = 0
  const modulo = carregar("features/vendas/vendas-context.tsx", { react: runtime.react, "@/api/sessao": sessao, "@/api": { indicadoresApi: { resumo: () => { quantidade++; return pedido.promise } } } })
  let estado = runtime.render(() => modulo.VendasProvider({ children: null })).props.value
  estado.aplicarVenda({ indicadores: { vendas_no_mes: 7 } }); estado = (await runtime.flush()).props.value
  pedido.resolve({ vendas_no_mes: 1 }); estado = (await runtime.flush()).props.value
  assert.equal(estado.indicadores.vendas_no_mes, 7)
  assert.equal(quantidade, 1)
  runtime.unmount(); assert.equal(estado.sessaoAtiva(), false)
})

for (const entrada of ["1,89", "1.89", "1.234567"]) test(`entrada real de taxa ${entrada} mantém a magnitude no POST`, async () => {
  const f = fixtureFormulario(); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick()
  await f.runtime.flush()
  f.controle("Taxa mensal").props.onChange({ target: { value: entrada } })
  f.controle("Banco").props.onChange({ target: { value: "8" } })
  f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: formato.hojeISO(new Date(Date.now() + 86400000)) } })
  await f.runtime.flush()
  assert.equal(f.controle("Taxa mensal").props.value, entrada)
  const envio = f.submit()
  assert.equal(f.chamadas[0].dados.financiamento.taxa_mensal, entrada === "1.234567" ? 0.012346 : 0.0189)
  f.post.resolve(f.resposta); await envio; f.runtime.unmount()
})
for (const entrada of ["1,8.9", "1.234,56", "abc", ""]) test(`taxa inválida ${JSON.stringify(entrada)} não dispara POST`, async () => {
  const f = fixtureFormulario(); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick()
  await f.runtime.flush()
  f.controle("Taxa mensal").props.onChange({ target: { value: entrada } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0)
  assert.equal(f.controle("Taxa mensal").props.value, entrada)
  assert.equal(f.field("Taxa mensal").props.erro, "Informe uma taxa válida.")
  f.runtime.unmount()
})
test("digitação progressiva com ponto mantém o separador decimal", async () => {
  const f = fixtureFormulario(); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick()
  await f.runtime.flush()
  for (const entrada of ["1", "1.", "1.8", "1.89"]) {
    f.controle("Taxa mensal").props.onChange({ target: { value: entrada } }); await f.runtime.flush()
    assert.equal(f.controle("Taxa mensal").props.value, entrada)
  }
  f.runtime.unmount()
})
test("409 vendido invalida leituras e limpa veículo sem publicar indicadores ou reenviar POST", async () => {
  const f = fixtureFormulario(); await f.preparar()
  const envio = f.submit()
  f.post.reject(new f.ApiError(409, "Este veículo já foi vendido."))
  await envio; await f.runtime.flush()
  assert.equal(f.invalidacoes(), 1)
  assert.equal(f.aplicacoes(), 0)
  assert.equal(f.chamadas.length, 1)
  assert.equal(f.field("Veículo").props.erro, "Este veículo já foi vendido.")
  const seletor = arvore(f.field("Veículo")).find(no => no.type === "Button")
  assert.ok(arvore(seletor).some(no => no.props?.children === "Escolher veículo"))
  f.runtime.unmount()
})
test("Card 129: venda bloqueia retroatividade e acréscimo acima dos valores da API", async () => {
  const f = fixtureFormulario({ configuracoes: { comercial: { limite_desconto: 5, venda_dias_retroativos: 0, venda_acrescimo_maximo: 2.75 }, financeiro: { prazo_primeira_parcela: 1 } } }); await f.preparar()
  f.controle("Valor da venda").props.onChange({ target: { value: "10275001" } })
  f.controle("Data").props.onChange({ target: { value: "2020-01-01" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0)
  assert.match(f.field("Valor da venda").props.erro, /2,75/)
  assert.match(f.field("Data").props.erro, /0 dias/)
  f.controle("Valor da venda").props.onChange({ target: { value: "10275000" } })
  f.controle("Data").props.onChange({ target: { value: formato.hojeISO() } }); await f.runtime.flush()
  const envio = f.submit(); assert.equal(f.chamadas.length, 1); f.post.resolve(f.resposta); await envio; f.runtime.unmount()
})

test("Card 129: venda com novo financiamento valida primeira parcela no prazo da API", async () => {
  const f = fixtureFormulario({ configuracoes: { comercial: { limite_desconto: 5, venda_dias_retroativos: 30, venda_acrescimo_maximo: 10 }, financeiro: { prazo_primeira_parcela: 1 } } }); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick(); await f.runtime.flush()
  f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: formato.hojeISO() } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0); assert.match(f.field("Vencimento da 1ª parcela").props.erro, /depois de hoje/)
  const regras = carregar("lib/validacoes-cadastro.ts")
  f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: regras.somarDiasISO(formato.hojeISO(), 2) } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0); assert.match(f.field("Vencimento da 1ª parcela").props.erro, /1 dias/)
  f.runtime.unmount()
})

for (const forma of ["avista", "financiamento", "consorcio"]) test(`erro de forma em ${forma} aparece uma vez no grupo comum`, async () => {
  const f = fixtureFormulario(); await f.preparar()
  if (forma !== "avista") {
    const icone = forma === "financiamento" ? "Landmark" : "Handshake"
    f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === icone)).props.onClick()
    await f.runtime.flush()
    if (forma === "financiamento") { f.controle("Banco").props.onChange({ target: { value: "8" } }); f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: formato.hojeISO(new Date(Date.now() + 86400000)) } }); await f.runtime.flush() }
    if (forma === "consorcio") {
      f.controle("Cota contemplada").props.onChange({ target: { value: "505" } }); await f.runtime.flush()
    }
  }
  const envio = f.submit()
  f.post.reject(new f.ApiError(422, "Falha ao validar", { forma_pagamento: "Forma inválida" }))
  await envio; await f.runtime.flush()
  assert.equal(f.nos().filter(no => no.type === "p" && no.props.children === "Forma inválida").length, 1)
  assert.ok(f.nos().some(no => no.props?.children === "Falha ao validar"))
  f.runtime.unmount()
})

test("cliente HTTP e listener real do App ignoram 401 de A após login B, mas encerram B no 401 atual", async () => {
  const janela = new EventTarget()
  janela.location = { hash: "#/vendas" }
  const antigo = diferida(); const atual = diferida()
  let logoutPendente
  let logouts = 0
  const usuario = id => ({ id, funcionario_id: id, nome: `Conta ${id}`, email: `${id}@teste.com`, perfil: "vendedor", ativo: true })
  const fetch = async url => {
    if (url.endsWith("/auth/eu")) return Response.json(usuario(1))
    if (url.endsWith("/auth/login")) return Response.json(usuario(2))
    if (url.endsWith("/auth/logout")) { logouts++; return logoutPendente ? logoutPendente.promise : new Response(null, { status: 204 }) }
    if (url.endsWith("/vendas/antiga")) return antigo.promise
    if (url.endsWith("/vendas/atual")) return atual.promise
    throw new Error(`Rota inesperada: ${url}`)
  }
  const client = carregar("api/client.ts", { "./sessao": sessao }, { fetch, window: janela, document: { cookie: "" } })
  const auth = carregar("api/auth.ts", { "./client": client })
  const runtimeAuth = hooks()
  const moduloAuth = carregar("auth-context.tsx", {
    react: runtimeAuth.react, "@/api": { ...client, ...auth }, "@/api/sessao": sessao,
  }, { window: janela })
  let estadoAuth
  runtimeAuth.render(() => {
    const no = moduloAuth.AuthProvider({ children: null })
    estadoAuth = no?.props.value
    return no
  })
  await runtimeAuth.flush()
  assert.equal(estadoAuth.usuario.id, 1)
  const runtimeApp = hooks()
  const app = carregar("App.tsx", {
    react: runtimeApp.react, "@/api": client, "@/app-context": { AppProvider: "AppProvider" },
    "@/auth-context": { AuthProvider: "AuthProvider", useAuth: () => estadoAuth },
  }, { window: janela })
  runtimeApp.render(() => {
    const aplicacao = arvore(app.default()).find(no => typeof no.type === "function" && no.type.name === "AplicacaoAutenticada")
    return aplicacao.type()
  })
  const postA = client.api.post("/vendas/antiga", {})
  const rejeicaoA = assert.rejects(postA, erro => erro.status === 401)
  await estadoAuth.sair(); await runtimeAuth.flush()
  await estadoAuth.entrar("b@teste.com", "senha"); await runtimeAuth.flush(); runtimeApp.render()
  assert.equal(estadoAuth.usuario.id, 2)
  antigo.resolve(Response.json({ erro: "Sessão A expirada" }, { status: 401 }))
  await rejeicaoA; await runtimeAuth.flush()
  assert.equal(logouts, 1)
  assert.equal(estadoAuth.usuario.id, 2)
  const postB = client.api.post("/vendas/atual", {})
  const rejeicaoB = assert.rejects(postB, erro => erro.status === 401)
  atual.resolve(Response.json({ erro: "Sessão B expirada" }, { status: 401 }))
  await rejeicaoB; await runtimeAuth.flush()
  assert.equal(logouts, 2)
  assert.equal(estadoAuth.autenticado, false)
  // Relogar a mesma conta também aguarda a confirmação do logout anterior.
  await estadoAuth.entrar("b@teste.com", "senha"); await runtimeAuth.flush()
  logoutPendente = diferida()
  const saidaAntiga = estadoAuth.sair()
  assert.equal((await estadoAuth.entrar("b@teste.com", "senha")).sucesso, false); await runtimeAuth.flush()
  logoutPendente.resolve(new Response(null, { status: 204 })); await saidaAntiga; await runtimeAuth.flush()
  assert.equal(estadoAuth.autenticado, false)
  await estadoAuth.entrar("b@teste.com", "senha"); await runtimeAuth.flush()
  assert.equal(estadoAuth.usuario.id, 2)
  runtimeApp.unmount(); runtimeAuth.unmount()
})

test("invalidação independente preserva indicadores e faz o Estoque consultar a API novamente", async () => {
  const runtimeProvider = hooks()
  const provider = carregar("features/vendas/vendas-context.tsx", {
    react: runtimeProvider.react, "@/api/sessao": sessao,
    "@/api": { indicadoresApi: { resumo: async () => ({ vendas_no_mes: 7 }) } },
  })
  let contexto
  runtimeProvider.render(() => { contexto = provider.VendasProvider({ children: null }).props.value; return contexto })
  await runtimeProvider.flush()
  const runtime = hooks(); let consultas = 0
  const dados = { itens: [], total: 0, resumo: { valor_em_estoque: 0, por_status: { disponivel: 0, reservado: 0, vendido: 0 } } }
  const modulo = carregar("features/estoque/estoque-page.tsx", {
    react: runtime.react,
    "@/lib/opcoes": carregar("lib/opcoes.ts"),
    "@/api": { veiculosApi: { listar: async () => { consultas++; return dados }, marcas: async () => [] }, reservasApi: { listar: async () => [] } },
    "@/app-context": { useApp: () => ({ setBuscaEstoque() {} }) },
    "@/auth-context": { useAuth: () => ({ usuario: { perfil: "vendedor" } }) },
    "@/features/vendas/vendas-context": { useVendas: () => contexto },
    "@/lib/format": formato, "@/lib/utils": { cn: () => "" }, sonner: { toast: { error() {} } },
    "./excluir-dialog": {}, "./quadro-view": {}, "./veiculo-detalhes-sheet": {}, "./veiculo-sheet": {},
    "./reserva-dialog": {}, "./cancelar-reserva-dialog": {}, "./reserva-helpers": {},
  })
  runtime.render(() => modulo.EstoquePage()); await runtime.flush()
  assert.equal(consultas, 2)
  contexto.invalidarLeituras(); await runtimeProvider.flush()
  runtime.render(); await runtime.flush()
  assert.equal(consultas, 4)
  assert.equal(contexto.indicadores.vendas_no_mes, 7)
  runtime.unmount(); runtimeProvider.unmount()
})

test("Estoque lê as reservas antes dos veículos, para não mostrar reservado sem reserva na virada do dia", async () => {
  const runtime = hooks(); let consultas = 0
  const reservas = diferida()
  const dados = { itens: [], total: 0, resumo: { valor_em_estoque: 0, por_status: { disponivel: 0, reservado: 0, vendido: 0 } } }
  const modulo = carregar("features/estoque/estoque-page.tsx", {
    react: runtime.react,
    "@/lib/opcoes": carregar("lib/opcoes.ts"),
    "@/api": { veiculosApi: { listar: async () => { consultas++; return dados }, marcas: async () => [] }, reservasApi: { listar: () => reservas.promise } },
    "@/app-context": { useApp: () => ({ setBuscaEstoque() {} }) },
    "@/auth-context": { useAuth: () => ({ usuario: { perfil: "admin" } }) },
    "@/features/vendas/vendas-context": { useVendas: () => ({ revisao: 0 }) },
    "@/lib/format": formato, "@/lib/utils": { cn: () => "" }, sonner: { toast: { error() {} } },
    "./excluir-dialog": {}, "./quadro-view": {}, "./veiculo-detalhes-sheet": {}, "./veiculo-sheet": {},
    "./reserva-dialog": {}, "./cancelar-reserva-dialog": {}, "./reserva-helpers": {},
  })
  runtime.render(() => modulo.EstoquePage()); await runtime.flush()
  assert.equal(consultas, 0, "veículos esperam GET /api/reservas")
  reservas.resolve([]); await runtime.flush()
  assert.equal(consultas, 2)
  runtime.unmount()
})

test("provider rejeita sucesso antigo desde o início da transição, antes do unmount", async () => {
  const runtime = hooks()
  const modulo = carregar("features/vendas/vendas-context.tsx", {
    react: runtime.react, "@/api/sessao": sessao,
    "@/api": { indicadoresApi: { resumo: async () => ({ vendas_no_mes: 3 }) } },
  })
  let contexto = runtime.render(() => modulo.VendasProvider({ children: null })).props.value
  contexto = (await runtime.flush()).props.value
  sessao.iniciarTransicaoDeSessao()
  assert.equal(contexto.sessaoAtiva(), false)
  contexto.aplicarVenda({ indicadores: { vendas_no_mes: 99 } }); contexto.invalidarLeituras()
  contexto = (await runtime.flush()).props.value
  assert.equal(contexto.indicadores.vendas_no_mes, 3)
  assert.equal(contexto.revisao, 0)
  runtime.unmount()
})

test("textos da página distinguem loading, indisponibilidade e vazio confirmado", () => {
  const runtime = hooks()
  let estado = { carregando: true }
  let historico = { carregando: true }
  const modulo = carregar("features/vendas/vendas-page.tsx", {
    react: runtime.react, "@/api": { vendasApi: {} }, "@/auth-context": { useAuth: () => ({ usuario: { perfil: "vendedor" } }) },
    "@/app-context": { useApp: () => ({}) }, "./venda-contrato": contrato, "./venda-detalhes-sheet": {},
    "./use-leitura-vendas": { useLeituraVendas: chave => chave === "historico-vendas" ? historico : estado },
    "./vendas-context": { useVendas: () => ({}) }, "@/lib/format": formato, "@/lib/utils": { cn: () => "" },
  })
  const textos = () => arvore(runtime.render(() => modulo.VendasPage())).flatMap(no => [no.props?.children, no.props?.detalhe, no.props?.valor]).filter(v => typeof v === "string").join(" ")
  assert.ok(textos().includes("Carregando"))
  assert.ok(!textos().includes("Nenhuma venda registrada"))
  estado = { carregando: false, erro: "offline" }; historico = { carregando: false, erro: "offline" }
  assert.ok(textos().includes("Indisponível"))
  assert.ok(!textos().includes("Nenhuma venda registrada"))
  estado = { carregando: false, dados: [] }; historico = { carregando: true }
  assert.ok(textos().includes("Carregando histórico"))
  assert.ok(!textos().includes("Nenhuma venda registrada"))
  historico = { carregando: false, erro: "offline" }
  assert.ok(textos().includes("Histórico indisponível"))
  historico = { carregando: false, dados: [] }
  assert.ok(textos().includes("Nenhuma venda registrada"))
  runtime.unmount()
})

test("Enter nos inputs de edição bloqueia o submit implícito; cmdk e botão preservam teclado", async () => {
  const f = fixtureFormulario(); await f.preparar()
  const form = () => f.nos().find(no => no.type === "form")
  const tecla = (tagName, { key = "Enter", cmdk = false, type = "text", composing = false, prevented = false } = {}) => {
    const evento = {
      key, defaultPrevented: prevented, nativeEvent: { isComposing: composing },
      target: { tagName, closest: seletor => cmdk && seletor === "[cmdk-root]" ? {} : null, getAttribute: () => type },
      preventDefault() { this.defaultPrevented = true },
    }
    form().props.onKeyDown(evento)
    return evento
  }
  // Sem preventDefault o navegador pode acionar o submit implícito do form válido.
  for (const type of ["text", "email", "tel", "number", "date"]) {
    const evento = tecla("INPUT", { type })
    if (!evento.defaultPrevented) await f.submit()
    assert.equal(evento.defaultPrevented, true)
  }
  assert.equal(f.chamadas.length, 0)
  for (const key of ["Tab", " ", "Escape", "ArrowDown"]) assert.equal(tecla("INPUT", { key }).defaultPrevented, false)
  assert.equal(tecla("INPUT", { composing: true }).defaultPrevented, false)
  assert.equal(tecla("SELECT").defaultPrevented, false)
  assert.equal(tecla("INPUT", { cmdk: true }).defaultPrevented, false)
  assert.equal(tecla("INPUT", { cmdk: true, prevented: true }).defaultPrevented, true)
  const cliente = f.nos().find(no => no.type === "CommandItem" && no.props.value === "Cliente API 52998224725")
  cliente.props.onSelect(); await f.runtime.flush()
  assert.equal(tecla("BUTTON", { type: "submit" }).defaultPrevented, false)
  const envio = f.submit(); const duplicado = f.submit()
  assert.equal(f.chamadas.length, 1)
  f.post.resolve(f.resposta); await Promise.all([envio, duplicado])
  f.runtime.unmount()
})

for (const campo of ["nome", "cpf", "telefone", "email"]) test(`editar ${campo} limpa somente seu erro inline e preserva máscaras`, async () => {
  const f = fixtureFormulario(); await f.preparar()
  f.nos().find(no => no.type === "button" && no.props.className?.includes("hover:underline")).props.onClick()
  await f.runtime.flush()
  const formularioCliente = f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm")
  if (formularioCliente) { formularioCliente.props.onChange({ ...formularioCliente.props.dados, nome: "Ana Silva" }, "nome"); await f.runtime.flush() }
  const envio = f.submit()
  const campos = { "cliente.nome": "Nome inválido", "cliente.cpf": "CPF inválido", "cliente.telefone": "Telefone inválido", "cliente.email": "Email inválido" }
  f.post.reject(new f.ApiError(422, "Confira os dados", campos)); await envio; await f.runtime.flush()
  const filho = () => f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm")
  const rotulos = { nome: "Nome completo", cpf: "CPF", telefone: "Telefone com DDD", email: "E-mail (opcional)" }
  const field = arvore(filho().type(filho().props)).find(no => no.type === "Field" && no.props.label === rotulos[campo])
  const input = arvore(field).find(no => no.type === "Input")
  const valores = { nome: "Ana Silva", cpf: "52998224725", telefone: "34999990000", email: "ana@teste.com" }
  input.props.onChange({ target: { value: valores[campo] } }); await f.runtime.flush()
  assert.equal(filho().props.erros[campo], undefined)
  for (const outro of Object.keys(rotulos).filter(chave => chave !== campo)) assert.equal(filho().props.erros[outro], campos[`cliente.${outro}`])
  assert.equal(filho().props.dados[campo], campo === "cpf" ? formato.mascaraCPF(valores[campo]) : campo === "telefone" ? formato.mascaraTelefone(valores[campo]) : valores[campo])
  assert.equal(f.chamadas.length, 1)
  f.runtime.unmount()
})

test("FIN-02 ciclo: novo submit localmente inválido preserva erros independentes do cliente", async () => {
  const pedidos = []
  const f = fixtureFormulario({ enviar() { const p = diferida(); pedidos.push(p); return p.promise } }); await f.preparar()
  f.nos().find(no => no.type === "button" && no.props.className?.includes("hover:underline")).props.onClick()
  await f.runtime.flush()
  const formularioCliente = f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm")
  if (formularioCliente) { formularioCliente.props.onChange({ ...formularioCliente.props.dados, nome: "Ana Silva" }, "nome"); await f.runtime.flush() }
  const envio = f.submit()
  pedidos[0].reject(new f.ApiError(422, "Confira os dados", { "cliente.cpf": "CPF recusado", "cliente.email": "E-mail recusado" }))
  await envio; await f.runtime.flush()
  const cliente = () => f.nos().find(no => typeof no.type === "function" && no.type.name === "ClienteDaVendaForm")
  f.controle("Valor da venda").props.onChange({ target: { value: "" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(cliente().props.erros.cpf, "CPF recusado"); assert.equal(cliente().props.erros.email, "E-mail recusado")
  assert.equal(f.chamadas.length, 1)
  f.controle("Valor da venda").props.onChange({ target: { value: "10000000" } }); await f.runtime.flush()
  assert.equal(cliente().props.erros.cpf, "CPF recusado")
  const segundo = f.submit(); await f.runtime.flush(); assert.equal(f.chamadas.length, 2)
  assert.equal(cliente().props.erros.cpf, "CPF recusado")
  pedidos[1].reject(new f.ApiError(422, "Confira os dados", { "cliente.email": "E-mail recusado" })); await segundo; await f.runtime.flush()
  assert.equal(cliente().props.erros.cpf, "CPF recusado")
  const cpf = arvore(cliente().type(cliente().props)).find(no => no.type === "Field" && no.props.label === "CPF")
  arvore(cpf).find(no => no.type === "Input").props.onChange({ target: { value: "11144477735" } }); await f.runtime.flush()
  assert.equal(cliente().props.erros.cpf, undefined); assert.equal(cliente().props.erros.email, "E-mail recusado")
  const email = arvore(cliente().type(cliente().props)).find(no => no.type === "Field" && no.props.label === "E-mail (opcional)")
  arvore(email).find(no => no.type === "Input").props.onChange({ target: { value: "qa@example.test" } }); await f.runtime.flush()
  assert.equal(cliente().props.erros.email, undefined)
  for (const [label, value] of [["Nome completo", "Cliente QA"], ["Telefone com DDD", "11900000000"]]) {
    const campo = arvore(cliente().type(cliente().props)).find(no => no.type === "Field" && no.props.label === label)
    arvore(campo).find(no => no.type === "Input").props.onChange({ target: { value } }); await f.runtime.flush()
  }
  const terceiro = f.submit(); pedidos[2].resolve(f.resposta); await terceiro; await f.runtime.flush()
  assert.equal(f.aplicacoes(), 1); assert.equal(f.chamadas.length, 3)
  f.runtime.unmount()
})

test("duplicidade CPF remove apenas o mapeamento de conflito; validação CPF continua inline", () => {
  assert.deepEqual(contrato.errosDaVenda({ cpf: "Duplicado", "cliente.cpf": "Duplicado", "cliente.email": "Inválido" }, true, true), { "cliente.email": "Inválido" })
  assert.equal(contrato.errosDaVenda({ cpf: "CPF inválido" }, true)["cliente.cpf"], "CPF inválido")
})

test("ausência de cota usa texto de compatibilidade sem afirmar validação local de crédito", async () => {
  const f = fixtureFormulario({ cotas: [] }); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Handshake")).props.onClick()
  await f.runtime.flush()
  assert.equal(f.field("Cota contemplada").props.dica, "Não há cota contemplada compatível para este cliente e veículo.")
  f.runtime.unmount()
})

test("venda de veículo reservado: cliente da reserva vem selecionado e outro cliente mostra o 409 da API no campo", async () => {
  const reserva = { id: 9, status: "ativa", valida_ate: "2026-11-24", dias_restantes: 7, valor_sinal: 1500, vendedor_id: 303, vendedor: "Vendedor API", veiculo: { id: 101 }, cliente: { id: 202, nome: "Cliente API" } }
  const mensagem = "Este veículo está reservado para outro cliente até 24/11/2026."
  const f = fixtureFormulario({ statusVeiculo: "reservado", reservas: [reserva], enviar: async () => { throw new f.ApiError(409, mensagem, { cliente_id: mensagem }) } })
  await f.runtime.flush(); await f.runtime.flush()
  assert.deepEqual(f.leiturasReserva, [{ status: "ativa", veiculo_id: 101 }])
  const aviso = f.nos().find(no => no.type === "p" && no.props.role === "status" && String(no.props.children).startsWith("Reservado para Cliente API"))
  assert.ok(aviso, "mostra para quem o veículo está reservado")
  f.controle("Valor da venda").props.onChange({ target: { value: "10000000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 1)
  assert.equal(f.chamadas[0].dados.cliente_id, 202, "envia o cliente da reserva pré-selecionado")
  assert.equal(f.field("Cliente existente").props.erro, mensagem)
  assert.equal(f.toasts.at(-1).description, mensagem)
  f.runtime.unmount()
})

test("409 sem campos não vai para o campo do cliente: o campo vem de ApiError.campos, não do texto", async () => {
  const reserva = { id: 9, status: "ativa", valida_ate: "2026-11-24", dias_restantes: 7, valor_sinal: 1500, vendedor_id: 303, vendedor: "Vendedor API", veiculo: { id: 101 }, cliente: { id: 202, nome: "Cliente API" } }
  const mensagem = "Este veículo está reservado para outro cliente até 24/11/2026."
  const f = fixtureFormulario({ statusVeiculo: "reservado", reservas: [reserva], enviar: async () => { throw new f.ApiError(409, mensagem) } })
  await f.runtime.flush(); await f.runtime.flush()
  f.controle("Valor da venda").props.onChange({ target: { value: "10000000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.field("Cliente existente").props.erro, undefined)
  assert.equal(f.toasts.at(-1).description, mensagem, "a mensagem continua no toast")
  f.runtime.unmount()
})

test("venda de veículo reservado: a pré-seleção vale uma vez; trocar o cliente depois é respeitado", async () => {
  const reserva = { id: 9, status: "ativa", valida_ate: "2026-11-24", dias_restantes: 7, valor_sinal: 1500, vendedor_id: 303, vendedor: "Vendedor API", veiculo: { id: 101 }, cliente: { id: 202, nome: "Cliente API" } }
  const f = fixtureFormulario({ statusVeiculo: "reservado", reservas: [reserva], outrosClientes: [{ id: 203, nome: "Outro Cliente", cpf: "16899535009" }], enviar: async () => { throw new f.ApiError(409, "x", { cliente_id: "x" }) } })
  await f.runtime.flush(); await f.runtime.flush()
  f.nos().find(no => no.type === "CommandItem" && no.props.value === "Outro Cliente 16899535009").props.onSelect()
  await f.runtime.flush(); await f.runtime.flush()
  f.controle("Valor da venda").props.onChange({ target: { value: "10000000" } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas[0].dados.cliente_id, 203, "envia o cliente que a pessoa escolheu depois da pré-seleção")
  assert.equal(f.field("Cliente existente").props.erro, "x", "o 409 com campos.cliente_id aparece no campo do cliente")
  f.runtime.unmount()
})

test("venda de veículo disponível não consulta reservas", async () => {
  const f = fixtureFormulario(); await f.preparar()
  assert.deepEqual(f.leiturasReserva, [])
  f.runtime.unmount()
})

test("venda com financiamento novo escolhe banco parceiro ativo e mostra a 1ª parcela do servidor", async () => {
  const simulacao = { parcela: 2000, primeira_parcela_com_desconto: 1900, desconto_primeira_parcela: 5 }
  const f = fixtureFormulario({ simulacao }); await f.preparar()
  f.nos().find(no => no.type === "button" && arvore(no).some(child => child.type === "Landmark")).props.onClick(); await f.runtime.flush()
  assert.deepEqual(f.leiturasParceiros, [{ tipo: "banco", ativo: true }])
  assert.equal(f.controle("Banco").type, "select")
  assert.deepEqual(arvore(f.controle("Banco")).filter(no => no.type === "option").map(no => no.props.value), ["", 8])
  const resumo = f.nos().find(no => no.type === "ResumoPrimeiraParcela")
  assert.equal(resumo.props.primeira, 1900)
  assert.equal(resumo.props.demais, 2000)
  assert.equal(resumo.props.instituicao, "banco")
  f.controle("Vencimento da 1ª parcela").props.onChange({ target: { value: formato.hojeISO(new Date(Date.now() + 86400000)) } }); await f.runtime.flush()
  await f.submit(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0, "sem banco não envia")
  assert.equal(f.field("Banco").props.erro, "Selecione o banco parceiro.")
  f.runtime.unmount()
})

test("venda à vista não consulta parceiros", async () => {
  const f = fixtureFormulario(); await f.preparar()
  assert.deepEqual(f.leiturasParceiros, [])
  f.runtime.unmount()
})
