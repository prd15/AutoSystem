package br.com.autosystem.commons.handler;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.CredenciaisInvalidasException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.MuitasTentativasException;
import br.com.autosystem.commons.exception.PermissaoNegadaException;
import br.com.autosystem.commons.exception.ServicoIndisponivelException;
import br.com.autosystem.commons.exception.UsuarioInativoException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.veiculo.VeiculoComVendaException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

// Tratamento de erro global. Devolve ProblemDetail (RFC 9457) com as propriedades
// estendidas { erro, campos } que o front espera (docs/contrato-de-api.md). Regra de seguranca do
// professor: mensagem em linguagem natural ao cliente; detalhe tecnico so no log.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidacao(MethodArgumentNotValidException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        pd.setTitle("Dados inválidos");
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
        return campo.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    // Regra de campo checada no service (ex.: desconto). Mesmo 422 e formato das validacoes
    // de Bean Validation, com a chave do campo ja em snake_case.
    @ExceptionHandler(ValidacaoException.class)
    public ProblemDetail handleValidacaoDeCampo(ValidacaoException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        pd.setTitle("Dados inválidos");
        pd.setProperty("erro", ex.getMessage());
        pd.setProperty("campos", ex.getCampos());
        return pd;
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ProblemDetail handleNaoEncontrado(EntityNotFoundException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        pd.setTitle("Não encontrado");
        pd.setProperty("erro", ex.getMessage());
        return pd;
    }

    // Login com e-mail/senha invalidos -> 401 (mesma mensagem para os dois casos).
    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ProblemDetail handleCredenciaisInvalidas(CredenciaisInvalidasException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        pd.setTitle("Não autorizado");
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

    // Login bloqueado por excesso de senhas erradas -> 429, com Retry-After em segundos.
    @ExceptionHandler(MuitasTentativasException.class)
    public ResponseEntity<ProblemDetail> handleMuitasTentativas(MuitasTentativasException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        pd.setTitle("Muitas tentativas");
        pd.setProperty("erro", ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, ex.getEspera().toSeconds())))
                .body(pd);
    }

    // Banco fora do ar ou sem conexao livre: nao e erro do usuario nem bug da regra -> 503, para o
    // front dizer "tente de novo" em vez de "erro interno".
    @ExceptionHandler({ServicoIndisponivelException.class, DataAccessResourceFailureException.class,
            CannotCreateTransactionException.class})
    public ProblemDetail handleIndisponivel(Exception ex) {
        log.error("Servico indisponivel", ex);
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        pd.setTitle("Serviço indisponível");
        pd.setProperty("erro", ex instanceof ServicoIndisponivelException
                ? ex.getMessage() : "O sistema está temporariamente indisponível. Tente novamente em instantes.");
        return pd;
    }

    @ExceptionHandler(PermissaoNegadaException.class)
    public ProblemDetail handlePermissaoNegada(PermissaoNegadaException ex) {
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
        pd.setTitle("Não encontrado");
        pd.setProperty("erro", "Recurso não encontrado.");
        return pd;
    }

    // Parametro de path/query com tipo errado (ex.: /api/veiculos/abc, ?de=31/12/2026) -> 400,
    // dizendo qual parametro e o que ele espera.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTipoDeParametro(MethodArgumentTypeMismatchException ex) {
        String esperado = tipoEsperado(ex.getRequiredType());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisição inválida");
        pd.setProperty("erro", esperado == null
                ? "O parâmetro '" + ex.getName() + "' é inválido."
                : "O parâmetro '" + ex.getName() + "' deve ser " + esperado + ".");
        return pd;
    }

    // O que um campo/parametro desse tipo aceita, em linguagem natural; null quando nao ha o que
    // dizer alem de "invalido".
    private static String tipoEsperado(Class<?> tipo) {
        if (tipo == null) {
            return null;
        }
        if (tipo == Boolean.class || tipo == boolean.class) {
            return "true ou false";
        }
        if (Number.class.isAssignableFrom(tipo) || tipo.isPrimitive()) {
            return "um número";
        }
        // LocalDate e os demais tipos de data do java.time (o contrato usa sempre yyyy-mm-dd).
        if ("java.time".equals(tipo.getPackageName())) {
            return "uma data no formato AAAA-MM-DD";
        }
        return null;
    }

    // Parametro obrigatorio ausente na query -> 400.
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleParametroAusente(MissingServletRequestParameterException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisição inválida");
        pd.setProperty("erro", "Parâmetro obrigatório ausente.");
        return pd;
    }

    // Metodo HTTP nao suportado pela rota (ex.: PATCH onde so ha GET/PUT) -> 405.
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMetodoNaoSuportado(HttpRequestMethodNotSupportedException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.METHOD_NOT_ALLOWED);
        pd.setTitle("Método não suportado");
        pd.setProperty("erro", "Método não suportado para este recurso.");
        return pd;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleArgumentoInvalido(IllegalArgumentException ex) {
        // Mensagem fixa ao cliente (nao expor ex.getMessage()); detalhe tecnico so no log.
        log.warn("Argumento invalido: {}", ex.getMessage());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisição inválida");
        pd.setProperty("erro", "Requisição inválida.");
        return pd;
    }

    // Parametro de query/path que fere @Min/@Max/@Pattern (metodos @Validated) -> 400.
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleParametroInvalido(ConstraintViolationException ex) {
        String msg = ex.getConstraintViolations().stream().findFirst()
                .map(ConstraintViolation::getMessage)
                .orElse("Parâmetro inválido.");
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisição inválida");
        pd.setProperty("erro", msg);
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleJsonMalformado(HttpMessageNotReadableException ex) {
        // Valor fora da lista de um enum (combustivel, cambio, status, forma_pagamento) ou com o
        // tipo errado (data fora do formato, texto num campo numerico) e erro de campo, nao JSON
        // quebrado: vira 422 com "campos", como as demais validacoes. JSON realmente malformado
        // (ou com o tipo errado na raiz, sem campo para apontar) continua 400, com mensagem propria.
        Class<?> enumInvalido = enumDoErro(ex.getCause());
        if (enumInvalido != null) {
            return enumForaDaLista((JsonMappingException) ex.getCause(), enumInvalido);
        }
        if (ex.getCause() instanceof MismatchedInputException mie && !caminhoDoCampo(mie).isEmpty()) {
            String esperado = tipoEsperado(mie.getTargetType());
            return campoInvalido(caminhoDoCampo(mie), esperado == null ? "Valor inválido." : "Informe " + esperado + ".");
        }
        log.warn("JSON malformado ou tipo invalido: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Requisição inválida");
        pd.setProperty("erro", "JSON malformado ou valor de campo inválido.");
        return pd;
    }

    // O Jackson reporta valor de enum fora da lista de duas formas: InvalidFormatException quando
    // converte direto, e ValueInstantiationException quando o @JsonCreator do enum lanca.
    private static Class<?> enumDoErro(Throwable causa) {
        if (causa instanceof InvalidFormatException ife
                && ife.getTargetType() != null && ife.getTargetType().isEnum()) {
            return ife.getTargetType();
        }
        if (causa instanceof ValueInstantiationException vie
                && vie.getType() != null && vie.getType().isEnumType()) {
            return vie.getType().getRawClass();
        }
        return null;
    }

    private ProblemDetail enumForaDaLista(JsonMappingException ex, Class<?> enumType) {
        return campoInvalido(caminhoDoCampo(ex), "Valor inválido. Valores aceitos: " + valoresAceitos(enumType) + ".");
    }

    private static ProblemDetail campoInvalido(String caminho, String mensagem) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        pd.setTitle("Dados inválidos");
        pd.setProperty("erro", "Verifique os campos destacados e tente novamente.");
        pd.setProperty("campos", Map.of(paraSnakeCase(caminho), mensagem));
        return pd;
    }

    // Caminho do campo no JSON, como o Jackson reporta: "combustivel", "comercial.limiteDesconto".
    private static String caminhoDoCampo(JsonMappingException ex) {
        return ex.getPath().stream()
                .map(JsonMappingException.Reference::getFieldName)
                .filter(nome -> nome != null && !nome.isBlank())
                .collect(Collectors.joining("."));
    }

    // Valores que o enum aceita no JSON, na ordem declarada (o @JsonValue e sempre getValor()).
    private static String valoresAceitos(Class<?> enumType) {
        return Arrays.stream(enumType.getEnumConstants())
                .map(GlobalExceptionHandler::valorNoJson)
                .collect(Collectors.joining(", "));
    }

    private static String valorNoJson(Object constante) {
        try {
            return String.valueOf(constante.getClass().getMethod("getValor").invoke(constante));
        } catch (ReflectiveOperationException e) {
            return String.valueOf(constante).toLowerCase(Locale.ROOT);
        }
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegridade(DataIntegrityViolationException ex) {
        // Sob concorrencia, o check-then-write pode perder para a constraint do banco. Remapeia
        // pelo nome da constraint para a mensagem de regra (o detalhe tecnico fica so no log).
        String causa = ex.getMostSpecificCause().getMessage();
        log.warn("Violacao de integridade: {}", causa);
        String detalhe = causa == null ? "" : causa.toLowerCase(Locale.ROOT);

        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        pd.setTitle("Conflito");
        if (detalhe.contains("idx_veiculos_placa")) {
            String msg = "Já existe um veículo cadastrado com esta placa.";
            pd.setProperty("erro", msg);
            pd.setProperty("campos", Map.of("placa", msg));
        } else if (detalhe.contains("clientes_cpf_key")) {
            String msg = "Já existe um cliente com este CPF.";
            pd.setProperty("erro", msg);
            pd.setProperty("campos", Map.of("cpf", msg));
        } else if (detalhe.contains("venda_unica_por_veiculo")) {
            pd.setProperty("erro", "Este veículo já foi vendido.");
        } else if (detalhe.contains("idx_financiamentos_veiculo_ativo")) {
            pd.setProperty("erro", "Este veículo já possui um financiamento ativo.");
        } else if (detalhe.contains("consorcios_numero_cota_key")) {
            // Dois cadastros simultaneos sortearam o mesmo numero: basta tentar de novo.
            pd.setProperty("erro", "Não foi possível reservar o número da cota. Tente novamente.");
        } else if (detalhe.contains("funcionarios_cpf_key")) {
            String msg = "Já existe um funcionário cadastrado com este CPF.";
            pd.setProperty("erro", msg);
            pd.setProperty("campos", Map.of("cpf", msg));
        } else if (detalhe.contains("usuarios_email_key")) {
            String msg = "Este e-mail já está sendo utilizado por outro usuário.";
            pd.setProperty("erro", msg);
            pd.setProperty("campos", Map.of("email", msg));
        } else if (detalhe.contains("usuarios_funcionario_id_key")) {
            pd.setProperty("erro", "Este funcionário já possui acesso ao sistema.");
        } else if (detalhe.contains("venda_unica_por_financiamento")) {
            pd.setProperty("erro", "Este financiamento já foi usado em outra venda.");
        } else if (detalhe.contains("venda_unica_por_consorcio")) {
            pd.setProperty("erro", "Esta cota de consórcio já foi usada em outra venda.");
        } else if (SQL_CHAVE_ESTRANGEIRA.equals(sqlState(ex))) {
            // Excluir ou mudar algo que outro registro usa (FK RESTRICT) sem regra propria no service.
            pd.setProperty("erro", "Este registro está ligado a outros dados e não pode ser removido ou alterado.");
        } else if (SQL_UNICIDADE.equals(sqlState(ex))) {
            pd.setProperty("erro", "Já existe um registro com esses dados.");
        } else {
            pd.setProperty("erro", "Operação viola uma restrição de integridade (registro duplicado ou em uso).");
        }
        return pd;
    }

    // Codigos SQLSTATE do Postgres para chave estrangeira e unicidade violadas.
    private static final String SQL_CHAVE_ESTRANGEIRA = "23503";
    private static final String SQL_UNICIDADE = "23505";

    private static String sqlState(DataIntegrityViolationException ex) {
        return ex.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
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
