import { readFileSync } from "node:fs"
import { setImmediate as turno } from "node:timers/promises"
import ts from "typescript"

export function hooks() {
  const slots = []
  let indice = 0, efeitos = [], renderizar, resultado, sujo = false, montado = true
  const igual = (a, b) => a && b && a.length === b.length && a.every((v, i) => Object.is(v, b[i]))
  const react = {
    useState(inicial) {
      const i = indice++
      slots[i] ??= { valor: typeof inicial === "function" ? inicial() : inicial }
      slots[i].setter ??= valor => {
        if (!montado) return
        slots[i].valor = typeof valor === "function" ? valor(slots[i].valor) : valor
        sujo = true
      }
      return [slots[i].valor, slots[i].setter]
    },
    useRef(valor) { const i = indice++; slots[i] ??= { current: valor }; return slots[i] },
    useCallback(fn, deps) { const i = indice++; if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, fn }; return slots[i].fn },
    useMemo(fn, deps) { const i = indice++; if (!igual(slots[i]?.deps, deps)) slots[i] = { deps, valor: fn() }; return slots[i].valor },
    useEffect(fn, deps) {
      const i = indice++
      if (!igual(slots[i]?.deps, deps)) {
        slots[i]?.limpar?.(); slots[i] = { deps }
        efeitos.push(() => { slots[i].limpar = fn() })
      }
    },
    useLayoutEffect(fn, deps) { return react.useEffect(fn, deps) },
    useSyncExternalStore(assinar, snapshot) { return snapshot() },
    createContext: valor => ({ valor, Provider: "Provider" }),
    useContext: contexto => contexto.valor,
  }
  return {
    react,
    render(fn = renderizar) {
      renderizar = fn; indice = 0; sujo = false
      resultado = fn(); const fila = efeitos; efeitos = []; fila.forEach(fn => fn())
      return resultado
    },
    async flush() { for (let i = 0; i < 8; i++) { await turno(); if (montado && sujo) this.render() } return resultado },
    unmount() { montado = false; slots.forEach(s => s?.limpar?.()); efeitos = [] },
  }
}

const jsx = (type, props, key) => ({ type, props, key })
export function carregar(arquivo, mocks = {}, globais = {}) {
  const fonte = readFileSync(new URL(`../../src/${arquivo}`, import.meta.url), "utf8").replace("import.meta.env.VITE_API_BASE", "undefined")
  const codigo = ts.transpileModule(fonte, { fileName: arquivo, compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2023, jsx: ts.JsxEmit.ReactJSX } }).outputText
  const exports = {}
  const require = nome => {
    if (Object.hasOwn(mocks, nome)) return mocks[nome]
    if (nome === "@/components/use-erros-formulario") return carregar("components/use-erros-formulario.ts", { react: mocks.react })
    if (nome === "@/lib/validacoes-cadastro") return carregar("lib/validacoes-cadastro.ts")
    if (nome === "@/api/configuracoes-contrato" || nome === "./configuracoes-contrato") return carregar("api/configuracoes-contrato.ts")
    if (nome === "@/api/sessao") return carregar("api/sessao.ts")
    if (nome === "react/jsx-runtime") return { jsx, jsxs: jsx }
    if (nome.startsWith("@/components/") || nome.startsWith("@/features/") || nome === "lucide-react") return new Proxy({}, { get: (_, prop) => prop })
    throw new Error(`Import sem mock: ${nome}`)
  }
  new Function("require", "exports", ...Object.keys(globais), codigo)(require, exports, ...Object.values(globais))
  return exports
}
export function arvore(no) {
  if (no == null || typeof no === "boolean") return []
  if (Array.isArray(no)) return no.flatMap(arvore)
  if (typeof no !== "object") return [no]
  return [no, ...arvore(no.props?.children)]
}
export const texto = no => arvore(no).filter(n => typeof n === "string" || typeof n === "number").join(" ").replace(/\s+/g, " ").trim()
export function diferida() { let resolve, reject; const promise = new Promise((ok, erro) => { resolve = ok; reject = erro }); return { promise, resolve, reject } }
export function janela() { const window = new EventTarget(); window.location = { hash: "" }; return window }
