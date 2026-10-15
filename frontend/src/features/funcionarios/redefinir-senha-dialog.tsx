import { useState } from "react"
import { funcionariosApi, type FuncionarioDTO } from "@/api"
import { useAuth } from "@/auth-context"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { podeGerenciarAcesso, useOperacaoAcesso } from "./use-operacao-acesso"

export function RedefinirSenhaDialog({ funcionario, onFechar, onSalvo, onAtualizar }: {
  funcionario: FuncionarioDTO; onFechar: () => void; onSalvo: () => void; onAtualizar: () => void
}) {
  const { usuario } = useAuth()
  const [senha, setSenha] = useState("")
  const [confirmacao, setConfirmacao] = useState("")
  const [confirmando, setConfirmando] = useState(false)
  const operacao = useOperacaoAcesso({ nova_senha: senha, confirmacao }, onAtualizar)
  const propria = usuario?.funcionarioId === funcionario.id
  const permitido = !propria && podeGerenciarAcesso(usuario?.perfil, funcionario)
  // Fechar durante o envio desmontaria o diálogo antes de onSalvo, deixando a tela desatualizada.
  const fechar = () => { if (operacao.salvando) return; setSenha(""); setConfirmacao(""); onFechar() }
  async function salvar(event: React.FormEvent) {
    event.preventDefault()
    if (!permitido || operacao.salvando) return
    const encontrados: Record<string, string> = {}
    if (senha.length < 6 || senha.length > 72) encontrados.nova_senha = "A nova senha deve ter entre 6 e 72 caracteres."
    if (senha !== confirmacao) encontrados.confirmacao = "A confirmação da senha não confere."
    operacao.setErros(anteriores => ({ ...anteriores, ...encontrados }))
    if (Object.keys(encontrados).length) return
    if (!confirmando) { setConfirmando(true); return }
    await operacao.executar(() => funcionariosApi.redefinirSenha(funcionario.id, { nova_senha: senha }), () => { setSenha(""); setConfirmacao(""); onSalvo() })
  }
  return <Dialog open onOpenChange={aberto => { if (!aberto) fechar() }}>
    <DialogContent className="max-h-[90dvh] overflow-y-auto" onCloseAutoFocus={event => {
      const botao = document.getElementById(`redefinir-senha-${funcionario.id}`)
      if (botao) { event.preventDefault(); botao.focus() }
    }}>
      <DialogHeader><DialogTitle>Redefinir senha</DialogTitle><DialogDescription>Defina uma nova senha para {funcionario.nome}. As sessões com a senha anterior perderão acesso na próxima requisição.</DialogDescription></DialogHeader>
      <form onSubmit={salvar} noValidate className="space-y-4" aria-busy={operacao.salvando}>
        {!permitido && <p role="alert">{propria ? "Para alterar a própria senha, use Configurações, na seção da sua conta." : "Você não tem permissão para redefinir a senha desta conta."}</p>}
        <fieldset disabled={!permitido || operacao.salvando} className="space-y-4">
          <div className="space-y-2"><Label htmlFor="nova-senha-acesso">Nova senha</Label><Input id="nova-senha-acesso" autoFocus type="password" autoComplete="new-password" maxLength={72} aria-describedby="erro-nova-senha-acesso dica-nova-senha-acesso" aria-invalid={!!operacao.erros.nova_senha} value={senha} onChange={event => { setSenha(event.target.value); setConfirmando(false) }} /><p id="dica-nova-senha-acesso" className="text-muted-foreground text-sm">Entre 6 e 72 caracteres.</p><p id="erro-nova-senha-acesso" className="text-destructive text-sm">{operacao.erros.nova_senha}</p></div>
          <div className="space-y-2"><Label htmlFor="confirmar-senha-acesso">Confirmar nova senha</Label><Input id="confirmar-senha-acesso" type="password" autoComplete="new-password" maxLength={72} aria-describedby="erro-confirmar-senha-acesso" aria-invalid={!!operacao.erros.confirmacao} value={confirmacao} onChange={event => { setConfirmacao(event.target.value); setConfirmando(false) }} /><p id="erro-confirmar-senha-acesso" className="text-destructive text-sm">{operacao.erros.confirmacao}</p></div>
        </fieldset>
        {confirmando && <p role="alert">Confirmar redefinição de senha? A senha anterior deixará de funcionar. Esta ação não ativa uma conta inativa.</p>}
        {operacao.mensagem && <p role="alert" className="text-destructive text-sm">{operacao.mensagem}</p>}
        <DialogFooter><Button type="button" variant="outline" disabled={operacao.salvando} onClick={fechar}>Cancelar</Button>{confirmando && <Button type="button" variant="outline" disabled={operacao.salvando} onClick={() => setConfirmando(false)}>Voltar</Button>}<Button type="submit" disabled={!permitido || operacao.salvando}>{operacao.salvando ? "Redefinindo..." : confirmando ? "Confirmar redefinição" : "Redefinir senha"}</Button></DialogFooter>
      </form>
    </DialogContent>
  </Dialog>
}
