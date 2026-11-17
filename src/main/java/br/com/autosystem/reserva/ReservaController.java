package br.com.autosystem.reserva;

import br.com.autosystem.commons.security.EscopoVendedor;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.reserva.dto.CancelamentoReservaRequest;
import br.com.autosystem.reserva.dto.ReservaRequest;
import br.com.autosystem.reserva.dto.ReservaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Rotas da reserva, inclusive a do veiculo (GET /api/veiculos/{id}/reserva). Todos os perfis logados
// acessam; o escopo do vendedor (so as proprias reservas, em nome proprio) fica no service.
@RestController
public class ReservaController {

    private final ReservaService service;
    private final EscopoVendedor escopoVendedor;

    public ReservaController(ReservaService service, EscopoVendedor escopoVendedor) {
        this.service = service;
        this.escopoVendedor = escopoVendedor;
    }

    // Filtros opcionais: status (ativa, convertida, cancelada, expirada; invalido -> 400), vendedor_id e
    // veiculo_id. Para o vendedor logado o vendedor_id e ignorado: ele ve so as proprias.
    @GetMapping("/api/reservas")
    public List<ReservaResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(name = "vendedor_id", required = false) Long vendedorId,
                                        @RequestParam(name = "veiculo_id", required = false) Long veiculoId) {
        return service.listar(StatusReserva.fromValor(status), vendedorId, veiculoId,
                escopoVendedor.escopo(principal));
    }

    @PostMapping("/api/reservas")
    public ResponseEntity<ReservaResponse> criar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                 @Valid @RequestBody ReservaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request, escopoVendedor.escopo(principal)));
    }

    // Corpo opcional: { "motivo": "..." }.
    @PostMapping("/api/reservas/{id}/cancelar")
    public ReservaResponse cancelar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                    @PathVariable("id") Long id,
                                    @Valid @RequestBody(required = false) CancelamentoReservaRequest request) {
        return service.cancelar(id, request == null ? null : request.motivo(), escopoVendedor.escopo(principal));
    }

    // Reserva ativa do veiculo; 404 quando o veiculo nao existe ou nao tem reserva ativa.
    @GetMapping("/api/veiculos/{id}/reserva")
    public ReservaResponse reservaDoVeiculo(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable("id") Long id) {
        return service.reservaDoVeiculo(id, escopoVendedor.escopo(principal));
    }
}
