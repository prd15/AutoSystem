package br.com.autosystem.commons.config;

import br.com.autosystem.commons.security.ContextoDeSessao;
import br.com.autosystem.commons.security.CsrfCookieFilter;
import br.com.autosystem.commons.security.RevalidacaoDeSessaoFilter;
import br.com.autosystem.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

// Seguranca do card B3: login por sessao (cookie JSESSIONID HttpOnly), CSRF via cookie
// (XSRF-TOKEN, o SPA reenvia em X-XSRF-TOKEN) e matriz de acesso por perfil. Mensagens de
// 401/403 em linguagem natural, no mesmo formato { erro } do restante da API (docs/04).
@Configuration
public class SegurancaConfig {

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
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(pontoDeEntrada())
                        .accessDeniedHandler(acessoNegado()))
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
                        // Financiamentos: registrar parcela e mudar status do contrato (listar,
                        // registrar e simular seguem liberados aos tres perfis)
                        .requestMatchers(HttpMethod.PATCH, "/api/financiamentos/*/parcela",
                                "/api/financiamentos/*/status").hasAnyRole("ADMIN", "GERENTE")
                        // Consorcios: excluir a cota (os demais verbos seguem liberados aos tres perfis)
                        .requestMatchers(HttpMethod.DELETE, "/api/consorcios/**").hasAnyRole("ADMIN", "GERENTE")
                        // So admin
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/configuracoes/**").hasRole("ADMIN")
                        // Demais rotas de API: qualquer usuario logado (inclui swagger/actuator)
                        .requestMatchers("/api/**").authenticated()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html",
                                "/v3/api-docs/**", "/actuator/**").authenticated()
                        // Arquivos do SPA e demais recursos estaticos
                        .anyRequest().permitAll());

        return http.build();
    }

    // Cookie XSRF-TOKEN legivel pelo SPA. Sai Secure quando a requisicao chega por HTTPS (ver
    // server.forward-headers-strategy no perfil prod).
    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    // 401: sem sessao valida em rota protegida. Mensagem generica; o /login devolve a sua propria.
    private AuthenticationEntryPoint pontoDeEntrada() {
        return (request, response, ex) -> escreverErro(response, HttpServletResponse.SC_UNAUTHORIZED,
                "Autenticação necessária.");
    }

    // 403: logado, mas sem permissao para a rota/perfil.
    private AccessDeniedHandler acessoNegado() {
        return (request, response, ex) -> escreverErro(response, HttpServletResponse.SC_FORBIDDEN,
                "Você não tem permissão para acessar este recurso.");
    }

    private static void escreverErro(HttpServletResponse response, int status, String mensagem) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"erro\":\"" + mensagem + "\"}");
    }
}
