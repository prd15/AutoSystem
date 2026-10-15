import { api } from "./client"
import type { ConfiguracoesDTO, ConfiguracoesEntrada } from "./tipos"
import { validarRespostaConfiguracoes } from "./configuracoes-contrato"

export const configuracoesApi = {
  obter: async (signal?: AbortSignal) => validarRespostaConfiguracoes(await api.get<ConfiguracoesDTO>("/configuracoes", undefined, signal)),
  salvar: async (dados: ConfiguracoesEntrada) => validarRespostaConfiguracoes(await api.put<ConfiguracoesDTO>("/configuracoes", dados)),
}
