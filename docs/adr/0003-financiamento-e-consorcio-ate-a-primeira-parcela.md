# ADR 0003 — Financiamento e consórcio só até a 1ª parcela

**Status:** Aceito · **Data:** 2026-11-17  
**Referências:** [regras de negócio](../regras-de-negocio.md#financiamento-e-consórcio-até-a-1ª-parcela),
[modelo de dados](../modelo-de-dados.md) (migration `V18`) e [diagramas](../diagramas.md)

## Contexto

Na revisão do sistema com o professor, em novembro de 2026, ficou claro como o dinheiro circula
numa venda financiada ou por consórcio:

- no **financiamento**, o banco paga o veículo à loja e recebe as parcelas direto do cliente;
- no **consórcio**, o cliente paga as parcelas à administradora do grupo.

A loja não recebe essas parcelas: ela intermedia o contrato ou a cota. Acompanhar o contrato
inteiro duplicaria um controle que é do parceiro, com dados que a loja não tem como conferir.

## Decisão

1. Bancos e administradoras viram **instituições parceiras** cadastradas pela loja (`parceiros`).
   Contrato novo exige banco ativo; cota nova usa a administradora ativa do grupo.
2. A loja acompanha o financiamento e a cota **só até a 1ª parcela**. Os status param nela:
   `primeira_parcela_paga` no financiamento e `ativo` na cota (que ainda pode ser contemplada).
3. Pode haver um **desconto na 1ª parcela** paga até o vencimento. O percentual vem das
   Configurações e é gravado no contrato ou na cota quando eles são criados.
4. Quando o desconto é concedido, a loja assume o custo: a confirmação gera uma saída pendente de
   categoria `subsidio`, que o gerente quita ao acertar com o parceiro.
5. Só admin e gerente confirmam o pagamento da 1ª parcela.

## Consequências

- O sistema não guarda nem cobra as parcelas seguintes, e não se integra com bancos ou
  administradoras.
- Depois da 1ª parcela o contrato não muda mais de status e a cota só pode passar a contemplada;
  a cota com a 1ª parcela confirmada não pode ser excluída.
- O atraso é calculado só para a 1ª parcela, e o subsídio aparece no caixa como saída da loja.
- Contratos e cotas antigos continuam com o parceiro e o percentual com que foram criados, mesmo
  que as Configurações ou o cadastro do parceiro mudem depois.

## Alternativa descartada

**Acompanhar todas as parcelas.** Exigiria registrar pagamentos que a loja não recebe e não tem como
conferir. O dado ficaria desatualizado em relação ao banco ou à administradora.
