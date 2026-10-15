package br.com.autosystem.usuario;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.usuario.dto.UsuarioResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

// GET /api/usuarios: com ou sem busca, a lista vem por nome (sem busca vinha na ordem em que o
// Postgres devolvesse as linhas, que nao e garantida e muda a cada UPDATE).
class UsuarioListagemTest extends IntegracaoTest {

    @Autowired
    UsuarioService service;

    @BeforeEach
    void semear() {
        // Gravados fora da ordem alfabetica.
        String[] nomes = {"Zélia Prado", "Bruno Lima", "Marta Souza", "Ana Costa"};
        for (int i = 0; i < nomes.length; i++) {
            jdbc.update("""
                    INSERT INTO usuarios (nome, email, senha, perfil, ativo)
                    VALUES (?, ?, 'hash-de-teste', 'VENDEDOR', TRUE)""",
                    nomes[i], "usuario" + i + "@autosystem.com.br");
        }
    }

    @Test
    void semBusca_vemPorNome() {
        assertThat(service.listar(null)).extracting(UsuarioResponse::nome)
                .containsExactly("Ana Costa", "Bruno Lima", "Marta Souza", "Zélia Prado");
    }

    @Test
    void comBusca_tambemVemPorNome() {
        assertThat(service.listar("a")).extracting(UsuarioResponse::nome)
                .containsExactly("Ana Costa", "Bruno Lima", "Marta Souza", "Zélia Prado");
    }
}
