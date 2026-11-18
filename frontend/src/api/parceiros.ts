import { api } from "./client"
import type { FiltroParceiros, ParceiroDTO, ParceiroEntrada } from "./tipos"

export const parceirosApi = {
  /** GET /api/parceiros — todos os perfis; filtros `tipo` e `ativo`, ordem por nome. */
  listar: (filtro: FiltroParceiros = {}, signal?: AbortSignal) =>
    api.get<ParceiroDTO[]>("/parceiros", filtro, signal),

  /** POST /api/parceiros — só admin · 422 campos · 409 nome ou CNPJ repetido. */
  criar: (dados: ParceiroEntrada) => api.post<ParceiroDTO>("/parceiros", dados),

  /** PUT /api/parceiros/{id} — só admin; inativa com `ativo: false` (não há exclusão). */
  atualizar: (id: number, dados: ParceiroEntrada) => api.put<ParceiroDTO>(`/parceiros/${id}`, dados),
}
