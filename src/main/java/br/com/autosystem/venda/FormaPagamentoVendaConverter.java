package br.com.autosystem.venda;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava a forma de pagamento em minusculo no banco (VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class FormaPagamentoVendaConverter implements AttributeConverter<FormaPagamentoVenda, String> {

    @Override
    public String convertToDatabaseColumn(FormaPagamentoVenda forma) {
        return forma == null ? null : forma.getValor();
    }

    @Override
    public FormaPagamentoVenda convertToEntityAttribute(String valor) {
        return valor == null ? null : FormaPagamentoVenda.fromValor(valor);
    }
}
