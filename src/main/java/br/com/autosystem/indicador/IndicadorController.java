package br.com.autosystem.indicador;

import br.com.autosystem.commons.security.EscopoVendedor;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.indicador.dto.EstoquePorMarca;
import br.com.autosystem.indicador.dto.FaturamentoMensal;
import br.com.autosystem.indicador.dto.IndicadoresResponse;
import br.com.autosystem.reserva.ReservaService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/indicadores")
@Validated
public class IndicadorController {

    private final IndicadorService service;
    private final ReservaService reservaService;
    private final EscopoVendedor escopoVendedor;

    public IndicadorController(IndicadorService service, ReservaService reservaService,
                               EscopoVendedor escopoVendedor) {
        this.service = service;
        this.reservaService = reservaService;
        this.escopoVendedor = escopoVendedor;
    }

    // Números de vendas contam só as do vendedor logado, por vendedor_id; o estoque continua da
    // loja (cards B3 e 116). Antes, expira as reservas vencidas numa transação própria, para
    // "reservados" não contar carro já liberado. Fica aqui, e não no IndicadorService, porque a
    // venda chama o service dentro da própria transação: expirar ali travaria as linhas de outros
    // veículos no meio da venda (risco de deadlock com uma leitura do Estoque).
    @GetMapping
    public IndicadoresResponse indicadores(@AuthenticationPrincipal UsuarioPrincipal principal) {
        reservaService.expirarVencidas();
        return service.indicadores(escopoVendedor.escopo(principal));
    }

    @GetMapping("/faturamento-mensal")
    public List<FaturamentoMensal> faturamentoMensal(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                     @RequestParam(defaultValue = "6")
                                                     @Min(value = 1, message = "O parâmetro 'meses' deve estar entre 1 e 36")
                                                     @Max(value = 36, message = "O parâmetro 'meses' deve estar entre 1 e 36") int meses) {
        return service.faturamentoMensal(meses, escopoVendedor.escopo(principal));
    }

    @GetMapping("/estoque-por-marca")
    public List<EstoquePorMarca> estoquePorMarca() {
        return service.estoquePorMarca();
    }
}
