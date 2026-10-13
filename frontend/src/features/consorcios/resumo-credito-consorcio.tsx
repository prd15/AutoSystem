import type { ConsorcioDTO } from "@/api"
import { moeda } from "@/lib/format"
import { ROTULO_TIPO_LANCE } from "./consorcio-helpers"

export function ResumoCreditoConsorcio({ cota }: { cota: ConsorcioDTO }) {
  return <div className="space-y-1 text-sm">
    <p>Carta: {moeda(cota.valor_carta)}</p>
    <p>{ROTULO_TIPO_LANCE[cota.tipo_lance]}{cota.tipo_lance === "fixo" && cota.percentual_lance != null ? ` · ${cota.percentual_lance.toLocaleString("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}%` : ""}{cota.valor_lance !== null ? ` · ${moeda(cota.valor_lance)}` : ""}</p>
    <p className="font-medium">Crédito líquido disponível: {moeda(cota.credito_liquido)}</p>
    {cota.tipo_lance === "embutido" && <p className="text-muted-foreground">O lance embutido sai da carta. Somente o crédito líquido está disponível para pagar o veículo; as parcelas do plano permanecem sobre a carta integral.</p>}
  </div>
}
