import { BookmarkCheck, BookmarkX, Clock, MoreHorizontal, Pencil, Plus, Receipt, Trash2 } from "lucide-react"

import type { ReservaDTO, VeiculoDTO } from "@/api"
import { StatusDot } from "@/components/status-badge"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import { CorSwatch, VeiculoTile } from "@/components/veiculo-tile"
import { diasDesde, moedaCurta, numero } from "@/lib/format"
import { ORDEM_STATUS, ROTULO_STATUS } from "@/lib/opcoes"
import { cn } from "@/lib/utils"

import { reservaPertoDeVencer, textoVencimento } from "./reserva-helpers"
import { ReservaResumo } from "./reserva-resumo"

type Status = VeiculoDTO["status"]
type Veiculo = VeiculoDTO

const LIMITE_PARADO = 60

/** Notas de atenção por cartão, no espírito dos avisos do print de referência. */
function nota(v: Veiculo, reserva: ReservaDTO | undefined): { texto: string; tom: "warning" | "info" } | null {
  const dias =
    v.dias_em_estoque ?? diasDesde(v.criado_em.slice(0, 10))

  if (v.status === "disponivel" && dias >= LIMITE_PARADO)
    return {
      texto: `${dias} dias em estoque. Considere revisar o preço.`,
      tom: "warning",
    }

  // A reserva vale até valida_ate (docs/contrato-de-api.md): o aviso olha o vencimento, não os dias em estoque.
  if (v.status === "reservado" && reserva && reservaPertoDeVencer(reserva))
    return {
      texto: `Reserva ${textoVencimento(reserva.dias_restantes)}. Confirmar com o cliente.`,
      tom: "warning",
    }

  if (v.status === "disponivel" && dias <= 3)
    return { texto: "Entrou esta semana.", tom: "info" }

  return null
}

type AcoesReserva = {
  /** Reservas ativas visíveis para o perfil, por id do veículo. */
  reservas: Map<number, ReservaDTO>
  /** Vendedor: reservado sem dados na lista = reserva de outro vendedor. */
  perfilVendedor: boolean
  onReservar: (v: Veiculo) => void
  onCancelarReserva: (r: ReservaDTO) => void
}

function Cartao({
  v,
  podeGerenciarEstoque,
  onEditar,
  onExcluir,
  onVender,
  reservas,
  perfilVendedor,
  onReservar,
  onCancelarReserva,
}: {
  v: Veiculo
  podeGerenciarEstoque: boolean
  onEditar: (v: Veiculo) => void
  onExcluir: (v: Veiculo) => void
  onVender: (v: Veiculo) => void
} & AcoesReserva) {
  const dias =
    v.dias_em_estoque ?? diasDesde(v.criado_em.slice(0, 10))
  const reserva = v.status === "reservado" ? reservas.get(v.id) : undefined
  const deOutroVendedor = v.status === "reservado" && !reserva && perfilVendedor
  const n = nota(v, reserva)
  const vendido = v.status === "vendido"
  const podeVender = !vendido && !deOutroVendedor

  return (
    <article
      className={cn(
        "group bg-card shadow-card ease-mac hover:shadow-raised relative rounded-xl p-3 transition-all duration-200 hover:-translate-y-px",
        vendido && "opacity-80",
      )}
    >
      <div className="flex items-start gap-3">
        <VeiculoTile marca={v.marca} cor={v.cor} />

        <div className="min-w-0 flex-1">
          <p className="truncate text-[13.5px] leading-5 font-semibold tracking-[-0.01em]">
            {v.marca} {v.modelo}
          </p>

          <p className="text-muted-foreground flex items-center gap-1.5 text-[12px]">
            <span className="tabular">{v.ano}</span>
            <span aria-hidden>·</span>
            <CorSwatch cor={v.cor} />
            {v.cor}
            <span aria-hidden>·</span>
            <span className="tabular">{numero(v.quilometragem)} km</span>
          </p>
        </div>

        {(podeGerenciarEstoque || podeVender) && (
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button
                variant="ghost"
                size="icon-xs"
                aria-label={`Ações de ${v.marca} ${v.modelo}`}
                className="text-muted-foreground -mt-0.5 -mr-1 opacity-0 transition-opacity group-hover:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100"
              >
                <MoreHorizontal className="size-4" />
              </Button>
            </DropdownMenuTrigger>

            <DropdownMenuContent
              align="end"
              className="glass shadow-pop min-w-44"
            >
              {podeGerenciarEstoque && (
                <DropdownMenuItem onClick={() => onEditar(v)}>
                  <Pencil />
                  Editar
                </DropdownMenuItem>
              )}

              {v.status === "disponivel" && (
                <DropdownMenuItem onClick={() => onReservar(v)}>
                  <BookmarkCheck />
                  Reservar
                </DropdownMenuItem>
              )}

              {reserva && (
                <DropdownMenuItem onClick={() => onCancelarReserva(reserva)}>
                  <BookmarkX />
                  Cancelar reserva
                </DropdownMenuItem>
              )}

              {podeVender && (
                <DropdownMenuItem onClick={() => onVender(v)}>
                  <Receipt />
                  Registrar venda
                </DropdownMenuItem>
              )}

              {podeGerenciarEstoque && (
                <>
                  <DropdownMenuSeparator />

                  <DropdownMenuItem
                    variant="destructive"
                    onClick={() => onExcluir(v)}
                  >
                    <Trash2 />
                    Excluir
                  </DropdownMenuItem>
                </>
              )}
            </DropdownMenuContent>
          </DropdownMenu>
        )}
      </div>

      <div className="mt-3 flex items-center justify-between gap-2">
        <p className="tabular text-[15px] font-semibold tracking-[-0.02em]">
          {moedaCurta(v.preco)}
        </p>

        <div className="flex items-center gap-1.5">
          {v.placa && (
            <span className="bg-secondary text-secondary-foreground rounded-[5px] px-1.5 py-px font-mono text-[10.5px] tracking-[0.06em]">
              {v.placa}
            </span>
          )}

          <span
            className={cn(
              "tabular inline-flex items-center gap-1 rounded-full px-1.5 py-px text-[11px] font-medium",
              !vendido && dias >= LIMITE_PARADO
                ? "bg-warning text-warning-foreground"
                : "bg-neutral text-neutral-foreground",
            )}
            title="Dias em estoque"
          >
            <Clock className="size-3" />
            {dias}d
          </span>
        </div>
      </div>

      {v.status === "reservado" && (
        <ReservaResumo
          reserva={reserva}
          reservaDeOutroVendedor={deOutroVendedor}
          compacto
          className="border-border/60 mt-2.5 border-t pt-2.5"
        />
      )}

      {n && (
        <p
          className={cn(
            "mt-2.5 rounded-lg px-2.5 py-1.5 text-[12px] leading-snug",
            n.tom === "warning"
              ? "bg-warning text-warning-foreground"
              : "bg-info text-info-foreground",
          )}
        >
          {n.texto}
        </p>
      )}
    </article>
  )
}

/**
 * Visualização em quadro: uma coluna por status. Mesma lista da tabela, mesmo
 * filtro; troca só o arranjo. Pensada para a recepção olhar de longe.
 */
export function QuadroView({
  veiculos,
  podeGerenciarEstoque,
  onNovo,
  onEditar,
  onExcluir,
  onVender,
  ...acoesReserva
}: {
  veiculos: Veiculo[]
  podeGerenciarEstoque: boolean
  onNovo: (status: Status) => void
  onEditar: (v: Veiculo) => void
  onExcluir: (v: Veiculo) => void
  onVender: (v: Veiculo) => void
} & AcoesReserva) {
  return (
    <div className="scroll-mac -mx-1 grid gap-3 overflow-x-auto px-1 pb-2 md:grid-cols-3">
      {ORDEM_STATUS.map((status) => {
        const lista = veiculos
          .filter((v) => v.status === status)
          .sort((a, b) => a.criado_em.localeCompare(b.criado_em))

        const valor = lista.reduce((s, v) => s + v.preco, 0)

        return (
          <section
            key={status}
            aria-label={ROTULO_STATUS[status]}
            className="bg-secondary/60 dark:bg-white/4 flex min-w-[260px] flex-col rounded-2xl p-2"
          >
            <header className="flex items-center gap-2 px-2 py-2">
              <StatusDot status={status} />

              <h3 className="text-[13px] font-semibold">
                {ROTULO_STATUS[status]}
              </h3>

              <span className="tabular bg-card text-muted-foreground shadow-card rounded-full px-1.5 py-px text-[11px]">
                {lista.length}
              </span>

              <span className="tabular text-muted-foreground ml-auto text-[12px]">
                {status === "vendido" ? "" : moedaCurta(valor)}
              </span>
            </header>

            <div className="flex flex-col gap-2">
              {lista.map((v) => (
                <Cartao
                  key={v.id}
                  v={v}
                  podeGerenciarEstoque={podeGerenciarEstoque}
                  onEditar={onEditar}
                  onExcluir={onExcluir}
                  onVender={onVender}
                  {...acoesReserva}
                />
              ))}

              {lista.length === 0 && (
                <p className="text-muted-foreground px-2 py-6 text-center text-[12.5px]">
                  Nenhum veículo {ROTULO_STATUS[status].toLowerCase()} com estes
                  filtros.
                </p>
              )}
            </div>

            {podeGerenciarEstoque && status === "disponivel" && (
              <Button
                variant="ghost"
                size="sm"
                className="text-muted-foreground hover:text-foreground mt-1 justify-start"
                onClick={() => onNovo(status)}
              >
                <Plus className="size-4" />
                Adicionar veículo
              </Button>
            )}
          </section>
        )
      })}
    </div>
  )
}
