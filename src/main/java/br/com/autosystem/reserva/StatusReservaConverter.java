package br.com.autosystem.reserva;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o status em minusculo no banco (VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class StatusReservaConverter implements AttributeConverter<StatusReserva, String> {

    @Override
    public String convertToDatabaseColumn(StatusReserva status) {
        return status == null ? null : status.getValor();
    }

    @Override
    public StatusReserva convertToEntityAttribute(String valor) {
        return valor == null ? null : StatusReserva.fromValor(valor);
    }
}
