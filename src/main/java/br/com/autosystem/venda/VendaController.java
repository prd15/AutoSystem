package br.com.autosystem.venda;

import br.com.autosystem.commons.Periodo;
import br.com.autosystem.commons.security.EscopoVendedor;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.venda.dto.VendaComFinanciamentoRequest;
import br.com.autosystem.venda.dto.VendaDetalheResponse;
import br.com.autosystem.venda.dto.VendaRegistradaResponse;
import br.com.autosystem.venda.dto.VendaRequest;
import br.com.autosystem.venda.dto.VendaResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/vendas")
public class VendaController {

    private final VendaService service;
    private final EscopoVendedor escopoVendedor;

    public VendaController(VendaService service, EscopoVendedor escopoVendedor) {
        this.service = service;
        this.escopoVendedor = escopoVendedor;
    }

    // Vendedor logado vê só as próprias vendas; admin/gerente veem todas (card B3).
    @GetMapping
    public List<VendaResponse> listar(
            @AuthenticationPrincipal UsuarioPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        Periodo.exigirValido(de, ate);
        return service.listar(de, ate, escopoVendedor.escopo(principal));
    }

    // Mesmo escopo da listagem: vendedor pedindo a venda de outro recebe 403.
    @GetMapping("/{id}")
    public VendaDetalheResponse buscarPorId(@AuthenticationPrincipal UsuarioPrincipal principal,
                                     @PathVariable("id") Long id) {
        return service.buscarPorId(id, escopoVendedor.escopo(principal));
    }

    // POST transacional: cliente novo (se veio embutido), venda, veiculo vendido, contrato/cota e os
    // lancamentos de caixa, tudo ou nada. Vendedor logado registra sempre em nome proprio;
    // admin/gerente escolhem o vendedor pelo corpo. Resposta em envelope { venda, indicadores }, com
    // os indicadores no escopo do GET /api/indicadores.
    @PostMapping
    public ResponseEntity<VendaRegistradaResponse> registrar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                             @Valid @RequestBody VendaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registrar(request, escopoVendedor.escopo(principal)));
    }

    // Venda criando o financiamento na hora (contrato ativo + venda financiada), numa transacao.
    @PostMapping("/com-financiamento")
    public ResponseEntity<VendaRegistradaResponse> registrarComFinanciamento(
            @AuthenticationPrincipal UsuarioPrincipal principal,
            @Valid @RequestBody VendaComFinanciamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registrarComFinanciamento(request, escopoVendedor.escopo(principal)));
    }
}
