package br.com.autosystem.indicador;

import br.com.autosystem.indicador.dto.EstoquePorMarca;
import br.com.autosystem.indicador.dto.FaturamentoMensal;
import br.com.autosystem.indicador.dto.IndicadoresResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

    public IndicadorController(IndicadorService service) {
        this.service = service;
    }

    @GetMapping
    public IndicadoresResponse indicadores() {
        return service.indicadores();
    }

    @GetMapping("/faturamento-mensal")
    public List<FaturamentoMensal> faturamentoMensal(
            @RequestParam(defaultValue = "6")
            @Min(value = 1, message = "O parâmetro 'meses' deve estar entre 1 e 36")
            @Max(value = 36, message = "O parâmetro 'meses' deve estar entre 1 e 36") int meses) {
        return service.faturamentoMensal(meses);
    }

    @GetMapping("/estoque-por-marca")
    public List<EstoquePorMarca> estoquePorMarca() {
        return service.estoquePorMarca();
    }
}
