import { api } from "./client"
import type {
  AcessoDTO,
  AcessoEntrada,
  AcessoAtualizacaoEntrada,
  SenhaAcessoEntrada,
  FuncionarioAtualizacaoEntrada,
  FuncionarioDTO,
  FuncionarioEntrada,
  VendedorAtivoDTO,
} from "./tipos"

export const funcionariosApi = {
  /** GET /api/funcionarios — listagem completa, ordenada por nome. */
  listar: (signal?: AbortSignal) =>
    api.get<FuncionarioDTO[]>("/funcionarios", undefined, signal),

  /** GET /api/funcionarios/vendedores-ativos — seleção enxuta para vendas. */
  listarVendedoresAtivos: (signal?: AbortSignal) =>
    api.get<VendedorAtivoDTO[]>(
      "/funcionarios/vendedores-ativos",
      undefined,
      signal
    ),

  /** POST /api/funcionarios — cria o cadastro, ainda sem conta de acesso. */
  criar: (dados: FuncionarioEntrada) =>
    api.post<FuncionarioDTO>("/funcionarios", dados),

  /** PUT /api/funcionarios/{id} — substitui todos os campos editáveis. */
  atualizar: (id: number, dados: FuncionarioAtualizacaoEntrada) =>
    api.put<FuncionarioDTO>(`/funcionarios/${id}`, dados),

  /** POST /api/funcionarios/{id}/acesso — cria a única conta vinculada. */
  criarAcesso: (id: number, dados: AcessoEntrada) =>
    api.post<AcessoDTO>(`/funcionarios/${id}/acesso`, dados),

  atualizarAcesso: (id: number, dados: AcessoAtualizacaoEntrada) =>
    api.put<AcessoDTO>(`/funcionarios/${id}/acesso`, dados),

  redefinirSenha: (id: number, dados: SenhaAcessoEntrada) =>
    api.put<void>(`/funcionarios/${id}/acesso/senha`, dados),
}
