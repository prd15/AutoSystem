package br.com.autosystem.usuario;

import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.usuario.dto.UsuarioResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Consulta de usuarios (só admin). A criação de conta ficou em AcessoService (B2) e a edição da
// própria conta em AuthService (B3); aqui só leitura.
@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar(String busca) {
        List<Usuario> usuarios = (busca == null || busca.isBlank())
                ? usuarioRepository.findAllByOrderByNomeAsc()
                : usuarioRepository.findByNomeContainingIgnoreCaseOrderByNomeAsc(busca.trim());
        return usuarios.stream().map(UsuarioResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscarPorId(Long id) {
        return usuarioRepository.findById(id)
                .map(UsuarioResponse::from)
                .orElseThrow(() -> new EntityNotFoundException("Usuário não encontrado."));
    }
}
