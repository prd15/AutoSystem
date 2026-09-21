package br.com.autosystem.commons.handler;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.CredenciaisInvalidasException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.UsuarioInativoException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.veiculo.VeiculoComVendaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

// Tratamento de erro global. Devolve ProblemDetail (RFC 9457) com as propriedades
// estendidas { erro, campos } que o front espera (docs/04). Regra de seguranca do
// professor: mensagem em linguagem natural ao cliente; detalhe tecnico so no log.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidacao(MethodArgumentNotValidException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        pd.setTitle("Dados invalidos");
        pd.setProperty("erro", "Verifique os campos destacados e tente novamente.");

        Map<String, String> campos = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            // Chave em snake_case (valorVenda -> valor_venda), como o formulario do front usa.
            campos.putIfAbsent(paraSnakeCase(fe.getField()), fe.getDefaultMessage());
        }
        pd.setProperty("campos", campos);
        return pd;
    }

    // camelCase da propriedade Java -> snake_case do contrato (front). Ex.: clienteId -> cliente_id.
    private static String paraSnakeCase(String campo) {
        return campo.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }

    // Regra de campo checada no service (ex.: desconto). Mesmo 422 e formato das validacoes
    // de Bean Validation, com a chave do campo ja em snake_case.
    @ExceptionHandler(ValidacaoException.class)
    public ProblemDetail handleValidacaoDeCampo(ValidacaoException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        pd.setTitle("Dados invalidos");
        pd.setProperty("erro", ex.getMessage());
        pd.setProperty("campos", ex.getCampos());
        return pd;
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ProblemDetail handleNaoEncontrado(EntityNotFoundException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        pd.setTitle("Nao encontrado");
        pd.setProperty("erro", ex.getMessage());
        return pd;
    }

    // Login com e-mail/senha invalidos -> 401 (mesma mensagem para os dois casos).
    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ProblemDetail handleCredenciaisInvalidas(CredenciaisInvalidasException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        pd.setTitle("Nao autorizado");
        pd.setProperty("erro", ex.getMessage());
        return pd;
    }

    // Login de conta desativada -> 403.
    @ExceptionHandler(UsuarioInativoException.class)
    public ProblemDetail handleUsuarioInativo(UsuarioInativoException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        pd.setTitle("Acesso negado");
        pd.setProperty("erro", ex.getMessage());
        return pd;
    }

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleRegraDeNegocio(BusinessException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        pd.setTitle("Conflito de regra");
        pd.setProperty("erro", ex.getMessage());
        // Conflito de campo especifico (ex.: CPF duplicado) -> destaca o campo no front.
        if (ex.getCampos() != null) {
            pd.setProperty("campos", ex.getCampos());
        }
        return pd;
    }

    // Especializa o 409 da exclusao bloqueada: alem do 'erro', devolve o bloco 'venda'
    // (id, data_venda, valor_venda, cliente) que o front usa no dialogo de bloqueio.
    @ExceptionHandler(VeiculoComVendaException.class)
    public ProblemDetail handleVeiculoComVenda(VeiculoComVendaException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        pd.setTitle("Conflito de regra");
        pd.setProperty("erro", ex.getMessage());
        pd.setProperty("venda", ex.getVenda());
        return pd;
    }

    // Rota inexistente -> 404 (em vez de cair no catch-all e virar 500).
    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleRotaInexistente(NoResourceFoundException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        pd.setTitle("Nao encontrado");
        pd.setProperty("erro", "Recurso não encontrado.");
        return pd;
    }

    // Parametro de path/query com tipo errado (ex.: /api/veiculos/abc) -> 400.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTipoDeParametro(MethodArgumentTypeMismatchException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisicao invalida");
        pd.setProperty("erro", "Parâmetro inválido.");
        return pd;
    }

    // Parametro obrigatorio ausente na query -> 400.
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleParametroAusente(MissingServletRequestParameterException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisicao invalida");
        pd.setProperty("erro", "Parâmetro obrigatório ausente.");
        return pd;
    }

    // Metodo HTTP nao suportado pela rota (ex.: PATCH onde so ha GET/PUT) -> 405.
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMetodoNaoSuportado(HttpRequestMethodNotSupportedException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.METHOD_NOT_ALLOWED);
        pd.setTitle("Metodo nao suportado");
        pd.setProperty("erro", "Método não suportado para este recurso.");
        return pd;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleArgumentoInvalido(IllegalArgumentException ex) {
        // Mensagem fixa ao cliente (nao expor ex.getMessage()); detalhe tecnico so no log.
        log.warn("Argumento invalido: {}", ex.getMessage());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisicao invalida");
        pd.setProperty("erro", "Requisição inválida.");
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleJsonMalformado(HttpMessageNotReadableException ex) {
        log.warn("JSON malformado ou tipo invalido: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisicao invalida");
        pd.setProperty("erro", "JSON malformado ou valor de campo invalido.");
        return pd;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegridade(DataIntegrityViolationException ex) {
        // detalhe do banco (nomes de tabela/coluna) so no log; corpo generico ao cliente
        log.warn("Violacao de integridade: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        pd.setTitle("Conflito");
        pd.setProperty("erro", "Operacao viola uma restricao de integridade (registro duplicado ou em uso).");
        return pd;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleInesperado(Exception ex) {
        log.error("Erro inesperado", ex);
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        pd.setTitle("Erro interno");
        pd.setProperty("erro", "Erro interno do servidor.");
        return pd;
    }
}
