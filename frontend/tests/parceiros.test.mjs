import test from "node:test"
import assert from "node:assert/strict"
import { arvore, carregar, hooks, texto } from "./helpers/harness.mjs"

test("parceirosApi usa as rotas do contrato", async () => {
  const chamadas = []
  const api = {
    get: async (rota, query) => { chamadas.push(["GET", rota, query]); return [] },
    post: async (rota, corpo) => { chamadas.push(["POST", rota, corpo]); return { id: 1 } },
    put: async (rota, corpo) => { chamadas.push(["PUT", rota, corpo]); return { id: 1 } },
  }
  const { parceirosApi } = carregar("api/parceiros.ts", { "./client": { api } })
  const dados = { nome: "Banco QA", tipo: "banco", cnpj: null, ativo: true }
  await parceirosApi.listar({ tipo: "banco", ativo: true })
  await parceirosApi.criar(dados)
  await parceirosApi.atualizar(7, { ...dados, ativo: false })
  assert.deepEqual(chamadas, [
    ["GET", "/parceiros", { tipo: "banco", ativo: true }],
    ["POST", "/parceiros", dados],
    ["PUT", "/parceiros/7", { ...dados, ativo: false }],
  ])
})

const formato = carregar("lib/format.ts")
const validacoes = carregar("lib/validacoes-cadastro.ts")

test("mascaraCNPJ mantém o CNPJ numérico e aceita o alfanumérico", () => {
  assert.equal(formato.mascaraCNPJ("11222333000181"), "11.222.333/0001-81")
  assert.equal(formato.mascaraCNPJ("11.222.333/0001-81"), "11.222.333/0001-81")
  assert.equal(formato.mascaraCNPJ("1122"), "11.22")
  assert.equal(formato.mascaraCNPJ("112223330"), "11.222.333/0")
  assert.equal(formato.mascaraCNPJ("112223330001819999"), "11.222.333/0001-81")
  assert.equal(formato.mascaraCNPJ("12abc34501de35"), "12.ABC.345/01DE-35")
  // Os dois últimos caracteres são dígitos verificadores: letra ali não entra.
  assert.equal(formato.mascaraCNPJ("12ABC34501DEX5"), "12.ABC.345/01DE-5")
})

test("erroCnpjParceiro aceita vazio, numérico e alfanumérico completos", () => {
  assert.equal(validacoes.erroCnpjParceiro(""), undefined)
  assert.equal(validacoes.erroCnpjParceiro("11.222.333/0001-81"), undefined)
  assert.equal(validacoes.erroCnpjParceiro("12.ABC.345/01DE-35"), undefined)
  assert.match(validacoes.erroCnpjParceiro("11.222"), /CNPJ inválido/)
})

class ApiError extends Error { constructor(status, mensagem, campos = {}) { super(mensagem); this.status = status; this.campos = campos } }
const banco = { id: 1, nome: "Banco QA", tipo: "banco", cnpj: "11222333000181", ativo: true }
const administradora = { id: 2, nome: "Adm QA", tipo: "administradora", cnpj: null, ativo: true }
const grupo = { codigo: "GRP-1", descricao: "Grupo QA", administradora_id: null, administradora: null, administradora_ativa: null }

function fixtura({ podeEditar = true, criar } = {}) {
  const runtime = hooks(), chamadas = [], toasts = [], focos = [], leituras = []
  const sessao = carregar("api/sessao.ts")
  const api = {
    ApiError,
    parceirosApi: {
      listar: async filtro => { leituras.push(["parceiros", filtro]); return [banco, administradora] },
      criar: async dados => { chamadas.push(["criar", dados]); return criar ? criar(dados) : { id: 9, ...dados } },
      atualizar: async (id, dados) => { chamadas.push(["atualizar", id, dados]); return { id, ...dados } },
    },
    consorciosApi: {
      grupos: async () => { leituras.push(["grupos"]); return [grupo] },
      vincularAdministradora: async (codigo, id) => { chamadas.push(["vincular", codigo, id]); return { ...grupo, administradora_id: id, administradora: "Adm QA", administradora_ativa: true } },
    },
  }
  const modulo = carregar("features/configuracoes/instituicoes-parceiras.tsx", {
    react: runtime.react, "@/api": api, "@/api/sessao": sessao, "@/lib/format": formato,
    sonner: { toast: { success: titulo => toasts.push(["ok", titulo]), error: (titulo, o) => toasts.push(["erro", titulo, o?.description]) } },
  }, { document: { getElementById: id => ({ focus: () => focos.push(id) }) } })
  let dialogo = null, raiz
  runtime.render(() => {
    raiz = modulo.InstituicoesParceiras({ podeEditar })
    const elemento = arvore(raiz).find(no => typeof no?.type === "function")
    dialogo = elemento ? elemento.type(elemento.props) : null
    return raiz
  })
  const expandir = no => arvore(no).flatMap(n => n?.type === "Field" && typeof n.props.children === "function" ? [n, ...expandir(n.props.children({ id: n.props.id }))] : [n])
  const botao = rotulo => arvore(raiz).find(no => no?.type === "Button" && (no.props["aria-label"] === rotulo || texto(no) === rotulo))
  return {
    runtime, chamadas, toasts, focos, leituras, botao,
    get raiz() { return raiz },
    campo: rotulo => expandir(dialogo).find(no => no?.type === "Field" && no.props.label === rotulo),
    controle: rotulo => expandir(expandir(dialogo).find(no => no?.type === "Field" && no.props.label === rotulo).props.children({ id: rotulo })).find(no => no?.type === "Input"),
    enviar: () => arvore(dialogo).find(no => no?.type === "form").props.onSubmit({ preventDefault() {} }),
  }
}

for (const perfil of ["gerente", "vendedor"]) test(`${perfil} só vê os parceiros: sem ações nem grupos`, async () => {
  const f = fixtura({ podeEditar: false }); await f.runtime.flush()
  assert.match(texto(f.raiz), /Banco QA/)
  assert.match(texto(f.raiz), /11\.222\.333\/0001-81/)
  assert.equal(f.botao("Novo parceiro"), undefined)
  assert.equal(f.botao("Editar Banco QA"), undefined)
  assert.equal(f.botao("Inativar Banco QA"), undefined)
  assert.doesNotMatch(texto(f.raiz), /Grupos de consórcio/)
  assert.deepEqual(f.leituras, [["parceiros", {}]])
  f.runtime.unmount()
})

test("admin cadastra parceiro: valida nome e CNPJ e mostra erro da API no campo", async () => {
  const mensagem = "Já existe um banco parceiro com este nome."
  const f = fixtura({ criar: async () => { throw new ApiError(409, mensagem, { nome: mensagem }) } }); await f.runtime.flush()
  f.botao("Novo parceiro").props.onClick(); await f.runtime.flush()
  f.controle("CNPJ").props.onChange({ target: { value: "123" } }); await f.runtime.flush()
  await f.enviar(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0)
  assert.equal(f.campo("Nome").props.erro, "Informe o nome do parceiro.")
  assert.match(f.campo("CNPJ").props.erro, /CNPJ inválido/)
  assert.equal(f.focos.at(-1), "parceiro-nome")
  f.controle("Nome").props.onChange({ target: { value: " Banco Novo " } })
  f.controle("CNPJ").props.onChange({ target: { value: "12abc34501de35" } }); await f.runtime.flush()
  await f.enviar(); await f.runtime.flush()
  assert.deepEqual(f.chamadas, [["criar", { nome: "Banco Novo", tipo: "banco", cnpj: "12.ABC.345/01DE-35", ativo: true }]])
  assert.equal(f.campo("Nome").props.erro, mensagem)
  assert.deepEqual(f.toasts.at(-1), ["erro", "Não foi possível salvar o parceiro", mensagem])
  f.runtime.unmount()
})

test("admin inativa com confirmação, sem excluir, e vincula grupo à administradora", async () => {
  const f = fixtura(); await f.runtime.flush()
  f.botao("Inativar Banco QA").props.onClick(); await f.runtime.flush()
  assert.equal(f.chamadas.length, 0, "só grava depois de confirmar")
  arvore(f.raiz).find(no => no?.type === "AlertDialogAction").props.onClick({ preventDefault() {} }); await f.runtime.flush()
  assert.deepEqual(f.chamadas[0], ["atualizar", 1, { nome: "Banco QA", tipo: "banco", cnpj: "11222333000181", ativo: false }])
  assert.match(texto(f.raiz), /Sem administradora: não aceita cotas novas/)
  arvore(f.raiz).find(no => no?.type === "Select").props.onValueChange("2"); await f.runtime.flush()
  assert.deepEqual(f.chamadas.at(-1), ["vincular", "GRP-1", 2])
  assert.doesNotMatch(texto(f.raiz), /Sem administradora/)
  f.runtime.unmount()
})
