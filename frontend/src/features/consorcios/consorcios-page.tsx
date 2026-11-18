import { useEffect, useMemo, useRef, useState } from "react"
import { BadgeCheck, CircleDollarSign, FileText, Hourglass, Search } from "lucide-react"
import { toast } from "sonner"
import { ApiError, consorciosApi, veiculosApi, type ConsorcioDTO, type GrupoConsorcioDTO, type StatusConsorcio, type StatusConsorcioEditavel, type VeiculoDTO } from "@/api"
import { useAuth } from "@/auth-context"
import { AcaoPrimeiraParcela } from "@/components/acao-primeira-parcela"
import { PagamentoPrimeiraParcela, ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { AlertDialog, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle } from "@/components/ui/alert-dialog"
import { dataBR, moeda } from "@/lib/format"
import { textoAtraso, valorPrimeiraParcela } from "@/lib/primeira-parcela"
import { cn } from "@/lib/utils"
import { alvoConsorcio, avisoLiberacaoConsorcio, confirmacaoConsorcio } from "./confirmacao-consorcio"
import { entradaDaCota, ORIENTACAO_VENDEDOR, podeExcluirCota, precisaVincularVendedor, primeiraParcelaConfirmada, ROTULO_STATUS, ROTULO_TIPO_LANCE, statusPermitidos, VARIANTE_STATUS_CONSORCIO } from "./consorcio-helpers"
import { ConsorcioSheet } from "./consorcio-sheet"
import { useConsorcios } from "./use-consorcios"
import { ResumoCreditoConsorcio } from "./resumo-credito-consorcio"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"

type Acao = { tipo: "status" | "cancelar" | "excluir"; cota: ConsorcioDTO }
type VeiculoEstado = { veiculo?: VeiculoDTO; erro?: string }

function StatusBadge({ status }: { status: StatusConsorcio }) {
  return <Badge variant={VARIANTE_STATUS_CONSORCIO[status]}>{ROTULO_STATUS[status]}</Badge>
}

export function ConsorciosPage() {
  const { usuario } = useAuth()
  const { consorcios, carregando, carregado, erro, recarregar, reconciliar } = useConsorcios()
  const vendedor = usuario?.perfil === "vendedor"
  const podeExcluir = usuario?.perfil === "admin" || usuario?.perfil === "gerente"
  const [busca, setBusca] = useState("")
  const [status, setStatus] = useState<StatusConsorcio | "todos">("todos")
  const [somenteAtraso, setSomenteAtraso] = useState(false)
  const [selecionadoId, setSelecionadoId] = useState<number | null>(null)
  const [editando, setEditando] = useState<ConsorcioDTO | null>(null)
  const [acao, setAcao] = useState<Acao | null>(null)
  const [novoStatus, setNovoStatus] = useState<StatusConsorcioEditavel>("em_analise")
  const [executando, setExecutando] = useState(false)
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [camposAcao, setCamposAcao] = useState<Record<string, string>>({})
  const trava = useRef(false)
  const ativo = useRef(true)
  const sessao = useRef(geracaoDaSessao())
  const [grupos, setGrupos] = useState<GrupoConsorcioDTO[]>([])
  const [erroGrupos, setErroGrupos] = useState<string | null>(null)
  const [tentativaGrupos, setTentativaGrupos] = useState(0)
  const [dadosVeiculos, setDadosVeiculos] = useState<{ chave: string; registros: Record<number, VeiculoEstado> }>({ chave: "", registros: {} })
  const [tentativaVeiculos, setTentativaVeiculos] = useState(0)
  const idsVeiculos = useMemo(() => [...new Set(consorcios.flatMap(cota => cota.veiculo_id === null ? [] : [cota.veiculo_id]))].sort((a, b) => a - b).join(","), [consorcios])
  const chaveVeiculos = `${idsVeiculos}:${tentativaVeiculos}`
  const veiculos = dadosVeiculos.chave === chaveVeiculos ? dadosVeiculos.registros : {}

  useEffect(() => {
    ativo.current = true
    return () => { ativo.current = false }
  }, [])
  useEffect(() => {
    const controller = new AbortController()
    void consorciosApi.grupos(controller.signal).then(lista => {
      if (!controller.signal.aborted) setGrupos(lista)
    }).catch(e => {
      if (!controller.signal.aborted) setErroGrupos(e instanceof Error ? e.message : "Não foi possível carregar os grupos.")
    })
    return () => controller.abort()
  }, [tentativaGrupos])
  useEffect(() => {
    let vigente = true
    const ids = idsVeiculos ? idsVeiculos.split(",").map(Number) : []
    void Promise.allSettled(ids.map(async id => {
      try {
        const veiculo = await veiculosApi.obter(id)
        if (vigente) setDadosVeiculos(dados => ({ chave: chaveVeiculos, registros: { ...(dados.chave === chaveVeiculos ? dados.registros : {}), [id]: { veiculo } } }))
      } catch (e) {
        if (vigente) setDadosVeiculos(dados => ({ chave: chaveVeiculos, registros: { ...(dados.chave === chaveVeiculos ? dados.registros : {}), [id]: { erro: e instanceof Error ? e.message : "Não foi possível carregar o veículo." } } }))
      }
    }))
    return () => { vigente = false }
  }, [idsVeiculos, chaveVeiculos])

  const filtrados = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR")
    return consorcios.filter(cota => (status === "todos" || cota.status === status) && (!somenteAtraso || cota.em_atraso) && [cota.numero_cota, cota.cliente.nome, cota.vendedor ?? "", cota.administradora, cota.grupo].join(" ").toLocaleLowerCase("pt-BR").includes(termo))
  }, [busca, status, somenteAtraso, consorcios])
  const selecionado = consorcios.find(cota => cota.id === selecionadoId)
  const aguardando = consorcios.filter(cota => cota.status === "aguardando_primeira_parcela").length
  const emAtraso = consorcios.filter(cota => cota.em_atraso).length
  const contemplados = consorcios.filter(cota => cota.status === "contemplado").length
  const totalPlanos = consorcios.reduce((total, cota) => total + cota.valor_total_plano, 0)
  const totalCartas = consorcios.reduce((total, cota) => total + cota.valor_carta, 0)

  function veiculoDaCota(cota: ConsorcioDTO) {
    if (cota.veiculo_id === null) return <span className="text-muted-foreground">Nenhum veículo vinculado</span>
    const estado = veiculos[cota.veiculo_id]
    if (!estado) return <span role="status">Carregando veículo…</span>
    if (estado.erro) return <div><p role="alert" className="text-destructive text-xs">{estado.erro}</p><Button variant="ghost" size="sm" onClick={e => { e.stopPropagation(); setTentativaVeiculos(v => v + 1) }}>Tentar novamente</Button></div>
    return <div><p className="font-medium">{estado.veiculo?.marca} {estado.veiculo?.modelo}</p><p className="text-muted-foreground text-xs">{estado.veiculo?.placa || "Sem placa"}</p></div>
  }

  function abrirAcao(tipo: Acao["tipo"], cota: ConsorcioDTO) {
    if (tipo !== "excluir" && precisaVincularVendedor(cota, usuario?.perfil)) {
      toast.error(ORIENTACAO_VENDEDOR)
      return
    }
    setErroAcao(null)
    setCamposAcao({})
    setNovoStatus(cota.status === "encerrado" ? "em_analise" : cota.status === "ativo" ? "contemplado" : cota.status)
    setSelecionadoId(null)
    setAcao({ tipo, cota })
  }

  async function executarAcao() {
    if (!acao || trava.current || !pertenceASessaoAtual(sessao.current)) return
    const cota = consorcios.find(item => item.id === acao.cota.id)
    if (!cota) { setErroAcao("Consórcio não encontrado. Atualize a lista."); return }
    if (acao.tipo !== "excluir" && precisaVincularVendedor(cota, usuario?.perfil)) { setErroAcao(ORIENTACAO_VENDEDOR); return }
    if (acao.tipo === "excluir" && (!podeExcluir || !podeExcluirCota(cota))) { setErroAcao("Esta cota não pode ser excluída."); return }
    if (acao.tipo !== "excluir" && cota.status === "encerrado") { setErroAcao("Consórcios encerrados não podem ser alterados."); return }
    trava.current = true
    setExecutando(true)
    setErroAcao(null)
    setCamposAcao({})
    try {
      let resultado: ConsorcioDTO | undefined
      if (acao.tipo === "excluir") await consorciosApi.excluir(cota.id)
      else resultado = await consorciosApi.atualizar(cota.id, entradaDaCota(cota, acao.tipo === "cancelar" ? "cancelado" : novoStatus))
      if (!ativo.current || !pertenceASessaoAtual(sessao.current)) return
      const atualizado = await reconciliar(resultado, acao.tipo === "excluir" ? cota.id : undefined)
      if (!ativo.current || !pertenceASessaoAtual(sessao.current)) return
      toast.success(acao.tipo === "excluir" ? "Cota excluída permanentemente" : acao.tipo === "cancelar" ? "Cota cancelada" : "Status atualizado")
      if (!atualizado) toast.warning("Operação concluída, mas a lista não pôde ser atualizada. Use Atualizar lista.")
      setAcao(null)
    } catch (e) {
      if (!ativo.current || !pertenceASessaoAtual(sessao.current)) return
      setErroAcao(e instanceof Error ? e.message : "Não foi possível concluir a operação.")
      if (e instanceof ApiError) setCamposAcao(e.campos)
    } finally {
      trava.current = false
      if (ativo.current) setExecutando(false)
    }
  }

  const errosDaAcao = <>{erroAcao && <p role="alert" className="text-destructive text-sm">{erroAcao}</p>}{Object.entries(camposAcao).filter(([campo]) => acao?.tipo !== "status" || campo !== "status").map(([campo, mensagem]) => <p key={campo} role="alert" className="text-destructive text-sm">{mensagem}</p>)}</>
  return <div className="space-y-6">
    <section className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      {[
        { titulo: vendedor ? "Meus consórcios" : "Consórcios", valor: consorcios.length, descricao: "contratos cadastrados", Icone: FileText },
        { titulo: "Aguardando 1ª parcela", valor: aguardando, descricao: emAtraso > 0 ? `${emAtraso} em atraso` : vendedor ? "minhas cotas em acompanhamento" : "cotas em acompanhamento", Icone: Hourglass },
        { titulo: vendedor ? "Meus contemplados" : "Contemplados", valor: contemplados, descricao: "cartas contempladas", Icone: BadgeCheck },
        { titulo: vendedor ? "Valor dos meus planos" : "Valor dos planos", valor: moeda(totalPlanos), descricao: `${moeda(totalCartas)} em cartas de crédito`, Icone: CircleDollarSign },
      ].map(({ titulo, valor, descricao, Icone }) => <div key={titulo} className="bg-card rounded-xl border p-4"><div className="flex items-center justify-between"><p className="text-muted-foreground text-sm">{titulo}</p><Icone className="text-muted-foreground size-4" /></div><p className="mt-3 text-2xl font-semibold tracking-tight">{carregado ? valor : "—"}</p><p className="text-muted-foreground mt-1 text-xs">{descricao}</p></div>)}
    </section>
    <div className="flex flex-wrap items-center gap-3"><Button variant="outline" disabled={carregando} onClick={() => void recarregar()}>{carregando ? "Atualizando…" : "Atualizar lista"}</Button>{carregando && <p role="status">{carregado ? "Atualizando consórcios…" : "Carregando consórcios…"}</p>}{erro && <p role="alert" className="text-destructive">{erro} {carregado ? "Os dados exibidos podem estar desatualizados." : "Tente atualizar a lista."}</p>}</div>
    {erroGrupos && <div role="alert" className="flex items-center gap-3"><p>{erroGrupos}</p><Button variant="outline" onClick={() => { setErroGrupos(null); setTentativaGrupos(v => v + 1) }}>Recarregar grupos</Button></div>}
    <section className="bg-card overflow-hidden rounded-xl border">
      <div className="flex flex-col gap-3 border-b p-4 lg:flex-row lg:items-center"><div className="relative flex-1"><Search className="text-muted-foreground absolute top-1/2 left-3 size-4 -translate-y-1/2" /><Input aria-label="Buscar consórcios" value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar por cliente, cota, vendedor, grupo…" className="pl-9" /></div><select aria-label="Filtrar status" value={status} onChange={e => setStatus(e.target.value as StatusConsorcio | "todos")} className="bg-background border-input h-9 rounded-md border px-3 text-sm"><option value="todos">Todos os status</option>{Object.entries(ROTULO_STATUS).map(([valor, rotulo]) => <option key={valor} value={valor}>{rotulo}</option>)}</select><Button type="button" variant={somenteAtraso ? "default" : "outline"} aria-pressed={somenteAtraso} onClick={() => setSomenteAtraso(atual => !atual)}>1ª parcela em atraso ({emAtraso})</Button></div>
      <div className="overflow-x-auto"><table className="w-full min-w-[1460px] text-sm"><thead><tr className="bg-muted/40 border-b text-left">{["Cota", "Cliente", "Vendedor", "Grupo", "Carta", "Taxas", "Plano", "1ª parcela", "Lance", "Status", "Adesão", "Veículo", "Ações"].map(titulo => <th key={titulo} className="text-muted-foreground px-4 py-3 font-medium">{titulo}</th>)}</tr></thead><tbody>
        {filtrados.map(cota => <tr key={cota.id} onClick={() => setSelecionadoId(cota.id)} className={cn("hover:bg-muted/30 cursor-pointer border-b last:border-b-0", cota.em_atraso && "bg-destructive/5")}>
          <td className="px-4 py-3"><p className="font-semibold">#{cota.numero_cota}</p><p className="text-muted-foreground text-xs">{cota.administradora}</p></td><td className="px-4 py-3">{cota.cliente.nome}</td><td className="px-4 py-3">{cota.vendedor ?? "Sem vendedor vinculado"}</td><td className="px-4 py-3"><p>{cota.grupo}</p><p className="text-muted-foreground text-xs">{grupos.find(item => item.codigo === cota.grupo)?.descricao}</p></td><td className="px-4 py-3 tabular-nums">{moeda(cota.valor_carta)}</td><td className="px-4 py-3 text-xs"><p>Adm. {cota.taxa_administracao}%</p><p>Reserva {cota.fundo_reserva}%</p>{cota.seguro > 0 && <p>Seguro {cota.seguro}%</p>}</td><td className="px-4 py-3"><p>{moeda(cota.valor_total_plano)}</p><p className="text-muted-foreground text-xs">{cota.parcelas}x de {moeda(cota.valor_parcela)}</p></td><td className="px-4 py-3"><p className="tabular-nums">{moeda(cota.primeira_parcela_valor_pago ?? valorPrimeiraParcela(cota))}</p><p className="text-muted-foreground text-xs">{primeiraParcelaConfirmada(cota.status) ? (cota.primeira_parcela_paga_em ? `paga em ${dataBR(cota.primeira_parcela_paga_em)}` : "paga") : cota.em_atraso ? `venceu em ${dataBR(cota.vencimento_primeira_parcela)}, sem desconto` : `vence em ${dataBR(cota.vencimento_primeira_parcela)}`}</p></td><td className="px-4 py-3"><p>{ROTULO_TIPO_LANCE[cota.tipo_lance]}</p>{cota.valor_lance !== null && <p className="text-muted-foreground text-xs">{moeda(cota.valor_lance)}</p>}</td><td className="px-4 py-3"><StatusBadge status={cota.status} />{cota.em_atraso && <p className="text-destructive mt-1 text-xs font-medium whitespace-nowrap">{textoAtraso(cota.dias_em_atraso)}</p>}</td><td className="px-4 py-3">{dataBR(cota.data_adesao)}</td><td className="px-4 py-3">{veiculoDaCota(cota)}</td><td className="px-4 py-3"><Button variant="ghost" size="sm" onClick={() => setSelecionadoId(cota.id)}>Ver detalhes</Button></td>
        </tr>)}
      </tbody></table></div>
      {carregado && !carregando && !erro && filtrados.length === 0 && <div className="px-4 py-12 text-center"><p className="font-medium">{consorcios.length ? "Nenhum consórcio encontrado" : "Nenhum consórcio cadastrado"}</p><p className="text-muted-foreground mt-1 text-sm">{consorcios.length ? "Altere os filtros para encontrar uma cota." : "Cadastre uma cota para começar."}</p></div>}
      <div className="text-muted-foreground border-t px-4 py-3 text-xs">{carregado ? `${filtrados.length} de ${consorcios.length} consórcios` : "Aguardando dados"}</div>
    </section>
    <Dialog open={Boolean(selecionado)} onOpenChange={aberto => { if (!aberto) setSelecionadoId(null) }}><DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl"><DialogHeader><DialogTitle>Consórcio #{selecionado?.numero_cota}</DialogTitle><DialogDescription>{selecionado?.administradora} · Grupo {selecionado?.grupo}</DialogDescription></DialogHeader>{selecionado && <>
      <StatusBadge status={selecionado.status} />{selecionado.em_atraso && <p role="status" className="text-destructive text-sm font-medium">{textoAtraso(selecionado.dias_em_atraso)}</p>}<div className="grid gap-4 sm:grid-cols-2">{[
        ["Cliente", selecionado.cliente.nome], ["Vendedor responsável", selecionado.vendedor ?? "Sem vendedor vinculado"], ["Carta de crédito", moeda(selecionado.valor_carta)], ["Valor total do plano", `${moeda(selecionado.valor_total_plano)} · ${selecionado.parcelas}x de ${moeda(selecionado.valor_parcela)}`], ["Taxas", `Administração ${selecionado.taxa_administracao}% · Reserva ${selecionado.fundo_reserva}% · Seguro ${selecionado.seguro}%`], ["Lance", `${ROTULO_TIPO_LANCE[selecionado.tipo_lance]}${selecionado.valor_lance !== null ? ` · ${moeda(selecionado.valor_lance)}` : ""}`], ["Data de adesão", dataBR(selecionado.data_adesao)], ["Vencimento da 1ª parcela", dataBR(selecionado.vencimento_primeira_parcela)],
      ].map(([titulo, valor]) => <div key={titulo} className="rounded-xl border p-4"><p className="text-muted-foreground text-xs">{titulo}</p><p className="mt-1 font-medium">{valor}</p></div>)}<div className="rounded-xl border p-4"><p className="text-muted-foreground mb-1 text-xs">Veículo vinculado</p>{veiculoDaCota(selecionado)}</div></div>
      <ResumoCreditoConsorcio cota={selecionado} />
      {primeiraParcelaConfirmada(selecionado.status)
        ? <div className="rounded-xl border p-4"><p className="text-muted-foreground mb-2 text-xs">Pagamento da 1ª parcela</p><PagamentoPrimeiraParcela pagaEm={selecionado.primeira_parcela_paga_em} desconto={selecionado.primeira_parcela_desconto} valorPago={selecionado.primeira_parcela_valor_pago} /></div>
        : selecionado.status !== "cancelado" && <ResumoPrimeiraParcela primeira={selecionado.primeira_parcela_com_desconto} demais={selecionado.valor_parcela} desconto={selecionado.desconto_primeira_parcela} instituicao="administradora" vencimento={selecionado.vencimento_primeira_parcela} vencida={selecionado.em_atraso} />}
      {selecionado.status === "encerrado" && <p className="text-muted-foreground text-sm">Esta cota está encerrada e não pode ser editada ou excluída.</p>}
      {selecionado.status !== "encerrado" && precisaVincularVendedor(selecionado, usuario?.perfil) && <p role="alert" className="text-sm">{ORIENTACAO_VENDEDOR}</p>}
      {carregando && <p role="status" className="text-sm">Aguarde a atualização da lista para abrir a edição.</p>}
      <DialogFooter className="flex-wrap sm:justify-start"><AcaoPrimeiraParcela item={selecionado} confirmacao={confirmacaoConsorcio} alvo={alvoConsorcio(selecionado)} avisoLiberacao={avisoLiberacaoConsorcio(selecionado)} />{selecionado.status !== "encerrado" && <><Button variant="outline" disabled={carregando} onClick={() => { if (carregando) return; setEditando(selecionado); setSelecionadoId(null) }}>Editar</Button>{statusPermitidos(selecionado.status).length > 1 && <Button variant="outline" disabled={precisaVincularVendedor(selecionado, usuario?.perfil)} onClick={() => abrirAcao("status", selecionado)}>Mudar status</Button>}{selecionado.status !== "cancelado" && statusPermitidos(selecionado.status).includes("cancelado") && <Button variant="outline" disabled={precisaVincularVendedor(selecionado, usuario?.perfil)} onClick={() => abrirAcao("cancelar", selecionado)}>Cancelar cota</Button>}</>}{podeExcluir && podeExcluirCota(selecionado) && <Button variant="destructive" onClick={() => abrirAcao("excluir", selecionado)}>Excluir permanentemente</Button>}</DialogFooter>
    </>}</DialogContent></Dialog>
    <ConsorcioSheet aberto={Boolean(editando)} cota={editando ?? undefined} onOpenChange={aberto => { if (!aberto) setEditando(null) }} />
    <AlertDialog open={Boolean(acao)} onOpenChange={aberto => { if (!aberto && !executando) setAcao(null) }}><AlertDialogContent><AlertDialogHeader><AlertDialogTitle>{acao?.tipo === "excluir" ? "Excluir cota permanentemente?" : acao?.tipo === "cancelar" ? "Cancelar cota?" : "Mudar status da cota"}</AlertDialogTitle><AlertDialogDescription>Cota #{acao?.cota.numero_cota}. {acao?.tipo === "excluir" ? "A cota será removida permanentemente. Esta ação não é um cancelamento e não pode ser desfeita." : acao?.tipo === "cancelar" ? "A cota permanecerá cadastrada com status Cancelado." : "Selecione a nova situação da cota."}</AlertDialogDescription></AlertDialogHeader>
      {acao?.tipo === "status" && <><label htmlFor="status-cota">Novo status</label><select id="status-cota" aria-invalid={Boolean(camposAcao.status)} aria-describedby={camposAcao.status ? "erro-status-cota" : undefined} disabled={executando} value={novoStatus} onChange={e => setNovoStatus(e.target.value as StatusConsorcioEditavel)} className="bg-background border-input h-10 rounded-md border px-3">{(acao ? statusPermitidos(acao.cota.status) : []).map(item => <option key={item} value={item}>{ROTULO_STATUS[item]}</option>)}</select>{camposAcao.status && <p id="erro-status-cota" role="alert" className="text-destructive text-sm">{camposAcao.status}</p>}</>}
      {errosDaAcao}<AlertDialogFooter><Button variant="outline" disabled={executando} onClick={() => setAcao(null)}>Voltar</Button><Button variant={acao?.tipo === "excluir" ? "destructive" : "default"} disabled={executando} onClick={executarAcao}>{executando ? "Processando…" : acao?.tipo === "excluir" ? "Excluir permanentemente" : acao?.tipo === "cancelar" ? "Confirmar cancelamento" : "Salvar status"}</Button></AlertDialogFooter>
    </AlertDialogContent></AlertDialog>
  </div>
}
