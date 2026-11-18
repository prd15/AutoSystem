import { createContext, useContext } from "react"
import type { ConsorcioDTO } from "@/api"

type Contexto = {
  consorcios: ConsorcioDTO[]
  carregando: boolean
  carregado: boolean
  erro: string | null
  recarregar: () => Promise<boolean>
  reconciliar: (cota?: ConsorcioDTO, excluidoId?: number) => Promise<boolean>
}

export const ConsorciosContext = createContext<Contexto | null>(null)

// Avisa o provider quando uma ação fora da árvore do contexto muda as cotas.
const ouvintes = new Set<() => void>()
export function atualizarConsorcios() { for (const ouvinte of ouvintes) ouvinte() }
export function assinarAtualizacaoConsorcios(ouvinte: () => void) {
  ouvintes.add(ouvinte)
  return () => { ouvintes.delete(ouvinte) }
}

export function useConsorcios() {
  const contexto = useContext(ConsorciosContext)
  if (!contexto) throw new Error("ConsorciosProvider ausente")
  return contexto
}
