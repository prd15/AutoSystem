package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.VendaRequest;
import br.com.autosystem.venda.dto.VendaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class VendaService {

    private static final LocalDate DATA_MINIMA = LocalDate.of(2000, 1, 1);
    private static final LocalDate DATA_MAXIMA = LocalDate.of(2100, 12, 31);

    // Teto de desconto (em %). Provisorio: vira configuracoes.comercial.limite_desconto no card B4.
    private static final BigDecimal LIMITE_DESCONTO_PERCENTUAL = new BigDecimal("10");
    private static final BigDecimal CEM = new BigDecimal("100");
    // Mesma tolerancia do front (store.validarDescontoVenda) na comparacao com o teto.
    private static final BigDecimal TOLERANCIA_DESCONTO = new BigDecimal("0.000001");

    private final VendaRepository vendaRepository;
    private final VeiculoRepository veiculoRepository;
    private final ClienteRepository clienteRepository;

    public VendaService(VendaRepository vendaRepository,
                        VeiculoRepository veiculoRepository,
                        ClienteRepository clienteRepository) {
        this.vendaRepository = vendaRepository;
        this.veiculoRepository = veiculoRepository;
        this.clienteRepository = clienteRepository;
    }

    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate) {
        return listar(de, ate, null);
    }

    // vendedorFiltro: null = todas as vendas (admin/gerente); caso contrario, so as do vendedor
    // (filtra-vendedor do card B3). "" (vendedor sem funcionario) nao casa nenhuma venda.
    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate, String vendedorFiltro) {
        boolean semPeriodo = de == null && ate == null;
        LocalDate ini = de != null ? de : DATA_MINIMA;
        LocalDate fim = ate != null ? ate : DATA_MAXIMA;

        List<Venda> vendas;
        if (vendedorFiltro == null) {
            vendas = semPeriodo
                    ? vendaRepository.findAllByOrderByDataVendaDescIdDesc()
                    : vendaRepository.findByDataVendaBetweenOrderByDataVendaDescIdDesc(ini, fim);
        } else {
            vendas = semPeriodo
                    ? vendaRepository.findByVendedorOrderByDataVendaDescIdDesc(vendedorFiltro)
                    : vendaRepository.findByVendedorAndDataVendaBetweenOrderByDataVendaDescIdDesc(vendedorFiltro, ini, fim);
        }
        return vendas.stream().map(VendaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public VendaResponse buscarPorId(Long id) {
        return buscarPorId(id, null);
    }

    // Mesmo escopo da listagem: vendedor so alcanca as proprias vendas; pedir a de outro da 403
    // (e nao 404, que mentiria sobre a venda nao existir).
    @Transactional(readOnly = true)
    public VendaResponse buscarPorId(Long id, String vendedorFiltro) {
        Venda venda = vendaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Venda não encontrada."));
        if (vendedorFiltro != null && !vendedorFiltro.equals(venda.getVendedor())) {
            throw new AcessoNegadoException("Você não tem permissão para acessar uma venda de outro vendedor.");
        }
        return VendaResponse.from(venda);
    }

    @Transactional
    public VendaResponse registrar(VendaRequest req) {
        return registrar(req, null);
    }

    // Endpoint transacional: registra a venda e muda o veiculo para VENDIDO, tudo ou nada.
    // vendedorFiltro: null = admin/gerente, que registram em nome de quem quiserem; preenchido =
    // vendedor logado, e ai a venda sai obrigatoriamente no nome dele (o campo do corpo e ignorado,
    // senao daria para transferir a comissao para outra pessoa).
    @Transactional
    public VendaResponse registrar(VendaRequest req, String vendedorFiltro) {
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
        venda.setVendedor(resolverVendedor(req, vendedorFiltro));
        venda.setValorVenda(valorVenda);
        venda.setDataVenda(req.dataVenda());
        Venda salva = vendaRepository.save(venda);

        // Regra: registrar a venda muda o status do veiculo automaticamente.
        veiculo.setStatus(StatusVeiculo.VENDIDO);

        return VendaResponse.from(salva);
    }

    // Vendedor logado: sempre ele proprio. Conta de vendedor sem funcionario vinculado ("") nao tem
    // nome para atribuir a venda, entao e barrada em vez de gravar um vendedor vazio.
    private String resolverVendedor(VendaRequest req, String vendedorFiltro) {
        if (vendedorFiltro == null) {
            return req.vendedor().trim();
        }
        if (vendedorFiltro.isBlank()) {
            throw new AcessoNegadoException(
                    "Sua conta não está vinculada a um funcionário, então não é possível registrar vendas.");
        }
        return vendedorFiltro;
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
        if (percentual.compareTo(LIMITE_DESCONTO_PERCENTUAL.add(TOLERANCIA_DESCONTO)) > 0) {
            throw new ValidacaoException("valor_venda",
                    "O desconto de " + formatarPercentual(percentual)
                            + "% ultrapassa o limite permitido de "
                            + formatarPercentual(LIMITE_DESCONTO_PERCENTUAL) + "%.");
        }
    }

    // Percentual com 2 casas e virgula decimal, como o front exibe (ex.: "15,00").
    private String formatarPercentual(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
