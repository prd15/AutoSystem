import { useCallback, useEffect, useRef, useState } from "react"
import { Building2, Landmark, Pencil, Plus, Power } from "lucide-react"
import { toast } from "sonner"

import { ApiError, consorciosApi, parceirosApi, type GrupoConsorcioDTO, type ParceiroDTO, type ParceiroEntrada, type TipoParceiro } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { EmptyState } from "@/components/empty-state"
import { Field } from "@/components/field"
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { Card } from "@/components/ui/card"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select"
import { Skeleton } from "@/components/ui/skeleton"
import { Switch } from "@/components/ui/switch"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { mascaraCNPJ } from "@/lib/format"
import { erroCnpjParceiro } from "@/lib/validacoes-cadastro"

const SECOES: { tipo: TipoParceiro; titulo: string; vazio: string }[] = [
  { tipo: "banco", titulo: "Bancos", vazio: "Nenhum banco parceiro cadastrado." },
  { tipo: "administradora", titulo: "Administradoras de consórcio", vazio: "Nenhuma administradora parceira cadastrada." },
]

const mensagem = (erro: unknown, padrao: string) => (erro instanceof Error ? erro.message : padrao)
const entradaDe = (parceiro: ParceiroDTO, ativo = parceiro.ativo): ParceiroEntrada => ({ nome: parceiro.nome, tipo: parceiro.tipo, cnpj: parceiro.cnpj, ativo })

export function InstituicoesParceiras({ podeEditar }: { podeEditar: boolean }) {
  const [parceiros, setParceiros] = useState<ParceiroDTO[]>([])
  const [grupos, setGrupos] = useState<GrupoConsorcioDTO[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState("")
  const [versao, setVersao] = useState(0)
  const [editando, setEditando] = useState<ParceiroDTO | "novo" | null>(null)
  const [inativando, setInativando] = useState<ParceiroDTO | null>(null)
  const [ocupado, setOcupado] = useState(false)
  const recarregar = useCallback(() => setVersao((v) => v + 1), [])

  useEffect(() => {
    const controller = new AbortController()
    const origem = geracaoDaSessao()
    // A vinculação de grupos é só do admin: os demais perfis não consultam os grupos aqui.
    Promise.all([
      parceirosApi.listar({}, controller.signal),
      podeEditar ? consorciosApi.grupos(controller.signal) : Promise.resolve([]),
    ]).then(([lista, listaGrupos]) => {
      if (controller.signal.aborted || !pertenceASessaoAtual(origem)) return
      setParceiros(lista)
      setGrupos(listaGrupos)
      setErro("")
      setCarregando(false)
    }).catch((e: unknown) => {
      if (controller.signal.aborted || !pertenceASessaoAtual(origem)) return
      setErro(mensagem(e, "Não foi possível carregar as instituições parceiras."))
      setCarregando(false)
    })
    return () => controller.abort()
  }, [versao, podeEditar])

  async function mudarSituacao(parceiro: ParceiroDTO, ativo: boolean) {
    if (ocupado) return
    const origem = geracaoDaSessao()
    setOcupado(true)
    try {
      await parceirosApi.atualizar(parceiro.id, entradaDe(parceiro, ativo))
      if (!pertenceASessaoAtual(origem)) return
      toast.success(ativo ? "Parceiro reativado" : "Parceiro inativado", { description: parceiro.nome })
      setInativando(null)
      recarregar()
    } catch (e) {
      if (pertenceASessaoAtual(origem)) toast.error("Não foi possível alterar o parceiro", { description: mensagem(e, "Tente novamente.") })
    } finally {
      setOcupado(false)
    }
  }

  async function vincular(grupo: GrupoConsorcioDTO, administradoraId: number) {
    if (ocupado || administradoraId === grupo.administradora_id) return
    const origem = geracaoDaSessao()
    setOcupado(true)
    try {
      const atualizado = await consorciosApi.vincularAdministradora(grupo.codigo, administradoraId)
      if (!pertenceASessaoAtual(origem)) return
      setGrupos((lista) => lista.map((item) => (item.codigo === atualizado.codigo ? atualizado : item)))
      toast.success("Administradora vinculada", { description: `${atualizado.codigo} · ${atualizado.administradora}` })
    } catch (e) {
      if (pertenceASessaoAtual(origem)) toast.error("Não foi possível vincular a administradora", { description: mensagem(e, "Tente novamente.") })
    } finally {
      setOcupado(false)
    }
  }

  const administradorasAtivas = parceiros.filter((p) => p.tipo === "administradora" && p.ativo)

  return (
    <div className="space-y-4">
      <Card className="gap-4 p-4">
        <div className="flex flex-wrap items-start gap-3">
          <div className="bg-muted flex size-9 shrink-0 items-center justify-center rounded-lg">
            <Landmark className="text-muted-foreground size-4" />
          </div>
          <div className="min-w-0 flex-1">
            <h3 className="text-[14px] font-semibold">Instituições parceiras</h3>
            <p className="text-muted-foreground mt-0.5 text-[12px]">
              Bancos e administradoras com quem a loja trabalha. {podeEditar ? "Parceiro inativo não entra em contratos e cotas novos." : "Somente administradores podem alterar."}
            </p>
          </div>
          {podeEditar && (
            <Button size="sm" onClick={() => setEditando("novo")}>
              <Plus className="size-4" />
              Novo parceiro
            </Button>
          )}
        </div>

        {carregando && (
          <div role="status" aria-label="Carregando instituições parceiras" className="space-y-2">
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
          </div>
        )}
        {!carregando && erro && (
          <div role="alert" className="space-y-2 text-sm">
            <p>{erro}</p>
            <Button variant="outline" size="sm" onClick={() => { setCarregando(true); setErro(""); recarregar() }}>Tentar novamente</Button>
          </div>
        )}
        {!carregando && !erro && SECOES.map(({ tipo, titulo, vazio }) => {
          const lista = parceiros.filter((p) => p.tipo === tipo)
          return (
            <section key={tipo} aria-label={titulo} className="space-y-1">
              <h4 className="text-muted-foreground text-[12px] font-medium">{titulo}</h4>
              {lista.length === 0 ? (
                <EmptyState icone={Building2} titulo={vazio} className="py-6" />
              ) : (
                <ul className="divide-y rounded-lg border">
                  {lista.map((parceiro) => (
                    <li key={parceiro.id} className="flex flex-wrap items-center gap-x-3 gap-y-1.5 px-3 py-2.5">
                      <div className="min-w-40 flex-1">
                        <p className="truncate text-[13px] font-medium">{parceiro.nome}</p>
                        <p className="text-muted-foreground tabular text-[12px]">{parceiro.cnpj ? mascaraCNPJ(parceiro.cnpj) : "CNPJ não informado"}</p>
                      </div>
                      <Badge variant={parceiro.ativo ? "secondary" : "outline"}>{parceiro.ativo ? "Ativo" : "Inativo"}</Badge>
                      {podeEditar && (
                        <div className="flex gap-1">
                          <Button variant="ghost" size="sm" aria-label={`Editar ${parceiro.nome}`} disabled={ocupado} onClick={() => setEditando(parceiro)}>
                            <Pencil className="size-3.5" />
                            Editar
                          </Button>
                          <Button
                            variant="ghost"
                            size="sm"
                            aria-label={`${parceiro.ativo ? "Inativar" : "Reativar"} ${parceiro.nome}`}
                            disabled={ocupado}
                            onClick={() => (parceiro.ativo ? setInativando(parceiro) : void mudarSituacao(parceiro, true))}
                          >
                            <Power className="size-3.5" />
                            {parceiro.ativo ? "Inativar" : "Reativar"}
                          </Button>
                        </div>
                      )}
                    </li>
                  ))}
                </ul>
              )}
            </section>
          )
        })}
      </Card>

      {podeEditar && !carregando && !erro && (
        <Card className="gap-4 p-4">
          <div>
            <h3 className="text-[14px] font-semibold">Grupos de consórcio</h3>
            <p className="text-muted-foreground mt-0.5 text-[12px]">
              A cota usa a administradora do grupo. Grupo sem administradora ativa não aceita cotas novas; as cotas já feitas continuam com a administradora delas.
            </p>
          </div>
          {grupos.length === 0 ? (
            <EmptyState icone={Building2} titulo="Nenhum grupo de consórcio encontrado." className="py-6" />
          ) : (
            <ul className="divide-y rounded-lg border">
              {grupos.map((grupo) => {
                const inativa = grupo.administradora_id !== null && grupo.administradora_ativa === false
                const opcoes = inativa ? [{ id: grupo.administradora_id!, nome: `${grupo.administradora} (inativa)` }, ...administradorasAtivas] : administradorasAtivas
                return (
                  <li key={grupo.codigo} className="flex flex-wrap items-center gap-x-3 gap-y-1.5 px-3 py-2.5">
                    <div className="min-w-40 flex-1">
                      <p className="text-[13px] font-medium">{grupo.codigo}</p>
                      <p className="text-muted-foreground text-[12px]">{grupo.descricao}</p>
                      {grupo.administradora_id === null && <p className="text-destructive text-[12px]">Sem administradora: não aceita cotas novas.</p>}
                      {inativa && <p className="text-destructive text-[12px]">Administradora inativa: não aceita cotas novas.</p>}
                    </div>
                    <Select
                      value={grupo.administradora_id === null ? undefined : String(grupo.administradora_id)}
                      disabled={ocupado || administradorasAtivas.length === 0}
                      onValueChange={(valor) => void vincular(grupo, Number(valor))}
                    >
                      <SelectTrigger aria-label={`Administradora do grupo ${grupo.codigo}`} className="bg-card w-full sm:w-56">
                        <SelectValue placeholder="Selecionar administradora" />
                      </SelectTrigger>
                      <SelectContent className="glass shadow-pop">
                        {opcoes.map((item) => (
                          <SelectItem key={item.id} value={String(item.id)} disabled={inativa && item.id === grupo.administradora_id}>{item.nome}</SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </li>
                )
              })}
            </ul>
          )}
        </Card>
      )}

      {podeEditar && editando !== null && (
        <ParceiroDialog
          key={editando === "novo" ? "novo" : editando.id}
          parceiro={editando === "novo" ? null : editando}
          onOpenChange={(aberto) => { if (!aberto) setEditando(null) }}
          onSalvo={recarregar}
        />
      )}

      <AlertDialog open={inativando !== null} onOpenChange={(aberto) => { if (!aberto && !ocupado) setInativando(null) }}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Inativar parceiro?</AlertDialogTitle>
            <AlertDialogDescription>
              {inativando?.nome} deixa de aparecer em contratos e cotas novos. Os contratos e as cotas já feitos continuam com ele.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={ocupado}>Voltar</AlertDialogCancel>
            <AlertDialogAction disabled={ocupado} onClick={(evento) => { evento.preventDefault(); if (inativando) void mudarSituacao(inativando, false) }}>
              {ocupado ? "Inativando..." : "Inativar"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  )
}

const CAMPOS = ["nome", "tipo", "cnpj"] as const

function ParceiroDialog({ parceiro, onOpenChange, onSalvo }: { parceiro: ParceiroDTO | null; onOpenChange: (aberto: boolean) => void; onSalvo: () => void }) {
  const [nome, setNome] = useState(parceiro?.nome ?? "")
  const [tipo, setTipo] = useState<TipoParceiro>(parceiro?.tipo ?? "banco")
  const [cnpj, setCnpj] = useState(parceiro?.cnpj ? mascaraCNPJ(parceiro.cnpj) : "")
  const [ativo, setAtivo] = useState(parceiro?.ativo ?? true)
  const [salvando, setSalvando] = useState(false)
  const [focoPendente, setFocoPendente] = useState<{ campo: string } | null>(null)
  const [erros, setErros] = useErrosFormulario({ nome, tipo, cnpj })
  const trava = useRef(false)

  useEffect(() => {
    if (salvando || !focoPendente) return
    document.getElementById(`parceiro-${focoPendente.campo}`)?.focus()
    // eslint-disable-next-line react/set-state-in-effect
    setFocoPendente(null)
  }, [salvando, focoPendente])

  async function salvar(evento: React.FormEvent) {
    evento.preventDefault()
    if (trava.current) return
    const faltas: Partial<Record<(typeof CAMPOS)[number], string>> = {}
    if (!nome.trim()) faltas.nome = "Informe o nome do parceiro."
    const erroCnpj = erroCnpjParceiro(cnpj)
    if (erroCnpj) faltas.cnpj = erroCnpj
    const primeiro = CAMPOS.find((campo) => faltas[campo])
    if (primeiro) {
      setErros((atual) => ({ ...atual, ...faltas }))
      setFocoPendente({ campo: primeiro })
      return
    }
    const origem = geracaoDaSessao()
    const dados: ParceiroEntrada = { nome: nome.trim(), tipo, cnpj: cnpj.trim() || null, ativo }
    trava.current = true
    setSalvando(true)
    try {
      if (parceiro) await parceirosApi.atualizar(parceiro.id, dados)
      else await parceirosApi.criar(dados)
      if (!pertenceASessaoAtual(origem)) return
      toast.success(parceiro ? "Parceiro atualizado" : "Parceiro cadastrado", { description: dados.nome })
      onSalvo()
      onOpenChange(false)
    } catch (e) {
      if (!pertenceASessaoAtual(origem)) return
      toast.error("Não foi possível salvar o parceiro", { description: mensagem(e, "Tente novamente.") })
      if (e instanceof ApiError) {
        setErros((atual) => ({ ...atual, ...e.campos }))
        const campo = CAMPOS.find((item) => e.campos[item])
        if (campo) setFocoPendente({ campo })
      }
    } finally {
      trava.current = false
      setSalvando(false)
    }
  }

  return (
    <Dialog open onOpenChange={(aberto) => { if (!trava.current) onOpenChange(aberto) }}>
      <DialogContent className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[440px]">
        <form onSubmit={salvar} noValidate>
          <DialogHeader className="border-b px-6 py-5">
            <DialogTitle className="text-[17px] tracking-[-0.01em]">{parceiro ? "Editar parceiro" : "Novo parceiro"}</DialogTitle>
            <DialogDescription className="text-[13px]">Banco ou administradora de consórcio com quem a loja trabalha.</DialogDescription>
          </DialogHeader>
          <fieldset disabled={salvando} className="space-y-4 px-6 py-5 disabled:opacity-70">
            <Field id="parceiro-nome" label="Nome" erro={erros.nome}>
              {(p) => <Input {...p} className="bg-card h-10" maxLength={80} value={nome} onChange={(e) => setNome(e.target.value)} />}
            </Field>
            <Field id="parceiro-tipo" label="Tipo" erro={erros.tipo} dica={parceiro ? "Parceiro já usado em contrato, cota ou grupo não muda de tipo." : undefined}>
              {(p) => (
                <Select value={tipo} onValueChange={(valor) => setTipo(valor as TipoParceiro)}>
                  <SelectTrigger {...p} className="bg-card h-10 w-full"><SelectValue /></SelectTrigger>
                  <SelectContent className="glass shadow-pop">
                    <SelectItem value="banco">Banco</SelectItem>
                    <SelectItem value="administradora">Administradora</SelectItem>
                  </SelectContent>
                </Select>
              )}
            </Field>
            <Field id="parceiro-cnpj" label="CNPJ" opcional erro={erros.cnpj}>
              {(p) => <Input {...p} className="bg-card tabular h-10" placeholder="00.000.000/0000-00" value={cnpj} onChange={(e) => setCnpj(mascaraCNPJ(e.target.value))} />}
            </Field>
            <div className="flex items-center justify-between gap-3 rounded-lg border p-3">
              <label htmlFor="parceiro-ativo" className="text-[13px] font-medium">Parceiro ativo</label>
              <Switch id="parceiro-ativo" checked={ativo} onCheckedChange={setAtivo} />
            </div>
          </fieldset>
          <DialogFooter className="border-t px-6 py-4">
            <Button type="button" variant="outline" disabled={salvando} onClick={() => onOpenChange(false)}>Cancelar</Button>
            <Button type="submit" className="min-w-28" disabled={salvando}>{salvando ? "Salvando…" : "Salvar"}</Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
