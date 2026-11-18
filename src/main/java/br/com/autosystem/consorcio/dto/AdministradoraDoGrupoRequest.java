package br.com.autosystem.consorcio.dto;

import jakarta.validation.constraints.NotNull;

// Corpo de PUT /api/consorcios/grupos/{codigo}/administradora (so admin).
public record AdministradoraDoGrupoRequest(

        @NotNull(message = "Selecione a administradora parceira.")
        Long administradoraId
) {
}
