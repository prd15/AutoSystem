# V15 — Percentual original do lance fixo

Migration: `V15__percentual_original_lance_fixo.sql`. Adiciona `consorcios.percentual_lance`
nullable NUMERIC(5,2), com CHECK permitindo percentual apenas para tipo fixo, maior que zero e
até 100. Não modifica migrations anteriores, não atualiza carta, lance, plano ou parcelas e não
preenche percentuais de históricos por divisão ou padrão de grupo.

NULL representa original desconhecido. Novas gravações fixas persistem o percentual aplicado.
O serviço preserva o lance histórico quando não há percentual informado e carta/grupo/modalidade
permanecem iguais; o lance enviado pode ser nulo ou igual ao registrado. Alterações incompatíveis
recebem 422 contextual. Um percentual novo explicitamente informado autoriza recalcular.

O mínimo de R$ 10.000 é uma validação de criação/alteração efetiva no serviço, não um CHECK
retroativo. Não existe correção automática de cartas menores.

O serviço também preserva taxas, plano e parcela já registrados quando carta/grupo/parcelas
permanecem iguais, evitando reescrita financeira em mudanças de status. Isso não exige outra
migration nem alteração dos valores existentes.

Aplicar primeiro a migration e o Back-End deste card, depois o Front-End compatível com percentual
null. Front-End antigo não deve enviar percentual reconstruído como se fosse o original.
Não há down-migration automática; não remover a coluna após novas gravações, pois perderia
os originais persistidos. Validar eventual colisão do número V15 antes de publicar.

Teste `MigracaoV15PercentualTest`: aplica V1–V14 em schema isolado de Testcontainers, insere
histórico sintético, aplica V15 e confere ausência de alterações financeiras e os CHECKs.
Nunca executar esse teste contra banco existente. Registros anteriores à V13 podem já ter sido
alterados por aquela migration histórica; V15 não recupera informação que deixou de existir.
