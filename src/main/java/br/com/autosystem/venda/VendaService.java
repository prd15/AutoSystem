package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.VendaRequest;
import br.com.autosystem.venda.dto.VendaResponse;
import org.springframework.stereotype.Service;
import br.com.autosystem.configuracao.ConfiguracaoService;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class VendaService {

    private static final String ACESSO_NEGADO_VENDA =
            "Você não tem permissão para acessar uma venda de outro vendedor.";

    private static final LocalDate DATA_MINIMA = LocalDate.of(2000, 1, 1);
    private static final LocalDate DATA_MAXIMA = LocalDate.of(2100, 12, 31);

    // Teto de desconto (em %): vem de configuracoes.comercial.limite_desconto, que so o admin
    // altera e que a propria API limita a 10% (decisao do P.O. de 18/09/2026).
    private static final BigDecimal CEM = new BigDecimal("100");
    // Mesma tolerancia do front (store.validarDescontoVenda) na comparacao com o teto.
    private static final BigDecimal TOLERANCIA_DESCONTO = new BigDecimal("0.000001");

    private final VendaRepository vendaRepository;
    private final VeiculoRepository veiculoRepository;
    private final ClienteRepository clienteRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final ConfiguracaoService configuracaoService;

    public VendaService(VendaRepository vendaRepository,
                        VeiculoRepository veiculoRepository,
                        ClienteRepository clienteRepository,
                        FuncionarioRepository funcionarioRepository,
                        ConfiguracaoService configuracaoService) {
        this.vendaRepository = vendaRepository;
        this.veiculoRepository = veiculoRepository;
        this.clienteRepository = clienteRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.configuracaoService = configuracaoService;
    }

    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate) {
        return listar(de, ate, EscopoVendas.todas());
    }

    // Filtra-vendedor do card B3, agora por vendedor_id. Vendedor sem vinculo nao ve nada.
    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            return List.of();
        }

        boolean semPeriodo = de == null && ate == null;
        LocalDate ini = de != null ? de : DATA_MINIMA;
        LocalDate fim = ate != null ? ate : DATA_MAXIMA;

        List<Venda> vendas;
        if (alvo.irrestrito()) {
            vendas = semPeriodo
                    ? vendaRepository.findAllByOrderByDataVendaDescIdDesc()
                    : vendaRepository.findByDataVendaBetweenOrderByDataVendaDescIdDesc(ini, fim);
        } else {
            Long vendedorId = alvo.funcionarioId();
            vendas = semPeriodo
                    ? vendaRepository.findByVendedorIdOrderByDataVendaDescIdDesc(vendedorId)
                    : vendaRepository.findByVendedorIdAndDataVendaBetweenOrderByDataVendaDescIdDesc(vendedorId, ini, fim);
        }
        return vendas.stream().map(VendaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public VendaResponse buscarPorId(Long id) {
        return buscarPorId(id, EscopoVendas.todas());
    }

    // Mesmo escopo da listagem: vendedor so alcanca as proprias vendas; pedir a de outro da 403
    // (e nao 404, que mentiria sobre a venda nao existir). Autorizacao por vendedor_id.
    @Transactional(readOnly = true)
    public VendaResponse buscarPorId(Long id, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Sem vinculo, nenhuma venda e dele: nega antes de consultar, senao id existente daria 403 e
        // id inexistente daria 404, revelando quais vendas existem.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(ACESSO_NEGADO_VENDA);
        }
        Venda venda = vendaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Venda não encontrada."));
        if (!alvo.alcanca(venda.getVendedorId())) {
            throw new AcessoNegadoException(ACESSO_NEGADO_VENDA);
        }
        return VendaResponse.from(venda);
    }

    @Transactional
    public VendaResponse registrar(VendaRequest req) {
        return registrar(req, EscopoVendas.todas());
    }

    // Endpoint transacional: registra a venda e muda o veiculo para VENDIDO, tudo ou nada.
    // escopo irrestrito = admin/gerente, que registram em nome de quem quiserem; escopo vinculado =
    // vendedor logado, e ai a venda sai obrigatoriamente no nome dele (o campo do corpo e ignorado,
    // senao daria para transferir a comissao para outra pessoa).
    @Transactional
    public VendaResponse registrar(VendaRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Antes de qualquer consulta: quem nao pode registrar nao descobre por 404/409/422 se o
        // veiculo existe ou se ja foi vendido.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(
                    "Sua conta não está vinculada a um funcionário, então não é possível registrar vendas.");
        }

        Veiculo veiculo = veiculoRepository.findById(req.veiculoId())
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));

        // Regra: veiculo vendido nao pode ser vendido de novo.
        if (veiculo.getStatus() == StatusVeiculo.VENDIDO) {
            throw new BusinessException("Este veículo já foi vendido.");
        }

        // Arredonda o dinheiro na entrada (2 casas) para o que grava e o que valida/devolve baterem.
        BigDecimal valorVenda = req.valorVenda().setScale(2, RoundingMode.HALF_UP);
        validarDesconto(veiculo.getPreco(), valorVenda, req.formaPagamento());

        // TODO(card D1): forma_pagamento hoje so e usada para validar o desconto; ainda nao e
        // persistida na venda (a entidade nao tem a coluna). Persistir quando o D1 entrar.
        Venda venda = new Venda();
        venda.setVeiculo(veiculo);
        venda.setCliente(cliente);
        aplicarVendedor(venda, req, alvo);
        venda.setValorVenda(valorVenda);
        venda.setDataVenda(req.dataVenda());
        Venda salva = vendaRepository.save(venda);

        // Regra: registrar a venda muda o status do veiculo automaticamente.
        veiculo.setStatus(StatusVeiculo.VENDIDO);

        return VendaResponse.from(salva);
    }

    // Vendedor logado: sempre ele proprio, gravando o vinculo (vendedor_id) e o nome na coluna de
    // texto, que continua sendo o que o front le ate o card D1.
    // Admin/gerente escolhem o vendedor pelo corpo, e o vinculo e resolvido pelo nome. Nenhuma venda
    // nasce orfa: sem vinculo ela sumiria da lista do vendedor legitimo e faltaria para comissao e
    // lancamento, entao nome que nao resolve para exatamente um vendedor ativo e recusado.
    private void aplicarVendedor(Venda venda, VendaRequest req, EscopoVendas escopo) {
        if (!escopo.irrestrito()) {
            venda.setVendedorId(escopo.funcionarioId());
            venda.setVendedor(escopo.nomeFuncionario());
            return;
        }
        String nome = req.vendedor().trim();
        venda.setVendedor(nome);
        venda.setVendedorId(idDoVendedorAtivo(nome));
    }

    // TODO(card D1): receber vendedor_id no corpo acaba com a resolucao por nome. Hoje o front
    // (venda-dialog.tsx) manda o nome, entao mudar o contrato aqui quebraria a tela.
    private Long idDoVendedorAtivo(String nome) {
        List<Funcionario> candidatos = funcionarioRepository
                .findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO)
                .stream()
                .filter(f -> nome.equalsIgnoreCase(f.getNome()))
                .toList();
        if (candidatos.isEmpty()) {
            throw new ValidacaoException("vendedor", "Nenhum vendedor ativo com este nome.");
        }
        if (candidatos.size() > 1) {
            throw new ValidacaoException("vendedor",
                    "Há mais de um vendedor ativo com este nome. Selecione pelo identificador.");
        }
        return candidatos.get(0).getId();
    }

    // Desconto = preco de tabela menos o valor negociado (so quando ha desconto de fato;
    // venda a tabela ou acima dela -- agio -- e sempre livre). Regra: desconto so em venda
    // a vista. Erro 422 no campo valor_venda, como o formulario do front espera.
    private void validarDesconto(BigDecimal preco, BigDecimal valorVenda, FormaPagamentoVenda forma) {
        boolean temDesconto = preco != null && valorVenda != null
                && preco.signum() > 0 && valorVenda.compareTo(preco) < 0;
        if (!temDesconto) {
            return;
        }
        if (forma != FormaPagamentoVenda.AVISTA) {
            throw new ValidacaoException("valor_venda", "Desconto é permitido somente em vendas à vista.");
        }
        // Regra: desconto (a vista) nao pode passar do teto. Mesma mensagem/formato do front
        // (store.validarDescontoVenda): mostra o percentual com 2 casas e virgula.
        BigDecimal percentual = preco.subtract(valorVenda)
                .multiply(CEM)
                .divide(preco, 6, RoundingMode.HALF_UP);
        BigDecimal limite = configuracaoService.limiteDesconto();
        if (percentual.compareTo(limite.add(TOLERANCIA_DESCONTO)) > 0) {
            throw new ValidacaoException("valor_venda",
                    "O desconto de " + formatarPercentual(percentual)
                            + "% ultrapassa o limite permitido de "
                            + formatarPercentual(limite) + "%.");
        }
    }

    // Percentual com 2 casas e virgula decimal, como o front exibe (ex.: "15,00").
    private String formatarPercentual(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
