package br.com.autosystem.relatorio;

import br.com.autosystem.commons.Periodo;
import br.com.autosystem.relatorio.dto.RelatorioResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

// Acesso so para admin e gerente, configurado em SegurancaConfig (/api/relatorios/**).
@RestController
@RequestMapping("/api/relatorios")
public class RelatorioController {

    private final RelatorioService service;

    public RelatorioController(RelatorioService service) {
        this.service = service;
    }

    // de/ate opcionais e inclusivos (yyyy-mm-dd); sem os dois, todo o periodo.
    @GetMapping
    public RelatorioResponse relatorio(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        Periodo.exigirValido(de, ate);
        return service.relatorio(de, ate);
    }
}
