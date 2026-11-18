import { dataBR, moeda } from "@/lib/format"
import { AVISO_DEMAIS_PARCELAS, percentualBR, type Instituicao } from "@/lib/primeira-parcela"
import { cn } from "@/lib/utils"

/** Valor da 1ª parcela (com desconto, se paga até o vencimento), das demais e quem as recebe. */
export function ResumoPrimeiraParcela({
  primeira,
  demais,
  desconto,
  instituicao,
  vencimento,
  estimativa = false,
  vencida = false,
  className,
}: {
  primeira: number
  demais: number
  /** Percentual: 5 = 5%. */
  desconto: number
  instituicao: Instituicao
  vencimento?: string
  estimativa?: boolean
  /** 1ª parcela em atraso: mostra o valor cheio, o mesmo que a confirmação aplica hoje. */
  vencida?: boolean
  className?: string
}) {
  const semPrazo = vencida && desconto > 0
  return (
    <div className={cn("bg-primary/5 border-primary/10 space-y-2 rounded-lg border p-3 text-[13px]", className)}>
      {estimativa && <p className="text-muted-foreground text-[12px] font-medium">Valores em estimativa. O servidor calcula ao salvar.</p>}
      <dl className="space-y-1.5">
        <div className="flex items-baseline justify-between gap-3">
          <dt className="text-muted-foreground">
            {semPrazo ? "1ª parcela sem desconto" : desconto > 0 ? `1ª parcela com ${percentualBR(desconto)} de desconto` : "1ª parcela"}
            {semPrazo && <span className="block text-[12px]">prazo do desconto encerrado{vencimento ? ` em ${dataBR(vencimento)}` : ""}</span>}
            {desconto > 0 && !vencida && <span className="block text-[12px]">se paga até o vencimento{vencimento ? ` (${dataBR(vencimento)})` : ""}</span>}
          </dt>
          <dd className="tabular font-semibold">{moeda(vencida ? demais : primeira)}</dd>
        </div>
        <div className="flex items-baseline justify-between gap-3">
          <dt className="text-muted-foreground">Demais parcelas</dt>
          <dd className="tabular font-medium">{moeda(demais)}</dd>
        </div>
      </dl>
      <p className="text-muted-foreground text-[12px] leading-snug">{AVISO_DEMAIS_PARCELAS[instituicao]}</p>
    </div>
  )
}

/** O que valeu na confirmação. Registros convertidos do histórico não têm data nem valores. */
export function PagamentoPrimeiraParcela({
  pagaEm,
  desconto,
  valorPago,
  className,
}: {
  pagaEm: string | null
  desconto: number | null
  valorPago: number | null
  className?: string
}) {
  if (!pagaEm) return <p className={cn("text-muted-foreground text-[13px]", className)}>1ª parcela paga antes do acompanhamento atual: data e valor não registrados.</p>
  return (
    <dl className={cn("space-y-1.5 text-[13px]", className)}>
      <div className="flex items-baseline justify-between gap-3">
        <dt className="text-muted-foreground">Paga em</dt>
        <dd className="tabular font-medium">{dataBR(pagaEm)}</dd>
      </div>
      {valorPago !== null && (
        <div className="flex items-baseline justify-between gap-3">
          <dt className="text-muted-foreground">Valor pago</dt>
          <dd className="tabular font-medium">{moeda(valorPago)}</dd>
        </div>
      )}
      <div className="flex items-baseline justify-between gap-3">
        <dt className="text-muted-foreground">Desconto</dt>
        <dd className="tabular font-medium">{desconto ? moeda(desconto) : "Não aplicado"}</dd>
      </div>
    </dl>
  )
}
