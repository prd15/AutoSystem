import { api } from "./client"
import type { ContaEntrada, SenhaEntrada, UsuarioSessaoDTO } from "./tipos"

export const authApi = {
  /** POST /api/auth/login — cria a sessão e devolve o usuário autenticado. */
  login: (email: string, senha: string) =>
    api.post<UsuarioSessaoDTO>("/auth/login", { email, senha }),

  /** GET /api/auth/eu — devolve o usuário da sessão atual. */
  eu: (signal?: AbortSignal) => api.get<UsuarioSessaoDTO>("/auth/eu", undefined, signal),

  /** POST /api/auth/logout — invalida a sessão atual. */
  logout: (signal?: AbortSignal): Promise<void> => api.post<void>("/auth/logout", undefined, signal),

  atualizarConta: (dados: ContaEntrada) => api.put<UsuarioSessaoDTO>("/auth/conta", dados),
  alterarSenha: (dados: SenhaEntrada): Promise<void> => api.put<void>("/auth/senha", dados),
}
