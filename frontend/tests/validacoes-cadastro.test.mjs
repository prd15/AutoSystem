import test from "node:test"
import assert from "node:assert/strict"
import { carregar } from "./helpers/harness.mjs"

const regras = carregar("lib/validacoes-cadastro.ts")
const formato = carregar("lib/format.ts")

for (const nome of ["José", "Ana-Maria D'Ávila", "João D’Ávila Jr.", "李", "Érica de Sá"]) test(`nome admitido pelo servidor: ${nome}`, () => assert.equal(regras.erroNome(nome), undefined))
for (const nome of ["", "123", "Ana@Maria", "-Ana", "a".repeat(101)]) test(`nome inválido: ${nome.slice(0, 15)}`, () => assert.ok(regras.erroNome(nome)))
test("comprimento combinado e nome único", () => {
  assert.equal(regras.nomeCompleto("  José  ", ""), "José")
  assert.equal(regras.erroNome("a".repeat(100)), undefined)
  assert.ok(regras.erroNome(regras.nomeCompleto("a".repeat(50), "b".repeat(50))))
})
for (const valor of ["320i", "Onix 1.0", "Citroën", "Despesa #123"]) test(`texto com letra: ${valor}`, () => assert.equal(regras.temLetra(valor), true))
for (const valor of ["123", "---", " "]) test(`texto sem letra: ${valor}`, () => assert.equal(regras.temLetra(valor), false))
test("cor aceita hífen e acento; rejeita número, apóstrofo e prefixo inválido", () => {
  for (const valor of ["Azul-marinho", "Cinza chumbo", "Pérola"]) assert.ok(regras.corValida(valor))
  for (const valor of ["Azul 123", "-Azul", "D'Azul"]) assert.equal(regras.corValida(valor), false)
})
test("comissão: teto da API, zero e exceção histórica inalterada", () => {
  assert.equal(regras.erroComissao(2.75, 2.75), undefined)
  assert.ok(regras.erroComissao(2.76, 2.75))
  assert.equal(regras.erroComissao(15, 2.75, 15), undefined)
  assert.ok(regras.erroComissao(14, 2.75, 15))
  assert.equal(regras.erroComissao(0, 0), undefined)
  assert.ok(regras.erroComissao(NaN, 10))
  assert.ok(regras.erroComissao(-1, 10))
})
test("dia de negócio usa São Paulo em ambos os lados da meia-noite UTC", () => {
  assert.equal(formato.hojeISO(new Date("2026-10-14T02:59:59Z")), "2026-10-13")
  assert.equal(formato.hojeISO(new Date("2026-10-14T03:00:00Z")), "2026-10-14")
  assert.equal(regras.somarDiasISO("2024-02-28", 1), "2024-02-29")
  assert.equal(regras.somarDiasISO("2026-01-01", -1), "2025-12-31")
})
test("adesão: criação rejeita ontem, edição permite passado conforme servidor", () => {
  assert.ok(regras.erroAdesao("2026-10-13", "2026-10-14", false))
  assert.equal(regras.erroAdesao("2026-10-14", "2026-10-14", false), undefined)
  assert.equal(regras.erroAdesao("2020-01-01", "2026-10-14", true), undefined)
  assert.ok(regras.erroAdesao("", "2026-10-14", true))
})
test("primeira parcela: hoje, amanhã, limite e limite + 1; prazo administrativo de 1 dia", () => {
  assert.ok(regras.erroPrimeiraParcela("2026-10-14", "2026-10-14", 30))
  assert.equal(regras.erroPrimeiraParcela("2026-10-15", "2026-10-14", 1), undefined)
  assert.ok(regras.erroPrimeiraParcela("2026-10-16", "2026-10-14", 1))
  assert.equal(regras.erroPrimeiraParcela("2026-11-13", "2026-10-14", 30), undefined)
  assert.ok(regras.erroPrimeiraParcela("2026-11-14", "2026-10-14", 30))
})
test("venda: limites dinâmicos inclusivos, retroatividade zero, futuro e arredondamento monetário", () => {
  assert.deepEqual(regras.errosLimitesVenda("2026-10-12", 102.5, 100, "2026-10-14", 2, 2.5), {})
  assert.ok(regras.errosLimitesVenda("2026-10-11", 102.51, 100, "2026-10-14", 2, 2.5).data)
  assert.ok(regras.errosLimitesVenda("2026-10-14", 102.51, 100, "2026-10-14", 2, 2.5).valor)
  assert.ok(regras.errosLimitesVenda("2026-10-13", 100, 100, "2026-10-14", 0, 0).data)
  assert.ok(regras.errosLimitesVenda("2026-10-15", 100, 100, "2026-10-14", 2, 0).data)
  assert.deepEqual(regras.errosLimitesVenda("2026-10-14", 105.01, 100.01, "2026-10-14", 0, 5), {})
})
