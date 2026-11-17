package br.com.autosystem;

import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

// Base dos testes de integracao: sobe UM Postgres real (Testcontainers), reutiliza o contexto
// entre as classes e limpa as tabelas antes de cada teste, na ordem segura (CASCADE),
// evitando poluicao entre testes que compartilham o mesmo banco.
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegracaoTest {

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    private FuncionarioRepository funcionarios;

    // Vendedor ativo com este nome. Registrar venda exige que o nome resolva para exatamente um
    // vendedor ativo (senao a venda nasceria orfa), entao os testes que registram precisam semear um.
    // Devolve o id gerado, para quem precisar conferir o vinculo (vendas.vendedor_id).
    protected Long vendedorAtivo(String nome) {
        return jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES (?, ?, '34999990000', 'vendedor', 1.50, 'ativo', DATE '2025-01-01')
                RETURNING id""", Long.class, nome, cpfSintetico());
    }

    // O mesmo vendedor ativo, como entidade: e o que a venda guarda (vendas.vendedor_id).
    protected Funcionario vendedorAtivoEntidade(String nome) {
        return funcionarios.findById(vendedorAtivo(nome)).orElseThrow();
    }

    private Long bancoParceiro;

    // Banco parceiro ativo para os testes que registram financiamento (V18: o contrato aponta para um
    // parceiro). Criado na primeira chamada de cada teste e reaproveitado nas seguintes.
    protected Long bancoParceiro() {
        if (bancoParceiro == null) {
            bancoParceiro = jdbc.queryForObject(
                    "INSERT INTO parceiros (nome, tipo) VALUES ('Banco Parceiro', 'banco') RETURNING id", Long.class);
        }
        return bancoParceiro;
    }

    private Long administradoraParceira;

    // Administradora parceira ativa, dona de todos os grupos de consorcio, para os testes que registram cotas
    // (V18: grupo sem administradora nao aceita cota). Criada na primeira chamada de cada teste.
    protected Long administradoraNosGrupos() {
        if (administradoraParceira == null) {
            administradoraParceira = jdbc.queryForObject("""
                    INSERT INTO parceiros (nome, tipo) VALUES ('Administradora Parceira', 'administradora')
                    RETURNING id""", Long.class);
            jdbc.update("UPDATE consorcio_grupos SET administradora_id = ?", administradoraParceira);
        }
        return administradoraParceira;
    }

    // CPF e UNIQUE e nao ha validacao de digito no banco: basta ser unico dentro do teste.
    private String cpfSintetico() {
        return String.valueOf(10000000000L + (System.nanoTime() % 89999999999L));
    }

    @BeforeEach
    void limparBanco() {
        // consorcio_grupos nao entra: e dado de referencia semeado pela migration (como configuracoes).
        jdbc.execute("TRUNCATE TABLE reservas, consorcios, financiamentos, lancamentos, vendas, veiculos, clientes, usuarios, funcionarios RESTART IDENTITY CASCADE");
        // Parceiros sao referenciados pelos grupos de consorcio (dado de referencia): TRUNCATE ... CASCADE
        // apagaria os grupos junto, entao sai por DELETE, com o id recomecando do 1.
        jdbc.execute("UPDATE consorcio_grupos SET administradora_id = NULL");
        jdbc.execute("DELETE FROM parceiros");
        bancoParceiro = null;
        administradoraParceira = null;
        jdbc.execute("ALTER TABLE parceiros ALTER COLUMN id RESTART WITH 1");
        // As Configuracoes sao um registro unico que varios testes alteram: volta aos valores das
        // migrations, para um teste nao herdar o dia de pagamento ou o limite que outro deixou.
        jdbc.update("""
                UPDATE configuracoes
                   SET nome = 'Concessionária Central', cnpj = NULL, telefone = NULL, email = NULL, cidade = NULL,
                       uf = NULL, comissao_padrao = DEFAULT, limite_desconto = DEFAULT,
                       dia_pagamento_comissao = DEFAULT, prazo_primeira_parcela = DEFAULT, comissao_maxima = DEFAULT,
                       venda_dias_retroativos = DEFAULT, venda_acrescimo_maximo = DEFAULT, lance_fixo_minimo = DEFAULT,
                       lance_fixo_maximo = DEFAULT, lance_embutido_maximo = DEFAULT,
                       prazo_reserva_dias = DEFAULT,
                       desconto_primeira_parcela_financiamento = DEFAULT, desconto_primeira_parcela_consorcio = DEFAULT""");
    }
}
