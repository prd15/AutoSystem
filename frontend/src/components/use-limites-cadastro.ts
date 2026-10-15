import { useEffect, useState } from "react"
import { configuracoesApi, type ConfiguracoesDTO } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"

/** Consulta cancelável, renovada a cada abertura; sem defaults locais de negócio. */
export function useLimitesCadastro(aberto: boolean) {
  const [consulta, setConsulta] = useState({ aberto, geracao: 0 })
  if (consulta.aberto !== aberto) setConsulta({ aberto, geracao: consulta.geracao + 1 })
  const { geracao } = consulta
  const [tentativa, setTentativa] = useState(0)
  const [resultado, setResultado] = useState<{ geracao: number; tentativa: number; sessao: number; dados: ConfiguracoesDTO | null; erro: string | null } | null>(null)
  useEffect(() => {
    if (!aberto) return
    const controller = new AbortController()
    const sessao = geracaoDaSessao()
    const vigente = () => !controller.signal.aborted && pertenceASessaoAtual(sessao)
    void configuracoesApi.obter(controller.signal).then(valor => {
      if (vigente()) setResultado({ geracao, tentativa, sessao, dados: valor, erro: null })
    }).catch(e => {
      if (vigente()) setResultado({ geracao, tentativa, sessao, dados: null, erro: e instanceof Error ? e.message : "Não foi possível consultar os limites administrativos." })
    })
    return () => controller.abort()
  }, [aberto, tentativa, geracao])
  const atual = aberto && resultado?.geracao === geracao && resultado.tentativa === tentativa && pertenceASessaoAtual(resultado.sessao)
  return { dados: atual ? resultado.dados : null, erro: atual ? resultado.erro : null, recarregar: () => setTentativa(valor => valor + 1) }
}
