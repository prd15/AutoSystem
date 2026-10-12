package br.com.autosystem.commons;

// Formatos de campo validados em mais de um cadastro, num lugar so. Sao constantes porque entram
// em anotacoes (@Pattern). Campo vazio passa em todos: quem cobra o preenchimento e o @NotBlank.
public final class Formatos {

    private Formatos() {
    }

    // Nome de pessoa: comeca por letra e so tem letras (com acento), espaco, apostrofo, hifen e
    // ponto — "D'Ávila", "Ana-Maria", "Jr." passam; numeros e outros simbolos nao.
    public static final String NOME_DE_PESSOA = "^\\s*$|^\\s*\\p{L}[\\p{L} .'’-]*$";

    // Texto livre que precisa ter ao menos uma letra (marca, modelo, descricao): "320i" e "Onix 1.0"
    // passam; "123" e "---" nao.
    public static final String COM_ALGUMA_LETRA = "^\\s*$|^.*\\p{L}.*$";

    // Cor: so letras (com acento), espaco e hifen ("Azul-marinho", "Cinza chumbo").
    public static final String COR = "^\\s*$|^\\s*\\p{L}[\\p{L} -]*$";

    // Telefone com DDD: 10 digitos (fixo) ou 11 (celular), ignorando a mascara.
    public static final String TELEFONE = "^\\s*$|^\\D*(\\d\\D*){10,11}$";
}
