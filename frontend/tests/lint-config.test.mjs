import test from "node:test"
import assert from "node:assert/strict"
import { mkdtempSync, mkdirSync, readFileSync, writeFileSync, rmSync } from "node:fs"
import { tmpdir } from "node:os"
import { join, resolve } from "node:path"
import { fileURLToPath } from "node:url"
import { spawnSync } from "node:child_process"

test("lint mantém regras em fontes, testes e configuração e exclui somente artefatos", () => {
  const pasta = mkdtempSync(join(tmpdir(), "autosystem-lint-"))
  const cli = fileURLToPath(new URL("../node_modules/oxlint/bin/oxlint", import.meta.url))
  const config = readFileSync(new URL("../.oxlintrc.json", import.meta.url), "utf8")
  try {
    writeFileSync(join(pasta, ".oxlintrc.json"), config)
    const mantidos = ["src/sentinela.ts", "tests/sentinela.test.mjs", "vite.config.ts"]
    const gerados = ["node_modules/dependencia/index.js", "node_modules/.vite/deps/cache.js", "dist/bundle.js", "dist-ssr/bundle.js", "coverage/relatorio.js", ".vite/cache.js"]
    for (const arquivo of [...mantidos, ...gerados]) {
      mkdirSync(resolve(pasta, arquivo, ".."), { recursive: true })
      writeFileSync(join(pasta, arquivo), 'import "./store";\n')
    }
    const executar = () => spawnSync(process.execPath, [cli], { cwd: pasta, encoding: "utf8" })
    const invalido = executar(), saida = invalido.stdout + invalido.stderr
    assert.equal(invalido.status, 1, saida)
    for (const arquivo of mantidos) assert.ok(saida.replaceAll("\\", "/").includes(arquivo), saida)
    for (const arquivo of gerados) assert.ok(!saida.replaceAll("\\", "/").includes(arquivo), saida)
    for (const arquivo of mantidos) writeFileSync(join(pasta, arquivo), "export const valido = true;\n")
    const valido = executar(); assert.equal(valido.status, 0, valido.stdout + valido.stderr)
  } finally { rmSync(pasta, { recursive: true, force: true }) }
})
