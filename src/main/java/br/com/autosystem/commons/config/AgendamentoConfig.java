package br.com.autosystem.commons.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Liga as rotinas agendadas (@Scheduled), hoje so a expiracao diaria das reservas.
@Configuration
@EnableScheduling
public class AgendamentoConfig {
}
