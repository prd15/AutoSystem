package br.com.autosystem.commons;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CpfTest {

    @ParameterizedTest
    @ValueSource(strings = {"52998224725", "11144477735", "12345678909", "98765432100", "16899535009"})
    void digitosVerificadoresCorretos_valido(String cpf) {
        assertThat(Cpf.valido(cpf)).isTrue();
    }

    // Um digito trocado, sequencias de um digito so (a conta fecha, mas o CPF nao existe), tamanho
    // errado e o que nao e so digito (a mascara e tirada antes, por quem chama).
    @ParameterizedTest
    @ValueSource(strings = {"52998224724", "12345678910", "00000000000", "11111111111", "99999999999",
            "5299822472", "529982247250", "529.982.247-25", "5299822472a"})
    void foraDaRegra_invalido(String cpf) {
        assertThat(Cpf.valido(cpf)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void nuloOuVazio_invalido(String cpf) {
        assertThat(Cpf.valido(cpf)).isFalse();
    }
}
