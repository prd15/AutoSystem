package br.com.autosystem.consorcio;

import br.com.autosystem.commons.security.EscopoVendedor;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.consorcio.dto.AdministradoraDoGrupoRequest;
import br.com.autosystem.consorcio.dto.ConsorcioRequest;
import br.com.autosystem.consorcio.dto.ConsorcioResponse;
import br.com.autosystem.consorcio.dto.GrupoConsorcioResponse;
import br.com.autosystem.consorcio.dto.PrimeiraParcelaDaCotaRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Consórcios (card C4). Grupos/listar/registrar/alterar: qualquer perfil (vendedor só as próprias
// cotas). Excluir: admin/gerente (matriz do SegurancaConfig).
@RestController
@RequestMapping("/api/consorcios")
public class ConsorcioController {

    private final ConsorcioService service;
    private final EscopoVendedor escopoVendedor;

    public ConsorcioController(ConsorcioService service, EscopoVendedor escopoVendedor) {
        this.service = service;
        this.escopoVendedor = escopoVendedor;
    }

    @GetMapping("/grupos")
    public List<GrupoConsorcioResponse> grupos() {
        return service.grupos();
    }

    // So admin (SegurancaConfig): o grupo passa a pertencer a uma administradora parceira ativa.
    @PutMapping("/grupos/{codigo}/administradora")
    public GrupoConsorcioResponse vincularAdministradora(@PathVariable("codigo") String codigo,
                                                         @Valid @RequestBody AdministradoraDoGrupoRequest request) {
        return service.vincularAdministradora(codigo, request.administradoraId());
    }

    // em_atraso (opcional): true traz so as cotas com a 1a parcela vencida e nao confirmada.
    @GetMapping
    public List<ConsorcioResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                          @RequestParam(name = "em_atraso", required = false) Boolean emAtraso) {
        return service.listar(escopoVendedor.escopo(principal), emAtraso);
    }

    @PostMapping
    public ResponseEntity<ConsorcioResponse> criar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                   @Valid @RequestBody ConsorcioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request, escopoVendedor.escopo(principal)));
    }

    @PutMapping("/{id}")
    public ConsorcioResponse atualizar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                       @PathVariable("id") Long id, @Valid @RequestBody ConsorcioRequest request) {
        return service.atualizar(id, request, escopoVendedor.escopo(principal));
    }

    // Confirma a 1a parcela (admin e gerente): a cota passa a ativa e depois so muda para contemplada.
    @PostMapping("/{id}/primeira-parcela")
    public ConsorcioResponse confirmarPrimeiraParcela(@PathVariable("id") Long id,
                                                      @Valid @RequestBody PrimeiraParcelaDaCotaRequest request) {
        return service.confirmarPrimeiraParcela(id, request.dataPagamento());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable("id") Long id) {
        service.excluir(id);
    }
}
