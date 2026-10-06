import { useCallback } from "react"
import { veiculosApi, type VeiculoDTO } from "@/api"
import { useLeituraFinanceira } from "./use-leitura-financeira"

export type VeiculoFinanceiro = { veiculo?: VeiculoDTO; erro?: string }

export function useVeiculosFinanceiros(ids: number[]) {
  const chave = [...new Set(ids)].sort((a, b) => a - b).join(",")
  const carregar = useCallback(async (signal: AbortSignal) => {
    const registros: Record<number, VeiculoFinanceiro> = {}
    await Promise.allSettled((chave ? chave.split(",").map(Number) : []).map(async id => {
      try {
        const veiculo = await veiculosApi.obter(id)
        if (!signal.aborted) registros[id] = { veiculo }
      } catch (e) {
        if (!signal.aborted) registros[id] = { erro: e instanceof Error ? e.message : "Não foi possível carregar o veículo." }
      }
    }))
    return registros
  }, [chave])
  return useLeituraFinanceira(`veiculos:${chave}`, carregar)
}
