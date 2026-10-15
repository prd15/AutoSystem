package br.com.autosystem.financeiro;

import br.com.autosystem.commons.Periodo;
import br.com.autosystem.financeiro.dto.FluxoMensalResponse;
import br.com.autosystem.financeiro.dto.ResumoFinanceiroResponse;
import br.com.autosystem.financeiro.dto.SaidaPorCategoriaResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Painel financeiro (card C1). Acesso admin/gerente pela matriz do B3 (SegurancaConfig).
@RestController
@RequestMapping("/api/financeiro")
@Validated
public class FinanceiroController {

    private final FinanceiroService service;

    public FinanceiroController(FinanceiroService service) {
        this.service = service;
    }

    @GetMapping("/resumo")
    public ResumoFinanceiroResponse resumo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        Periodo.exigirValido(de, ate);
        return service.resumo(de, ate);
    }

    // 1 a 36 meses, como a serie de faturamento dos indicadores: sem teto, meses=100000 segurava uma
    // conexao do banco por minutos.
    @GetMapping("/fluxo-mensal")
    public List<FluxoMensalResponse> fluxoMensal(@RequestParam(defaultValue = "6")
                                                 @Min(value = 1, message = "O parâmetro 'meses' deve estar entre 1 e 36")
                                                 @Max(value = 36, message = "O parâmetro 'meses' deve estar entre 1 e 36") int meses) {
        return service.fluxoMensal(meses);
    }

    @GetMapping("/saidas-por-categoria")
    public List<SaidaPorCategoriaResponse> saidasPorCategoria(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        Periodo.exigirValido(de, ate);
        return service.saidasPorCategoria(de, ate);
    }
}
