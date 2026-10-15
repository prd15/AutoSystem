import test from "node:test"
import assert from "node:assert/strict"
import { hooks, carregar, arvore, texto, diferida } from "./helpers/harness.mjs"

const funcionario = (id, nome, extra = {}) => ({
  id, nome, cpf: "11144477735", telefone: "31999990000", email: `pessoa${id}@example.test`, cargo: "vendedor", comissao: 1.5,
  status: "ativo", data_admissao: "2024-01-10", acesso: { email: `pessoa${id}@example.test`, perfil: "vendedor", ativo: true }, ...extra,
})
const PROPRIA = 10, OUTRA = 20

async function fixture({ perfil = "admin", dados = [funcionario(PROPRIA, "Conta Propria"), funcionario(OUTRA, "Outra Pessoa")], listar } = {}) {
  const runtime = hooks(), sessao = carregar("api/sessao.ts"), chamadas = [], toasts = []
  const { Field } = carregar("components/field.tsx", { react: { useId: () => "campo-gerado" }, "@/lib/utils": { cn: (...classes) => classes.filter(Boolean).join(" ") } })
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const funcionariosApi = {
    listar: listar ?? (async () => dados),
    atualizar: async (id, corpo) => { chamadas.push(["atualizar", id, corpo]); return { ...dados.find(item => item.id === id), ...corpo } },
  }
  const base = { react: runtime.react, "@/components/use-limites-cadastro": { useLimitesCadastro: () => ({ dados: { comercial: { comissao_maxima: 10 }, financeiro: { prazo_primeira_parcela: 30 } } }) }, "@/api": { ApiError, funcionariosApi }, "@/api/sessao": sessao }
  const modulo = carregar("features/funcionarios/funcionarios-page.tsx", {
    ...base, "@/components/field": { Field }, "@/auth-context": { useAuth: () => ({ usuario: { perfil, funcionarioId: PROPRIA } }) },
    sonner: { toast: { success: (...args) => toasts.push(["success", ...args]), error: (...args) => toasts.push(["error", ...args]) } },
    "@/lib/format": { mascaraCPF: valor => valor, mascaraTelefone: valor => valor },
    "./gerenciar-acesso-dialog": { GerenciarAcessoDialog: "GerenciarAcessoDialog" },
    "./redefinir-senha-dialog": { RedefinirSenhaDialog: "RedefinirSenhaDialog" },
    "./use-operacao-acesso": carregar("features/funcionarios/use-operacao-acesso.ts", base),
  })
  let tree = runtime.render(() => modulo.FuncionariosPage())
  tree = await runtime.flush()
  const achar = predicado => arvore(tree).flatMap(no => no?.type === Field ? arvore(Field(no.props)) : [no]).find(predicado)
  const botao = rotulo => achar(no => no?.type === "Button" && texto(no) === rotulo)
  return {
    runtime, chamadas, toasts, ApiError, funcionariosApi,
    get tree() { return tree },
    async flush() { tree = await runtime.flush() },
    achar, botao,
    porId: id => achar(no => no?.props?.id === id),
    dialogoStatus: () => achar(no => no?.type === "Dialog"),
    botaoDoDialogo: rotulo => arvore(achar(no => no?.type === "Dialog")).find(no => no?.type === "Button" && texto(no) === rotulo),
    async abrir(id) {
      const indice = dados.findIndex(item => item.id === id)
      arvore(tree).filter(no => no?.type === "Button" && texto(no) === "Gerenciar")[indice].props.onClick()
      await this.flush()
    },
  }
}

for (const editando of [false, true]) test(`P2: data de admissão na ${editando ? "edição" : "criação"} usa Field real e preserva erros independentes`, async () => {
  const f = await fixture()
  const falhar = async () => { throw new f.ApiError(422, "Confira os campos", { data_admissao: "A data de admissão deve ser a partir de 01/01/1950.", telefone: "Telefone recusado" }) }
  const dataId = editando ? "admissao-edicao" : "data-admissao"
  if (editando) {
    await f.abrir(OUTRA); f.botao("Editar funcionário").props.onClick(); await f.flush()
    f.funcionariosApi.atualizar = falhar
  } else {
    f.botao("Cadastrar funcionário").props.onClick(); await f.flush()
    f.funcionariosApi.criar = falhar
    for (const [id, value] of [["nome-funcionario", "José"], ["cpf-funcionario", "11144477735"], ["telefone-funcionario", "31999990000"]]) {
      f.porId(id).props.onChange({ target: { value } }); await f.flush()
    }
  }
  f.porId(dataId).props.onChange({ target: { value: "1949-01-01" } }); await f.flush()
  const nomeOperacao = editando ? "salvarEdicao" : "cadastrarFuncionario"
  await arvore(f.tree).find(no => no.type === "form" && no.props.onSubmit?.name === nomeOperacao).props.onSubmit({ preventDefault() {} }); await f.flush()
  assert.equal(f.porId(dataId).props["aria-invalid"], true)
  assert.equal(f.porId(dataId).props["aria-describedby"], `${dataId}-desc`)
  assert.equal(f.porId(`${dataId}-desc`).props.role, "alert")
  assert.match(texto(f.porId(`${dataId}-desc`)), /01\/01\/1950/)
  assert.ok(f.achar(no => no.type === "Label" && no.props.htmlFor === dataId))
  f.porId(dataId).props.onChange({ target: { value: "2024-01-10" } }); await f.flush()
  assert.equal(f.porId(dataId).props["aria-invalid"], false)
  assert.equal(f.porId(dataId).props["aria-describedby"], undefined)
  assert.equal(f.porId(`${dataId}-desc`), undefined)
  assert.equal(f.porId(editando ? "telefone-edicao" : "telefone-funcionario").props["aria-invalid"], true)
  f.runtime.unmount()
})

test("Card 129: edição aceita nome único e preserva comissão histórica acima do teto", async () => {
  const f = await fixture({ dados: [funcionario(OUTRA, "D’Ávila", { comissao: 15 })] }); await f.abrir(OUTRA)
  f.botao("Editar funcionário").props.onClick(); await f.flush()
  assert.equal(f.porId("sobrenome-edicao").props.value, "")
  const form = () => arvore(f.tree).find(no => no.type === "form" && no.props.onSubmit?.name === "salvarEdicao")
  f.porId("comissao-edicao").props.onChange({ target: { value: "14" } }); await f.flush()
  await form().props.onSubmit({ preventDefault() {} }); await f.flush()
  assert.equal(f.chamadas.length, 0); assert.equal(f.porId("comissao-edicao").props["aria-invalid"], true)
  assert.match(f.porId("comissao-edicao-erro").props.mensagem, /10,00/)
  f.porId("comissao-edicao").props.onChange({ target: { value: "15" } }); await f.flush()
  await form().props.onSubmit({ preventDefault() {} }); await f.flush()
  assert.equal(f.chamadas.length, 1); assert.equal(f.chamadas[0][2].nome, "D’Ávila"); assert.equal(f.chamadas[0][2].comissao, 15)
  f.runtime.unmount()
})

test("validação local de CPF preserva erro independente devolvido pelo servidor", async () => {
  const f = await fixture(); await f.abrir(OUTRA)
  f.botao("Editar funcionário").props.onClick(); await f.flush()
  f.funcionariosApi.atualizar = async () => { throw new f.ApiError(422, "Confira os campos", { telefone: "Telefone recusado" }) }
  const form = () => arvore(f.tree).find(no => no.type === "form" && no.props.onSubmit?.name === "salvarEdicao")
  await form().props.onSubmit({ preventDefault() {} }); await f.flush()
  assert.equal(f.porId("telefone-edicao-erro").props.mensagem, "Telefone recusado")
  f.porId("cpf-edicao").props.onChange({ target: { value: "00000000000" } }); await f.flush()
  await form().props.onSubmit({ preventDefault() {} }); await f.flush()
  assert.equal(f.porId("telefone-edicao-erro").props.mensagem, "Telefone recusado")
  assert.match(f.porId("cpf-edicao-erro").props.mensagem, /CPF inválido/)
  f.runtime.unmount()
})

test("própria conta: Inativar desabilitado e Redefinir senha oculto; em outra conta ambos ficam disponíveis", async () => {
  const f = await fixture(); await f.abrir(PROPRIA)
  assert.equal(f.botao("Inativar").props.disabled, true)
  assert.equal(f.porId(`redefinir-senha-${PROPRIA}`), undefined)
  assert.ok(f.porId(`gerenciar-acesso-${PROPRIA}`))
  assert.match(texto(f.tree), /Para alterar sua senha, use Configurações/)
  f.runtime.unmount()

  const g = await fixture(); await g.abrir(OUTRA)
  assert.equal(g.botao("Inativar").props.disabled, false)
  assert.ok(g.porId(`redefinir-senha-${OUTRA}`)); assert.ok(g.porId(`gerenciar-acesso-${OUTRA}`))
  g.runtime.unmount()
})

test("inativar pede confirmação: Cancelar não altera nada e Confirmar envia status inativo uma vez", async () => {
  const f = await fixture(); await f.abrir(OUTRA)
  assert.equal(f.dialogoStatus().props.open, false)
  f.botao("Inativar").props.onClick(); await f.flush()
  assert.equal(f.dialogoStatus().props.open, true)
  assert.match(texto(f.dialogoStatus()), /Inativar funcionário/); assert.match(texto(f.dialogoStatus()), /conta de login será desativada/)
  assert.equal(f.chamadas.length, 0)

  f.botaoDoDialogo("Cancelar").props.onClick(); await f.flush()
  assert.equal(f.dialogoStatus().props.open, false); assert.equal(f.chamadas.length, 0)

  f.botao("Inativar").props.onClick(); await f.flush()
  f.botaoDoDialogo("Confirmar").props.onClick(); await f.flush()
  assert.equal(f.dialogoStatus().props.open, false)
  assert.equal(f.chamadas.length, 1); assert.equal(f.chamadas[0][1], OUTRA); assert.equal(f.chamadas[0][2].status, "inativo")
  assert.equal(f.toasts[0][1], "Funcionário inativado")
  f.runtime.unmount()
})

test("funcionário inativo mostra Reativar e avisa que o acesso não é reativado automaticamente", async () => {
  const dados = [funcionario(PROPRIA, "Conta Propria"), funcionario(OUTRA, "Outra Pessoa", { status: "inativo", acesso: { email: "pessoa20@example.test", perfil: "vendedor", ativo: false } })]
  const f = await fixture({ dados }); await f.abrir(OUTRA)
  assert.equal(f.botao("Inativar"), undefined)
  f.botao("Ativar").props.onClick(); await f.flush()
  assert.match(texto(f.dialogoStatus()), /Reativar funcionário/); assert.match(texto(f.dialogoStatus()), /não reativa automaticamente a conta de login/)
  f.botaoDoDialogo("Confirmar").props.onClick(); await f.flush()
  assert.equal(f.chamadas[0][2].status, "ativo"); assert.equal(f.toasts[0][1], "Funcionário ativado")
  f.runtime.unmount()
})

test("onSalvo do diálogo de acesso faz merge no funcionário aberto, fecha o diálogo e recarrega a lista", async () => {
  const dados = [funcionario(PROPRIA, "Conta Propria"), funcionario(OUTRA, "Outra Pessoa")]
  const recarga = diferida(); let listagens = 0
  const f = await fixture({ dados, listar: () => ++listagens === 1 ? Promise.resolve(dados) : recarga.promise })
  await f.abrir(OUTRA)
  f.porId(`gerenciar-acesso-${OUTRA}`).props.onClick(); await f.flush()
  const dialogo = () => f.achar(no => no?.type === "GerenciarAcessoDialog")
  assert.equal(dialogo().props.funcionario.id, OUTRA)

  const acesso = { email: "novo@example.test", perfil: "gerente", ativo: false }
  dialogo().props.onSalvo(acesso); await f.flush()
  assert.equal(dialogo(), undefined)
  assert.equal(listagens, 2)
  assert.deepEqual(f.toasts[0], ["success", "Acesso atualizado"])
  // A recarga ainda não respondeu: a tela já reflete o acesso salvo, sem perder os demais dados do cadastro.
  const sheet = texto(f.tree)
  assert.match(sheet, /novo@example\.test/); assert.match(sheet, /Gerente/); assert.match(sheet, /Acesso inativo/); assert.match(sheet, /Outra Pessoa/)
  assert.doesNotMatch(sheet, /E-mail: pessoa20@example\.test/)

  recarga.resolve(dados.map(item => item.id === OUTRA ? { ...item, acesso } : item)); await f.flush()
  assert.match(texto(f.tree), /novo@example\.test/)
  f.runtime.unmount()
})
