package br.com.autosystem.reserva;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Expira as reservas vencidas todo dia logo depois da meia-noite de Brasilia, e tambem quando a aplicacao
// sobe (se ela estava parada na virada do dia, a rotina daquele dia nao rodou). As rotas de reserva ainda
// conferem a validade na leitura, entao nada depende so deste horario.
@Component
public class ReservaExpiracao {

    private static final Logger log = LoggerFactory.getLogger(ReservaExpiracao.class);

    private final ReservaService service;

    public ReservaExpiracao(ReservaService service) {
        this.service = service;
    }

    @Scheduled(cron = "${autosystem.reservas.expiracao-cron:0 5 0 * * *}", zone = "America/Sao_Paulo")
    public void diaria() {
        expirar();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void aoSubir() {
        expirar();
    }

    private void expirar() {
        int expiradas = service.expirarVencidas();
        if (expiradas > 0) {
            log.info("Reservas vencidas expiradas: {}", expiradas);
        }
    }
}
