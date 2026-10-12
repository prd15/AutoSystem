import { createContext, useCallback, useContext, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from "react"
import { ApiError, authApi, EVENTO_PERMISSAO_NEGADA, type ContaEntrada, type PerfilUsuarioSessao, type UsuarioSessaoDTO } from "@/api"
import { geracaoDaSessao, iniciarTransicaoDeSessao, pertenceASessaoAtual } from "@/api/sessao"

export type PerfilUsuario = PerfilUsuarioSessao
export type Usuario = Omit<UsuarioSessaoDTO, "funcionario_id"> & { funcionarioId: number | null }
type Resultado = { sucesso: boolean; mensagem?: string; campos?: Record<string, string> }
type Transicao = "restaurando" | "livre" | "login" | "logout" | "incerta"
type AuthContexto = {
  usuario: Usuario | null
  autenticado: boolean
  avisoLogout: string | null
  transicaoPendente: boolean
  logoutIncerto: boolean
  confirmarSaida: () => Promise<void>
  entrar: (email: string, senha: string) => Promise<Resultado>
  sair: () => Promise<void>
  atualizarConta: (dados: ContaEntrada) => Promise<Resultado>
  alterarSenha: (senhaAtual: string, novaSenha: string) => Promise<Resultado>
}
const AuthContext = createContext<AuthContexto | null>(null)

function usuarioDaSessao({ funcionario_id, ...dados }: UsuarioSessaoDTO): Usuario {
  return { ...dados, funcionarioId: funcionario_id }
}

function limparStorageLegado() {
  // Descartar o protótipo, nunca importar suas credenciais ou configurações para a API.
  for (const chave of ["autosystem.usuarios", "autosystem.configuracoes", "autosystem.sessao"]) {
    for (const nome of ["localStorage", "sessionStorage"] as const) {
      try { window[nome].removeItem(chave) } catch { /* Storage pode estar bloqueado. */ }
    }
  }
}

const operacaoEncerrada = (): Resultado => ({ sucesso: false, mensagem: "Esta operação pertence a uma sessão encerrada." })
function falha(erro: unknown): Resultado {
  return { sucesso: false, mensagem: erro instanceof Error ? erro.message : "Não foi possível concluir a operação.", campos: erro instanceof ApiError ? erro.campos : undefined }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState<Usuario | null>(null)
  const [restaurandoSessao, setRestaurandoSessao] = useState(true)
  const [falhaConexao, setFalhaConexao] = useState(false)
  const [tentativaSessao, setTentativaSessao] = useState(0)
  const [avisoLogout, setAvisoLogout] = useState<string | null>(null)
  const ativo = useRef(false)
  const versaoConta = useRef(0)
  const [transicao, setTransicao] = useState<Transicao>("restaurando")
  // A ref bloqueia inclusive dois submits na mesma tarefa, antes do render.
  const transicaoAtual = useRef<Transicao>("restaurando")
  const mudarTransicao = useCallback((valor: Transicao) => {
    transicaoAtual.current = valor
    if (ativo.current) setTransicao(valor)
  }, [])

  useEffect(() => {
    ativo.current = true
    limparStorageLegado()
    return () => { ativo.current = false }
  }, [])

  useEffect(() => {
    let vigente = true
    const origem = iniciarTransicaoDeSessao()
    transicaoAtual.current = "restaurando"
    authApi.eu().then(dados => {
      if (vigente && pertenceASessaoAtual(origem)) setUsuario(dados.ativo ? usuarioDaSessao(dados) : null)
    }).catch((erro: unknown) => {
      if (!vigente || !pertenceASessaoAtual(origem)) return
      if (erro instanceof ApiError && erro.status === 401) setUsuario(null)
      else setFalhaConexao(true)
    }).finally(() => {
      if (vigente && pertenceASessaoAtual(origem)) {
        mudarTransicao("livre")
        setRestaurandoSessao(false)
      }
    })
    return () => { vigente = false }
  }, [tentativaSessao, mudarTransicao])

  useLayoutEffect(() => {
    // Só normaliza depois de /eu: refresh com sessão válida preserva a rota.
    if (restaurandoSessao || falhaConexao || usuario || transicao === "login") return
    const mostrarLogin = () => {
      if (window.location.hash === "#/login") return
      // Substituir evita criar uma entrada extra de histórico a cada saída.
      if (window.history?.replaceState) window.history.replaceState(window.history.state, "", "#/login")
      else window.location.hash = "#/login"
    }
    mostrarLogin()
    window.addEventListener("hashchange", mostrarLogin)
    window.addEventListener("popstate", mostrarLogin)
    return () => {
      window.removeEventListener("hashchange", mostrarLogin)
      window.removeEventListener("popstate", mostrarLogin)
    }
  }, [restaurandoSessao, falhaConexao, usuario, transicao])

  const entrar = async (email: string, senha: string): Promise<Resultado> => {
    if (transicaoAtual.current !== "livre") return { sucesso: false, mensagem: transicaoAtual.current === "incerta"
      ? "Verifique a saída no servidor antes de entrar novamente."
      : "Aguarde a transição de autenticação em andamento." }
    mudarTransicao("login")
    const origem = iniciarTransicaoDeSessao()
    setUsuario(null)
    setAvisoLogout(null)
    let resultadoIncerto = false
    try {
      const dados = await authApi.login(email, senha)
      if (!ativo.current || !pertenceASessaoAtual(origem)) return operacaoEncerrada()
      if (dados.ativo) window.location.hash = "/visao-geral"
      setUsuario(dados.ativo ? usuarioDaSessao(dados) : null)
      return { sucesso: dados.ativo }
    } catch (erro) {
      if (ativo.current && pertenceASessaoAtual(origem) && (!(erro instanceof ApiError) || erro.status === 0)) {
        resultadoIncerto = true
        mudarTransicao("incerta")
        setAvisoLogout("Não foi possível confirmar o resultado do login no servidor. Verifique a saída antes de entrar novamente.")
      }
      return falha(erro)
    } finally {
      if (pertenceASessaoAtual(origem) && !resultadoIncerto) mudarTransicao("livre")
    }
  }

  const sair = useCallback(async () => {
    // Um 401 de /login não deve iniciar logout concorrente com o próprio login.
    if (transicaoAtual.current !== "livre") return
    mudarTransicao("logout")
    const origem = iniciarTransicaoDeSessao()
    // A UI encerra imediatamente, mesmo quando o servidor não responde.
    setUsuario(null)
    setAvisoLogout("Saída local concluída. Aguardando confirmação do servidor.")
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), 10000)
    try {
      await authApi.logout(controller.signal)
      if (ativo.current && pertenceASessaoAtual(origem)) {
        setAvisoLogout(null)
        mudarTransicao("livre")
      }
    } catch {
      if (ativo.current && pertenceASessaoAtual(origem)) {
        mudarTransicao("incerta")
        setAvisoLogout("Saída local concluída, mas não foi possível confirmar o encerramento no servidor. Verifique a saída antes de entrar novamente. Ao recarregar, a sessão pode ser restaurada.")
      }
    } finally { clearTimeout(timer) }
  }, [mudarTransicao])

  const confirmarSaida = useCallback(async () => {
    if (transicaoAtual.current !== "incerta") return
    mudarTransicao("logout")
    const origem = iniciarTransicaoDeSessao()
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), 10000)
    try {
      // Um logout confirmado invalida a sessão antiga. O próximo login cria
      // outra sessão: um logout anterior tardio carrega o cookie antigo.
      // Abort sozinho NÃO confirma que o controller deixou de executar.
      await authApi.logout(controller.signal)
      try {
        await authApi.eu(controller.signal)
        throw new Error("A sessão ainda está ativa no servidor. Verifique a saída novamente.")
      } catch (erro) {
        if (!(erro instanceof ApiError && erro.status === 401)) throw erro
      }
      if (ativo.current && pertenceASessaoAtual(origem)) {
        setAvisoLogout(null)
        mudarTransicao("livre")
      }
    } catch {
      if (ativo.current && pertenceASessaoAtual(origem)) {
        mudarTransicao("incerta")
        setAvisoLogout("Não foi possível confirmar o encerramento no servidor. Tente verificar a saída novamente quando a conexão voltar.")
      }
    } finally { clearTimeout(timer) }
  }, [mudarTransicao])

  useEffect(() => {
    if (!usuario?.id || restaurandoSessao || transicao !== "livre" || typeof document === "undefined") return
    let vigente = true, emAndamento = false, ultimaConsulta = 0
    let agendada: number | undefined
    let cancelarConsulta: (() => void) | undefined

    const revalidar = async () => {
      if (!vigente || emAndamento || document.visibilityState !== "visible") return
      // Agrupa foco, visibilidade e 403; uma consulta por vez, no máximo a cada 5 s.
      const espera = 5000 - (Date.now() - ultimaConsulta)
      if (espera > 0) {
        agendada ??= window.setTimeout(() => { agendada = undefined; void revalidar() }, espera)
        return
      }
      emAndamento = true
      ultimaConsulta = Date.now()
      const origem = geracaoDaSessao(), versao = versaoConta.current
      const controller = new AbortController()
      let cancelarEspera: () => void = () => {}
      // Além de cancelar o fetch, encerra a espera mesmo se a operação não reagir ao abort.
      const cancelada = new Promise<never>((_, reject) => {
        cancelarEspera = () => reject(new DOMException("Revalidação cancelada", "AbortError"))
        controller.signal.addEventListener("abort", cancelarEspera, { once: true })
      })
      const timeout = window.setTimeout(() => controller.abort(), 10000)
      cancelarConsulta = () => { window.clearTimeout(timeout); controller.abort() }
      try {
        const dados = await Promise.race([authApi.eu(controller.signal), cancelada])
        if (!vigente || controller.signal.aborted || !pertenceASessaoAtual(origem) || versao !== versaoConta.current) return
        const atual = dados.ativo ? usuarioDaSessao(dados) : null
        setUsuario(anterior => JSON.stringify(anterior) === JSON.stringify(atual) ? anterior : atual)
      } catch (erro) {
        // Indisponibilidade não encerra uma sessão válida; 401 usa o fluxo de saída existente.
        if (vigente && !controller.signal.aborted && pertenceASessaoAtual(origem) && erro instanceof ApiError && erro.status === 401) void sair()
      } finally {
        window.clearTimeout(timeout)
        controller.signal.removeEventListener("abort", cancelarEspera)
        cancelarConsulta = undefined
        emAndamento = false
      }
    }
    const solicitar = () => { void revalidar() }
    window.addEventListener(EVENTO_PERMISSAO_NEGADA, solicitar)
    window.addEventListener("focus", solicitar)
    document.addEventListener("visibilitychange", solicitar)
    // Detecta mudanças externas mesmo sem navegação; abas ocultas não consultam.
    const intervalo = window.setInterval(solicitar, 60000)
    return () => {
      vigente = false
      cancelarConsulta?.()
      window.clearInterval(intervalo)
      if (agendada !== undefined) window.clearTimeout(agendada)
      window.removeEventListener(EVENTO_PERMISSAO_NEGADA, solicitar)
      window.removeEventListener("focus", solicitar)
      document.removeEventListener("visibilitychange", solicitar)
    }
  }, [usuario?.id, restaurandoSessao, transicao, sair])

  const atualizarConta = async (dados: ContaEntrada): Promise<Resultado> => {
    if (!usuario) return operacaoEncerrada()
    const origem = geracaoDaSessao(), versao = ++versaoConta.current
    try {
      const resposta = await authApi.atualizarConta(dados)
      if (!ativo.current || !pertenceASessaoAtual(origem) || versao !== versaoConta.current) return operacaoEncerrada()
      setUsuario(resposta.ativo ? usuarioDaSessao(resposta) : null)
      return { sucesso: true }
    } catch (erro) { return falha(erro) }
  }

  const alterarSenha = async (senhaAtual: string, novaSenha: string): Promise<Resultado> => {
    if (!usuario) return operacaoEncerrada()
    const origem = geracaoDaSessao()
    try {
      await authApi.alterarSenha({ senha_atual: senhaAtual, nova_senha: novaSenha })
      return ativo.current && pertenceASessaoAtual(origem) ? { sucesso: true } : operacaoEncerrada()
    } catch (erro) { return falha(erro) }
  }

  if (restaurandoSessao) return null
  if (falhaConexao) return <main className="flex min-h-screen items-center justify-center p-4 text-center"><div>
    <h1 className="text-lg font-semibold">Não foi possível falar com o servidor</h1>
    <button type="button" className="mt-4 rounded-md border px-4 py-2 text-sm font-medium" onClick={() => {
      setRestaurandoSessao(true); setFalhaConexao(false); setTentativaSessao(atual => atual + 1)
    }}>Tentar de novo</button>
  </div></main>
  return <AuthContext.Provider value={{ usuario, autenticado: usuario !== null, avisoLogout, transicaoPendente: transicao === "login" || transicao === "logout", logoutIncerto: transicao === "incerta", confirmarSaida, entrar, sair, atualizarConta, alterarSenha }}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const contexto = useContext(AuthContext)
  if (!contexto) throw new Error("useAuth precisa estar dentro de AuthProvider")
  return contexto
}
