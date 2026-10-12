package br.com.autosystem.funcionario;

import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.funcionario.dto.VendedorAtivoResponse;
import br.com.autosystem.usuario.AcessoService;
import br.com.autosystem.usuario.dto.AcessoAtualizacaoRequest;
import br.com.autosystem.usuario.dto.AcessoRequest;
import br.com.autosystem.usuario.dto.AcessoResponse;
import br.com.autosystem.usuario.dto.SenhaAcessoRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Modulo Funcionarios (card B1). Nao ha DELETE: desligar e mudar o status para 'inativo'.
// TODO(card B3): restringir GET (lista) / POST / PUT a admin e gerente; a rota de
// vendedores-ativos fica liberada a todos. Enquanto o login (B3) nao existe, tudo aberto.
@RestController
@RequestMapping("/api/funcionarios")
public class FuncionarioController {

    private final FuncionarioService service;
    private final AcessoService acessoService;

    public FuncionarioController(FuncionarioService service, AcessoService acessoService) {
        this.service = service;
        this.acessoService = acessoService;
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
    public FuncionarioResponse atualizar(@PathVariable("id") Long id, @Valid @RequestBody FuncionarioRequest request,
                                         @AuthenticationPrincipal UsuarioPrincipal principal) {
        return service.atualizar(id, request, principal);
    }

    // Cria a conta de login do funcionario. A rota aceita admin/gerente, mas somente admin
    // pode atribuir o proprio perfil administrativo.
    @PostMapping("/{id}/acesso")
    public ResponseEntity<AcessoResponse> criarAcesso(@PathVariable("id") Long id,
                                                      @Valid @RequestBody AcessoRequest request,
                                                      @AuthenticationPrincipal UsuarioPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(acessoService.criarAcesso(id, request, principal));
    }

    // Edita a conta que o funcionario ja tem: e-mail, perfil e situacao (ativo/inativo).
    @PutMapping("/{id}/acesso")
    public AcessoResponse atualizarAcesso(@PathVariable("id") Long id,
                                          @Valid @RequestBody AcessoAtualizacaoRequest request,
                                          @AuthenticationPrincipal UsuarioPrincipal principal) {
        return acessoService.atualizarAcesso(id, request, principal);
    }

    // Define uma senha nova para a conta do funcionario (quem esqueceu a senha pede a admin/gerente).
    @PutMapping("/{id}/acesso/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redefinirSenha(@PathVariable("id") Long id,
                               @Valid @RequestBody SenhaAcessoRequest request,
                               @AuthenticationPrincipal UsuarioPrincipal principal) {
        acessoService.redefinirSenha(id, request, principal);
    }
}
