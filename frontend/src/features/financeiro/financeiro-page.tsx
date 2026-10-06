import { useCallback, useEffect, useMemo, useRef, useState } from "react"

import {
  CalendarRange,
  HandCoins,
  Handshake,
  Landmark,
  Wallet,
} from "lucide-react"

import { financeiroApi, type ComissaoVendedorDTO, type LancamentoDTO } from "@/api"
import { useApp } from "@/app-context"
import { Segmented } from "@/components/segmented"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { useConsorcios } from "@/features/consorcios/use-consorcios"
import { useVendas } from "@/features/vendas/vendas-context"
import { useLeituraFinanceira } from "./use-leitura-financeira"
import { useResumoFinanceiro } from "./resumo-financeiro-context"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"

import { Comissoes } from "./comissoes"
import { Consorcios } from "./consorcios"
import { Financiamentos } from "./financiamentos"
import { FluxoCaixa } from "./fluxo-caixa"
import { LancamentoDialog } from "./lancamento-dialog"
import { hojeFinanceiroISO } from "./lancamento-status"
import { SimuladorDialog } from "./simulador-dialog"

const carregarPendencias = (signal: AbortSignal) => financeiroApi.lancamentos.listar({ categoria: "comissao", status: "pendente" }, signal)

type Aba =
  | "fluxo"
  | "comissoes"
  | "financiamentos"
  | "consorcios"

type Periodo =
  | "mes"
  | "30"
  | "90"
  | "tudo"
  | "personalizado"

function diasAntes(dataISO: string, dias: number) {
  const [ano, mes, dia] = dataISO.split("-").map(Number)
  // Aritmética de calendário, sem converter uma data recebida da API.
  return new Date(Date.UTC(ano, mes - 1, dia - dias)).toISOString().slice(0, 10)
}

function intervalo(
  p: Periodo,
  de: string,
  ate: string
): {
  de: string | null
  ate: string | null
} {
  const hoje = hojeFinanceiroISO()

  switch (p) {
    case "mes": {
      const [ano, mes] = hoje.split("-").map(Number)
      const ultimoDia = new Date(Date.UTC(ano, mes, 0)).getUTCDate()
      return {
        de: `${hoje.slice(0, 7)}-01`,
        ate: `${hoje.slice(0, 7)}-${String(ultimoDia).padStart(2, "0")}`,
      }
    }

    case "30": {
      return {
        de: diasAntes(hoje, 30),
        ate: null,
      }
    }

    case "90": {
      return {
        de: diasAntes(hoje, 90),
        ate: null,
      }
    }

    case "tudo":
      return {
        de: null,
        ate: null,
      }

    case "personalizado":
      return {
        de: de || null,
        ate: ate || null,
      }
  }
}

const ROTULO_PERIODO: Record<
  Periodo,
  string
> = {
  mes: "no mês",
  "30": "em 30 dias",
  "90": "em 90 dias",
  tudo: "no total",
  personalizado: "no período",
}

export function FinanceiroPage() {
  const resumoGlobal = useResumoFinanceiro()
  const cotas = useConsorcios()
  const { revisao: revisaoVendas } = useVendas()

  const {
    novoLancamento,
    setNovoLancamento,
    simulador,
    setSimulador,
  } = useApp()

  const [aba, setAba] =
    useState<Aba>("fluxo")

  const [periodo, setPeriodo] =
    useState<Periodo>("mes")

  const [de, setDe] =
    useState("")

  const [ate, setAte] =
    useState(hojeFinanceiroISO())

  const [
    editando,
    setEditando,
  ] = useState<
    LancamentoDTO | null
  >(null)

  const faixa = useMemo(
    () =>
      intervalo(
        periodo,
        de,
        ate
      ),
    [
      periodo,
      de,
      ate,
    ]
  )

  const periodoInvalido = Boolean(
    faixa.de && faixa.ate && faixa.de > faixa.ate
  )
  const pendencias = useLeituraFinanceira(`pendencias:${revisaoVendas}`, carregarPendencias)
  const carregarComissoes = useCallback((signal: AbortSignal) => financeiroApi.comissoes.listar(faixa, signal), [faixa])
  const grupos = useLeituraFinanceira<ComissaoVendedorDTO[]>(`comissoes:${faixa.de ?? ""}:${faixa.ate ?? ""}:${revisaoVendas}`, carregarComissoes, aba === "comissoes" && !periodoInvalido)
  const sessao = useRef(geracaoDaSessao())
  const ativo = useRef(false)
  const revisaoLida = useRef(resumoGlobal.revisaoFinanceira)
  const aguardandoLeitura = useRef(new Set<(sucesso: boolean) => void>())
  const { recarregar: recarregarPendencias } = pendencias
  const { recarregar: recarregarGrupos } = grupos
  useEffect(() => {
    ativo.current = true
    const aguardando = aguardandoLeitura.current
    return () => {
      ativo.current = false
      aguardando.forEach(resolver => resolver(false))
      aguardando.clear()
    }
  }, [])
  useEffect(() => {
    if (revisaoLida.current === resumoGlobal.revisaoFinanceira) return
    revisaoLida.current = resumoGlobal.revisaoFinanceira
    const aguardando = [...aguardandoLeitura.current]
    aguardandoLeitura.current.clear()
    void Promise.all([recarregarPendencias(), recarregarGrupos()]).then(resultados => {
      aguardando.forEach(resolver => resolver(resultados.every(Boolean)))
    })
  }, [resumoGlobal.revisaoFinanceira, recarregarPendencias, recarregarGrupos])
  const dadosAlterados = async () => {
    if (!pertenceASessaoAtual(sessao.current)) return false
    // A revisão persistente atualiza também uma página remontada durante a mutação.
    const leitura = ativo.current
      ? new Promise<boolean>(resolver => aguardandoLeitura.current.add(resolver))
      : Promise.resolve(true)
    const resultados = await Promise.all([resumoGlobal.invalidar(), leitura])
    return resultados.every(Boolean)
  }
  const comissoesPendentes = !pendencias.carregando && !pendencias.erro ? pendencias.dados?.length : undefined
  const totalConsorcios = cotas.carregado && !cotas.carregando && !cotas.erro ? cotas.consorcios.length : undefined
  const pendenciasFluxo = !resumoGlobal.carregando && !resumoGlobal.erro ? resumoGlobal.dados?.pendentes : undefined

  const exibirPeriodo =
    aba === "fluxo" ||
    aba === "comissoes"

  return (
    <div className="space-y-4">
      {pendencias.erro && aba !== "comissoes" && <div role="alert" className="flex flex-wrap items-center gap-2 text-sm"><p>Não foi possível atualizar a contagem de comissões: {pendencias.erro}</p><button type="button" className="underline" onClick={() => void pendencias.recarregar()}>Atualizar comissões</button></div>}
      <div className="flex flex-wrap items-center gap-2">
        <Segmented
          aria-label="Área da gestão financeira"
          valor={aba}
          onChange={
            setAba
          }
          opcoes={[
            {
              valor:
                "fluxo",
              rotulo:
                "Fluxo de caixa",
              icone:
                Wallet,
              contagem:
                (!periodoInvalido && pendenciasFluxo) ||
                undefined,
            },
            {
              valor:
                "comissoes",
              rotulo:
                "Comissões",
              icone:
                HandCoins,
              contagem:
                comissoesPendentes ||
                undefined,
            },
            {
              valor:
                "financiamentos",
              rotulo:
                "Financiamentos",
              icone:
                Landmark,
            },
            {
              valor:
                "consorcios",
              rotulo:
                "Consórcios",
              icone:
                Handshake,
              contagem:
                totalConsorcios ||
                undefined,
            },
          ]}
        />

        {exibirPeriodo && (
          <div className="ml-auto flex flex-wrap items-center gap-2">
            {periodo ===
              "personalizado" && (
              <div className="flex items-center gap-2">
                <Label
                  htmlFor="fin-de"
                  className="text-muted-foreground text-[12px]"
                >
                  de
                </Label>

                <Input
                  id="fin-de"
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
                      e
                        .target
                        .value
                    )
                  }
                  className="bg-card tabular h-8 w-36 text-[13px]"
                />

                <Label
                  htmlFor="fin-ate"
                  className="text-muted-foreground text-[12px]"
                >
                  até
                </Label>

                <Input
                  id="fin-ate"
                  type="date"
                  value={ate}
                  min={de}
                  onChange={(
                    e
                  ) =>
                    setAte(
                      e
                        .target
                        .value
                    )
                  }
                  className="bg-card tabular h-8 w-36 text-[13px]"
                />
              </div>
            )}

            <Segmented
              aria-label="Período"
              valor={
                periodo
              }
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
          </div>
        )}
      </div>

      {aba ===
        "fluxo" && (
        <FluxoCaixa
          faixa={
            faixa
          }
          rotuloPeriodo={
            ROTULO_PERIODO[
              periodo
            ]
          }
          onNovo={() =>
            setNovoLancamento(
              true
            )
          }
          onEditar={
            setEditando
          }
          versaoDados={resumoGlobal.revisao}
          periodoInvalido={
            periodoInvalido
          }
          onDadosAlterados={() => void dadosAlterados()}
        />
      )}

      {aba ===
        "comissoes" && (
        <Comissoes grupos={grupos} pendencias={pendencias} periodoInvalido={periodoInvalido} onDadosAlterados={dadosAlterados} rotuloPeriodo={ROTULO_PERIODO[periodo]} />
      )}

      {aba ===
        "financiamentos" && (
        <Financiamentos
          onSimular={() =>
            setSimulador(
              true
            )
          }
        />
      )}

      {aba ===
        "consorcios" && (
        <Consorcios />
      )}

      <LancamentoDialog
        aberto={
          novoLancamento ||
          editando !==
            null
        }
        onOpenChange={(
          v
        ) => {
          if (!v) {
            setNovoLancamento(
              false
            )
            setEditando(
              null
            )
          }
        }}
        lancamento={
          editando
        }
        onSalvo={() => void dadosAlterados()}
      />

      <SimuladorDialog
        aberto={
          simulador
        }
        onOpenChange={
          setSimulador
        }
      />
    </div>
  )
}
