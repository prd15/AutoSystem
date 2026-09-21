import { api } from "./client"
import type { UsuarioSessaoDTO } from "./tipos"

export const authApi = {
  /** POST /api/auth/login — cria a sessão e devolve o usuário autenticado. */
  login: (email: string, senha: string) =>
    api.post<UsuarioSessaoDTO>("/auth/login", { email, senha }),

  /** GET /api/auth/eu — devolve o usuário da sessão atual. */
  eu: () => api.get<UsuarioSessaoDTO>("/auth/eu"),

  /** POST /api/auth/logout — invalida a sessão atual. */
  logout: (): Promise<void> => api.post<void>("/auth/logout"),
}
