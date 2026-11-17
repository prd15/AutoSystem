package br.com.autosystem.parceiro;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.parceiro.dto.ParceiroRequest;
import br.com.autosystem.parceiro.dto.ParceiroResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

// Instituicoes parceiras. Cadastro e edicao so pelo admin (matriz do SegurancaConfig); leitura por todos.
// Os financiamentos e consorcios usam parceiroAtivo() para exigir um parceiro ativo do tipo certo.
@Service
public class ParceiroService {

    private final ParceiroRepository repository;

    public ParceiroService(ParceiroRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ParceiroResponse> listar(TipoParceiro tipo, Boolean ativo) {
        return repository.listar(tipo, ativo).stream().map(ParceiroResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ParceiroResponse buscarPorId(Long id) {
        return ParceiroResponse.from(carregar(id));
    }

    @Transactional
    public ParceiroResponse criar(ParceiroRequest req) {
        Parceiro p = new Parceiro();
        aplicar(p, req);
        return ParceiroResponse.from(repository.save(p));
    }

    @Transactional
    public ParceiroResponse atualizar(Long id, ParceiroRequest req) {
        Parceiro p = carregar(id);
        // Um banco com contratos nao vira administradora (nem o contrario): o contrato ficaria apontando
        // para um parceiro do tipo errado.
        if (req.tipo() != p.getTipo() && repository.emUso(id)) {
            throw new BusinessException("Este parceiro já está em uso e não pode mudar de tipo.", "tipo",
                    "Este parceiro já está em uso e não pode mudar de tipo.");
        }
        aplicar(p, req);
        return ParceiroResponse.from(repository.save(p));
    }

    // Parceiro que um contrato ou cota novo vai usar: precisa existir, ser do tipo certo e estar ativo.
    // Erro 422 no campo de quem chamou (banco_id, financiamento.banco_id, administradora_id...).
    @Transactional(readOnly = true)
    public Parceiro parceiroAtivo(Long id, TipoParceiro tipo, String campo) {
        if (id == null) {
            throw new ValidacaoException(campo, tipo.selecione());
        }
        Parceiro p = repository.findById(id)
                .filter(encontrado -> encontrado.getTipo() == tipo)
                .orElseThrow(() -> new ValidacaoException(campo, tipo.selecioneCadastrado()));
        if (!p.isAtivo()) {
            throw new ValidacaoException(campo, tipo.inativo(p.getNome()));
        }
        return p;
    }

    private void aplicar(Parceiro p, ParceiroRequest req) {
        String nome = req.nome().trim();
        String cnpj = cnpj(req.cnpj());
        repository.mesmoNome(req.tipo(), nome)
                .filter(outro -> !outro.getId().equals(p.getId()))
                .ifPresent(outro -> {
                    String msg = req.tipo().nomeRepetido();
                    throw new BusinessException(msg, "nome", msg);
                });
        if (cnpj != null) {
            repository.findByCnpj(cnpj)
                    .filter(outro -> !outro.getId().equals(p.getId()))
                    .ifPresent(outro -> {
                        String msg = "Já existe um parceiro com este CNPJ.";
                        throw new BusinessException(msg, "cnpj", msg);
                    });
        }
        p.setNome(nome);
        p.setTipo(req.tipo());
        p.setCnpj(cnpj);
        p.setAtivo(req.ativo() == null || req.ativo());
    }

    // Aceita com ou sem mascara; grava so os 14 caracteres, em maiusculo (CNPJ alfanumerico da Receita:
    // 12 letras ou numeros e 2 digitos verificadores). Vazio = sem CNPJ.
    private static String cnpj(String informado) {
        if (informado == null || informado.isBlank()) {
            return null;
        }
        String limpo = informado.replaceAll("[.\\-/\\s]", "").toUpperCase(Locale.ROOT);
        if (!limpo.matches("[0-9A-Z]{12}[0-9]{2}")) {
            throw new ValidacaoException("cnpj", "CNPJ inválido: informe os 14 caracteres (ex.: 12.345.678/0001-90).");
        }
        return limpo;
    }

    private Parceiro carregar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Parceiro não encontrado."));
    }
}
