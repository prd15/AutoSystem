import assert from "node:assert/strict"
import { test } from "node:test"
import type { ConsorcioDTO } from "../src/api/tipos.ts"
import { calcularPlanoConsorcio, cotaFoiAtualizada, dinheiroDaMascara, entradaDaCota, podeExcluirCota, precisaVincularVendedor, primeiraParcelaEstimada, ROTULO_STATUS, statusPermitidos } from "../src/features/consorcios/consorcio-helpers.ts"

test("máscaras monetárias preservam centavos e rejeitam valores fora do contrato", () => {
  assert.equal(dinheiroDaMascara("1.234,56"), 1234.56)
  assert.equal(dinheiroDaMascara("0,01"), 0.01)
  assert.equal(dinheiroDaMascara("9.999.999.999,99"), 9999999999.99)
  assert.ok(Number.isNaN(dinheiroDaMascara("10.000.000.000,00")))
  assert.ok(Number.isNaN(dinheiroDaMascara("999999999999999999999")))
})

const cota: ConsorcioDTO = {
  id: 42, numero_cota: 12345, cliente_id: 7, cliente: { id: 7, nome: "Cliente real" },
  vendedor: null, administradora: "Administradora", grupo: "GRP-2026-01",
  valor_carta: 77777.77, parcelas: 36, data_adesao: "2026-10-03",
  status: "ativo", tipo_lance: "livre", valor_lance: 10000.01,
  taxa_administracao: 16, fundo_reserva: 2, seguro: 0,
  valor_total_plano: 91777.77, valor_parcela: 2549.38, veiculo_id: 99,
}

test("PUT de status mantém campos editáveis sem enviar campos derivados ou identidade", () => {
  const entrada = entradaDaCota(cota, "cancelado")
  assert.deepEqual(entrada, {
    cliente_id: 7, vendedor: null, grupo: "GRP-2026-01",
    valor_carta: 77777.77, parcelas: 36, data_adesao: "2026-10-03",
    status: "cancelado", tipo_lance: "livre", valor_lance: 10000.01,
  })
  assert.equal(Object.hasOwn(entrada, "administradora"), false, "a administradora é a do grupo")
  assert.equal(Object.hasOwn(entrada, "vencimento_primeira_parcela"), false, "sem mudança, a API mantém o vencimento")
  assert.equal(cota.status, "ativo")
})

test("admin e gerente precisam vincular vendedor antes de mudar status ou cancelar", () => {
  for (const perfil of ["admin", "gerente"]) {
    for (const vendedor of [null, "", "   "]) {
      assert.equal(precisaVincularVendedor({ ...cota, vendedor }, perfil), true)
    }
    assert.equal(precisaVincularVendedor({ ...cota, vendedor: "Vendedor da API" }, perfil), false)
  }
})

test("vendedor logado continua dependendo do vínculo resolvido pelo backend", () => {
  assert.equal(precisaVincularVendedor(cota, "vendedor"), false)
  assert.equal(precisaVincularVendedor(cota, undefined), false)
})

test("GET com objetos novos e os mesmos valores não invalida a edição", () => {
  assert.equal(cotaFoiAtualizada(cota, { ...cota, cliente: { ...cota.cliente } }), false)
  const { vendedor, ...restante } = cota
  assert.equal(cotaFoiAtualizada(cota, { ...restante, vendedor }), false)
})

test("alteração em qualquer campo da cota ou do cliente invalida o snapshot", () => {
  for (const campo of Object.keys(cota) as (keyof ConsorcioDTO)[]) {
    if (campo === "cliente") continue
    const valor = cota[campo]
    const alterado = typeof valor === "number" ? valor + 1 : valor === null ? "novo" : `${valor}-novo`
    assert.equal(cotaFoiAtualizada(cota, { ...cota, [campo]: alterado } as ConsorcioDTO), true, campo)
  }
  assert.equal(cotaFoiAtualizada(cota, { ...cota, cliente: { ...cota.cliente, nome: "Nome atualizado" } }), true)
  assert.equal(cotaFoiAtualizada(cota, { ...cota, cliente: { ...cota.cliente, id: 8 } }), true)
})

test("cota removida da lista também invalida a edição", () => {
  assert.equal(cotaFoiAtualizada(cota, undefined), true)
})

test("cota ativa aparece como 1ª parcela paga e aguardando tem rótulo próprio", () => {
  assert.equal(ROTULO_STATUS.ativo, "1ª parcela paga")
  assert.equal(ROTULO_STATUS.aguardando_primeira_parcela, "Aguardando 1ª parcela")
})

test("status permitidos seguem a regra da 1ª parcela", () => {
  for (const status of ["em_analise", "aguardando_primeira_parcela", "cancelado"] as const) {
    assert.deepEqual(statusPermitidos(status), ["em_analise", "aguardando_primeira_parcela", "cancelado"])
  }
  assert.deepEqual(statusPermitidos("ativo"), ["ativo", "contemplado"])
  assert.deepEqual(statusPermitidos("contemplado"), ["contemplado"])
  assert.deepEqual(statusPermitidos("encerrado"), [])
})

test("só cota sem a 1ª parcela confirmada pode ser excluída", () => {
  for (const status of ["em_analise", "aguardando_primeira_parcela", "cancelado"] as const) assert.equal(podeExcluirCota({ status }), true, status)
  for (const status of ["ativo", "contemplado", "encerrado"] as const) assert.equal(podeExcluirCota({ status }), false, status)
})

test("prévia do plano e da 1ª parcela usam a mesma conta do servidor", () => {
  assert.deepEqual(calcularPlanoConsorcio(120000, { taxa_administracao: 17, fundo_reserva: 2, seguro: 0 }, 80), { total: 142800, parcela: 1785 })
  assert.equal(primeiraParcelaEstimada(1785, 5), 1695.75)
  assert.equal(primeiraParcelaEstimada(2693.56, 5), 2558.88)
  assert.equal(primeiraParcelaEstimada(1785, 0), 1785)
})
