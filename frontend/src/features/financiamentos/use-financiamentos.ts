import { createContext, createElement, useCallback, useContext, useEffect, useState, type ReactNode } from "react"
import { financeiroApi } from "@/api/financeiro"
import { clientesApi } from "@/api/clientes"
import { veiculosApi } from "@/api/veiculos"
import { funcionariosApi } from "@/api/funcionarios"
import { parceirosApi } from "@/api/parceiros"
import { ApiError } from "@/api/client"
import type { ClienteDTO, FinanciamentoDTO, ParceiroDTO, SimulacaoDTO, SimulacaoEntrada, VeiculoDTO, VendedorAtivoDTO } from "@/api/tipos"

const EVENTO = "autosystem:financiamentos-atualizados"
export function atualizarFinanciamentos() { window.dispatchEvent(new Event(EVENTO)) }
export function mensagemErro(erro: unknown) {
  return erro instanceof Error ? erro.message : "Não foi possível concluir a operação."
}

function useListaFinanciamentos() {
  const [versao, setVersao] = useState(0)
  const [resultado, setResultado] = useState<{ versao: number; dados: FinanciamentoDTO[]; erro: string } | null>(null)
  const recarregar = useCallback(() => setVersao((v) => v + 1), [])
  useEffect(() => {
    const controller = new AbortController()
    financeiroApi.financiamentos.listar(controller.signal).then((dados) => {
      if (!controller.signal.aborted) setResultado({ versao, dados, erro: "" })
    }).catch((e: unknown) => {
      if (!controller.signal.aborted) setResultado({ versao, dados: [], erro: mensagemErro(e) })
    })
    return () => controller.abort()
  }, [versao])
  useEffect(() => {
    window.addEventListener(EVENTO, recarregar)
    return () => window.removeEventListener(EVENTO, recarregar)
  }, [recarregar])
  return { dados: resultado?.dados ?? [], carregando: resultado?.versao !== versao, erro: resultado?.versao === versao ? resultado.erro : "", recarregar }
}

const FinanciamentosContexto = createContext<ReturnType<typeof useListaFinanciamentos> | null>(null)

/** Uma consulta compartilhada pelo badge e pelas telas, limitada à sessão do shell. */
export function FinanciamentosProvider({ children }: { children: ReactNode }) {
  const lista = useListaFinanciamentos()
  return createElement(FinanciamentosContexto.Provider, { value: lista }, children)
}

export function useFinanciamentos() {
  const lista = useContext(FinanciamentosContexto)
  if (!lista) throw new Error("useFinanciamentos precisa estar dentro de FinanciamentosProvider")
  return lista
}

export function useOpcoesFinanciamento(aberto: boolean, incluirVendedores = false) {
  const [consulta, setConsulta] = useState({ aberto, incluirVendedores, geracao: 0 })
  // A transição faz parte da identidade, inclusive ao reabrir com os mesmos parâmetros.
  // React descarta esta renderização e renderiza novamente antes de atualizar os filhos.
  if (consulta.aberto !== aberto || consulta.incluirVendedores !== incluirVendedores) {
    setConsulta({ aberto, incluirVendedores, geracao: consulta.geracao + 1 })
  }
  const { geracao } = consulta
  const [resultado, setResultado] = useState<{ geracao: number; clientes: ClienteDTO[]; veiculos: VeiculoDTO[]; vendedores: VendedorAtivoDTO[]; bancos: ParceiroDTO[]; erro: string } | null>(null)
  const [clientesLocais, setClientesLocais] = useState<ClienteDTO[]>([])
  function mesclarClientes(recebidos: ClienteDTO[]) {
    const porId = new Map(clientesLocais.map((c) => [c.id, c]))
    for (const cliente of recebidos) porId.set(cliente.id, cliente)
    return [...porId.values()]
  }
  useEffect(() => {
    if (!aberto) return
    const controller = new AbortController()
    Promise.all([
      clientesApi.listar(undefined, controller.signal),
      veiculosApi.listar({}, controller.signal),
      incluirVendedores ? funcionariosApi.listarVendedoresAtivos(controller.signal) : Promise.resolve([]),
      parceirosApi.listar({ tipo: "banco", ativo: true }, controller.signal),
    ]).then(([c, v, f, b]) => {
      if (!controller.signal.aborted) setResultado({ geracao, clientes: c, veiculos: v.itens, vendedores: f, bancos: b, erro: "" })
    }).catch((e: unknown) => {
      if (!controller.signal.aborted) setResultado({ geracao, clientes: [], veiculos: [], vendedores: [], bancos: [], erro: mensagemErro(e) })
    })
    return () => controller.abort()
  }, [aberto, incluirVendedores, geracao])
  const adicionarCliente = (cliente: ClienteDTO) => {
    setClientesLocais((lista) => [...lista.filter((c) => c.id !== cliente.id), cliente])
  }
  const atual = resultado?.geracao === geracao && consulta.aberto === aberto && consulta.incluirVendedores === incluirVendedores
  return {
    clientes: atual ? mesclarClientes(resultado.clientes) : clientesLocais,
    veiculos: atual ? resultado.veiculos : [], vendedores: atual ? resultado.vendedores : [], bancos: atual ? resultado.bancos : [], adicionarCliente,
    carregando: aberto && !atual,
    erro: atual ? resultado.erro : "",
    recarregar: () => setConsulta((c) => ({ ...c, geracao: c.geracao + 1 })),
  }
}

/** Debounce e descarte de respostas antigas; só apresenta resultado dos valores atuais. */
export function useSimulacao(aberto: boolean, entrada: SimulacaoEntrada, preenchido: boolean) {
  const chave = JSON.stringify(entrada)
  const { valor_veiculo, parcelas, taxa_mensal, entrada: valorEntrada } = entrada
  const [tentativa, setTentativa] = useState(0)
  const [resultado, setResultado] = useState<{ chave: string; dados: SimulacaoDTO } | null>(null)
  const [falha, setFalha] = useState<{ chave: string; mensagem: string; campos: Record<string, string> } | null>(null)
  useEffect(() => {
    if (!aberto || !preenchido) return
    let vigente = true
    const timer = window.setTimeout(() => {
      financeiroApi.financiamentos.simular({ valor_veiculo, entrada: valorEntrada, parcelas, taxa_mensal }).then((dados) => {
        if (vigente) { setResultado({ chave, dados }); setFalha(null) }
      }).catch((e: unknown) => {
        if (vigente) { setResultado(null); setFalha({ chave, mensagem: mensagemErro(e), campos: e instanceof ApiError ? e.campos : {} }) }
      })
    }, 350)
    return () => { vigente = false; window.clearTimeout(timer) }
  }, [aberto, chave, preenchido, valor_veiculo, valorEntrada, parcelas, taxa_mensal, tentativa])
  const sim = aberto && preenchido && resultado?.chave === chave ? resultado.dados : null
  const erro = aberto && preenchido && falha?.chave === chave ? falha : null
  const recarregar = () => { setResultado(null); setFalha(null); setTentativa((v) => v + 1) }
  return { sim, erro, recarregar, carregando: aberto && preenchido && !sim && !erro }
}
