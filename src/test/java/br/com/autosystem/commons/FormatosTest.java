package br.com.autosystem.commons;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

// Os formatos entram em @Pattern, que exige o casamento do texto inteiro (String.matches faz o mesmo).
class FormatosTest {

    @ParameterizedTest
    @ValueSource(strings = {"Ana", "Patrícia Gomes", "João D'Ávila", "Ana-Maria", "José Silva Jr.",
            "Conceição", "  Ana Souza  ", "Müller", "", "   "})
    void nomeDePessoa_aceita(String nome) {
        assertThat(nome.matches(Formatos.NOME_DE_PESSOA)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ana 2", "4na", "Ana_Souza", "Ana@Souza", "Ana (teste)", "12345", "-Ana", "'Ana",
            "<script>", "Ana\nSouza"})
    void nomeDePessoa_recusa(String nome) {
        assertThat(nome.matches(Formatos.NOME_DE_PESSOA)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"(34) 99999-1001", "34999991001", "(34) 3222-1001", "3432221001", "+34 99999 1001",
            "", "  "})
    void telefone_aceita(String telefone) {
        assertThat(telefone.matches(Formatos.TELEFONE)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"99999-1001", "123", "(34) 99999-10011", "telefone", "(34) 9999-100"})
    void telefone_recusa(String telefone) {
        assertThat(telefone.matches(Formatos.TELEFONE)).isFalse();
    }
}
