package br.com.autosystem.commons.config;

import br.com.autosystem.commons.Fuso;
import org.springframework.boot.autoconfigure.validation.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

// "Hoje" vem de um Clock injetado (nao de LocalDate.now() espalhado) — torna testaveis
// regras que dependem da data. Fixado no fuso da aplicacao (America/Sao_Paulo) e nao no
// fuso da JVM/container (UTC): senao, entre 21h e meia-noite de Brasilia, "hoje" viraria o
// dia seguinte e erraria dias_em_estoque e o corte de mes dos indicadores.
@Configuration
public class AppConfig {

    @Bean
    public Clock clock() {
        return Clock.system(Fuso.PADRAO);
    }

    // O Bean Validation tambem le o "hoje" deste Clock. Por padrao ele usa o fuso da JVM, e ai a
    // regra "a data da venda nao pode ser futura" (@PastOrPresent) aceitaria, num servidor em UTC,
    // uma venda datada de amanha entre 21h e meia-noite de Brasilia.
    @Bean
    public ValidationConfigurationCustomizer relogioDaValidacao(Clock clock) {
        return configuracao -> configuracao.clockProvider(() -> clock);
    }
}
