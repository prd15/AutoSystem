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

export function useConsorcios() {
  const contexto = useContext(ConsorciosContext)
  if (!contexto) throw new Error("ConsorciosProvider ausente")
  return contexto
}
