import { useEffect, useState } from "react"
import { useVendas } from "./vendas-context"

/** A chave identifica filtro, abertura ou recurso. Mudá-la oculta dados anteriores imediatamente. */
export function useLeituraVendas<T>(
  chave: string,
  carregar: (signal: AbortSignal) => Promise<T>,
  habilitada = true,
) {
  const { revisao } = useVendas()
  const [tentativa, setTentativa] = useState(0)
  const identidade = `${chave}:${revisao}:${tentativa}`
  const [estado, setEstado] = useState<{ identidade: string; dados?: T; erro?: string; carregando: boolean }>(
    { identidade: "", carregando: true },
  )
  useEffect(() => {
    if (!habilitada) {
      // Reset da leitura externa: evita reutilizar opções antigas ao reabrir este modo.
      // eslint-disable-next-line react/set-state-in-effect
      setEstado({ identidade: "", carregando: false })
      return
    }
    const controller = new AbortController()
    // A identidade já oculta o resultado anterior; o reset também cobre troca de loader.
    // eslint-disable-next-line react/set-state-in-effect
    setEstado({ identidade, carregando: true })
    carregar(controller.signal).then((dados) => {
      if (!controller.signal.aborted) setEstado({ identidade, dados, carregando: false })
    }).catch((erro: unknown) => {
      if (!controller.signal.aborted) setEstado({ identidade, erro: erro instanceof Error ? erro.message : "Não foi possível carregar os dados.", carregando: false })
    })
    return () => controller.abort()
  }, [identidade, carregar, habilitada])
  const atual = habilitada && estado.identidade === identidade
  return {
    dados: atual ? estado.dados : undefined,
    erro: atual ? estado.erro : undefined,
    carregando: habilitada && (!atual || estado.carregando),
    recarregar: () => setTentativa((valor) => valor + 1),
  }
}
