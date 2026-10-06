import { api } from "./client"
import type { ClienteDTO, ClienteEntrada } from "./tipos"
import { geracaoDaSessao, pertenceASessaoAtual } from "./sessao"

export const EVENTO_CLIENTES_ATUALIZADOS = "autosystem:clientes-atualizados"
function notificarCadastro(pedido: Promise<ClienteDTO>) {
  const origem = geracaoDaSessao()
  return pedido.then(cliente => {
    if (pertenceASessaoAtual(origem) && typeof window !== "undefined") window.dispatchEvent(new Event(EVENTO_CLIENTES_ATUALIZADOS))
    return cliente
  })
}

/** Equivalentes no protótipo: store.clientes, obterCliente, criarCliente, atualizarCliente, cpfEmUso. */
export const clientesApi = {
  /** GET /api/clientes?busca= — nome, CPF sem pontuação ou e-mail; já vem com compras e total gasto. */
  listar: (busca?: string, signal?: AbortSignal) => api.get<ClienteDTO[]>("/clientes", { busca }, signal),

  /** GET /api/clientes/{id}. */
  obter: (id: number) => api.get<ClienteDTO>(`/clientes/${id}`),

  /** POST /api/clientes — 201 · 422 campos · 409 CPF duplicado. */
  criar: (dados: ClienteEntrada) => notificarCadastro(api.post<ClienteDTO>("/clientes", dados)),

  /** PUT /api/clientes/{id} — edição de cliente; 404 · 422 · 409 CPF duplicado. */
  atualizar: (id: number, dados: ClienteEntrada) =>
    notificarCadastro(api.put<ClienteDTO>(`/clientes/${id}`, dados)),
}
