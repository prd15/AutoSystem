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
  const { ApiError } = carregar("api/client.ts", { "./sessao": sessao })
  const funcionariosApi = {
    listar: listar ?? (async () => dados),
    atualizar: async (id, corpo) => { chamadas.push(["atualizar", id, corpo]); return { ...dados.find(item => item.id === id), ...corpo } },
  }
  const base = { react: runtime.react, "@/api": { ApiError, funcionariosApi }, "@/api/sessao": sessao }
  const modulo = carregar("features/funcionarios/funcionarios-page.tsx", {
    ...base, "@/auth-context": { useAuth: () => ({ usuario: { perfil, funcionarioId: PROPRIA } }) },
    sonner: { toast: { success: (...args) => toasts.push(["success", ...args]), error: (...args) => toasts.push(["error", ...args]) } },
    "@/lib/format": { mascaraCPF: valor => valor, mascaraTelefone: valor => valor },
    "./gerenciar-acesso-dialog": { GerenciarAcessoDialog: "GerenciarAcessoDialog" },
    "./redefinir-senha-dialog": { RedefinirSenhaDialog: "RedefinirSenhaDialog" },
    "./use-operacao-acesso": carregar("features/funcionarios/use-operacao-acesso.ts", base),
  })
  let tree = runtime.render(() => modulo.FuncionariosPage())
  tree = await runtime.flush()
  const achar = predicado => arvore(tree).find(predicado)
  const botao = rotulo => achar(no => no?.type === "Button" && texto(no) === rotulo)
  return {
    runtime, chamadas, toasts, ApiError,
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
