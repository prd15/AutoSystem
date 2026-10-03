package br.com.autosystem.commons.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

// Front servido pelo proprio Spring (card E1): o build do Vite vai no JAR em static/ e o Boot ja o
// entrega na raiz, sem fallback de rota (a navegacao e por hash) e sem CORS (mesma origem).
// So o cache precisa de ajuste. Os arquivos de /assets tem hash no nome (conteudo novo = nome novo),
// entao o navegador pode guarda-los por um ano. O index.html, que aponta para eles, fica sem cache
// (padrao do Spring Security): versao nova do front aparece no proximo carregamento.
@Configuration
public class FrontConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
