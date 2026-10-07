import test from "node:test"
import assert from "node:assert/strict"
import { defaultFilter } from "cmdk"
import { hooks, carregar, arvore, texto, diferida, janela } from "./helpers/harness.mjs"

const veiculo = id => ({ id, marca: "Marca API", modelo: `Modelo ${id}`, placa: "ABC1D23", ano: 2025, preco: 95000, status: "disponivel" })
function fixture(perfil = "vendedor") {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), requests = [], timers = [], window = janela()
  const rotas = carregar("app-context.tsx", { react: hooks().react, "@/auth-context": {} })
  let usuario = { id: 1, perfil }, aberta = true
  const navegar = [], buscasEstoque = []
  const modulo = carregar("components/command-palette.tsx", {
    react: runtime.react, "@/api": { veiculosApi: { listar: (filtro, signal) => { const pedido = diferida(); requests.push({ filtro, signal, ...pedido }); return pedido.promise } } },
    "@/api/sessao": sessao, "@/lib/opcoes": carregar("lib/opcoes.ts"), "@/lib/format": { moedaCurta: n => String(n) },
    "@/auth-context": { useAuth: () => ({ usuario }) },
    "@/app-context": { ROTAS: rotas.ROTAS, useApp: () => ({ paleta: aberta, setPaleta: v => { aberta = v }, rotasPermitidas: rotas.rotasDoPerfil(usuario.perfil), navegar: r => navegar.push(r), setNovoVeiculo() {}, setVenda() {}, setNovoCliente() {}, setNovoLancamento() {}, setSimulador() {}, setBuscaEstoque: busca => buscasEstoque.push(busca) }) },
    "@/components/theme-provider": { useTheme: () => ({ temaResolvido: "light", setTema() {} }) },
  }, { window, setTimeout: fn => { const item = { fn, cancelado: false }; timers.push(item); return item }, clearTimeout: timer => { timer.cancelado = true } })
  runtime.render(() => modulo.CommandPalette())
  return { runtime, sessao, requests, navegar, buscasEstoque, async tree() { return runtime.flush() }, async disparar() { for (const timer of timers.splice(0)) if (!timer.cancelado) timer.fn(); return runtime.flush() }, abrir: valor => { aberta = valor; runtime.render() }, usuario: valor => { usuario = valor; runtime.render() } }
}

for (const [placa, esperado] of [["ABC1D23", "ABC1D23"], [" ABC1D23 ", "ABC1D23"], [null, "Corolla"], ["", "Corolla"], ["   ", "Corolla"]]) test(`seleção de veículo com placa ${JSON.stringify(placa)} encaminha ${esperado} ao Estoque`, async () => {
  const f = fixture(); await f.disparar()
  assert.equal(f.requests.length, 1); assert.equal(f.requests[0].filtro, undefined)
  const real = { ...veiculo(8), marca: "Toyota", modelo: "Corolla", placa }
  f.requests[0].resolve({ itens: [real], total: 1 })
  const tree = await f.tree()
  arvore(tree).find(no => no.type === "CommandItem" && no.props.value?.startsWith("Toyota Corolla")).props.onSelect()
  assert.deepEqual(f.buscasEstoque, [esperado])
  assert.deepEqual(f.navegar, ["estoque"])
  await f.tree(); await f.disparar(); assert.equal(f.requests.length, 1)
  f.runtime.unmount()
})

test("paleta consulta veículos reais somente aberta; loading, vazio e erro/retry têm estados distintos", async () => {
  const f = fixture(); assert.match(texto(await f.tree()), /Carregando veículos/)
  await f.disparar(); assert.equal(f.requests.length, 1); f.requests[0].resolve({ itens: [], total: 0 })
  assert.match(texto(await f.tree()), /Nenhum veículo encontrado/)
  arvore(await f.tree()).find(no => no.type === "CommandInput").props.onValueChange("Marca")
  await f.tree(); await f.disparar(); assert.equal(f.requests.length, 1)
  assert.equal(f.requests[0].filtro, undefined)
  f.abrir(false); await f.tree(); f.abrir(true); await f.disparar()
  f.requests[1].reject(new Error("API indisponível")); let tree = await f.tree()
  assert.match(texto(tree), /API indisponível/); assert.doesNotMatch(texto(tree), /Nenhum veículo encontrado/)
  arvore(tree).find(no => no.type === "button").props.onClick(); await f.tree(); await f.disparar()
  f.requests[2].resolve({ itens: [veiculo(7)], total: 1 }); tree = await f.tree()
  assert.match(texto(tree), /Modelo 7/)
  f.abrir(false); await f.disparar(); assert.equal(f.requests.length, 3)
  f.runtime.unmount()
})

test("digitação reutiliza lista; fechamento/reabertura e sessão anterior não publicam veículos obsoletos", async () => {
  const f = fixture(); await f.disparar()
  arvore(await f.tree()).find(no => no.type === "CommandInput").props.onValueChange("Nova")
  await f.tree(); await f.disparar(); assert.equal(f.requests.length, 1)
  f.abrir(false); await f.tree(); assert.equal(f.requests[0].signal.aborted, true)
  f.abrir(true); await f.disparar()
  f.requests[1].resolve({ itens: [veiculo(2)] }); await f.tree(); f.requests[0].resolve({ itens: [veiculo(1)] })
  assert.doesNotMatch(texto(await f.tree()), /Modelo 1/)
  f.abrir(false); await f.tree(); f.abrir(true)
  assert.doesNotMatch(texto(await f.tree()), /Modelo 2/)
  await f.disparar(); f.sessao.iniciarTransicaoDeSessao(); f.usuario({ id: 2, perfil: "admin" }); await f.disparar()
  f.requests[2].resolve({ itens: [veiculo(3)] }); f.requests[3].resolve({ itens: [veiculo(4)] })
  assert.match(texto(await f.tree()), /Modelo 4/); assert.doesNotMatch(texto(await f.tree()), /Modelo 3/)
  f.runtime.unmount()
})

test("filtro cmdk instalado encontra marca/modelo combinados, placa, ano e status sem novo HTTP", async () => {
  const f = fixture(); await f.disparar()
  const real = { ...veiculo(8), marca: "Toyota", modelo: "Corolla" }
  f.requests[0].resolve({ itens: [real], total: 1 }); await f.tree()
  for (const busca of ["Toyota", "Corolla", "Toyota Corolla", "ABC1D23", "2025", "Disponível", "Corolla 2025", "Toyota Disponível", "inexistente"]) {
    arvore(await f.tree()).find(no => no.type === "CommandInput").props.onValueChange(busca)
    const tree = await f.tree()
    const valores = arvore(tree).filter(no => no.type === "CommandItem" && no.props.value?.startsWith("Toyota Corolla")).map(no => no.props.value)
    assert.equal(valores.filter(valor => defaultFilter(valor, busca) > 0).length, busca === "inexistente" ? 0 : 1, busca)
    await f.disparar(); assert.equal(f.requests.length, 1)
  }
  f.runtime.unmount()
})

for (const perfil of ["admin", "gerente", "vendedor"]) test(`paleta ${perfil}: preserva Estoque e oferece somente ações/rotas permitidas`, async () => {
  const f = fixture(perfil), tree = await f.tree(), conteudo = texto(tree)
  assert.match(conteudo, /Estoque/)
  if (perfil === "vendedor") {
    assert.doesNotMatch(conteudo, /Funcionários|Relatórios|Gestão Financeira|Novo lançamento no caixa|Cadastrar veículo/)
  } else assert.match(conteudo, /Novo lançamento no caixa/)
  arvore(tree).find(no => no.type === "CommandItem" && no.props.value === "tela Estoque").props.onSelect()
  assert.deepEqual(f.navegar, ["estoque"]); f.runtime.unmount()
})

test("hash proibido e mudança de perfil resolvem rota segura antes de renderizar filhos", async () => {
  const runtime = hooks(), window = janela(); window.location.hash = "#/financeiro"
  let usuario = { perfil: "vendedor" }
  const modulo = carregar("app-context.tsx", { react: runtime.react, "@/auth-context": { useAuth: () => ({ usuario }) } }, { window })
  let tree = runtime.render(() => modulo.AppProvider({ children: "Conteúdo" }))
  assert.equal(tree.props.value.rota, "visao-geral")
  assert.equal(window.location.hash, "/visao-geral")
  usuario = { perfil: "admin" }; runtime.render(); await runtime.flush()
  tree = await runtime.flush(); tree.props.value.navegar("financeiro"); tree = await runtime.flush()
  assert.equal(tree.props.value.rota, "financeiro")
  usuario = { perfil: "vendedor" }; tree = runtime.render()
  assert.equal(tree.props.value.rota, "visao-geral")
  assert.equal(tree.props.value.podeAcessar("estoque"), true)
  assert.equal(tree.props.value.podeAcessar("financeiro"), false)
  runtime.unmount()
})
