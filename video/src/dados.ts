import type { Status } from "@/api/tipos"

/** Dados fictícios, no formato das telas da aplicação. Nenhum vem do back-end. */

export const FATURAMENTO_6_MESES = [
  { mes: "mai", valor: 38_000 },
  { mes: "jun", valor: 52_000 },
  { mes: "jul", valor: 101_900 },
  { mes: "ago", valor: 61_000 },
  { mes: "set", valor: 109_500 },
  { mes: "out", valor: 117_000 },
]

export const ESTOQUE_POR_STATUS: { status: Status; rotulo: string; qtd: number }[] = [
  { status: "disponivel", rotulo: "Disponível", qtd: 9 },
  { status: "reservado", rotulo: "Reservado", qtd: 2 },
  { status: "vendido", rotulo: "Vendido", qtd: 4 },
]

export const POR_MARCA = [
  { marca: "Honda", qtd: 2, valor: 279_800 },
  { marca: "Chevrolet", qtd: 2, valor: 214_800 },
  { marca: "Toyota", qtd: 2, valor: 198_400 },
  { marca: "Fiat", qtd: 2, valor: 161_300 },
]

export type VeiculoVideo = {
  marca: string
  modelo: string
  ano: number
  km: number
  cor: string
  placa: string
  preco: number
  status: Status
}

export const VEICULOS: VeiculoVideo[] = [
  { marca: "Toyota", modelo: "Corolla XEi", ano: 2022, km: 31_200, cor: "Prata", placa: "RTA-4E21", preco: 118_500, status: "disponivel" },
  { marca: "Honda", modelo: "HR-V EXL", ano: 2023, km: 18_400, cor: "Branco", placa: "QWE-7B33", preco: 139_900, status: "disponivel" },
  { marca: "Volkswagen", modelo: "T-Cross 200TSI", ano: 2022, km: 27_900, cor: "Azul", placa: "PLK-2C90", preco: 117_000, status: "reservado" },
  { marca: "Chevrolet", modelo: "Tracker Premier", ano: 2024, km: 6_100, cor: "Vermelho", placa: "SDF-1A45", preco: 139_900, status: "disponivel" },
  { marca: "Fiat", modelo: "Pulse Audace", ano: 2023, km: 22_700, cor: "Cinza", placa: "MNB-8D12", preco: 98_900, status: "disponivel" },
  { marca: "Hyundai", modelo: "HB20 Comfort", ano: 2022, km: 35_600, cor: "Branco", placa: "HBV-3G28", preco: 71_900, status: "disponivel" },
  { marca: "Jeep", modelo: "Compass Longitude", ano: 2021, km: 48_300, cor: "Preto", placa: "JKL-5F67", preco: 128_700, status: "vendido" },
]

/** Índice do veículo que é vendido durante a cena de estoque. */
export const VEICULO_VENDIDO = 0

export const FLUXO_CAIXA = [
  { mes: "mai", entradas: 64_000, saidas: 41_000 },
  { mes: "jun", entradas: 78_000, saidas: 47_500 },
  { mes: "jul", entradas: 121_000, saidas: 69_000 },
  { mes: "ago", entradas: 88_000, saidas: 58_000 },
  { mes: "set", entradas: 132_000, saidas: 74_500 },
  { mes: "out", entradas: 146_000, saidas: 79_000 },
]

export const LANCAMENTOS = [
  { descricao: "Venda · Toyota Corolla XEi", categoria: "Venda de veículo", valor: 118_500, tipo: "entrada" as const },
  { descricao: "Comissão · Patrícia Gomes", categoria: "Comissão", valor: -3_555, tipo: "saida" as const },
  { descricao: "Parcela 4/48 · Financiamento", categoria: "Financiamento", valor: 2_890, tipo: "entrada" as const },
  { descricao: "Revisão e polimento · Pulse", categoria: "Preparação", valor: -1_240, tipo: "saida" as const },
]
