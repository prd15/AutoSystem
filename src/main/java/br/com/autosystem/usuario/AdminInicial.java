package br.com.autosystem.usuario;

import br.com.autosystem.commons.config.ConfiguracaoDeProducaoException;
import br.com.autosystem.commons.validacao.SenhaBcrypt;
import br.com.autosystem.commons.validacao.SenhaBcryptValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

// Producao nao tem seed (card E2): sem isto a tabela de usuarios nasce vazia e ninguem entra, nem
// para criar a primeira conta, que depende de um admin logado (POST /api/funcionarios/{id}/acesso).
// Na subida, com a tabela vazia, cria o administrador a partir de ADMIN_EMAIL e ADMIN_SENHA
// (segredos do ambiente, nunca no repositorio); se faltarem, a aplicacao nao sobe. Com qualquer
// usuario ja cadastrado nao faz nada: mudar a variavel depois nao troca a senha de ninguem.
@Component
@Profile("prod")
public class AdminInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicial.class);

    // Mesmos limites da senha inicial das demais contas (AcessoRequest): 6 caracteres no minimo e no
    // maximo os 72 bytes do BCrypt (SenhaBcrypt).
    private static final int SENHA_MINIMA = 6;
    private static final int SENHA_MAXIMA = SenhaBcrypt.BYTES_MAXIMOS;
    private static final int EMAIL_MAXIMO = 150;

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String senha;

    public AdminInicial(UsuarioRepository usuarioRepository,
                        PasswordEncoder passwordEncoder,
                        @Value("${autosystem.admin-inicial.email:}") String email,
                        @Value("${autosystem.admin-inicial.senha:}") String senha) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        this.senha = senha == null ? "" : senha;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarioRepository.count() > 0) {
            return;
        }
        if (email.isEmpty() || senha.isEmpty()) {
            throw falha("Nenhum usuário cadastrado e as variáveis ADMIN_EMAIL e ADMIN_SENHA não foram informadas.");
        }
        if (email.length() > EMAIL_MAXIMO) {
            throw falha("ADMIN_EMAIL deve ter no máximo " + EMAIL_MAXIMO + " caracteres.");
        }
        if (senha.length() < SENHA_MINIMA || !SenhaBcryptValidator.cabeNoBcrypt(senha)) {
            throw falha("ADMIN_SENHA deve ter entre " + SENHA_MINIMA + " e " + SENHA_MAXIMA
                    + " caracteres (letras com acento contam como dois).");
        }

        Usuario admin = new Usuario();
        admin.setNome("Administrador");
        admin.setEmail(email);
        admin.setSenha(passwordEncoder.encode(senha)); // BCrypt — nunca texto puro
        admin.setPerfil(Perfil.ADMIN);
        admin.setAtivo(true);
        usuarioRepository.save(admin);
        // So o e-mail vai para o log; a senha, nunca.
        log.info("Administrador inicial criado: {}", email);
    }

    private static ConfiguracaoDeProducaoException falha(String descricao) {
        return new ConfiguracaoDeProducaoException(descricao,
                "Defina ADMIN_EMAIL e ADMIN_SENHA (6 a 72 caracteres) para criar o administrador inicial na "
                        + "primeira subida. Guia: docs/15-operacao-em-producao.md.");
    }
}
