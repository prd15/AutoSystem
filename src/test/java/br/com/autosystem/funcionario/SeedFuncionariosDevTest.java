package br.com.autosystem.funcionario;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Cpf;
import br.com.autosystem.commons.Formatos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Os funcionarios do seed de dev precisam passar nas regras do proprio cadastro: sao eles que o QA
// abre e edita na tela, e o PUT reenvia nome, CPF e telefone.
class SeedFuncionariosDevTest extends IntegracaoTest {

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        jdbc.execute(new ClassPathResource("db/dev/afterMigrate.sql")
                .getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void funcionariosDoSeedTemCpfNomeETelefoneValidos() {
        List<Map<String, Object>> funcionarios = jdbc.queryForList("SELECT nome, cpf, telefone FROM funcionarios");

        assertThat(funcionarios).hasSize(5);
        for (Map<String, Object> f : funcionarios) {
            String nome = (String) f.get("nome");
            assertThat(Cpf.valido((String) f.get("cpf"))).as("CPF de %s", nome).isTrue();
            assertThat(nome.matches(Formatos.NOME_DE_PESSOA)).as("nome %s", nome).isTrue();
            assertThat(((String) f.get("telefone")).matches(Formatos.TELEFONE)).as("telefone de %s", nome).isTrue();
        }
    }

    @Test
    void clientesDoSeedTemCpfENomeValidos() {
        List<Map<String, Object>> clientes = jdbc.queryForList("SELECT nome, cpf FROM clientes");

        assertThat(clientes).hasSize(5);
        for (Map<String, Object> c : clientes) {
            String nome = (String) c.get("nome");
            assertThat(Cpf.valido((String) c.get("cpf"))).as("CPF de %s", nome).isTrue();
            assertThat(nome.matches(Formatos.NOME_DE_PESSOA)).as("nome %s", nome).isTrue();
        }
    }
}
