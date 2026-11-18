import { api } from "./client"
import type { ConsorcioDTO, ConsorcioEntrada, GrupoConsorcioDTO } from "./tipos"

export const consorciosApi = {
  listar: (signal?: AbortSignal) => api.get<ConsorcioDTO[]>("/consorcios", undefined, signal),
  grupos: (signal?: AbortSignal) => api.get<GrupoConsorcioDTO[]>("/consorcios/grupos", undefined, signal),
  /** PUT /api/consorcios/grupos/{codigo}/administradora — só admin; administradora parceira ativa. */
  vincularAdministradora: (codigo: string, administradora_id: number) =>
    api.put<GrupoConsorcioDTO>(`/consorcios/grupos/${encodeURIComponent(codigo)}/administradora`, { administradora_id }),
  criar: (dados: ConsorcioEntrada) => api.post<ConsorcioDTO>("/consorcios", dados),
  atualizar: (id: number, dados: ConsorcioEntrada) => api.put<ConsorcioDTO>(`/consorcios/${id}`, dados),
  excluir: (id: number) => api.delete(`/consorcios/${id}`),
  /** POST /api/consorcios/{id}/primeira-parcela — admin e gerente; a cota passa a `ativo`. */
  confirmarPrimeiraParcela: (id: number, dataPagamento: string) =>
    api.post<ConsorcioDTO>(`/consorcios/${id}/primeira-parcela`, { data_pagamento: dataPagamento }),
}
