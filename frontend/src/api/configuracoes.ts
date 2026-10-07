import { api } from "./client"
import type { ConfiguracoesDTO, ConfiguracoesEntrada } from "./tipos"

export const configuracoesApi = {
  obter: (signal?: AbortSignal) => api.get<ConfiguracoesDTO>("/configuracoes", undefined, signal),
  salvar: (dados: ConfiguracoesEntrada) => api.put<ConfiguracoesDTO>("/configuracoes", dados),
}
