import { api } from "./client"
import type { ConsorcioDTO, ConsorcioEntrada, GrupoConsorcioDTO } from "./tipos"

export const consorciosApi = {
  listar: (signal?: AbortSignal) => api.get<ConsorcioDTO[]>("/consorcios", undefined, signal),
  grupos: (signal?: AbortSignal) => api.get<GrupoConsorcioDTO[]>("/consorcios/grupos", undefined, signal),
  criar: (dados: ConsorcioEntrada) => api.post<ConsorcioDTO>("/consorcios", dados),
  atualizar: (id: number, dados: ConsorcioEntrada) => api.put<ConsorcioDTO>(`/consorcios/${id}`, dados),
  excluir: (id: number) => api.delete(`/consorcios/${id}`),
}
