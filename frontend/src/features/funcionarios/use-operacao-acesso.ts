import { useEffect, useRef, useState } from "react"
import { ApiError, type FuncionarioDTO, type PerfilAcesso } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useErrosFormulario } from "@/components/use-erros-formulario"

export function podeGerenciarAcesso(perfil: PerfilAcesso | undefined, funcionario: FuncionarioDTO) {
  return !!funcionario.acesso && (perfil === "admin" || (perfil === "gerente" && funcionario.acesso.perfil !== "admin"))
}

export function useOperacaoAcesso(valores: Record<string, unknown>, onAtualizar: () => void) {
  const [erros, setErros] = useErrosFormulario(valores)
  const [mensagem, setMensagem] = useState("")
  const [salvando, setSalvando] = useState(false)
  const ativo = useRef(false), pendente = useRef(false)
  useEffect(() => { ativo.current = true; return () => { ativo.current = false } }, [])

  async function executar<T>(pedido: () => Promise<T>, sucesso: (dados: T) => void) {
    if (!ativo.current || pendente.current) return
    pendente.current = true
    setSalvando(true); setMensagem("")
    const origem = geracaoDaSessao()
    const vigente = () => ativo.current && pertenceASessaoAtual(origem)
    try {
      const dados = await pedido()
      if (vigente()) sucesso(dados)
    } catch (erro) {
      if (!vigente()) return
      // Erros de campo não são duplicados no alerta geral: editar o campo remove sua mensagem.
      setMensagem(erro instanceof ApiError && Object.keys(erro.campos).length ? "" : erro instanceof Error ? erro.message : "Não foi possível concluir a operação.")
      if (erro instanceof ApiError) {
        setErros(anteriores => ({ ...anteriores, ...erro.campos }))
        if (erro.status === 403 || erro.status === 404) onAtualizar()
      }
    } finally {
      pendente.current = false
      if (ativo.current) setSalvando(false)
    }
  }
  return { erros, setErros, mensagem, salvando, executar }
}
