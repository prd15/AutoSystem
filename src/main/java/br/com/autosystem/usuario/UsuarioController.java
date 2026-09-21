package br.com.autosystem.usuario;

import br.com.autosystem.usuario.dto.UsuarioResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Consulta de usuarios (só admin — ver SegurancaConfig). O cadastro público de usuários foi
// removido no card B3; contas de login nascem via POST /api/funcionarios/{id}/acesso (card B2).
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping
    public List<UsuarioResponse> listar(@RequestParam(required = false) String busca) {
        return usuarioService.listar(busca);
    }

    @GetMapping("/{id}")
    public UsuarioResponse buscarPorId(@PathVariable("id") Long id) {
        return usuarioService.buscarPorId(id);
    }
}
