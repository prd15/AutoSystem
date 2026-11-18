package br.com.autosystem.consorcio.dto;

import br.com.autosystem.consorcio.StatusConsorcio;
import br.com.autosystem.consorcio.TipoLance;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpo de POST/PUT /api/consorcios (consorcio-sheet.tsx). Taxas, total e parcela NÃO vêm do
// cliente: vêm do grupo e são calculadas no servidor. A administradora também vem do grupo (V18). vendedor: nome (admin/gerente; o vendedor
// logado é sempre ele mesmo). tipo_lance ausente = sem_lance. Regras entre campos (limite do grupo,
// parcelas válidas, lance obrigatório com lance) ficam no service, com as mensagens do front.
public record ConsorcioRequest(

        @NotNull(message = "Selecione um cliente.")
        Long clienteId,

        String vendedor,


        @NotBlank(message = "Selecione um grupo de consórcio.")
        String grupo,

        @NotNull(message = "Informe o valor da carta.")
        @DecimalMin(value = "0.01", message = "Informe o valor da carta.")
        @Digits(integer = 10, fraction = 2, message = "O valor da carta excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorCarta,

        @NotNull(message = "Informe a quantidade de parcelas.")
        Integer parcelas,

        @NotNull(message = "Informe a data de adesão.")
        LocalDate dataAdesao,

        // Vencimento da 1a parcela (V18): opcional; ausente no cadastro = a data de adesao, na edicao mantem.
        // Entre a adesao e o prazo da 1a parcela das Configuracoes.
        LocalDate vencimentoPrimeiraParcela,

        StatusConsorcio status,

        TipoLance tipoLance,

        @Digits(integer = 10, fraction = 2, message = "O valor do lance excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorLance,

        // So para tipo_lance fixo: percentual da carta, dentro da faixa das Configuracoes (o valor em R$ e
        // calculado no servidor). Ausente na criação = padrão do grupo; na edição preserva o
        // persistido. Histórico sem percentual mantém o lance quando carta/grupo não mudam.
        @Digits(integer = 3, fraction = 2, message = "O percentual do lance excede o formato permitido (máx. 3 dígitos e 2 casas)")
        BigDecimal percentualLance,

        // Identifica o vendedor (admin/gerente), inclusive entre homonimos; tem prioridade sobre o nome.
        Long vendedorId
) {
}
