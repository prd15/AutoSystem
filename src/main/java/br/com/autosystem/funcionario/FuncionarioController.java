package br.com.autosystem.funcionario;

import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.funcionario.dto.VendedorAtivoResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Modulo Funcionarios (card B1). Nao ha DELETE: desligar e mudar o status para 'inativo'.
// TODO(card B3): restringir GET (lista) / POST / PUT a admin e gerente; a rota de
// vendedores-ativos fica liberada a todos. Enquanto o login (B3) nao existe, tudo aberto.
@RestController
@RequestMapping("/api/funcionarios")
public class FuncionarioController {

    private final FuncionarioService service;

    public FuncionarioController(FuncionarioService service) {
        this.service = service;
    }

    @GetMapping
    public List<FuncionarioResponse> listar() {
        return service.listar();
    }

    @GetMapping("/vendedores-ativos")
    public List<VendedorAtivoResponse> vendedoresAtivos() {
        return service.vendedoresAtivos();
    }

    @PostMapping
    public ResponseEntity<FuncionarioResponse> criar(@Valid @RequestBody FuncionarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @PutMapping("/{id}")
    public FuncionarioResponse atualizar(@PathVariable("id") Long id, @Valid @RequestBody FuncionarioRequest request) {
        return service.atualizar(id, request);
    }
}
