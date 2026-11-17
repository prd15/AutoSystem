package br.com.autosystem.reserva.dto;

import jakarta.validation.constraints.Size;

// Corpo opcional do POST /api/reservas/{id}/cancelar.
public record CancelamentoReservaRequest(

        @Size(max = 200, message = "O motivo deve ter no máximo 200 caracteres")
        String motivo
) {
}
