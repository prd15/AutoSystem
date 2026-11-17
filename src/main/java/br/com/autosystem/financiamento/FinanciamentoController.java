package br.com.autosystem.financiamento;

import br.com.autosystem.commons.security.EscopoVendedor;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.financiamento.dto.FinanciamentoRequest;
import br.com.autosystem.financiamento.dto.FinanciamentoResponse;
import br.com.autosystem.financiamento.dto.PrimeiraParcelaRequest;
import br.com.autosystem.financiamento.dto.SimulacaoRequest;
import br.com.autosystem.financiamento.dto.SimulacaoResponse;
import br.com.autosystem.financiamento.dto.StatusFinanciamentoRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Financiamentos (card C3). Listar/registrar/simular: qualquer perfil (vendedor só vê e registra os
// próprios). Confirmar a 1ª parcela e mudar status: admin/gerente (matriz do SegurancaConfig).
@RestController
@RequestMapping("/api/financiamentos")
public class FinanciamentoController {

    private final FinanciamentoService service;
    private final EscopoVendedor escopoVendedor;

    public FinanciamentoController(FinanciamentoService service, EscopoVendedor escopoVendedor) {
        this.service = service;
        this.escopoVendedor = escopoVendedor;
    }

    // em_atraso (opcional): true traz so os contratos com a 1a parcela vencida e nao confirmada.
    @GetMapping
    public List<FinanciamentoResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                              @RequestParam(name = "em_atraso", required = false) Boolean emAtraso) {
        return service.listar(escopoVendedor.escopo(principal), emAtraso);
    }

    @PostMapping
    public ResponseEntity<FinanciamentoResponse> criar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                       @Valid @RequestBody FinanciamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.criar(request, escopoVendedor.escopo(principal)));
    }

    // Confirma a 1a parcela (admin e gerente): o contrato passa a primeira_parcela_paga e nao muda mais.
    @PostMapping("/{id}/primeira-parcela")
    public FinanciamentoResponse confirmarPrimeiraParcela(@PathVariable("id") Long id,
                                                          @Valid @RequestBody PrimeiraParcelaRequest request) {
        return service.confirmarPrimeiraParcela(id, request.dataPagamento());
    }

    @PatchMapping("/{id}/status")
    public FinanciamentoResponse atualizarStatus(@PathVariable("id") Long id,
                                                 @Valid @RequestBody StatusFinanciamentoRequest request) {
        return service.atualizarStatus(id, request.status());
    }

    @PostMapping("/simular")
    public SimulacaoResponse simular(@Valid @RequestBody SimulacaoRequest request) {
        return service.simular(request);
    }
}
