package br.com.autosystem.commons.config;

import br.com.autosystem.commons.security.UsuarioPrincipal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

// Fornece "quem" para o JPA Auditing (@CreatedBy/@LastModifiedBy): o id do usuario logado.
// Sem sessao (seed, jobs, testes sem login) -> vazio, e as colunas de autor ficam nulas.
@Configuration
public class AuditoriaConfig {

    @Bean
    public AuditorAware<Long> auditorProvider() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated()
                    || !(auth.getPrincipal() instanceof UsuarioPrincipal principal)) {
                return Optional.empty();
            }
            return Optional.ofNullable(principal.getId());
        };
    }
}
