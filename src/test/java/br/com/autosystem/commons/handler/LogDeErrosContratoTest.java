package br.com.autosystem.commons.handler;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card E2: erro de cliente (4xx) nao vira stack trace nem linha ERROR no log, senao o erro real de
// servidor some no meio do barulho (achado da auditoria de 17/09/2026). O erro inesperado (500)
// continua registrado com stack trace, e o cliente so recebe a mensagem generica.
@AutoConfigureMockMvc(addFilters = false)
@ExtendWith(OutputCaptureExtension.class)
class LogDeErrosContratoTest extends IntegracaoTest {

    private static final String CLIENTE = """
            {"nome":"Ana Souza","cpf":"529.982.247-25","telefone":"(34) 99999-0000"}""";

    @Autowired
    MockMvc mockMvc;

    @Test
    void errosDeCliente_naoDeixamStackTraceNemLinhaDeErroNoLog(CapturedOutput log) throws Exception {
        mockMvc.perform(get("/api/rota-que-nao-existe")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/veiculos/abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/veiculos/999999")).andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/veiculos/1")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content("{isto nao e json"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity());
        // 409 por regra de negocio: o segundo cadastro com o mesmo CPF.
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(CLIENTE))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(CLIENTE))
                .andExpect(status().isConflict());

        assertThat(log.getAll()).doesNotContain("\tat ").doesNotContain(" ERROR ");
    }

    @Test
    void erroInesperado_ficaNoLogComStackTrace_eOClienteRecebeSoAMensagemGenerica(CapturedOutput log) {
        ProblemDetail resposta = new GlobalExceptionHandler()
                .handleInesperado(new IllegalStateException("detalhe interno que o cliente nao pode ver"));

        assertThat(resposta.getStatus()).isEqualTo(500);
        assertThat(resposta.getProperties()).containsEntry("erro", "Erro interno do servidor.");
        assertThat(resposta.toString()).doesNotContain("detalhe interno");
        assertThat(log.getAll()).contains(" ERROR ")
                .contains("detalhe interno que o cliente nao pode ver")
                .contains("\tat ");
    }
}
