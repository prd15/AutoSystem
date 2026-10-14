package br.com.autosystem.commons.handler;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

// O que o banco recusa sob concorrencia (ou sem regra propria no service) chega ao usuario com a
// mensagem da regra, e nao com "registro duplicado ou em uso". O detalhe tecnico fica so no log.
class IntegridadeContratoTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static DataIntegrityViolationException violacao(String mensagemDoBanco, PSQLState estado) {
        return new DataIntegrityViolationException("x", new PSQLException(mensagemDoBanco, estado));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "funcionarios_cpf_key|Já existe um funcionário cadastrado com este CPF.",
            "usuarios_email_key|Este e-mail já está sendo utilizado por outro usuário.",
            "usuarios_funcionario_id_key|Este funcionário já possui acesso ao sistema.",
            "venda_unica_por_financiamento|Este financiamento já foi usado em outra venda.",
            "venda_unica_por_consorcio|Esta cota de consórcio já foi usada em outra venda.",
            "clientes_cpf_key|Já existe um cliente com este CPF.",
            "idx_veiculos_placa|Já existe um veículo cadastrado com esta placa."
    })
    void constraintConhecida_mensagemDaRegra(String constraint, String mensagem) {
        ProblemDetail pd = handler.handleIntegridade(violacao(
                "ERROR: duplicate key value violates unique constraint \"" + constraint + "\"", PSQLState.UNIQUE_VIOLATION));

        assertThat(pd.getStatus()).isEqualTo(409);
        assertThat(pd.getProperties()).containsEntry("erro", mensagem);
    }

    @ParameterizedTest(name = "{0} vai para o campo {1}")
    @CsvSource({"funcionarios_cpf_key, cpf", "usuarios_email_key, email"})
    void constraintDeCampo_destacaOCampo(String constraint, String campo) {
        ProblemDetail pd = handler.handleIntegridade(violacao(
                "ERROR: duplicate key value violates unique constraint \"" + constraint + "\"", PSQLState.UNIQUE_VIOLATION));

        assertThat(pd.getProperties().get("campos")).asInstanceOf(
                org.assertj.core.api.InstanceOfAssertFactories.MAP).containsKey(campo);
    }

    @org.junit.jupiter.api.Test
    void chaveEstrangeiraSemRegraPropria_mensagemDeRegistroEmUso() {
        ProblemDetail pd = handler.handleIntegridade(violacao(
                "ERROR: update or delete on table \"clientes\" violates foreign key constraint \"vendas_cliente_id_fkey\"",
                PSQLState.FOREIGN_KEY_VIOLATION));

        assertThat(pd.getProperties()).containsEntry("erro",
                "Este registro está ligado a outros dados e não pode ser removido ou alterado.");
    }

    @org.junit.jupiter.api.Test
    void unicidadeSemRegraPropria_mensagemDeRegistroRepetido() {
        ProblemDetail pd = handler.handleIntegridade(violacao(
                "ERROR: duplicate key value violates unique constraint \"outra_constraint\"", PSQLState.UNIQUE_VIOLATION));

        assertThat(pd.getProperties()).containsEntry("erro", "Já existe um registro com esses dados.");
    }
}
