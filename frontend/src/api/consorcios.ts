import { api } from "./client"
import type { ConsorcioDTO } from "./tipos"

/** Leitura das cotas no escopo da sessão, para seleção no registro de venda. */
export const consorciosApi = {
  listar: (signal?: AbortSignal) =>
    api.get<ConsorcioDTO[]>("/consorcios", undefined, signal),
}
