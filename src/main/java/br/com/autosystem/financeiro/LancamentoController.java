package br.com.autosystem.financeiro;

import br.com.autosystem.commons.Periodo;
import br.com.autosystem.financeiro.dto.LancamentoRequest;
import br.com.autosystem.financeiro.dto.LancamentoResponse;
import br.com.autosystem.financeiro.dto.QuitarRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Lancamentos do fluxo de caixa (card C1). Acesso admin/gerente pela matriz do B3 (SegurancaConfig).
@RestController
@RequestMapping("/api/lancamentos")
public class LancamentoController {

    private final LancamentoService service;

    public LancamentoController(LancamentoService service) {
        this.service = service;
    }

    @GetMapping
    public List<LancamentoResponse> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String busca) {
        Periodo.exigirValido(de, ate);
        return service.listar(de, ate, tipo, categoria, status, busca);
    }

    @PostMapping
    public ResponseEntity<LancamentoResponse> criar(@Valid @RequestBody LancamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @PutMapping("/{id}")
    public LancamentoResponse atualizar(@PathVariable("id") Long id, @Valid @RequestBody LancamentoRequest request) {
        return service.atualizar(id, request);
    }

    @PatchMapping("/{id}/quitar")
    public LancamentoResponse quitar(@PathVariable("id") Long id, @Valid @RequestBody QuitarRequest request) {
        return service.quitar(id, request.forma());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable("id") Long id) {
        service.excluir(id);
    }
}
