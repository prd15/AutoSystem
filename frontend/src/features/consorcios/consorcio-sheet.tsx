import { erroAdesao, erroVencimentoCota, somarDiasISO } from "@/lib/validacoes-cadastro"
import { useEffect, useRef, useState } from "react"
import { toast } from "sonner"
import { ApiError, clientesApi, configuracoesApi, consorciosApi, funcionariosApi, parceirosApi, type ParceiroDTO, type ClienteDTO, type ConsorcioDTO, type GrupoConsorcioDTO, type LimitesConsorcioDTO, type StatusConsorcioEditavel, type VendedorAtivoDTO } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { percentualDoCampo, previaPercentual, validarLance } from "./lance-consorcio"
import { useAuth } from "@/auth-context"
import { Field } from "@/components/field"
import { ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Sheet, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from "@/components/ui/sheet"
import { ClienteForm, clienteVazio, validarCliente, type ClienteFormDados } from "@/features/clientes/cliente-form"
import { hojeISO, mascaraMoeda, moeda, moedaCampo } from "@/lib/format"
import { calcularPlanoConsorcio, cotaFoiAtualizada, dinheiroDaMascara, ORIENTACAO_EDICAO_OBSOLETA, PARCELAS, primeiraParcelaConfirmada, primeiraParcelaEstimada, ROTULO_STATUS, ROTULO_TIPO_LANCE, STATUS_INICIAIS, statusPermitidos } from "./consorcio-helpers"
import { useConsorcios } from "./use-consorcios"

type Props = { aberto: boolean; onOpenChange: (aberto: boolean) => void; cota?: ConsorcioDTO }
const selectClass = "bg-background border-input h-10 w-full rounded-md border px-3 text-sm"

export function ConsorcioSheet({ aberto, onOpenChange, cota }: Props) {
  const { usuario } = useAuth()
  const { consorcios, carregando: atualizandoLista, reconciliar } = useConsorcios()
  // Desmontar ao fechar também descarta respostas de catálogos e dados do formulário.
  if (!aberto) return null
  return <Formulario key={cota?.id ?? "nova"} cota={cota} cotaAtual={consorcios.find(item => item.id === cota?.id)} atualizandoLista={atualizandoLista} vendedorLogado={usuario?.perfil === "vendedor"} onOpenChange={onOpenChange} reconciliar={reconciliar} />
}

function Formulario({ cota, cotaAtual, atualizandoLista, vendedorLogado, onOpenChange, reconciliar }: Omit<Props, "aberto"> & { cotaAtual?: ConsorcioDTO; atualizandoLista: boolean; vendedorLogado: boolean; reconciliar: (cota?: ConsorcioDTO) => Promise<boolean> }) {
  const [clientes, setClientes] = useState<Pick<ClienteDTO, "id" | "nome">[]>(cota ? [cota.cliente] : [])
  const [vendedores, setVendedores] = useState<VendedorAtivoDTO[]>([])
  const [grupos, setGrupos] = useState<GrupoConsorcioDTO[]>([])
  const [limites, setLimites] = useState<LimitesConsorcioDTO | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erroCarga, setErroCarga] = useState<string | null>(null)
  const [tentativa, setTentativa] = useState(0)
  const [clienteId, setClienteId] = useState(String(cota?.cliente_id ?? ""))
  const [vendedor, setVendedor] = useState(cota?.vendedor ?? "")
  const [administradoras, setAdministradoras] = useState<ParceiroDTO[]>([])
  // Só filtra os grupos: a administradora da cota é a do grupo e não vai para a API.
  const [administradoraId, setAdministradoraId] = useState(cota ? String(cota.administradora_id) : "")
  const [prazoPrimeiraParcela, setPrazoPrimeiraParcela] = useState<number | null>(null)
  const [vencimento, setVencimento] = useState(cota?.vencimento_primeira_parcela ?? "")
  const [grupo, setGrupo] = useState(cota?.grupo ?? "")
  const [valorCarta, setValorCarta] = useState(cota ? moedaCampo(cota.valor_carta) : "")
  const [parcelas, setParcelas] = useState(String(cota?.parcelas ?? ""))
  const [dataAdesao, setDataAdesao] = useState(cota?.data_adesao ?? hojeISO())
  const [status, setStatus] = useState<StatusConsorcioEditavel>(cota && cota.status !== "encerrado" ? cota.status : "em_analise")
  const [tipoLance, setTipoLance] = useState<ConsorcioDTO["tipo_lance"]>(cota?.tipo_lance ?? "sem_lance")
  const [valorLance, setValorLance] = useState(cota?.valor_lance != null ? moedaCampo(cota.valor_lance) : "")
  const [percentualLance, setPercentualLance] = useState(cota?.percentual_lance != null ? String(cota.percentual_lance).replace(".", ",") : "")
  const [campos, setCampos] = useErrosFormulario({
    cliente_id: clienteId, vendedor, grupo, vencimento_primeira_parcela: vencimento, valor_carta: valorCarta,
    parcelas, data_adesao: dataAdesao, status, tipo_lance: tipoLance, valor_lance: valorLance, percentual_lance: percentualLance,
  })
  const [erro, setErro] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [cadastroRapido, setCadastroRapido] = useState(false)
  const [novoCliente, setNovoCliente] = useState<ClienteFormDados>(clienteVazio)
  const [errosCliente, setErrosCliente] = useErrosFormulario({ ...novoCliente, nome: `${novoCliente.nome} ${novoCliente.sobrenome ?? ""}` })
  const [erroCliente, setErroCliente] = useState<string | null>(null)
  const [salvandoCliente, setSalvandoCliente] = useState(false)
  const trava = useRef(false)
  const ativo = useRef(true)
  const sessao = useRef(geracaoDaSessao())
  const vigente = () => ativo.current && pertenceASessaoAtual(sessao.current)
  const fechado = cota?.status === "encerrado"
  const [edicaoInvalidada, setEdicaoInvalidada] = useState(false)
  const cotaMudou = Boolean(cota && cotaFoiAtualizada(cota, cotaAtual))
  const edicaoObsoleta = edicaoInvalidada || cotaMudou
  const aguardandoLista = Boolean(cota && atualizandoLista)

  // A invalidação persiste até fechar, mesmo se a lista voltar aos valores anteriores.
  if (cotaMudou && !edicaoInvalidada) setEdicaoInvalidada(true)

  useEffect(() => {
    ativo.current = true
    return () => { ativo.current = false }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    let vigente = true
    const pedidos = [clientesApi.listar(undefined, controller.signal), consorciosApi.grupos(controller.signal), configuracoesApi.obter(controller.signal),
      vendedorLogado ? Promise.resolve([] as VendedorAtivoDTO[]) : funcionariosApi.listarVendedoresAtivos(controller.signal),
      parceirosApi.listar({ tipo: "administradora", ativo: true }, controller.signal)] as const
    void Promise.all(pedidos).then(([listaClientes, listaGrupos, configuracoes, listaVendedores, listaAdministradoras]) => {
      if (!vigente || !pertenceASessaoAtual(sessao.current)) return
      setClientes(cota && !listaClientes.some(item => item.id === cota.cliente_id) ? [cota.cliente, ...listaClientes] : listaClientes)
      setGrupos(listaGrupos)
      setLimites(configuracoes.consorcio)
      setPrazoPrimeiraParcela(configuracoes.financeiro.prazo_primeira_parcela)
      setAdministradoras(listaAdministradoras)
      setVendedores(listaVendedores)
    }).catch(e => {
      if (vigente && pertenceASessaoAtual(sessao.current)) setErroCarga(e instanceof Error ? e.message : "Não foi possível carregar os dados do formulário.")
    }).finally(() => { if (vigente && pertenceASessaoAtual(sessao.current)) setCarregando(false) })
    return () => { vigente = false; controller.abort() }
  }, [tentativa, vendedorLogado, cota])

  async function salvarClienteRapido() {
    if (trava.current) return
    const erros = validarCliente(novoCliente)
    setErrosCliente(atuais => ({ ...atuais, ...erros }))
    setErroCliente(null)
    if (Object.keys(erros).length) return
    trava.current = true
    setSalvandoCliente(true)
    try {
      const cliente = await clientesApi.criar({ nome: `${novoCliente.nome.trim()} ${novoCliente.sobrenome?.trim() ?? ""}`.trim(), cpf: novoCliente.cpf.trim(), telefone: novoCliente.telefone.trim(), email: novoCliente.email.trim() })
      if (!vigente()) return
      setClientes(lista => [...lista, cliente])
      setClienteId(String(cliente.id))
      setCadastroRapido(false)
      setNovoCliente(clienteVazio)
      toast.success("Cliente cadastrado e selecionado")
    } catch (e) {
      if (!vigente()) return
      setErroCliente(e instanceof Error ? e.message : "Não foi possível cadastrar o cliente.")
      if (e instanceof ApiError) setErrosCliente(atuais => ({ ...atuais, ...e.campos }))
    } finally {
      trava.current = false
      if (vigente()) setSalvandoCliente(false)
    }
  }

  const grupoSelecionado = grupos.find(item => item.codigo === grupo)
  const carta = dinheiroDaMascara(valorCarta)
  const percentual = percentualDoCampo(percentualLance)
  const fixoHistorico = cota?.tipo_lance === "fixo" && cota.percentual_lance == null && tipoLance === "fixo"
  const preservarLanceHistorico = fixoHistorico && !percentualLance.trim() && carta === cota.valor_carta && grupo === cota.grupo
  const lance = tipoLance === "sem_lance" || tipoLance === "fixo" ? null : dinheiroDaMascara(valorLance)
  const tetoEmbutido = grupoSelecionado && limites ? Math.min(grupoSelecionado.lance_embutido_maximo, limites.lance_embutido_maximo) : NaN
  const creditoPrevisto = tipoLance === "embutido" && lance !== null ? (Math.round(carta * 100) - Math.round(lance * 100)) / 100 : carta
  const historicoForaDaFaixa = cota?.tipo_lance === "fixo" && cota.percentual_lance != null && limites && (cota.percentual_lance < limites.lance_fixo_minimo || cota.percentual_lance > limites.lance_fixo_maximo)
  const preservarPlano = cota && carta === cota.valor_carta && grupo === cota.grupo && Number(parcelas) === cota.parcelas
  const plano = grupoSelecionado && Number.isFinite(carta) ? calcularPlanoConsorcio(carta, grupoSelecionado, Number(parcelas)) : null
  const totalPrevisto = preservarPlano ? cota.valor_total_plano : plano?.total ?? 0
  const parcelaPrevista = preservarPlano ? cota.valor_parcela : plano?.parcela ?? 0
  // Cota salva usa o percentual gravado nela; cota nova, o percentual atual das Configurações.
  const descontoPrevisto = cota?.desconto_primeira_parcela ?? limites?.desconto_primeira_parcela ?? 0
  const cotaConfirmada = Boolean(cota && primeiraParcelaConfirmada(cota.status))
  const vencimentoAlterado = vencimento !== (cota?.vencimento_primeira_parcela ?? "")
  const opcoesAdministradora = cota && !administradoras.some(item => item.id === cota.administradora_id)
    ? [{ id: cota.administradora_id, nome: `${cota.administradora} (inativa)` }, ...administradoras]
    : administradoras
  // Grupo sem administradora ativa não aceita cota; o grupo atual da cota continua na lista.
  const gruposDisponiveis = grupos.filter(item => item.codigo === cota?.grupo || (item.administradora_id !== null && item.administradora_ativa === true && (!administradoraId || String(item.administradora_id) === administradoraId)))

  function escolherAdministradora(valor: string) {
    setAdministradoraId(valor)
    if (valor && grupoSelecionado && String(grupoSelecionado.administradora_id) !== valor) setGrupo("")
  }

  function escolherGrupo(codigo: string) {
    setGrupo(codigo)
    const escolhido = grupos.find(item => item.codigo === codigo)
    if (escolhido?.administradora_id != null && codigo !== cota?.grupo) setAdministradoraId(String(escolhido.administradora_id))
  }

  async function salvar() {
    if (trava.current || !vigente() || carregando || erroCarga || !limites || fechado || edicaoObsoleta || aguardandoLista) return
    const erros: Record<string, string> = {}
    if (!clienteId) erros.cliente_id = "Selecione um cliente."
    if (!vendedorLogado && !vendedor) erros.vendedor = "Selecione um vendedor."
    if (!grupoSelecionado) erros.grupo = "Selecione um grupo de consórcio."
    if (!Number.isFinite(carta) || carta <= 0) erros.valor_carta = "Informe um valor válido com até dez dígitos e duas casas."
    else if (carta < 10000 && (!cota || carta !== cota.valor_carta)) erros.valor_carta = "O valor mínimo da carta é R$ 10.000,00 para novas cotas ou alteração do valor."
    else if (grupoSelecionado && carta > grupoSelecionado.limite_carta) erros.valor_carta = "O valor da carta ultrapassa o limite deste grupo."
    if (!PARCELAS.includes(Number(parcelas))) erros.parcelas = "Selecione uma quantidade de parcelas válida."
    const mensagemAdesao = erroAdesao(dataAdesao, hojeISO(), Boolean(cota))
    if (mensagemAdesao) erros.data_adesao = mensagemAdesao
    const mensagemVencimento = vencimentoAlterado && vencimento && prazoPrimeiraParcela !== null ? erroVencimentoCota(vencimento, dataAdesao, prazoPrimeiraParcela) : undefined
    if (mensagemVencimento) erros.vencimento_primeira_parcela = mensagemVencimento
    if (!preservarLanceHistorico) Object.assign(erros, validarLance(tipoLance, carta, lance, percentual, limites, grupoSelecionado?.lance_embutido_maximo ?? NaN))
    if (fixoHistorico && !percentualLance.trim() && !preservarLanceHistorico) erros.percentual_lance = "Informe explicitamente o percentual para alterar a carta ou o grupo desta cota histórica."
    setCampos(atuais => ({ ...atuais, ...erros }))
    setErro(null)
    if (Object.keys(erros).length) return
    trava.current = true
    setSalvando(true)
    try {
      const dados = { cliente_id: Number(clienteId), ...(vendedorLogado ? {} : { vendedor }), ...(vencimentoAlterado && vencimento ? { vencimento_primeira_parcela: vencimento } : {}), grupo, valor_carta: carta, parcelas: Number(parcelas), data_adesao: dataAdesao, status, tipo_lance: tipoLance, valor_lance: preservarLanceHistorico ? cota.valor_lance : lance, percentual_lance: tipoLance === "fixo" && !preservarLanceHistorico ? percentual : null }
      const resultado = cota ? await consorciosApi.atualizar(cota.id, dados) : await consorciosApi.criar(dados)
      if (!vigente()) return
      const atualizado = await reconciliar(resultado)
      if (!vigente()) return
      toast.success(cota ? "Consórcio atualizado" : `Cota #${resultado.numero_cota} cadastrada`)
      if (!atualizado) toast.warning("Operação concluída, mas a lista não pôde ser atualizada. Use Atualizar lista.")
      onOpenChange(false)
    } catch (e) {
      if (!vigente()) return
      setErro(e instanceof Error ? e.message : "Não foi possível salvar o consórcio.")
      if (e instanceof ApiError) setCampos(atuais => ({ ...atuais, ...e.campos }))
    } finally {
      trava.current = false
      if (vigente()) setSalvando(false)
    }
  }

  const ocupado = salvando || salvandoCliente
  const atualForaDaLista = cota?.vendedor && !vendedores.some(item => item.nome === cota.vendedor)
  return <Sheet open onOpenChange={valor => { if (!ocupado) onOpenChange(valor) }}>
    <SheetContent className="w-full overflow-y-auto sm:max-w-xl">
      <SheetHeader>
        <SheetTitle>{cota ? `Editar cota #${cota.numero_cota}` : "Novo consórcio"}</SheetTitle>
        <SheetDescription>{cota ? "Atualize os dados da cota. Número e veículo vinculado são preservados." : "O grupo define as taxas e o servidor gera o número da cota."}</SheetDescription>
      </SheetHeader>
      <div className="space-y-6 px-4 py-6">
        {carregando && <p role="status">Carregando clientes, vendedores e grupos…</p>}
        {erroCarga && <div role="alert"><p>{erroCarga}</p><Button variant="outline" onClick={() => { setCarregando(true); setErroCarga(null); setTentativa(v => v + 1) }}>Tentar novamente</Button></div>}
        {erro && <p role="alert" className="text-destructive">{erro}</p>}
        {edicaoObsoleta && <p role="alert" className="text-destructive">{ORIENTACAO_EDICAO_OBSOLETA}</p>}
        {aguardandoLista && !edicaoObsoleta && <p role="status">Aguarde a atualização da lista antes de salvar.</p>}
        {fechado && <p role="alert">Consórcios encerrados não podem ser alterados.</p>}
        <fieldset disabled={ocupado || carregando || Boolean(erroCarga) || fechado} className="space-y-6 disabled:opacity-70">
          <section className="space-y-4"><h3 className="text-sm font-semibold">Participantes</h3>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Cliente" erro={campos.cliente_id}>{props => <select {...props} className={selectClass} value={clienteId} onChange={e => setClienteId(e.target.value)}><option value="">Selecione</option>{clientes.map(item => <option key={item.id} value={item.id}>{item.nome}</option>)}</select>}</Field>
              <Field label="Vendedor" erro={campos.vendedor}>{props => vendedorLogado ? <Input {...props} readOnly value="Em seu próprio nome" /> : <select {...props} className={selectClass} value={vendedor} onChange={e => setVendedor(e.target.value)}><option value="">Selecione</option>{atualForaDaLista && <option value={cota.vendedor!}>{cota.vendedor} · atual</option>}{vendedores.map(item => <option key={item.id} value={item.nome}>{item.nome}</option>)}</select>}</Field>
            </div>
            {!cadastroRapido ? <Button variant="outline" size="sm" onClick={() => setCadastroRapido(true)}>Cadastrar cliente rápido</Button> : <div className="bg-muted/30 space-y-4 rounded-lg border p-4">
              <p className="text-sm font-semibold">Cadastro rápido de cliente</p>
              {erroCliente && <p role="alert" className="text-destructive">{erroCliente}</p>}
              <ClienteForm dados={novoCliente} onChange={setNovoCliente} erros={errosCliente} compacto />
              <div className="flex justify-end gap-2"><Button variant="outline" onClick={() => setCadastroRapido(false)}>Fechar cadastro</Button><Button onClick={salvarClienteRapido}>{salvandoCliente ? "Salvando…" : "Salvar cliente"}</Button></div>
            </div>}
          </section>
          <section className="space-y-4"><h3 className="text-sm font-semibold">Dados da cota</h3>
            <Field label="Administradora" dica="Mostra só os grupos desta administradora parceira.">{props => <select {...props} className={selectClass} value={administradoraId} onChange={e => escolherAdministradora(e.target.value)}><option value="">Todas as administradoras ativas</option>{opcoesAdministradora.map(item => <option key={item.id} value={item.id}>{item.nome}</option>)}</select>}</Field>
            <Field label="Grupo" erro={campos.grupo} dica={!carregando && !erroCarga && gruposDisponiveis.length === 0 ? "Nenhum grupo com administradora ativa. Peça ao administrador para vincular em Configurações." : undefined}>{props => <select {...props} className={selectClass} value={grupo} onChange={e => escolherGrupo(e.target.value)}><option value="">Selecione</option>{gruposDisponiveis.map(item => <option key={item.codigo} value={item.codigo}>{item.codigo} · {item.descricao}</option>)}</select>}</Field>
            {grupoSelecionado && <div className="bg-muted/40 rounded-lg border p-3 text-sm"><p>Administradora: {grupo === cota?.grupo ? cota.administradora : grupoSelecionado.administradora ?? "não vinculada"}</p><p>Limite: {moeda(grupoSelecionado.limite_carta)}</p><p>Administração: {grupoSelecionado.taxa_administracao}% · Reserva: {grupoSelecionado.fundo_reserva}% · Seguro: {grupoSelecionado.seguro}%</p></div>}
            <Field label="Data de adesão" erro={campos.data_adesao}>{props => <Input {...props} type="date" min={cota ? undefined : hojeISO()} value={dataAdesao} onChange={e => setDataAdesao(e.target.value)} />}</Field>
            <Field label="Vencimento da 1ª parcela" erro={campos.vencimento_primeira_parcela} dica={prazoPrimeiraParcela !== null ? `Da adesão até ${prazoPrimeiraParcela} dias depois. Em branco, vence na adesão.` : undefined}>{props => <Input {...props} type="date" disabled={cotaConfirmada} min={dataAdesao} max={prazoPrimeiraParcela !== null && dataAdesao ? somarDiasISO(dataAdesao, prazoPrimeiraParcela) : undefined} value={vencimento} onChange={e => setVencimento(e.target.value)} />}</Field>
          </section>
          <section className="space-y-4"><h3 className="text-sm font-semibold">Plano financeiro</h3><div className="grid gap-4 sm:grid-cols-2">
            <Field label="Valor da carta" erro={campos.valor_carta}>{props => <Input {...props} inputMode="numeric" value={valorCarta} onChange={e => setValorCarta(mascaraMoeda(e.target.value))} />}</Field>
            <p className="text-sm text-muted-foreground">Carta mínima: R$ 10.000,00. Cotas históricas abaixo desse valor podem ser mantidas sem alterar a carta.</p>
            <Field label="Parcelas" erro={campos.parcelas}>{props => <select {...props} className={selectClass} value={parcelas} onChange={e => setParcelas(e.target.value)}><option value="">Selecione</option>{PARCELAS.map(item => <option key={item} value={item}>{item} parcelas</option>)}</select>}</Field>
          </div>{totalPrevisto > 0 && Number(parcelas) > 0 && <div className="bg-primary/5 rounded-lg border p-4"><p className="text-sm font-medium">{preservarPlano ? "Plano registrado" : "Prévia estimada do plano"}: {moeda(totalPrevisto)}</p><p className="text-sm">{parcelas}x de {moeda(parcelaPrevista)}</p><p className="text-muted-foreground mt-2 text-xs">{preservarPlano ? "Taxas e valores registrados são preservados enquanto carta, grupo e parcelas não mudarem." : "Os valores confirmados serão calculados pelo servidor ao salvar."}</p></div>}
            {parcelaPrevista > 0 && !cotaConfirmada && <ResumoPrimeiraParcela primeira={preservarPlano ? cota.primeira_parcela_com_desconto : primeiraParcelaEstimada(parcelaPrevista, descontoPrevisto)} demais={parcelaPrevista} desconto={descontoPrevisto} instituicao="administradora" vencimento={vencimento || dataAdesao} estimativa={!preservarPlano} vencida={Boolean(preservarPlano && !vencimentoAlterado && cota.em_atraso)} />}</section>
          <section className="space-y-4"><h3 className="text-sm font-semibold">Situação e lance</h3><div className="grid gap-4 sm:grid-cols-2">
            <Field label="Status" erro={campos.status}>{props => <select {...props} className={selectClass} value={status} onChange={e => setStatus(e.target.value as StatusConsorcioEditavel)}>{(cota ? statusPermitidos(cota.status) : STATUS_INICIAIS).map(item => <option key={item} value={item}>{ROTULO_STATUS[item]}</option>)}</select>}</Field>
            <Field label="Tipo de lance" erro={campos.tipo_lance}>{props => <select {...props} className={selectClass} value={tipoLance} onChange={e => { setTipoLance(e.target.value as ConsorcioDTO["tipo_lance"]); if (e.target.value === "sem_lance") setValorLance("") }}>{Object.entries(ROTULO_TIPO_LANCE).map(([valor, rotulo]) => <option key={valor} value={valor}>{rotulo}</option>)}</select>}</Field>
          </div>
            {historicoForaDaFaixa && <p role="alert" className="text-sm text-destructive">Lance registrado: {cota.percentual_lance}% · {moeda(cota.valor_lance ?? 0)}. Está fora da faixa vigente ({limites.lance_fixo_minimo}% a {limites.lance_fixo_maximo}%). Nenhum valor foi ajustado automaticamente; o servidor pode recusar a edição ou mudança de status.</p>}
            {fixoHistorico && <p role="status" className="text-sm text-muted-foreground">Percentual original não registrado. Lance histórico: {moeda(cota.valor_lance ?? 0)}. Deixe o percentual vazio para preservar esse valor, mantendo carta e grupo. Informar um percentual recalcula o lance no servidor.</p>}
            {tipoLance === "fixo" && <><Field label="Percentual do lance fixo (%)" erro={campos.percentual_lance}>{props => <Input {...props} inputMode="decimal" value={percentualLance} onChange={e => setPercentualLance(e.target.value)} />}</Field>{limites && <p className="text-sm text-muted-foreground">Faixa vigente: {limites.lance_fixo_minimo}% a {limites.lance_fixo_maximo}%. {grupoSelecionado && `Padrão do grupo: ${grupoSelecionado.lance_fixo_percentual}%.`}</p>}{Number.isFinite(previaPercentual(carta, percentual)) && <p className="text-sm">Prévia do lance: {moeda(previaPercentual(carta, percentual))}</p>}</>}
            {(tipoLance === "livre" || tipoLance === "embutido") && <Field label="Valor do lance" erro={campos.valor_lance}>{props => <Input {...props} inputMode="numeric" value={valorLance} onChange={e => setValorLance(mascaraMoeda(e.target.value))} />}</Field>}
            {tipoLance === "embutido" && Number.isFinite(tetoEmbutido) && <p className="text-sm">Teto efetivo: {tetoEmbutido}% da carta ({moeda(previaPercentual(carta, tetoEmbutido))}). O lance sai da carta; o plano continua sobre a carta integral.</p>}
            {Number.isFinite(creditoPrevisto) && <p className="text-sm font-medium">Prévia do crédito líquido: {moeda(creditoPrevisto)}. Valores definitivos calculados pelo servidor ao salvar.</p>}
          </section>
        </fieldset>
      </div>
      <SheetFooter className="border-t"><Button variant="outline" disabled={ocupado} onClick={() => onOpenChange(false)}>Fechar</Button><Button disabled={ocupado || carregando || Boolean(erroCarga) || fechado || edicaoObsoleta || aguardandoLista} onClick={salvar}>{salvando ? "Salvando…" : cota ? "Salvar alterações" : "Cadastrar consórcio"}</Button></SheetFooter>
    </SheetContent>
  </Sheet>
}
