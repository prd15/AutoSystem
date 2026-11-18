package br.com.autosystem.parceiro;

import br.com.autosystem.commons.exception.ValidacaoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

// parceiroAtivo: a regra que os financiamentos e consorcios usam para aceitar um parceiro em contrato novo.
@ExtendWith(MockitoExtension.class)
class ParceiroServiceTest {

    @Mock
    ParceiroRepository repository;

    ParceiroService service;

    @BeforeEach
    void init() {
        service = new ParceiroService(repository);
    }

    @Test
    void parceiroAtivo_doTipoCerto_devolveOParceiro() {
        Parceiro itau = parceiro("Itaú", TipoParceiro.BANCO, true);
        when(repository.findById(1L)).thenReturn(Optional.of(itau));

        assertThat(service.parceiroAtivo(1L, TipoParceiro.BANCO, "banco_id")).isSameAs(itau);
    }

    @Test
    void parceiroAtivo_semId_422NoCampoDeQuemChamou() {
        assertThatThrownBy(() -> service.parceiroAtivo(null, TipoParceiro.BANCO, "financiamento.banco_id"))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos())
                        .containsEntry("financiamento.banco_id", "Selecione o banco parceiro."));
    }

    @Test
    void parceiroAtivo_bancoInativo_422ComONome() {
        when(repository.findById(4L)).thenReturn(Optional.of(parceiro("Banco Sul", TipoParceiro.BANCO, false)));

        assertThatThrownBy(() -> service.parceiroAtivo(4L, TipoParceiro.BANCO, "banco_id"))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos()).containsEntry("banco_id",
                        "O banco Banco Sul está inativo e não pode ser usado em contratos novos."));
    }

    @Test
    void parceiroAtivo_deOutroTipo_422() {
        when(repository.findById(2L)).thenReturn(Optional.of(parceiro("Consórcio Aurora", TipoParceiro.ADMINISTRADORA, true)));

        assertThatThrownBy(() -> service.parceiroAtivo(2L, TipoParceiro.BANCO, "banco_id"))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos())
                        .containsEntry("banco_id", "Selecione um banco parceiro cadastrado."));
    }

    @Test
    void parceiroAtivo_inativo_422ComONome() {
        when(repository.findById(3L)).thenReturn(Optional.of(parceiro("Consórcio Aurora", TipoParceiro.ADMINISTRADORA, false)));

        assertThatThrownBy(() -> service.parceiroAtivo(3L, TipoParceiro.ADMINISTRADORA, "grupo"))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos()).containsEntry("grupo",
                        "A administradora Consórcio Aurora está inativa e não pode ser usada em cotas novas."));
    }

    private static Parceiro parceiro(String nome, TipoParceiro tipo, boolean ativo) {
        Parceiro p = new Parceiro();
        p.setNome(nome);
        p.setTipo(tipo);
        p.setAtivo(ativo);
        return p;
    }
}
