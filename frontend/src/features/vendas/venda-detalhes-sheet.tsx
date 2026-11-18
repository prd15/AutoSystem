import { useCallback } from "react"
import { ResumoCreditoConsorcio } from "@/features/consorcios/resumo-credito-consorcio"
import {
  CalendarDays,
  Car,
  CircleDollarSign,
  Hash,
  Percent,
  Receipt,
  User,
  UserRound,
} from "lucide-react"

import { Button } from "@/components/ui/button"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"
import { VeiculoTile } from "@/components/veiculo-tile"
import { vendasApi, type VendaDetalheDTO } from "@/api"
import { useLeituraVendas } from "./use-leitura-vendas"
import {
  dataBR,
  moeda,
} from "@/lib/format"
import { ROTULO_STATUS_FINANCIAMENTO } from "@/lib/opcoes"
import { ROTULO_STATUS } from "@/features/consorcios/consorcio-helpers"

type VendaDetalhesSheetProps = {
  aberto: boolean
  onOpenChange: (aberto: boolean) => void
  vendaId: number | null
}

export function VendaDetalhesSheet({ aberto, onOpenChange, vendaId }: VendaDetalhesSheetProps) {
  return aberto && vendaId !== null ? <CarregarDetalhe key={vendaId} vendaId={vendaId} onOpenChange={onOpenChange} /> : null
}
function CarregarDetalhe({ vendaId, onOpenChange }: { vendaId: number; onOpenChange: (aberto: boolean) => void }) {
  const carregar = useCallback((signal: AbortSignal) => vendasApi.obter(vendaId, signal), [vendaId])
  const leitura = useLeituraVendas("detalhe:" + vendaId, carregar)
  if (leitura.dados) return <DetalheConteudo aberto onOpenChange={onOpenChange} venda={leitura.dados} />
  return <Sheet open onOpenChange={onOpenChange}><SheetContent className="space-y-4"><SheetHeader><SheetTitle>Detalhes da venda</SheetTitle><SheetDescription>Dados da venda registrada.</SheetDescription></SheetHeader>
    {leitura.carregando ? <p role="status">Carregando detalhes…</p> : <div role="alert"><p>{leitura.erro}</p><Button variant="outline" onClick={leitura.recarregar}>Tentar novamente</Button></div>}
  </SheetContent></Sheet>
}

function LinhaDetalhe({
  icone,
  rotulo,
  valor,
  destaque = false,
}: {
  icone: React.ReactNode
  rotulo: string
  valor: React.ReactNode
  destaque?: boolean
}) {
  return (
    <div className="flex min-h-14 items-center gap-3 border-b py-3 last:border-b-0">
      <div className="bg-muted text-muted-foreground flex size-9 shrink-0 items-center justify-center rounded-lg">
        {icone}
      </div>

      <div className="min-w-0 flex-1">
        <p className="text-muted-foreground text-[12px]">
          {rotulo}
        </p>

        <div
          className={
            destaque
              ? "mt-0.5 text-[15px] font-semibold"
              : "mt-0.5 text-[14px] font-medium"
          }
        >
          {valor}
        </div>
      </div>
    </div>
  )
}

function DetalheConteudo({
  aberto,
  onOpenChange,
  venda,
}: { aberto: boolean; onOpenChange: (aberto: boolean) => void; venda: VendaDetalheDTO }) {
  if (!venda) {
    return null
  }

  const veiculo = venda.veiculo
  const cliente = venda.cliente

  const precoTabela = veiculo?.preco ?? 0
  const diferenca = venda.diferenca

  const percentualNegociacao =
    veiculo && precoTabela > 0
      ? (Math.abs(diferenca) / precoTabela) * 100
      : 0

  const nomeVeiculo = veiculo
    ? `${veiculo.marca} ${veiculo.modelo}`
    : "Veículo removido"

  const textoNegociacao =
    !veiculo || diferenca === 0
      ? "Sem diferença da tabela"
      : diferenca < 0
        ? `Desconto de ${moeda(Math.abs(diferenca))}`
        : `${moeda(diferenca)} acima da tabela`

  return (
    <Sheet open={aberto} onOpenChange={onOpenChange}>
      <SheetContent className="glass shadow-pop flex w-full flex-col gap-0 border-l-0 p-0 sm:max-w-[520px]">
        <SheetHeader className="border-b px-6 py-5">
          <div className="pr-8">
            <div className="flex items-center gap-3">
              {veiculo ? (
                <VeiculoTile
                  marca={veiculo.marca}
                  cor=""
                  size="sm"
                />
              ) : (
                <div className="bg-primary/10 text-primary flex size-11 items-center justify-center rounded-xl">
                  <Receipt className="size-5" />
                </div>
              )}

              <div className="min-w-0">
                <SheetTitle className="truncate text-[18px] tracking-[-0.01em]">
                  {nomeVeiculo}
                </SheetTitle>

                <SheetDescription className="mt-0.5">
                  Venda realizada em {dataBR(venda.data_venda)}
                </SheetDescription>
              </div>
            </div>
          </div>
        </SheetHeader>

        <div className="scroll-mac flex-1 overflow-y-auto px-6 py-5">
          <section>
            <p className="text-muted-foreground mb-2 text-[11px] font-semibold tracking-[0.08em] uppercase">
              Dados da venda
            </p>

            <div className="rounded-xl border px-4">
              <LinhaDetalhe
                icone={<CalendarDays className="size-4" />}
                rotulo="Data da venda"
                valor={dataBR(venda.data_venda)}
              />

              <LinhaDetalhe
                icone={<UserRound className="size-4" />}
                rotulo="Vendedor"
                valor={venda.vendedor}
              />

              <LinhaDetalhe
                icone={<User className="size-4" />}
                rotulo="Cliente"
                valor={cliente?.nome || "Cliente não encontrado"}
              />
            </div>
          </section>

          <section className="mt-6">
            <p className="text-muted-foreground mb-2 text-[11px] font-semibold tracking-[0.08em] uppercase">
              Veículo
            </p>

            <div className="rounded-xl border px-4">
              <LinhaDetalhe
                icone={<Car className="size-4" />}
                rotulo="Marca e modelo"
                valor={nomeVeiculo}
              />

              <LinhaDetalhe
                icone={<CalendarDays className="size-4" />}
                rotulo="Ano"
                valor={veiculo?.ano ?? "Não informado"}
              />

              <LinhaDetalhe
                icone={<Hash className="size-4" />}
                rotulo="Placa"
                valor={
                  veiculo?.placa?.trim() ? (
                    <span className="font-mono tracking-[0.08em] uppercase">
                      {veiculo.placa}
                    </span>
                  ) : (
                    "Não informada"
                  )
                }
              />
            </div>
          </section>

          <section className="mt-6 space-y-3"><h3 className="text-sm font-semibold">Pagamento: {{ avista: "À vista", financiamento: "Financiamento", consorcio: "Consórcio" }[venda.forma_pagamento]}</h3>
            {venda.financiamento && <div className="rounded-xl border p-4 space-y-2 text-sm"><p>{venda.financiamento.banco} · {ROTULO_STATUS_FINANCIAMENTO[venda.financiamento.status]}</p><p>Entrada: {moeda(venda.financiamento.entrada)}</p><p>Financiado: {moeda(venda.financiamento.valor_financiado)}</p><p>{venda.financiamento.parcelas} parcelas de {moeda(venda.financiamento.valor_parcela)} · {(venda.financiamento.taxa_mensal * 100).toFixed(2).replace(".", ",")}% a.m.</p><p>Total: {moeda(venda.financiamento.valor_total_financiamento)}</p><p>Vencimento da 1ª parcela: {dataBR(venda.financiamento.inicio)}</p></div>}
            {venda.consorcio && <div className="rounded-xl border p-4 space-y-2 text-sm"><p>Cota #{venda.consorcio.numero_cota} · {venda.consorcio.administradora}</p><p>Grupo: {venda.consorcio.grupo} · {ROTULO_STATUS[venda.consorcio.status]}</p><ResumoCreditoConsorcio cota={venda.consorcio} /><p>{venda.consorcio.parcelas} parcelas de {moeda(venda.consorcio.valor_parcela)}</p><p>Total do plano: {moeda(venda.consorcio.valor_total_plano)}</p><p>Adesão: {dataBR(venda.consorcio.data_adesao)}</p></div>}
          </section>
          <section className="mt-6">
            <p className="text-muted-foreground mb-2 text-[11px] font-semibold tracking-[0.08em] uppercase">
              Valores
            </p>

            <div className="rounded-xl border px-4">
              <LinhaDetalhe
                icone={<CircleDollarSign className="size-4" />}
                rotulo="Preço de tabela"
                valor={veiculo ? moeda(precoTabela) : "Não disponível"}
              />

              <LinhaDetalhe
                icone={<Receipt className="size-4" />}
                rotulo="Valor da venda"
                valor={moeda(venda.valor_venda)}
                destaque
              />

              <LinhaDetalhe
                icone={<Percent className="size-4" />}
                rotulo="Negociação"
                valor={
                  <div>
                    <span>{textoNegociacao}</span>

                    {veiculo && diferenca !== 0 && (
                      <span className="text-muted-foreground ml-1.5 text-[12px] font-normal">
                        ({percentualNegociacao.toFixed(1).replace(".", ",")}%)
                      </span>
                    )}
                  </div>
                }
              />
            </div>
          </section>
        </div>

        <SheetFooter className="flex-row items-center justify-end gap-2 border-t px-6 py-4">
          <Button
            type="button"
            variant="outline"
            onClick={() => onOpenChange(false)}
          >
            Fechar
          </Button>
        </SheetFooter>
      </SheetContent>
    </Sheet>
  )
}
