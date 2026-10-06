import type { VeiculoDTO } from "@/api"

/** A idade é a do servidor; ausência desse campo não inventa idade no navegador. */
export function alertasDeEstoque(veiculos: VeiculoDTO[]) {
  const emEstoque = veiculos.filter((v) => v.status !== "vendido")
  return [
    ...emEstoque
      .filter((v) => v.status === "reservado" && (v.dias_em_estoque ?? 0) >= 30)
      .map((v) => ({ v, tipo: "reserva" as const, texto: `Reservado há ${v.dias_em_estoque} dias` })),
    ...emEstoque
      .filter((v) => v.status === "disponivel" && (v.dias_em_estoque ?? 0) >= 60)
      .map((v) => ({ v, tipo: "parado" as const, texto: `${v.dias_em_estoque} dias sem venda` })),
    ...emEstoque
      .filter((v) => !v.placa)
      .map((v) => ({ v, tipo: "placa" as const, texto: "Sem placa cadastrada" })),
  ].slice(0, 5)
}
