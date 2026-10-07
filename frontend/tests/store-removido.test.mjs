import test from "node:test"
import assert from "node:assert/strict"
import { existsSync, readdirSync, readFileSync, mkdtempSync, writeFileSync, unlinkSync, rmdirSync } from "node:fs"
import { tmpdir } from "node:os"
import { join } from "node:path"
import { fileURLToPath } from "node:url"
import { spawnSync } from "node:child_process"
import ts from "typescript"
import { carregar, hooks, janela } from "./helpers/harness.mjs"

const raiz = new URL("../", import.meta.url)
function arquivos(dir) { return readdirSync(dir, { withFileTypes: true }).flatMap(item => item.isDirectory() ? arquivos(new URL(`${item.name}/`, dir)) : [new URL(item.name, dir)]) }
const producao = arquivos(new URL("src/", raiz)).filter(p => /\.[cm]?[jt]sx?$/.test(p.pathname))
function literal(no) {
  if (!no) return ""
  if (ts.isStringLiteralLike(no)) return no.text
  if (ts.isBinaryExpression(no) && no.operatorToken.kind === ts.SyntaxKind.PlusToken) return literal(no.left) + literal(no.right)
  return ""
}

test("store.ts está ausente e todo o grafo de produção está livre de import/reexport/require/import dinâmico legado", () => {
  assert.equal(existsSync(new URL("src/data/store.ts", raiz)), false)
  for (const p of producao) {
    const fonte = readFileSync(p, "utf8"), ast = ts.createSourceFile(p.pathname, fonte, ts.ScriptTarget.Latest, true)
    function visitar(no) {
      let caminho = ""
      if (ts.isImportDeclaration(no) || ts.isExportDeclaration(no)) caminho = literal(no.moduleSpecifier)
      if (ts.isCallExpression(no) && (no.expression.kind === ts.SyntaxKind.ImportKeyword || no.expression.getText(ast) === "require")) caminho = literal(no.arguments[0])
      assert.doesNotMatch(caminho, /(?:^|\/)store(?:\.[cm]?[jt]sx?)?$/, `${p.pathname}: dependência legada`)
      if (ts.isPropertyAccessExpression(no)) assert.notEqual(no.expression.getText(ast), "store", p.pathname)
      if (ts.isCallExpression(no)) assert.notEqual(no.expression.getText(ast), "useEstado", p.pathname)
      ts.forEachChild(no, visitar)
    }
    visitar(ast)
  }
})

test("Oxlint bloqueia alias, caminhos relativos, extensão, import type e reexport do legado", () => {
  const dir = mkdtempSync(join(tmpdir(), "autosystem-store-lint-")), p = join(dir, "regressao.ts")
  try {
    for (const codigo of ['import "@/data/store"', 'import "@/data/store.ts"', 'import "../data/store"', 'import "../../data/store.ts"', 'import type { Status } from "./store.ts"', 'export * from "../data/store"']) {
      writeFileSync(p, codigo)
      const resultado = spawnSync(process.execPath, [fileURLToPath(new URL("node_modules/oxlint/bin/oxlint", raiz)), "--config", fileURLToPath(new URL(".oxlintrc.json", raiz)), p], { encoding: "utf8" })
      assert.equal(resultado.status, 1, resultado.stderr + resultado.stdout)
      assert.match(resultado.stderr + resultado.stdout, /no-restricted-imports|Use a API ou constantes independentes/)
    }
  } finally { if (existsSync(p)) unlinkSync(p); rmdirSync(dir) }
})

test("produção não lê credenciais/configurações antigas nem persiste senha; só tema pode usar storage", () => {
  for (const p of producao) {
    const fonte = readFileSync(p, "utf8")
    assert.doesNotMatch(fonte, /123456|Restaurar dados de exemplo/, p.pathname)
    if (!p.pathname.endsWith("/theme-provider.tsx")) assert.doesNotMatch(fonte, /(?:localStorage|sessionStorage)\s*\.\s*(?:getItem|setItem)/, p.pathname)
  }
  const auth = readFileSync(new URL("src/auth-context.tsx", raiz), "utf8")
  assert.doesNotMatch(auth, /usuariosIniciais|salvarUsuarios|usuario\.senha|store\.funcionarios/)
  assert.doesNotMatch(readFileSync(new URL("src/features/configuracoes/configuracoes-page.tsx", raiz), "utf8"), /localStorage|sessionStorage/)
})

test("constantes preservam valores públicos e consumidores usam módulo independente", () => {
  const opcoes = carregar("lib/opcoes.ts")
  assert.deepEqual(opcoes.ORDEM_STATUS, ["disponivel", "reservado", "vendido"])
  assert.deepEqual(opcoes.PARCELAS_FINANCIAMENTO, [12, 24, 36, 48, 60, 72])
  assert.equal(opcoes.BANCOS.length, 6); assert.equal(opcoes.BANCOS[2], "Itaú")
  for (const p of ["components/status-badge.tsx", "features/visao-geral/visao-geral-page.tsx", "features/financiamentos/financiamento-sheet.tsx", "features/financiamentos/financiamentos-page.tsx", "features/financeiro/financiamentos.tsx", "features/financeiro/simulador-dialog.tsx"]) {
    assert.match(readFileSync(new URL(`src/${p}`, raiz), "utf8"), /from "@\/lib\/opcoes"/)
  }
})

test("tema mantém armazenamento local após fechamento da migração", async () => {
  const runtime = hooks(), window = janela(), salvos = [], localStorage = { getItem: chave => { assert.equal(chave, "autosystem.tema"); return "dark" }, setItem: (...args) => salvos.push(args) }
  const mq = new EventTarget(); mq.matches = false; window.matchMedia = () => mq
  const document = { documentElement: { classList: { toggle() {} }, style: {} } }
  const modulo = carregar("components/theme-provider.tsx", { react: runtime.react }, { window, document, localStorage })
  runtime.render(() => modulo.ThemeProvider({ children: null })); const tree = await runtime.flush()
  assert.equal(tree.props.value.tema, "dark"); tree.props.value.setTema("light")
  assert.deepEqual(salvos, [["autosystem.tema", "light"]]); runtime.unmount()
})
