import { useState } from "react"
import { funcionariosApi, type AcessoDTO, type FuncionarioDTO, type PerfilAcesso } from "@/api"
import { useAuth } from "@/auth-context"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { podeGerenciarAcesso, useOperacaoAcesso } from "./use-operacao-acesso"

export function GerenciarAcessoDialog({ funcionario, onFechar, onSalvo, onAtualizar }: {
  funcionario: FuncionarioDTO; onFechar: () => void; onSalvo: (acesso: AcessoDTO) => void; onAtualizar: () => void
}) {
  const { usuario } = useAuth()
  const [email, setEmail] = useState(funcionario.acesso?.email ?? "")
  const [perfil, setPerfil] = useState<PerfilAcesso>(funcionario.acesso?.perfil ?? "vendedor")
  const [ativo, setAtivo] = useState(funcionario.acesso?.ativo ?? false)
  const [confirmando, setConfirmando] = useState(false)
  const operacao = useOperacaoAcesso({ email, perfil, ativo }, onAtualizar)
  const propria = usuario?.funcionarioId === funcionario.id
  const permitido = podeGerenciarAcesso(usuario?.perfil, funcionario)
  const sensivel = perfil !== funcionario.acesso?.perfil || ativo !== funcionario.acesso?.ativo
  const campo = (nome: string) => ({ id: `acesso-${nome}`, "aria-invalid": !!operacao.erros[nome], "aria-describedby": operacao.erros[nome] ? `acesso-erro-${nome}` : undefined })
  const erro = (nome: string) => operacao.erros[nome] && <p role="alert" id={`acesso-erro-${nome}`} className="text-destructive text-sm">{operacao.erros[nome]}</p>

  // Fechar durante o envio desmontaria o diálogo antes de onSalvo, deixando a tela com o acesso antigo.
  const fechar = () => { if (!operacao.salvando) onFechar() }

  async function salvar(event: React.FormEvent) {
    event.preventDefault()
    if (operacao.salvando || !permitido) return
    const encontrados: Record<string, string> = {}
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) encontrados.email = "Informe um e-mail de acesso válido."
    if (email.trim().length > 150) encontrados.email = "O e-mail deve ter no máximo 150 caracteres."
    if (ativo && funcionario.status === "inativo") encontrados.ativo = "Reative o funcionário antes de ativar o acesso."
    if (propria && (perfil !== funcionario.acesso?.perfil || ativo !== funcionario.acesso?.ativo)) return
    if (usuario?.perfil !== "admin" && perfil === "admin") return
    operacao.setErros(anteriores => ({ ...anteriores, ...encontrados }))
    if (Object.keys(encontrados).length) return
    if (sensivel && !confirmando) { setConfirmando(true); return }
    await operacao.executar(() => funcionariosApi.atualizarAcesso(funcionario.id, { email: email.trim(), perfil, ativo }), onSalvo)
  }

  return <Dialog open onOpenChange={aberto => { if (!aberto) fechar() }}>
    <DialogContent className="max-h-[90dvh] overflow-y-auto" onCloseAutoFocus={event => {
      const botao = document.getElementById(`gerenciar-acesso-${funcionario.id}`)
      if (botao) { event.preventDefault(); botao.focus() }
    }}>
      <DialogHeader><DialogTitle>Gerenciar acesso</DialogTitle><DialogDescription>Conta de login de {funcionario.nome}. O cadastro do funcionário é independente das credenciais.</DialogDescription></DialogHeader>
      <form onSubmit={salvar} noValidate className="space-y-4" aria-busy={operacao.salvando}>
        {!permitido && <p role="alert">Você não tem permissão para gerenciar esta conta.</p>}
        <fieldset disabled={operacao.salvando || !permitido} className="space-y-4">
          <div className="space-y-2"><Label htmlFor="acesso-email">E-mail de acesso</Label><Input {...campo("email")} autoFocus type="email" autoComplete="off" maxLength={150} value={email} onChange={event => { setEmail(event.target.value); setConfirmando(false) }} />{erro("email")}</div>
          <div className="space-y-2"><Label htmlFor="acesso-perfil">Perfil de acesso</Label><select {...campo("perfil")} className="border-input bg-background h-9 w-full rounded-md border px-3 text-sm focus-visible:outline-2 focus-visible:outline-ring" disabled={propria} value={perfil} onChange={event => { setPerfil(event.target.value as PerfilAcesso); setConfirmando(false) }}>
            <option value="vendedor">Vendedor</option><option value="gerente">Gerente</option>{usuario?.perfil === "admin" && <option value="admin">Administrador</option>}
          </select>{erro("perfil")}</div>
          <div className="space-y-2"><Label htmlFor="acesso-ativo">Situação do acesso</Label><select {...campo("ativo")} className="border-input bg-background h-9 w-full rounded-md border px-3 text-sm focus-visible:outline-2 focus-visible:outline-ring" disabled={propria} value={String(ativo)} onChange={event => { setAtivo(event.target.value === "true"); setConfirmando(false) }}>
            <option value="false">Acesso inativo</option><option value="true" disabled={funcionario.status === "inativo"}>Acesso ativo</option>
          </select>{erro("ativo")}</div>
        </fieldset>
        {propria && <p className="text-muted-foreground text-sm">Na própria conta, somente o e-mail pode ser alterado aqui.</p>}
        {funcionario.status === "inativo" && <p className="text-muted-foreground text-sm">Funcionário inativo. Reativar o cadastro não reativa automaticamente o acesso.</p>}
        {confirmando && <p role="alert" className="text-sm">Confirme a alteração para o perfil {perfil === "admin" ? "Administrador" : perfil === "gerente" ? "Gerente" : "Vendedor"} e acesso {ativo ? "ativo" : "inativo"}. Desativar bloqueia novos logins e a sessão existente perde acesso na próxima requisição. A mudança de perfil altera as permissões vigentes.</p>}
        {operacao.mensagem && <p role="alert" className="text-destructive text-sm">{operacao.mensagem}</p>}
        <DialogFooter><Button type="button" variant="outline" disabled={operacao.salvando} onClick={fechar}>Cancelar</Button>{confirmando && <Button type="button" variant="outline" disabled={operacao.salvando} onClick={() => setConfirmando(false)}>Voltar</Button>}<Button type="submit" disabled={operacao.salvando || !permitido}>{operacao.salvando ? "Salvando..." : confirmando ? "Confirmar alterações" : "Salvar acesso"}</Button></DialogFooter>
      </form>
    </DialogContent>
  </Dialog>
}
