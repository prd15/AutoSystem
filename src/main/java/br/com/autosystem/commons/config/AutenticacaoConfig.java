package br.com.autosystem.commons.config;

import br.com.autosystem.commons.security.UsuarioDetailsService;
import br.com.autosystem.usuario.UsuarioRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

// Provedor do login (e-mail + senha BCrypt). A diferenca para o padrao do Spring e a ORDEM das
// conferencias: o padrao olha se a conta esta ativa antes de conferir a senha, e ai "Este usuario
// esta inativo." aparecia para qualquer senha — dava para descobrir quais e-mails sao de contas
// desativadas sem saber a senha de ninguem. Aqui a senha vem primeiro; sem ela, conta inativa
// responde como senha errada (401).
@Configuration
public class AutenticacaoConfig {

    @Bean
    public DaoAuthenticationProvider provedorDeLogin(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provedor = new DaoAuthenticationProvider(new UsuarioDetailsService(usuarioRepository));
        provedor.setPasswordEncoder(passwordEncoder);
        provedor.setPreAuthenticationChecks(conta -> {
        });
        provedor.setPostAuthenticationChecks(conta -> {
            if (!conta.isEnabled()) {
                throw new DisabledException("Conta inativa");
            }
        });
        return provedor;
    }
}
