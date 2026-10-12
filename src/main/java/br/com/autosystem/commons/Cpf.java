package br.com.autosystem.commons;

// Digito verificador do CPF, para os cadastros que o conferem no service (o cliente usa a anotacao
// @CPF; o funcionario precisa decidir quando conferir — ver FuncionarioService).
public final class Cpf {

    private Cpf() {
    }

    // Recebe so os 11 digitos. Sequencias de um digito so (000..., 111...) passam na conta, mas
    // nao existem.
    public static boolean valido(String digitos) {
        if (digitos == null || !digitos.matches("\\d{11}") || digitos.chars().distinct().count() == 1) {
            return false;
        }
        return digito(digitos, 9) == digitos.charAt(9) - '0'
                && digito(digitos, 10) == digitos.charAt(10) - '0';
    }

    // Modulo 11 sobre os primeiros 'tamanho' digitos, com pesos decrescentes a partir de tamanho + 1.
    private static int digito(String digitos, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (digitos.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
