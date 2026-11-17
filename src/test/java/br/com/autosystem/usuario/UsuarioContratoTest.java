package br.com.autosystem.usuario;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP do recurso usuarios: lista (com busca por nome) e detalhe, em snake_case, perfil em
// minusculas e datas yyyy-mm-dd. A garantia principal: a senha nunca sai na resposta, nem o hash.
// Sem o filtro de seguranca: a matriz de acesso (so admin) fica em AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class UsuarioContratoTest extends IntegracaoTest {

    private static final String DATA = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository repository;
    @Autowired
    PasswordEncoder passwordEncoder;

    private Long salvar(String nome, String email, Perfil perfil) {
        Usuario u = new Usuario();
        u.setNome(nome);
        u.setEmail(email);
        u.setSenha(passwordEncoder.encode("123456"));
        u.setPerfil(perfil);
        u.setAtivo(true);
        return repository.save(u).getId();
    }

    @Test
    void listar_200_emOrdemDeNome_semSenhaNemHash() throws Exception {
        salvar("Bruno Admin", "bruno@autosystem.com.br", Perfil.ADMIN);
        salvar("Ana Gerente", "ana@autosystem.com.br", Perfil.GERENTE);

        mockMvc.perform(get("/api/usuarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Ana Gerente"))
                .andExpect(jsonPath("$[0].perfil").value("gerente"))
                .andExpect(jsonPath("$[0].ativo").value(true))
                .andExpect(jsonPath("$[0].criado_em").value(matchesPattern(DATA)))
                .andExpect(jsonPath("$[0].senha").doesNotExist())
                .andExpect(content().string(not(containsString("$2"))));
    }

    @Test
    void listar_comBusca_filtraPeloNome() throws Exception {
        salvar("Bruno Admin", "bruno@autosystem.com.br", Perfil.ADMIN);
        salvar("Ana Gerente", "ana@autosystem.com.br", Perfil.GERENTE);

        mockMvc.perform(get("/api/usuarios").param("busca", "brun"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("bruno@autosystem.com.br"));
    }

    @Test
    void buscarPorId_200_semSenhaNemHash() throws Exception {
        Long id = salvar("Ana Gerente", "ana@autosystem.com.br", Perfil.GERENTE);

        mockMvc.perform(get("/api/usuarios/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("ana@autosystem.com.br"))
                .andExpect(jsonPath("$.perfil").value("gerente"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(content().string(not(containsString("$2"))));
    }

    @Test
    void buscarPorId_inexistente_404ComErro() throws Exception {
        mockMvc.perform(get("/api/usuarios/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Usuário não encontrado."));
    }
}
