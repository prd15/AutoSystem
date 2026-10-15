package br.com.autosystem.financeiro;

import br.com.autosystem.commons.Periodo;
import br.com.autosystem.financeiro.dto.ComissaoVendedorResponse;
import br.com.autosystem.financeiro.dto.PagarComissoesRequest;
import br.com.autosystem.financeiro.dto.PagarComissoesResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Comissões (card C2). Acesso admin/gerente pela matriz do B3 (SegurancaConfig).
@RestController
@RequestMapping("/api/comissoes")
public class ComissaoController {

    private final ComissaoService service;

    public ComissaoController(ComissaoService service) {
        this.service = service;
    }

    @GetMapping
    public List<ComissaoVendedorResponse> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        Periodo.exigirValido(de, ate);
        return service.listar(de, ate);
    }

    @PostMapping("/pagar")
    public PagarComissoesResponse pagar(@Valid @RequestBody PagarComissoesRequest request) {
        return service.pagar(request.vendedorId(), request.vendedor(), request.forma());
    }
}
