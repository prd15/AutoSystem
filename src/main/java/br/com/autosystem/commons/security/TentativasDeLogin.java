package br.com.autosystem.commons.security;

import br.com.autosystem.commons.exception.MuitasTentativasException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

// Freio contra adivinhacao de senha: depois de N senhas erradas para o mesmo e-mail dentro da janela,
// o login desse e-mail fica bloqueado por um tempo (HTTP 429), mesmo com a senha certa. Login certo
// zera a contagem. Vale igual para e-mail cadastrado e inexistente, para nao revelar quais existem.
// Fica na memoria da aplicacao (uma instancia, como o deploy de hoje) e some ao reiniciar.
@Component
public class TentativasDeLogin {

    // Teto de e-mails acompanhados: quem tenta milhares de e-mails diferentes nao enche a memoria.
    private static final int REGISTROS_MAXIMOS = 10_000;

    private final int falhasMaximas;
    private final Duration janela;
    private final Duration bloqueio;
    private final Clock clock;
    private final ConcurrentHashMap<String, Registro> registros = new ConcurrentHashMap<>();

    public TentativasDeLogin(@Value("${autosystem.login.falhas-maximas:5}") int falhasMaximas,
                             @Value("${autosystem.login.janela:15m}") Duration janela,
                             @Value("${autosystem.login.bloqueio:15m}") Duration bloqueio,
                             Clock clock) {
        this.falhasMaximas = falhasMaximas;
        this.janela = janela;
        this.bloqueio = bloqueio;
        this.clock = clock;
    }

    public void exigirLiberado(String email) {
        Registro registro = registros.get(email);
        if (registro == null || registro.bloqueadoAte() == null) {
            return;
        }
        Instant agora = clock.instant();
        if (agora.isBefore(registro.bloqueadoAte())) {
            throw new MuitasTentativasException(Duration.between(agora, registro.bloqueadoAte()));
        }
        registros.remove(email, registro);   // o bloqueio passou: recomeca do zero
    }

    public void registrarFalha(String email) {
        Instant agora = clock.instant();
        if (registros.size() >= REGISTROS_MAXIMOS) {
            descartarVencidos(agora);
        }
        registros.compute(email, (chave, atual) -> {
            Registro base = atual == null || agora.isAfter(atual.inicio().plus(janela))
                    ? new Registro(0, agora, null) : atual;
            int falhas = base.falhas() + 1;
            return new Registro(falhas, base.inicio(), falhas >= falhasMaximas ? agora.plus(bloqueio) : null);
        });
    }

    public void registrarSucesso(String email) {
        registros.remove(email);
    }

    private void descartarVencidos(Instant agora) {
        registros.entrySet().removeIf(e -> {
            Registro r = e.getValue();
            return r.bloqueadoAte() != null ? !agora.isBefore(r.bloqueadoAte()) : agora.isAfter(r.inicio().plus(janela));
        });
    }

    private record Registro(int falhas, Instant inicio, Instant bloqueadoAte) {
    }
}
