package br.com.autosystem.configuracao;

import br.com.autosystem.configuracao.dto.ConfiguracaoRequest;
import br.com.autosystem.configuracao.dto.ConfiguracaoResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/configuracoes")
public class ConfiguracaoController {

    private final ConfiguracaoService service;

    public ConfiguracaoController(ConfiguracaoService service) {
        this.service = service;
    }

    // GET: liberado a todos os perfis logados.
    @GetMapping
    public ConfiguracaoResponse buscar() {
        return service.buscar();
    }

    // PUT: apenas admin. TODO(card B3): restringir a admin (403 p/ gerente/vendedor) quando a
    // autenticacao entrar; por ora fica aberto, pois ainda nao ha perfis logados.
    @PutMapping
    public ConfiguracaoResponse atualizar(@Valid @RequestBody ConfiguracaoRequest request) {
        return service.atualizar(request);
    }
}
