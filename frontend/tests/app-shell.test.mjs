import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida, janela } from "./helpers/harness.mjs"

test("shell usa indicadores/clientes reais, omite números desconhecidos e remove ambas as restaurações", async () => {
  const runtime = hooks(), resumo = { dados: [], carregando: false }, clientes = { total: 8 }, vendas = { indicadores: { veiculos_em_estoque: 23, vendas_no_mes: 6, reservados: 2 }, erroIndicadores: null }
  const modulo = carregar("components/app-shell.tsx", {
    react: runtime.react, "./use-contagem-clientes": { useContagemClientes: () => clientes },
    "@/app-context": { ROTAS: { estoque: { titulo: "Estoque" }, clientes: { titulo: "Clientes" }, vendas: { titulo: "Vendas" } }, useApp: () => ({ rota: "estoque", rotasPermitidas: ["estoque", "clientes", "vendas"] }) },
    "@/auth-context": { useAuth: () => ({ usuario: { id: 1, perfil: "admin", nome: "Real" } }) },
    "@/components/theme-provider": { useTheme: () => ({ tema: "light" }) },
    "@/features/financiamentos/use-financiamentos": { FinanciamentosProvider: "FinanciamentosProvider", useFinanciamentos: () => resumo },
    "@/features/financeiro/resumo-financeiro-context": { ResumoFinanceiroProvider: "ResumoFinanceiroProvider", useResumoFinanceiro: () => ({}) },
    "@/features/consorcios/use-consorcios": { useConsorcios: () => ({ consorcios: [], carregado: false }) },
    "@/features/vendas/vendas-context": { useVendas: () => vendas }, "@/lib/utils": { cn: () => "" }, "@/lib/plataforma": { teclaMod: () => "Ctrl" },
  })
  let tree
  runtime.render(() => { const wrapper = modulo.AppShell({ children: "Página" }); const no = wrapper.props.children.props.children; return tree = no.type(no.props) })
  const contagem = rota => arvore(tree).find(no => no.props?.rota === rota).props.contagem
  assert.equal(contagem("estoque"), 23); assert.equal(contagem("clientes"), 8); assert.equal(contagem("vendas"), 6)
  assert.doesNotMatch(texto(tree), /Restaurar dados/)
  clientes.total = undefined; vendas.indicadores = null; runtime.render()
  assert.equal(contagem("estoque"), undefined); assert.equal(contagem("clientes"), undefined); assert.match(texto(tree), /Reservas indisponíveis/)
  vendas.erroIndicadores = "offline"; clientes.erro = "offline"; runtime.render()
  assert.match(texto(tree), /Atualizar contador de clientes/); assert.equal(contagem("estoque"), undefined)
  clientes.total = 0; clientes.erro = undefined; vendas.erroIndicadores = null; vendas.indicadores = { veiculos_em_estoque: 0, vendas_no_mes: 0, reservados: 0 }; runtime.render()
  assert.equal(contagem("estoque"), 0); assert.equal(contagem("clientes"), 0)
})

test("contador de clientes consulta API, atualiza por cadastro/venda e descarta respostas antigas", async () => {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), window = janela(), pedidos = []
  let revisao = 0
  const modulo = carregar("components/use-contagem-clientes.ts", {
    react: runtime.react, "@/api/sessao": sessao,
    "@/api/clientes": { EVENTO_CLIENTES_ATUALIZADOS: "clientes", clientesApi: { listar: (_, signal) => { const pedido = diferida(); pedidos.push({ ...pedido, signal }); return pedido.promise } } },
    "@/features/vendas/vendas-context": { useVendas: () => ({ revisao }) },
  }, { window })
  runtime.render(() => modulo.useContagemClientes()); assert.equal((await runtime.flush()).total, undefined)
  window.dispatchEvent(new Event("clientes")); await runtime.flush(); assert.equal(pedidos[0].signal.aborted, true)
  pedidos[1].resolve([{}, {}, {}]); assert.equal((await runtime.flush()).total, 3)
  pedidos[0].resolve([{}]); assert.equal((await runtime.flush()).total, 3)
  revisao++; runtime.render(); assert.equal((await runtime.flush()).total, undefined)
  pedidos[2].reject(new Error("offline")); assert.equal((await runtime.flush()).erro, "offline")
  ;(await runtime.flush()).recarregar(); await runtime.flush(); pedidos[3].resolve([])
  assert.equal((await runtime.flush()).total, 0)
  ;(await runtime.flush()).recarregar(); await runtime.flush(); sessao.iniciarTransicaoDeSessao(); pedidos[4].resolve([{}])
  assert.equal((await runtime.flush()).total, undefined); runtime.unmount()
})

for (const recurso of ["clientes", "veiculos"]) test(`mutação ${recurso} atualiza contadores somente após sucesso da sessão atual`, async () => {
  const sessao = carregar("api/sessao.ts"), window = janela(), pedidos = []
  let eventos = 0; window.addEventListener(`autosystem:${recurso}-atualizados`, () => eventos++)
  const api = { post: () => { const p = diferida(); pedidos.push(p); return p.promise } }
  const modulo = carregar(`api/${recurso}.ts`, { "./client": { api }, "./sessao": sessao }, { window })
  const atual = modulo[`${recurso}Api`].criar({}); pedidos[0].resolve({ id: 1 }); await atual; assert.equal(eventos, 1)
  const antigo = modulo[`${recurso}Api`].criar({}); sessao.iniciarTransicaoDeSessao(); pedidos[1].resolve({ id: 2 }); await antigo; assert.equal(eventos, 1)
})

for (const perfil of ["admin", "gerente", "vendedor"]) test(`Estoque ${perfil}: consulta API e restringe ações de gestão`, async () => {
  const runtime = hooks(); let consultas = 0; const filtrosReserva = [], ordem = []
  const dados = { itens: [], total: 0, resumo: { valor_em_estoque: 0, por_status: { disponivel: 0, reservado: 0, vendido: 0 } } }
  const modulo = carregar("features/estoque/estoque-page.tsx", {
    react: runtime.react,
    "@/lib/opcoes": carregar("lib/opcoes.ts"),
    "@/api": { veiculosApi: { listar: async () => { consultas++; ordem.push("veiculos"); return dados }, marcas: async () => [] }, reservasApi: { listar: async filtro => { filtrosReserva.push(filtro); ordem.push("reservas"); return [] } } },
    "@/app-context": { useApp: () => ({ setBuscaEstoque() {} }) }, "@/auth-context": { useAuth: () => ({ usuario: { perfil } }) },
    "@/features/vendas/vendas-context": { useVendas: () => ({ revisao: 0 }) },
    "@/lib/format": carregar("lib/format.ts"), "@/lib/utils": { cn: () => "" }, sonner: { toast: { error() {} } },
    "./excluir-dialog": { ExcluirDialog: "ExcluirDialog" }, "./quadro-view": { QuadroView: "QuadroView" }, "./veiculo-detalhes-sheet": { VeiculoDetalhesSheet: "VeiculoDetalhesSheet" }, "./veiculo-sheet": { VeiculoSheet: "VeiculoSheet" },
    "./reserva-dialog": { ReservaDialog: "ReservaDialog" }, "./cancelar-reserva-dialog": { CancelarReservaDialog: "CancelarReservaDialog" }, "./reserva-helpers": carregar("features/estoque/reserva-helpers.ts"),
  })
  runtime.render(() => modulo.EstoquePage()); const tree = await runtime.flush()
  assert.equal(consultas, 2)
  // Todos os perfis reservam; a lista de reservas ativas vem da API (o vendedor recebe só as próprias).
  assert.deepEqual(filtrosReserva, [{ status: "ativa" }])
  // A leitura de reservas expira as vencidas: precisa vir antes da lista de veículos.
  assert.deepEqual(ordem, ["reservas", "veiculos", "veiculos"])
  assert.equal(arvore(tree).some(no => no.type === "ReservaDialog"), true)
  assert.equal(arvore(tree).some(no => no.type === "CancelarReservaDialog"), true)
  assert.equal(arvore(tree).some(no => no.type === "VeiculoSheet"), perfil !== "vendedor")
  assert.equal(arvore(tree).some(no => no.type === "ExcluirDialog"), perfil !== "vendedor")
  runtime.unmount()
})
test("menu mobile disponibiliza logout e chama a saída da sessão", async () => {
  const runtime = hooks()
  let saidas = 0

  const modulo = carregar("components/app-shell.tsx", {
    react: runtime.react,
    "./use-contagem-clientes": {
      useContagemClientes: () => ({ total: 0 }),
    },
    "@/app-context": {
      ROTAS: {
        estoque: { titulo: "Estoque" },
      },
      useApp: () => ({
        rota: "estoque",
        rotasPermitidas: ["estoque"],
      }),
    },
    "@/auth-context": {
      useAuth: () => ({
        usuario: {
          id: 1,
          perfil: "admin",
          nome: "Usuário Teste",
        },
        sair: () => {
          saidas++
        },
      }),
    },
    "@/components/theme-provider": {
      useTheme: () => ({ tema: "light" }),
    },
    "@/features/financiamentos/use-financiamentos": {
      FinanciamentosProvider: "FinanciamentosProvider",
      useFinanciamentos: () => ({ dados: [], carregando: false }),
    },
    "@/features/financeiro/resumo-financeiro-context": {
      ResumoFinanceiroProvider: "ResumoFinanceiroProvider",
      useResumoFinanceiro: () => ({}),
    },
    "@/features/consorcios/use-consorcios": {
      useConsorcios: () => ({ consorcios: [], carregado: false }),
    },
    "@/features/vendas/vendas-context": {
      useVendas: () => ({
        indicadores: null,
        erroIndicadores: null,
      }),
    },
    "@/lib/utils": {
      cn: (...classes) => classes.filter(Boolean).join(" "),
    },
    "@/lib/plataforma": {
      teclaMod: () => "Ctrl",
    },
  })

  let tree

  runtime.render(() => {
    const wrapper = modulo.AppShell({ children: "Página" })
    const no = wrapper.props.children.props.children
    tree = no.type(no.props)
    return tree
  })

  const elementos = arvore(tree)

  const gatilhoMobile = elementos.find(
    (no) => no.props?.["aria-label"] === "Abrir menu do usuário"
  )

  assert.ok(gatilhoMobile, "O cabeçalho deve oferecer o menu mobile")
  assert.match(gatilhoMobile.props.className, /md:hidden/)

  const opcaoSair = elementos.find(
    (no) =>
      no.type === "DropdownMenuItem" &&
      texto(no).includes("Sair do sistema")
  )

  assert.ok(opcaoSair, "O menu mobile deve oferecer a opção de sair")

  opcaoSair.props.onSelect()

  assert.equal(saidas, 1, "A opção deve chamar a saída da sessão")

  runtime.unmount()
})
