import { useLayoutEffect, useRef, useState } from "react"

/** Mantém erros locais/de API até o valor do próprio campo mudar. */
export function useErrosFormulario(valores: Record<string, unknown>) {
  const [erros, setErros] = useState<Record<string, string>>({})
  const anteriores = useRef(valores)

  useLayoutEffect(() => {
    const alterados = Object.keys(valores).filter(campo => !Object.is(valores[campo], anteriores.current[campo]))
    anteriores.current = valores
    if (!alterados.length) return
    setErros(atual => {
      if (!alterados.some(campo => campo in atual)) return atual
      const proximo = { ...atual }
      for (const campo of alterados) delete proximo[campo]
      return proximo
    })
  }, [valores])

  return [erros, setErros] as const
}
