package br.com.autosystem.financeiro;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class CategoriaLancamentoConverter implements AttributeConverter<CategoriaLancamento, String> {

    @Override
    public String convertToDatabaseColumn(CategoriaLancamento categoria) {
        return categoria == null ? null : categoria.getValor();
    }

    @Override
    public CategoriaLancamento convertToEntityAttribute(String valor) {
        return valor == null ? null : CategoriaLancamento.fromValor(valor);
    }
}
