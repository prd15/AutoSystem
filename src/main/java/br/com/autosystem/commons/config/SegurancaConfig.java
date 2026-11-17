package br.com.autosystem.commons.config;

import br.com.autosystem.commons.security.ContextoDeSessao;
import br.com.autosystem.commons.security.CsrfCookieFilter;
import br.com.autosystem.commons.security.ErrosDeAcesso;
import br.com.autosystem.commons.security.RevalidacaoDeSessaoFilter;
import br.com.autosystem.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import java.util.Locale;

// Seguranca do card B3: login por sessao (cookie JSESSIONID HttpOnly), CSRF via cookie
// (XSRF-TOKEN, o SPA reenvia em X-XSRF-TOKEN) e matriz de acesso por perfil. Mensagens de
// 401/403 em linguagem natural, no mesmo formato { erro } do restante da API (ErrosDeAcesso).
@Configuration
public class SegurancaConfig {

    private final ErrosDeAcesso errosDeAcesso;

    public SegurancaConfig(ErrosDeAcesso errosDeAcesso) {
        this.errosDeAcesso = errosDeAcesso;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, SecurityContextRepository contextRepository,
                                           CsrfTokenRepository csrfTokenRepository,
                                           UsuarioRepository usuarioRepository,
                                           ContextoDeSessao contextoDeSessao) throws Exception {
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfHandler)
                        // O login e o unico POST sem sessao previa (sem cookie CSRF ainda).
                        .ignoringRequestMatchers("/api/auth/login"))
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                // Antes da autorizacao: conta desativada ou com a senha trocada perde a sessao aqui.
                .addFilterBefore(new RevalidacaoDeSessaoFilter(usuarioRepository, contextoDeSessao),
                        AnonymousAuthenticationFilter.class)
                .securityContext(sc -> sc.securityContextRepository(contextRepository))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                // HSTS (padrao do Spring: so por HTTPS) apenas para dominio de verdade. Em localhost,
                // onde o compose de producao e testado, o navegador passaria a forcar HTTPS em todas
                // as portas do localhost, inclusive no servidor de desenvolvimento.
                .headers(h -> h.httpStrictTransportSecurity(hsts -> hsts
                        .requestMatcher(req -> req.isSecure() && !nomeLocal(req.getServerName()))))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errosDeAcesso)
                        .accessDeniedHandler(errosDeAcesso))
                .authorizeHttpRequests(reg -> reg
                        // Publico
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Vendedores ativos: liberado a qualquer logado (selecao no registro de venda)
                        .requestMatchers(HttpMethod.GET, "/api/funcionarios/vendedores-ativos").authenticated()
                        // So admin e gerente
                        .requestMatchers("/api/funcionarios/**").hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers("/api/lancamentos/**", "/api/financeiro/**",
                                "/api/comissoes/**", "/api/relatorios/**").hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(HttpMethod.POST, "/api/veiculos/**").hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(HttpMethod.PUT, "/api/veiculos/**").hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(HttpMethod.DELETE, "/api/veiculos/**").hasAnyRole("ADMIN", "GERENTE")
                        // Financiamentos: confirmar a 1a parcela e mudar status do contrato (listar,
                        // registrar e simular seguem liberados aos tres perfis)
                        .requestMatchers(HttpMethod.POST, "/api/financiamentos/*/primeira-parcela")
                                .hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(HttpMethod.PATCH, "/api/financiamentos/*/status").hasAnyRole("ADMIN", "GERENTE")
                        // Consorcios: confirmar a 1a parcela e excluir a cota (os demais verbos seguem liberados
                        // aos tres perfis)
                        .requestMatchers(HttpMethod.POST, "/api/consorcios/*/primeira-parcela")
                                .hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(HttpMethod.DELETE, "/api/consorcios/**").hasAnyRole("ADMIN", "GERENTE")
                        // So admin
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/configuracoes/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/parceiros/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/parceiros/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/consorcios/grupos/**").hasRole("ADMIN")
                        // Demais rotas de API: qualquer usuario logado (inclui swagger/actuator)
                        .requestMatchers("/api/**").authenticated()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html",
                                "/v3/api-docs/**", "/actuator/**").authenticated()
                        // Arquivos do SPA e demais recursos estaticos
                        .anyRequest().permitAll());

        return http.build();
    }

    // Cookie XSRF-TOKEN legivel pelo SPA. Segue a mesma regra do cookie de sessao: Secure sempre que
    // o perfil pede (server.servlet.session.cookie.secure, ligado no prod); sem isso, so quando a
    // requisicao chega por HTTPS.
    @Bean
    public CsrfTokenRepository csrfTokenRepository(
            @Value("${server.servlet.session.cookie.secure:false}") boolean cookieSeguro) {
        CookieCsrfTokenRepository repositorio = CookieCsrfTokenRepository.withHttpOnlyFalse();
        if (cookieSeguro) {
            repositorio.setCookieCustomizer(cookie -> cookie.secure(true));
        }
        return repositorio;
    }

    private static boolean nomeLocal(String host) {
        if (host == null) {
            return true;
        }
        String nome = host.toLowerCase(Locale.ROOT);
        return nome.equals("localhost") || nome.endsWith(".localhost")
                || nome.startsWith("127.") || nome.equals("::1") || nome.equals("[::1]");
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
