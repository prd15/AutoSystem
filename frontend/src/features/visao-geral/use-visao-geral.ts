import { useCallback } from "react"

import { indicadoresApi, veiculosApi, vendasApi } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useAuth } from "@/auth-context"
import { useLeituraVendas } from "@/features/vendas/use-leitura-vendas"
import { useVendas } from "@/features/vendas/vendas-context"

async function carregarDados(signal: AbortSignal) {
  const [indicadores, meses, marcas, veiculos, vendas] = await Promise.all([
    indicadoresApi.resumo(signal),
    indicadoresApi.faturamentoMensal(6, signal),
    indicadoresApi.estoquePorMarca(signal),
    veiculosApi.listar({}, signal),
    vendasApi.listar({}, signal),
  ])
  return { indicadores, meses, marcas, veiculos, vendas }
}

type Resultado =
  | { sessao: number; dados: Awaited<ReturnType<typeof carregarDados>>; erro?: never }
  | { sessao: number; erro: string; dados?: never }

/** Reutiliza cancelamento/retry/revisão de Vendas, com validação adicional dos 200 da sessão. */
export function useVisaoGeral() {
  const { usuario } = useAuth()
  const { sessaoAtiva } = useVendas()
  const sessao = geracaoDaSessao()
  const ativa = sessaoAtiva() && pertenceASessaoAtual(sessao)
  const carregar = useCallback(async (signal: AbortSignal): Promise<Resultado | undefined> => {
    const podePublicar = () => !signal.aborted && pertenceASessaoAtual(sessao) && sessaoAtiva()
    try {
      const dados = await carregarDados(signal)
      if (podePublicar()) return { sessao, dados }
    } catch (erro) {
      if (podePublicar()) {
        return { sessao, erro: erro instanceof Error && erro.message ? erro.message : "Não foi possível carregar a visão geral." }
      }
    }
  }, [sessao, sessaoAtiva])
  const leitura = useLeituraVendas(
    `visao-geral:${sessao}:${usuario?.id}:${usuario?.funcionarioId}:${usuario?.perfil}`,
    carregar,
    !!usuario && ativa,
  )
  // Sucesso e erro só são publicados para a sessão que iniciou a leitura.
  // A identidade do hook compartilhado oculta resultados antigos já no render da revisão/retry.
  const atual = ativa && leitura.dados?.sessao === sessao
  return {
    dados: atual ? leitura.dados?.dados : undefined,
    erro: atual ? leitura.dados?.erro : undefined,
    carregando: leitura.carregando || !atual,
    recarregar: leitura.recarregar,
  }
}
