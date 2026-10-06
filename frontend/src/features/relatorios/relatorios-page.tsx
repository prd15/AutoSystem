import {
  BarChart3,
  CalendarRange,
  Car,
  CircleDollarSign,
  Receipt,
  Trophy,
  Users,
} from "lucide-react"
import { useEffect, useMemo, useState } from "react"

import { Segmented } from "@/components/segmented"
import { Card } from "@/components/ui/card"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { ApiError } from "@/api/client"
import { relatoriosApi, type RelatorioDTO } from "@/api/relatorios"
import { Button } from "@/components/ui/button"
import { moeda } from "@/lib/format"

type Periodo =
  | "mes"
  | "30"
  | "90"
  | "tudo"
  | "personalizado"

const calendarioSaoPaulo = new Intl.DateTimeFormat("en-US", {
  timeZone: "America/Sao_Paulo",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
})

function hojeRelatoriosISO() {
  const partes = calendarioSaoPaulo.formatToParts(new Date())
  const valor = (tipo: Intl.DateTimeFormatPartTypes) =>
    partes.find((parte) => parte.type === tipo)!.value
  return valor("year") + "-" + valor("month") + "-" + valor("day")
}

function intervalo(periodo: Periodo, de: string, ate: string, hoje: string) {
  // UTC serve apenas para aritmética do calendário civil já obtido em São Paulo.
  // Nenhum instante local é convertido para ISO para definir os limites.
  const [ano, mes, dia] = hoje.split("-").map(Number)
  const dataCivil = (data: Date) =>
    data.getUTCFullYear() + "-" + String(data.getUTCMonth() + 1).padStart(2, "0") + "-" + String(data.getUTCDate()).padStart(2, "0")
  switch (periodo) {
    case "mes":
      return { de: hoje.slice(0, 7) + "-01", ate: dataCivil(new Date(Date.UTC(ano!, mes!, 0))) }
    case "30":
    case "90":
      return { de: dataCivil(new Date(Date.UTC(ano!, mes! - 1, dia! - (Number(periodo) - 1)))), ate: hoje }
    case "tudo":
      return { de: undefined, ate: undefined }
    case "personalizado":
      return { de: de || undefined, ate: ate || undefined }
  }
}

const ROTULO_PAGAMENTO = {
  avista: "À vista",
  financiamento: "Financiamento",
  consorcio: "Consórcio",
}

const ROTULO_PERIODO: Record<
  Periodo,
  string
> = {
  mes: "este mês",
  "30": "últimos 30 dias",
  "90": "últimos 90 dias",
  tudo: "todo o período",
  personalizado:
    "período selecionado",
}

export function RelatoriosPage() {
  const [periodo, setPeriodo] = useState<Periodo>("mes")
  const [de, setDe] = useState("")
  const [ate, setAte] = useState(hojeRelatoriosISO)
  const [tentativa, setTentativa] = useState(0)
  const hoje = hojeRelatoriosISO()
  const faixa = useMemo(() => intervalo(periodo, de, ate, hoje), [periodo, de, ate, hoje])
  const erroPeriodo = faixa.de && faixa.ate && faixa.de > faixa.ate
    ? "A data inicial deve ser anterior ou igual à data final."
    : ""

  // A geração distingue inclusive A → B → A e esconde dados antigos já no render.
  const chave = JSON.stringify([periodo, faixa.de, faixa.ate, tentativa])
  const [consulta, setConsulta] = useState({ chave, geracao: 0 })
  if (consulta.chave !== chave) {
    setConsulta({ chave, geracao: consulta.geracao + 1 })
  }
  const { geracao } = consulta
  const [resultado, setResultado] = useState<{
    geracao: number
    dados: RelatorioDTO | null
    erro: string
  } | null>(null)

  useEffect(() => {
    if (erroPeriodo) return
    const controller = new AbortController()
    relatoriosApi.obter({ de: faixa.de, ate: faixa.ate }, controller.signal)
      .then((dados) => {
        if (!controller.signal.aborted) setResultado({ geracao, dados, erro: "" })
      })
      .catch((erro: unknown) => {
        if (controller.signal.aborted) return
        const mensagem = erro instanceof ApiError
          ? erro.status === 401
            ? "Sua sessão expirou. Entre novamente para consultar os relatórios."
            : erro.message
          : "Não foi possível carregar os relatórios. Tente novamente."
        setResultado({ geracao, dados: null, erro: mensagem })
      })
    return () => controller.abort()
  }, [geracao, faixa.de, faixa.ate, erroPeriodo])

  const atual = consulta.chave === chave && resultado?.geracao === geracao
  const dados = atual && !erroPeriodo ? resultado.dados : null
  const erro = erroPeriodo || (atual ? resultado.erro : "")
  const ranking = dados?.ranking.slice(0, 5) ?? []
  const porPagamento = dados?.por_pagamento.map((item) => ({
    ...item,
    tipo: ROTULO_PAGAMENTO[item.forma],
  })) ?? []
  const maiorFormaPagamento = [...porPagamento].sort((a, b) => b.quantidade - a.quantidade)[0]

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <Segmented
          aria-label="Período dos relatórios"
          valor={periodo}
          onChange={
            setPeriodo
          }
          opcoes={[
            {
              valor:
                "mes",
              rotulo:
                "Este mês",
            },
            {
              valor:
                "30",
              rotulo:
                "30 dias",
            },
            {
              valor:
                "90",
              rotulo:
                "90 dias",
            },
            {
              valor:
                "tudo",
              rotulo:
                "Tudo",
            },
            {
              valor:
                "personalizado",
              rotulo:
                "Período",
              icone:
                CalendarRange,
            },
          ]}
        />

        {periodo ===
          "personalizado" && (
          <div className="ml-auto flex flex-wrap items-center gap-2">
            <Label
              htmlFor="rel-de"
              className="text-muted-foreground text-[12px]"
            >
              de
            </Label>

            <Input
              id="rel-de"
              type="date"
              value={de}
              max={
                ate ||
                undefined
              }
              onChange={(
                e
              ) =>
                setDe(
                  e.target
                    .value
                )
              }
              className="bg-card tabular h-8 w-36 text-[13px]"
            />

            <Label
              htmlFor="rel-ate"
              className="text-muted-foreground text-[12px]"
            >
              até
            </Label>

            <Input
              id="rel-ate"
              type="date"
              value={ate}
              min={de}
              onChange={(
                e
              ) =>
                setAte(
                  e.target
                    .value
                )
              }
              className="bg-card tabular h-8 w-36 text-[13px]"
            />
          </div>
        )}
      </div>

      {erro ? (
        <Card className="p-4" role="alert">
          <p className="text-destructive text-[13px]">{erro}</p>
          {!erroPeriodo && (
            <Button variant="outline" size="sm" className="mt-3" onClick={() => setTentativa((valor) => valor + 1)}>
              Tentar novamente
            </Button>
          )}
        </Card>
      ) : !dados ? (
        <Card className="text-muted-foreground p-4 text-[13px]" role="status" aria-live="polite">
          Carregando relatórios para {ROTULO_PERIODO[periodo]}…
        </Card>
      ) : null}

      {dados && <>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Faturamento
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {moeda(dados.faturamento)}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {
                  dados.vendas
                }{" "}
                {dados.vendas ===
                1
                  ? "venda registrada"
                  : "vendas registradas"}{" "}
                em{" "}
                {
                  ROTULO_PERIODO[
                    periodo
                  ]
                }
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <CircleDollarSign className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Ticket médio
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {moeda(dados.ticket_medio)}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                Valor médio por
                venda
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <Receipt className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Estoque disponível
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {
                  dados.veiculos_em_estoque
                }
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {moeda(dados.valor_estoque)}{" "}
                em veículos
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <Car className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>

        <Card className="p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-muted-foreground text-[12px] font-medium">
                Forma mais usada
              </p>

              <p className="mt-1 text-xl font-semibold tracking-[-0.02em]">
                {maiorFormaPagamento
                  ?.quantidade
                  ? maiorFormaPagamento.tipo
                  : "Sem vendas"}
              </p>

              <p className="text-muted-foreground mt-1 text-[11px]">
                {maiorFormaPagamento
                  ?.quantidade
                  ? `${maiorFormaPagamento.quantidade} ${
                      maiorFormaPagamento.quantidade ===
                      1
                        ? "venda"
                        : "vendas"
                    }`
                  : "Nenhuma venda no período"}
              </p>
            </div>

            <div className="bg-muted flex size-9 items-center justify-center rounded-lg">
              <BarChart3 className="text-muted-foreground size-4" />
            </div>
          </div>
        </Card>
      </div>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card className="overflow-hidden">
          <div className="border-b px-4 py-3">
            <div className="flex items-center gap-2">
              <Trophy className="text-muted-foreground size-4" />

              <div>
                <h2 className="text-[14px] font-semibold">
                  Ranking de
                  vendedores
                </h2>

                <p className="text-muted-foreground mt-0.5 text-[12px]">
                  Desempenho por
                  faturamento no
                  período
                </p>
              </div>
            </div>
          </div>

          <div className="divide-y">
            {dados.vendas === 0 || ranking.length ===
            0 ? (
              <div className="text-muted-foreground px-4 py-10 text-center text-[13px]">
                Nenhuma venda
                registrada neste
                período.
              </div>
            ) : (
              ranking.map(
                (
                  item,
                  index
                ) => (
                  <div
                    key={item.vendedor_id}
                    className="flex items-center gap-3 px-4 py-3"
                  >
                    <div className="bg-muted flex size-8 shrink-0 items-center justify-center rounded-full text-[12px] font-semibold">
                      {index +
                        1}
                    </div>

                    <div className="min-w-0 flex-1">
                      <p className="truncate text-[13px] font-medium">
                        {
                          item.nome
                        }
                      </p>

                      <p className="text-muted-foreground text-[11px]">
                        {
                          item.quantidade
                        }{" "}
                        {item.quantidade ===
                        1
                          ? "venda"
                          : "vendas"}{" "}
                        · comissão{" "}
                        {
                          item.comissao
                        }
                        %
                      </p>
                    </div>

                    <p className="tabular text-[13px] font-semibold">
                      {moeda(
                        item.total
                      )}
                    </p>
                  </div>
                )
              )
            )}
          </div>
        </Card>

        <Card className="overflow-hidden">
          <div className="border-b px-4 py-3">
            <div className="flex items-center gap-2">
              <Users className="text-muted-foreground size-4" />

              <div>
                <h2 className="text-[14px] font-semibold">
                  Formas de
                  pagamento
                </h2>

                <p className="text-muted-foreground mt-0.5 text-[12px]">
                  Distribuição das
                  vendas no período
                </p>
              </div>
            </div>
          </div>

          <div className="divide-y">
            {porPagamento.map(
              (item) => {
                const percentual =
                  dados.vendas >
                  0
                    ? Math.round(
                        (item.quantidade /
                          dados.vendas) *
                          100
                      )
                    : 0

                return (
                  <div
                    key={
                      item.tipo
                    }
                    className="flex items-center gap-3 px-4 py-3"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="text-[13px] font-medium">
                        {
                          item.tipo
                        }
                      </p>

                      <p className="text-muted-foreground text-[11px]">
                        {
                          percentual
                        }
                        % das
                        vendas
                      </p>
                    </div>

                    <p className="tabular text-[13px] font-semibold">
                      {
                        item.quantidade
                      }
                    </p>
                  </div>
                )
              }
            )}
          </div>
        </Card>
      </div>
      </>}
    </div>
  )
}
