import { api } from "./client"
import type { FiltroReservas, ReservaDTO, ReservaEntrada } from "./tipos"
import { EVENTO_VEICULOS_ATUALIZADOS } from "./veiculos"
import { geracaoDaSessao, pertenceASessaoAtual } from "./sessao"

// Reservar e cancelar mudam o status do veículo: o Estoque recarrega pelo mesmo evento do veiculos.ts.
function notificarEstoque<T>(pedido: Promise<T>) {
  const origem = geracaoDaSessao()
  return pedido.then(dados => {
    if (pertenceASessaoAtual(origem) && typeof window !== "undefined") window.dispatchEvent(new Event(EVENTO_VEICULOS_ATUALIZADOS))
    return dados
  })
}

export const reservasApi = {
  /** GET /api/reservas — mais recentes primeiro. Para o vendedor, só as próprias. */
  listar: (filtro: FiltroReservas = {}, signal?: AbortSignal) =>
    api.get<ReservaDTO[]>("/reservas", filtro, signal),

  /** GET /api/veiculos/{id}/reserva — reserva ativa · 404 sem reserva · 403 de outro vendedor. */
  doVeiculo: (veiculoId: number, signal?: AbortSignal) =>
    api.get<ReservaDTO>(`/veiculos/${veiculoId}/reserva`, undefined, signal),

  /** POST /api/reservas — 201 e o veículo vira reservado · 422 campos · 404 · 409. */
  criar: (dados: ReservaEntrada) => notificarEstoque(api.post<ReservaDTO>("/reservas", dados)),

  /** POST /api/reservas/{id}/cancelar — motivo opcional (até 200) · 409 já encerrada · 403. */
  cancelar: (id: number, motivo?: string) =>
    notificarEstoque(api.post<ReservaDTO>(`/reservas/${id}/cancelar`, motivo ? { motivo } : {})),
}
