package br.com.autosystem.parceiro;

import br.com.autosystem.parceiro.dto.ParceiroRequest;
import br.com.autosystem.parceiro.dto.ParceiroResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Instituicoes parceiras. GET para todos os perfis; POST e PUT so admin (SegurancaConfig). Sem DELETE:
// parceiro que sai fica inativo.
@RestController
@RequestMapping("/api/parceiros")
public class ParceiroController {

    private final ParceiroService service;

    public ParceiroController(ParceiroService service) {
        this.service = service;
    }

    // Filtros opcionais: tipo (banco | administradora; outro valor -> 400) e ativo (true | false).
    @GetMapping
    public List<ParceiroResponse> listar(@RequestParam(required = false) String tipo,
                                         @RequestParam(required = false) Boolean ativo) {
        return service.listar(TipoParceiro.fromValor(tipo), ativo);
    }

    @GetMapping("/{id}")
    public ParceiroResponse buscarPorId(@PathVariable("id") Long id) {
        return service.buscarPorId(id);
    }

    @PostMapping
    public ResponseEntity<ParceiroResponse> criar(@Valid @RequestBody ParceiroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @PutMapping("/{id}")
    public ParceiroResponse atualizar(@PathVariable("id") Long id, @Valid @RequestBody ParceiroRequest request) {
        return service.atualizar(id, request);
    }
}
