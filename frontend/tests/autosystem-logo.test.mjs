import test from "node:test"
import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { createHash } from "node:crypto"
import { carregar, hooks, arvore } from "./helpers/harness.mjs"

const { AutoSystemLogo } = carregar("components/autosystem-logo.tsx")
const publico = caminho => readFileSync(new URL(`../public/${caminho}`, import.meta.url), "utf8")

// Impressões dos atributos originais, calculadas na prancha oficial antes da extração.
const originais = {
  "brand/logo-light.svg": [5, "398036865009d9ec660af3cb9c9db0e2fe67aed5c1665b4ac4fb39089369148f"],
  "brand/logo-dark.svg": [5, "70801826e3dd566dcde64a31af6bd74be1aec7b990679ad8fd6e206a90a36e61"],
  "brand/wordmark-dark.svg": [2, "c2b816aaea5589d091cb821329eb9a96f98cd0856faf1441424b864f2455a014"],
  "brand/symbol.svg": [3, "f8076d66689d2a8c8b78f5aaff6a6dba86a7434af95ba37420cddaddaf6c77ee"],
  "favicon.svg": [3, "9b38112f93a50d658e30c65b017549a20cf3e58c76554f6a88c514d456d0f0ac"],
  "brand/logo-login.svg": [5, "fd65be7f8945fa24b7ab906e569902335c08161ad8df5e5424edca75965e8883"],
}

for (const [arquivo, [quantidade, hash]] of Object.entries(originais)) {
  test(`${arquivo}: preserva paths, cores e contornos oficiais, com referências locais válidas`, () => {
    const svg = publico(arquivo)
    const paths = [...svg.matchAll(/<path\b[^>]*>/g)].map(([tag]) => Object.fromEntries(
      ["d", "fill", "stroke", "stroke-width"].map(chave => [chave, new RegExp(`(?:^|\\s)${chave}="([^"]*)"`).exec(tag)?.[1] ?? ""]),
    ))
    assert.equal(paths.length, quantidade)
    assert.equal(createHash("sha256").update(JSON.stringify(paths)).digest("hex"), hash)
    assert.doesNotMatch(svg, /<(?:image|script|text)\b|(?:href|src)="https?:/)
    for (const [, id] of svg.matchAll(/url\(#([^)]*)\)/g)) assert.ok(svg.includes(`id="${id}"`))
  })
}

test("componente real oferece variantes proporcionais e nome acessível único ou decorativo", () => {
  for (const [props, arquivo] of [
    [{ background: "light" }, "logo-light"], [{ background: "dark" }, "logo-dark"],
    [{ variant: "symbol" }, "symbol"], [{ variant: "wordmark", background: "dark" }, "wordmark-dark"],
    [{ variant: "login" }, "logo-login"],
  ]) {
    const img = AutoSystemLogo(props)
    assert.equal(img.type, "img")
    assert.equal(img.props.src, `/brand/${arquivo}.svg`)
    assert.equal(img.props.alt, "AutoSystem")
    assert.ok(img.props.width > img.props.height)
    assert.match(img.props.className, /h-auto max-w-full/)
    assert.ok(publico(img.props.src.slice(1)).includes("<svg"))
    const decorativa = AutoSystemLogo({ ...props, decorative: true })
    assert.equal(decorativa.props.alt, "")
    assert.equal(decorativa.props["aria-hidden"], true)
  }
})

test("favicon referenciado pelo HTML tem viewport quadrado e símbolo vetorial oficial", () => {
  const html = readFileSync(new URL("../index.html", import.meta.url), "utf8")
  assert.match(html, /rel="icon"[^>]*href="\/favicon.svg"/)
  const [, , , largura, altura] = /viewBox="([\d.]+) ([\d.]+) ([\d.]+) ([\d.]+)"/.exec(publico("favicon.svg"))
  assert.equal(largura, altura)
})

test("sidebar real alterna logo completa/símbolo e acompanha o fundo nos dois temas", async () => {
  const runtime = hooks()
  let temaResolvido = "light"
  const modulo = carregar("components/app-shell.tsx", {
    react: runtime.react,
    "@/components/autosystem-logo": { AutoSystemLogo },
    "./use-contagem-clientes": { useContagemClientes: () => ({ total: 0 }) },
    "@/app-context": { ROTAS: { estoque: { titulo: "Estoque" } }, useApp: () => ({ rota: "estoque", rotasPermitidas: ["estoque"] }) },
    "@/auth-context": { useAuth: () => ({ usuario: { id: 1, perfil: "admin", nome: "QA" } }) },
    "@/components/theme-provider": { useTheme: () => ({ tema: temaResolvido, temaResolvido }) },
    "@/features/financiamentos/use-financiamentos": { FinanciamentosProvider: "Provider", useFinanciamentos: () => ({ dados: [], carregando: false }) },
    "@/features/financeiro/resumo-financeiro-context": { ResumoFinanceiroProvider: "Provider", useResumoFinanceiro: () => ({}) },
    "@/features/consorcios/use-consorcios": { useConsorcios: () => ({ consorcios: [], carregado: false }) },
    "@/features/vendas/vendas-context": { useVendas: () => ({ indicadores: null }) },
    "@/lib/utils": { cn: (...classes) => classes.filter(Boolean).join(" ") },
    "@/lib/plataforma": { teclaMod: () => "Ctrl" },
  })
  let tree
  runtime.render(() => {
    const wrapper = modulo.AppShell({ children: "Página" })
    const conteudo = wrapper.props.children.props.children
    return tree = conteudo.type(conteudo.props)
  })
  const imagem = () => {
    const logo = arvore(tree).find(no => no.type?.name === "Logo")
    const componente = arvore(logo.type(logo.props)).find(no => no.type === AutoSystemLogo)
    return componente.type(componente.props)
  }
  assert.equal(imagem().props.src, "/brand/logo-light.svg")
  temaResolvido = "dark"; runtime.render()
  assert.equal(imagem().props.src, "/brand/logo-dark.svg")
  arvore(tree).find(no => no.props?.["aria-label"] === "Recolher barra lateral").props.onClick()
  await runtime.flush()
  assert.equal(imagem().props.src, "/brand/symbol.svg")
  arvore(tree).find(no => no.props?.["aria-label"] === "Expandir barra lateral").props.onClick()
  await runtime.flush()
  assert.equal(imagem().props.src, "/brand/logo-dark.svg")
  runtime.unmount()
})

test("login Fluxo real mantém assinatura decorativa fixa, hierarquia, campos e formulário", () => {
  for (const temaResolvido of ["light", "dark"]) {
    const runtime = hooks()
    const { LoginPage } = carregar("features/auth/login-page.tsx", {
      react: runtime.react,
      "@/components/autosystem-logo": { AutoSystemLogo },
      "@/components/theme-provider": { useTheme: () => ({ temaResolvido }) },
      "@/auth-context": { useAuth: () => ({ entrar() {} }) },
      sonner: { toast: { error() {} } },
    })
    const tree = runtime.render(LoginPage)
    const marca = arvore(tree).find(no => no.type === AutoSystemLogo)
    const img = marca.type(marca.props)
    assert.equal(img.props.src, "/brand/logo-login.svg")
    assert.equal(img.props.alt, "")
    assert.equal(img.props["aria-hidden"], true)
    const titulos = arvore(tree).filter(no => no.type === "h1")
    assert.equal(titulos.length, 1)
    assert.match(titulos[0].props.children.filter(item => typeof item === "string").join(""), /Sua operação automotiva,.*em um só lugar\./)
    assert.match(titulos[0].props.className, /sr-only lg:not-sr-only/)
    assert.equal(titulos[0].props["aria-hidden"], undefined)
    assert.equal(titulos[0].props.hidden, undefined)
    assert.ok(arvore(tree).some(no => no.type === "p" && no.props.children === "Estoque, vendas e gestão trabalhando juntos."))
    assert.ok(arvore(tree).some(no => no.type === "h2" && no.props.children === "Bem-vindo de volta"))
    assert.ok(arvore(tree).some(no => no.type === "form" && typeof no.props.onSubmit === "function"))
    runtime.unmount()
  }
})
