import { useCallback, useEffect, useMemo, useState } from "react"
import {
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
  BookmarkCheck,
  BookmarkX,
  Car,
  ChevronDown,
  Columns3,
  Eye,
  Filter,
  MoreHorizontal,
  Pencil,
  Plus,
  Receipt,
  Rows3,
  Search,
  Trash2,
  X,
} from "lucide-react"
import { toast } from "sonner"

import {
  ApiError,
  reservasApi,
  veiculosApi,
  type FiltroVeiculos,
  type ListaVeiculosDTO,
  type ReservaDTO,
  type VeiculoDTO,
} from "@/api"
import { useApp } from "@/app-context"
import { useAuth } from "@/auth-context"
import { useVendas } from "@/features/vendas/vendas-context"
import { EmptyState } from "@/components/empty-state"
import { Segmented } from "@/components/segmented"
import { StatusBadge } from "@/components/status-badge"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/components/ui/popover"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select"
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table"
import { CorSwatch, VeiculoTile } from "@/components/veiculo-tile"
import {
  diasDesde,
  moeda,
  moedaCompacta,
  moedaCurta,
  numero,
  paraNumero,
} from "@/lib/format"
import { ROTULO_STATUS } from "@/lib/opcoes"
import { cn } from "@/lib/utils"

import { CancelarReservaDialog } from "./cancelar-reserva-dialog"
import { ExcluirDialog } from "./excluir-dialog"
import { QuadroView } from "./quadro-view"
import { ReservaDialog } from "./reserva-dialog"
import { textoVencimento } from "./reserva-helpers"
import { VeiculoDetalhesSheet } from "./veiculo-detalhes-sheet"
import { VeiculoSheet } from "./veiculo-sheet"

type Veiculo = VeiculoDTO
type Status = VeiculoDTO["status"]

type Filtros = {
  busca: string
  status: Status | "todos"
  marca: string
  precoMin: number | null
  precoMax: number | null
}

type Visao = "tabela" | "quadro"
type ChaveOrdem =
  | "veiculo"
  | "ano"
  | "quilometragem"
  | "preco"
  | "status"
  | "dias"

type Ordem = {
  chave: ChaveOrdem
  dir: "asc" | "desc"
}

const filtrosVazios: Filtros = {
  busca: "",
  status: "todos",
  marca: "",
  precoMin: null,
  precoMax: null,
}

const ABAS: { valor: Status | "todos"; rotulo: string }[] = [
  { valor: "todos", rotulo: "Todos" },
  { valor: "disponivel", rotulo: "Disponíveis" },
  { valor: "reservado", rotulo: "Reservados" },
  { valor: "vendido", rotulo: "Vendidos" },
]

const listaVazia: ListaVeiculosDTO = {
  itens: [],
  total: 0,
  resumo: {
    valor_em_estoque: 0,
    por_status: {
      disponivel: 0,
      reservado: 0,
      vendido: 0,
    },
  },
}

function FiltroPreco({
  filtros,
  setFiltros,
}: {
  filtros: Filtros
  setFiltros: React.Dispatch<React.SetStateAction<Filtros>>
}) {
  const [min, setMin] = useState("")
  const [max, setMax] = useState("")
  const [aberto, setAberto] = useState(false)

  const ativo =
    filtros.precoMin !== null || filtros.precoMax !== null

  useEffect(() => {
    if (aberto) {
      setMin(
        filtros.precoMin !== null
          ? String(filtros.precoMin)
          : "",
      )
      setMax(
        filtros.precoMax !== null
          ? String(filtros.precoMax)
          : "",
      )
    }
  }, [aberto, filtros.precoMin, filtros.precoMax])

  const rotulo = ativo
    ? `${filtros.precoMin !== null ? moedaCompacta(filtros.precoMin) : "até"}${
        filtros.precoMin !== null && filtros.precoMax !== null
          ? " – "
          : " "
      }${
        filtros.precoMax !== null
          ? moedaCompacta(filtros.precoMax)
          : filtros.precoMin !== null
            ? "ou mais"
            : ""
      }`
    : "Preço"

  const aplicar = (e: React.FormEvent) => {
    e.preventDefault()

    setFiltros((f) => ({
      ...f,
      precoMin: paraNumero(min),
      precoMax: paraNumero(max),
    }))

    setAberto(false)
  }

  return (
    <Popover open={aberto} onOpenChange={setAberto}>
      <PopoverTrigger asChild>
        <Button
          variant="outline"
          size="sm"
          className={cn(
            "h-8 gap-1.5",
            ativo &&
              "border-primary/40 bg-primary/5 text-primary",
          )}
        >
          {rotulo}
          <ChevronDown className="size-3.5 opacity-60" />
        </Button>
      </PopoverTrigger>

      <PopoverContent
        align="start"
        className="glass shadow-pop w-72 rounded-xl border-0 p-4"
      >
        <form onSubmit={aplicar} className="space-y-3">
          <p className="text-[13px] font-semibold">
            Faixa de preço
          </p>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label
                htmlFor="preco-min"
                className="text-[12px]"
              >
                Mínimo
              </Label>

              <Input
                id="preco-min"
                inputMode="numeric"
                className="tabular h-8"
                placeholder="0"
                value={min}
                onChange={(e) =>
                  setMin(e.target.value.replace(/\D/g, ""))
                }
              />
            </div>

            <div className="space-y-1.5">
              <Label
                htmlFor="preco-max"
                className="text-[12px]"
              >
                Máximo
              </Label>

              <Input
                id="preco-max"
                inputMode="numeric"
                className="tabular h-8"
                placeholder="Sem limite"
                value={max}
                onChange={(e) =>
                  setMax(e.target.value.replace(/\D/g, ""))
                }
              />
            </div>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {[
              ["até 60 mil", "", "60000"],
              ["60 a 100 mil", "60000", "100000"],
              ["100 mil+", "100000", ""],
            ].map(([rotuloAtalho, minimo, maximo]) => (
              <button
                key={rotuloAtalho}
                type="button"
                onClick={() => {
                  setMin(minimo)
                  setMax(maximo)
                }}
                className="bg-secondary hover:bg-accent rounded-full px-2 py-0.5 text-[11.5px] transition-colors"
              >
                {rotuloAtalho}
              </button>
            ))}
          </div>

          <div className="flex justify-between gap-2 pt-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => {
                setFiltros((f) => ({
                  ...f,
                  precoMin: null,
                  precoMax: null,
                }))
                setAberto(false)
              }}
            >
              Limpar
            </Button>

            <Button type="submit" size="sm">
              Aplicar
            </Button>
          </div>
        </form>
      </PopoverContent>
    </Popover>
  )
}

function CabecalhoOrdenavel({
  chave,
  ordem,
  setOrdem,
  children,
  className,
}: {
  chave: ChaveOrdem
  ordem: Ordem
  setOrdem: (o: Ordem) => void
  children: React.ReactNode
  className?: string
}) {
  const ativo = ordem.chave === chave
  const Icone = !ativo
    ? ArrowUpDown
    : ordem.dir === "asc"
      ? ArrowUp
      : ArrowDown

  return (
    <TableHead className={cn("h-10", className)}>
      <button
        type="button"
        onClick={() =>
          setOrdem({
            chave,
            dir:
              ativo && ordem.dir === "asc"
                ? "desc"
                : "asc",
          })
        }
        className={cn(
          "hover:text-foreground -mx-1 inline-flex items-center gap-1 rounded px-1 text-[12px] font-medium transition-colors",
          ativo
            ? "text-foreground"
            : "text-muted-foreground",
        )}
        aria-sort={
          ativo
            ? ordem.dir === "asc"
              ? "ascending"
              : "descending"
            : "none"
        }
      >
        {children}
        <Icone
          className={cn(
            "size-3",
            !ativo && "opacity-50",
          )}
        />
      </button>
    </TableHead>
  )
}

export function EstoquePage() {
  const { revisao: revisaoVendas } = useVendas()
  const { usuario } = useAuth()
  const {
    novoVeiculo,
    setNovoVeiculo,
    buscaEstoque,
    setBuscaEstoque,
    setVenda,
    setVendaVeiculoId,
  } = useApp()

  const podeGerenciarEstoque =
    usuario?.perfil === "admin" ||
    usuario?.perfil === "gerente"
  const perfilVendedor = usuario?.perfil === "vendedor"

  const [filtros, setFiltros] =
    useState<Filtros>(filtrosVazios)

  const [visao, setVisao] =
    useState<Visao>("tabela")

  const [ordem, setOrdem] = useState<Ordem>({
    chave: "dias",
    dir: "asc",
  })

  const [dados, setDados] =
    useState<ListaVeiculosDTO>(listaVazia)

  const [resumo, setResumo] =
    useState<ListaVeiculosDTO>(listaVazia)

  const [marcas, setMarcas] = useState<string[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erroCarregamento, setErroCarregamento] =
    useState<string | null>(null)

  const [versaoDados, setVersaoDados] = useState(0)

  const [editando, setEditando] =
    useState<Veiculo | null>(null)

  const [visualizando, setVisualizando] =
    useState<Veiculo | null>(null)

  const [excluindo, setExcluindo] =
    useState<Veiculo | null>(null)

  const [statusNovo, setStatusNovo] =
    useState<Status>("disponivel")

  const [reservando, setReservando] =
    useState<Veiculo | null>(null)

  const [cancelandoReserva, setCancelandoReserva] =
    useState<ReservaDTO | null>(null)

  // Reservas ativas visíveis para o perfil (o vendedor recebe só as próprias).
  const [reservas, setReservas] = useState<Map<number, ReservaDTO>>(() => new Map())

  useEffect(() => {
    if (buscaEstoque) {
      setFiltros((f) => ({
        ...f,
        busca: buscaEstoque,
        status: "todos",
      }))
      setBuscaEstoque("")
    }
  }, [buscaEstoque, setBuscaEstoque])

  useEffect(() => {
    let ativo = true

    const carregarMarcas = async () => {
      try {
        const resposta = await veiculosApi.marcas()

        if (ativo) {
          setMarcas(resposta)
        }
      } catch (erro) {
        if (!ativo) return

        const mensagem =
          erro instanceof ApiError
            ? erro.message
            : "Não foi possível carregar as marcas."

        toast.error("Não foi possível carregar as marcas", {
          description: mensagem,
        })
      }
    }

    void carregarMarcas()

    return () => {
      ativo = false
    }
  }, [versaoDados])

  const filtroApi = useMemo<FiltroVeiculos>(
    () => ({
      busca: filtros.busca.trim() || undefined,
      status:
        filtros.status === "todos"
          ? undefined
          : filtros.status,
      marca: filtros.marca || undefined,
      preco_min: filtros.precoMin ?? undefined,
      preco_max: filtros.precoMax ?? undefined,
      ordem: ordem.chave,
      dir: ordem.dir,
    }),
    [filtros, ordem],
  )

  const filtroResumo = useMemo<FiltroVeiculos>(
    () => ({
      busca: filtros.busca.trim() || undefined,
      marca: filtros.marca || undefined,
      preco_min: filtros.precoMin ?? undefined,
      preco_max: filtros.precoMax ?? undefined,
    }),
    [
      filtros.busca,
      filtros.marca,
      filtros.precoMin,
      filtros.precoMax,
    ],
  )

  useEffect(() => {
    const controller = new AbortController()

    const carregar = async () => {
      setCarregando(true)
      setErroCarregamento(null)

      // Reservas antes dos veículos, em sequência: as duas leituras expiram as vencidas (docs/contrato-de-api.md,
      // Expiração), cada uma com o "hoje" do momento em que roda. Lendo os veículos depois, um carro
      // nunca vem reservado sem a reserva na lista, nem na virada do dia. Em paralelo, os veículos
      // podiam ser lidos antes da meia-noite e as reservas depois: o carro apareceria reservado sem
      // dados (para o vendedor, "de outro vendedor", sem a ação de vender) até a próxima carga.
      try {
        const ativas = await reservasApi.listar({ status: "ativa" }, controller.signal)
        if (controller.signal.aborted) return
        setReservas(new Map(ativas.map((r) => [r.veiculo.id, r])))
      } catch (erro) {
        if (controller.signal.aborted) return
        // Sem as reservas o Estoque continua utilizável; o cartão avisa que os dados não vieram.
        setReservas(new Map())
        toast.error("Não foi possível carregar as reservas", {
          description: erro instanceof Error ? erro.message : undefined,
        })
      }

      try {
        const [lista, listaResumo] = await Promise.all([
          veiculosApi.listar(
            filtroApi,
            controller.signal,
          ),
          veiculosApi.listar(
            filtroResumo,
            controller.signal,
          ),
        ])

        if (controller.signal.aborted) return

        setDados(lista)
        setResumo(listaResumo)
      } catch (erro) {
        if (controller.signal.aborted) return

        const mensagem =
          erro instanceof ApiError
            ? erro.message
            : "Não foi possível carregar o estoque."

        setErroCarregamento(mensagem)

        toast.error("Não foi possível carregar o estoque", {
          description: mensagem,
        })
      } finally {
        if (!controller.signal.aborted) {
          setCarregando(false)
        }
      }
    }

    void carregar()

    return () => controller.abort()
  }, [filtroApi, filtroResumo, versaoDados, revisaoVendas])

  const recarregar = useCallback(() => {
    setVersaoDados((versao) => versao + 1)
  }, [])

  const lista = dados.itens
  const total = dados.total

  const contagem = (status: Status | "todos") => {
    if (status === "todos") {
      return resumo.total
    }

    return resumo.resumo.por_status[status] ?? 0
  }

  const filtroAtivo =
    filtros.busca !== "" ||
    filtros.status !== "todos" ||
    filtros.marca !== "" ||
    filtros.precoMin !== null ||
    filtros.precoMax !== null

  const valorFiltrado = lista
    .filter((veiculo) => veiculo.status !== "vendido")
    .reduce(
      (soma, veiculo) => soma + veiculo.preco,
      0,
    )

  const vender = (veiculo: Veiculo) => {
    setVendaVeiculoId(veiculo.id)
    setVenda(true)
  }

  const sheetAberto =
    podeGerenciarEstoque &&
    (novoVeiculo || editando !== null)

  const fecharSheet = (aberto: boolean) => {
    if (!aberto) {
      setNovoVeiculo(false)
      setEditando(null)
      setStatusNovo("disponivel")
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <div className="relative min-w-52 flex-1 sm:max-w-72">
          <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />

          <Input
            value={filtros.busca}
            onChange={(e) =>
              setFiltros((f) => ({
                ...f,
                busca: e.target.value,
              }))
            }
            placeholder="Marca, modelo ou placa"
            aria-label="Buscar veículo"
            className="bg-card h-8 rounded-[8px] pl-8 text-[13px]"
          />

          {filtros.busca && (
            <button
              type="button"
              aria-label="Limpar busca"
              onClick={() =>
                setFiltros((f) => ({
                  ...f,
                  busca: "",
                }))
              }
              className="text-muted-foreground hover:text-foreground absolute top-1/2 right-2 -translate-y-1/2"
            >
              <X className="size-3.5" />
            </button>
          )}
        </div>

        <Segmented
          aria-label="Filtrar por status"
          valor={filtros.status}
          onChange={(status) =>
            setFiltros((f) => ({
              ...f,
              status,
            }))
          }
          opcoes={ABAS.map((aba) => ({
            valor: aba.valor,
            rotulo: aba.rotulo,
            contagem: contagem(aba.valor),
          }))}
        />

        <Select
          value={filtros.marca || "todas"}
          onValueChange={(marca) =>
            setFiltros((f) => ({
              ...f,
              marca:
                marca === "todas"
                  ? ""
                  : marca,
            }))
          }
        >
          <SelectTrigger
            size="sm"
            aria-label="Filtrar por marca"
            className={cn(
              "bg-card h-8 min-w-32 text-[13px]",
              filtros.marca &&
                "border-primary/40 bg-primary/5 text-primary",
            )}
          >
            <SelectValue />
          </SelectTrigger>

          <SelectContent className="glass shadow-pop">
            <SelectItem value="todas">
              Todas as marcas
            </SelectItem>

            {marcas.map((marca) => (
              <SelectItem
                key={marca}
                value={marca}
              >
                {marca}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <FiltroPreco
          filtros={filtros}
          setFiltros={setFiltros}
        />

        {filtroAtivo && (
          <Button
            variant="ghost"
            size="sm"
            className="text-muted-foreground h-8"
            onClick={() =>
              setFiltros(filtrosVazios)
            }
          >
            <X className="size-3.5" />
            Limpar
          </Button>
        )}

        <div className="ml-auto flex items-center gap-2">
          <Segmented
            aria-label="Visualização"
            valor={visao}
            onChange={setVisao}
            opcoes={[
              {
                valor: "tabela",
                rotulo: "Tabela",
                icone: Rows3,
              },
              {
                valor: "quadro",
                rotulo: "Quadro",
                icone: Columns3,
              },
            ]}
          />

          {podeGerenciarEstoque && (
            <Button
              size="sm"
              className="h-8"
              onClick={() => {
                setEditando(null)
                setStatusNovo("disponivel")
                setNovoVeiculo(true)
              }}
            >
              <Plus className="size-4" />
              Cadastrar veículo
            </Button>
          )}
        </div>
      </div>

      <p className="text-muted-foreground flex flex-wrap items-center gap-x-1.5 text-[12.5px]">
        <span className="tabular text-foreground font-medium">
          {lista.length}{" "}
          {lista.length === 1
            ? "veículo"
            : "veículos"}
        </span>

        {filtroAtivo && <span>de {total}</span>}

        <span aria-hidden>·</span>

        <span>
          <span className="tabular text-foreground font-medium">
            {moedaCurta(valorFiltrado)}
          </span>{" "}
          em estoque{" "}
          {filtroAtivo ? "nesta seleção" : ""}
        </span>
      </p>

      {carregando ? (
        <div className="bg-card shadow-card rounded-xl px-6 py-14 text-center">
          <p className="text-muted-foreground text-[13px]">
            Carregando estoque...
          </p>
        </div>
      ) : erroCarregamento ? (
        <div className="bg-card shadow-card rounded-xl">
          <EmptyState
            icone={Car}
            titulo="Não foi possível carregar o estoque"
            descricao={erroCarregamento}
            acao={
              <Button
                variant="outline"
                size="sm"
                onClick={recarregar}
              >
                Tentar novamente
              </Button>
            }
          />
        </div>
      ) : lista.length === 0 ? (
        <div className="bg-card shadow-card rounded-xl">
          <EmptyState
            icone={filtroAtivo ? Filter : Car}
            titulo={
              filtroAtivo
                ? "Nenhum veículo com estes filtros"
                : "Nenhum veículo cadastrado"
            }
            descricao={
              filtroAtivo
                ? "Ajuste a busca, o status, a marca ou a faixa de preço."
                : "Cadastre o primeiro veículo para começar a controlar o estoque."
            }
            acao={
              filtroAtivo ? (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() =>
                    setFiltros(filtrosVazios)
                  }
                >
                  Limpar filtros
                </Button>
              ) : podeGerenciarEstoque ? (
                <Button
                  size="sm"
                  onClick={() =>
                    setNovoVeiculo(true)
                  }
                >
                  <Plus className="size-4" />
                  Cadastrar veículo
                </Button>
              ) : undefined
            }
          />
        </div>
      ) : visao === "quadro" ? (
        <QuadroView
          veiculos={lista}
          podeGerenciarEstoque={podeGerenciarEstoque}
          onNovo={(status) => {
            if (!podeGerenciarEstoque) return

            setStatusNovo(status)
            setNovoVeiculo(true)
          }}
          onEditar={(veiculo) => {
            if (!podeGerenciarEstoque) return

            setEditando(veiculo)
          }}
          onExcluir={(veiculo) => {
            if (!podeGerenciarEstoque) return

            setExcluindo(veiculo)
          }}
          onVender={vender}
          reservas={reservas}
          perfilVendedor={perfilVendedor}
          onReservar={setReservando}
          onCancelarReserva={setCancelandoReserva}
        />
      ) : (
        <div className="bg-card shadow-card overflow-hidden rounded-xl">
          <div className="scroll-mac overflow-x-auto">
            <Table className="text-[13px]">
              <TableHeader>
                <TableRow className="bg-muted/40 hover:bg-muted/40 dark:bg-white/3">
                  <CabecalhoOrdenavel
                    chave="veiculo"
                    ordem={ordem}
                    setOrdem={setOrdem}
                    className="pl-4"
                  >
                    Veículo
                  </CabecalhoOrdenavel>

                  <CabecalhoOrdenavel
                    chave="ano"
                    ordem={ordem}
                    setOrdem={setOrdem}
                  >
                    Ano
                  </CabecalhoOrdenavel>

                  <TableHead className="text-muted-foreground h-10 text-[12px] font-medium">
                    Cor
                  </TableHead>

                  <CabecalhoOrdenavel
                    chave="quilometragem"
                    ordem={ordem}
                    setOrdem={setOrdem}
                    className="text-right"
                  >
                    Km
                  </CabecalhoOrdenavel>

                  <CabecalhoOrdenavel
                    chave="preco"
                    ordem={ordem}
                    setOrdem={setOrdem}
                    className="text-right"
                  >
                    Preço
                  </CabecalhoOrdenavel>

                  <CabecalhoOrdenavel
                    chave="status"
                    ordem={ordem}
                    setOrdem={setOrdem}
                  >
                    Status
                  </CabecalhoOrdenavel>

                  <CabecalhoOrdenavel
                    chave="dias"
                    ordem={ordem}
                    setOrdem={setOrdem}
                    className="text-right"
                  >
                    Em estoque
                  </CabecalhoOrdenavel>

                  <TableHead className="w-12" />
                </TableRow>
              </TableHeader>

              <TableBody>
                {lista.map((veiculo) => {
                  const dias =
                    veiculo.dias_em_estoque ??
                    diasDesde(veiculo.criado_em.slice(0, 10))

                  const reserva =
                    veiculo.status === "reservado"
                      ? reservas.get(veiculo.id)
                      : undefined
                  const deOutroVendedor =
                    perfilVendedor &&
                    veiculo.status === "reservado" &&
                    !reserva

                  const parado =
                    veiculo.status !== "vendido" &&
                    dias >= 60

                  return (
                    <TableRow
                      key={veiculo.id}
                      className="group cursor-default"
                      onDoubleClick={() =>
                        podeGerenciarEstoque &&
                        setEditando(veiculo)
                      }
                    >
                      <TableCell className="py-2.5 pl-4">
                        <div className="flex items-center gap-3">
                          <VeiculoTile
                            marca={veiculo.marca}
                            cor={veiculo.cor}
                            size="sm"
                          />

                          <div className="min-w-0 leading-tight">
                            <p className="truncate font-medium">
                              {veiculo.marca}{" "}
                              {veiculo.modelo}
                            </p>

                            <p className="text-muted-foreground font-mono text-[11px] tracking-[0.06em]">
                              {veiculo.placa || (
                                <span className="font-sans tracking-normal italic">
                                  sem placa
                                </span>
                              )}
                            </p>
                          </div>
                        </div>
                      </TableCell>

                      <TableCell className="tabular">
                        {veiculo.ano}
                      </TableCell>

                      <TableCell>
                        <span className="inline-flex items-center gap-1.5">
                          <CorSwatch
                            cor={veiculo.cor}
                          />
                          {veiculo.cor}
                        </span>
                      </TableCell>

                      <TableCell className="tabular text-right">
                        {numero(
                          veiculo.quilometragem,
                        )}
                      </TableCell>

                      <TableCell className="tabular text-right font-medium">
                        {moeda(veiculo.preco)}
                      </TableCell>

                      <TableCell>
                        <StatusBadge
                          status={veiculo.status}
                        />
                        {reserva && (
                          <p className="text-muted-foreground mt-1 text-[11.5px] whitespace-nowrap">
                            {textoVencimento(reserva.dias_restantes)}
                          </p>
                        )}
                      </TableCell>

                      <TableCell
                        className={cn(
                          "tabular text-right",
                          parado
                            ? "text-warning-foreground font-medium"
                            : "text-muted-foreground",
                        )}
                      >
                        {dias}{" "}
                        {dias === 1 ? "dia" : "dias"}
                      </TableCell>

                      <TableCell className="pr-3 text-right">
                        <DropdownMenu>
                          <DropdownMenuTrigger asChild>
                            <Button
                              variant="ghost"
                              size="icon-sm"
                              aria-label={`Ações de ${veiculo.marca} ${veiculo.modelo}`}
                              className="text-muted-foreground"
                            >
                              <MoreHorizontal className="size-4" />
                            </Button>
                          </DropdownMenuTrigger>

                          <DropdownMenuContent
                            align="end"
                            className="glass shadow-pop min-w-44"
                          >
                            <DropdownMenuItem
                              onClick={() =>
                                setVisualizando(
                                  veiculo,
                                )
                              }
                            >
                              <Eye />
                              Visualizar detalhes
                            </DropdownMenuItem>

                            {podeGerenciarEstoque && (
                              <DropdownMenuItem
                                onClick={() =>
                                  setEditando(
                                    veiculo,
                                  )
                                }
                              >
                                <Pencil />
                                Editar
                              </DropdownMenuItem>
                            )}

                            {veiculo.status === "disponivel" && (
                              <DropdownMenuItem
                                onClick={() =>
                                  setReservando(veiculo)
                                }
                              >
                                <BookmarkCheck />
                                Reservar
                              </DropdownMenuItem>
                            )}

                            {reserva && (
                              <DropdownMenuItem
                                onClick={() =>
                                  setCancelandoReserva(reserva)
                                }
                              >
                                <BookmarkX />
                                Cancelar reserva
                              </DropdownMenuItem>
                            )}

                            {veiculo.status !==
                              "vendido" && !deOutroVendedor && (
                              <DropdownMenuItem
                                onClick={() =>
                                  vender(veiculo)
                                }
                              >
                                <Receipt />
                                Registrar venda
                              </DropdownMenuItem>
                            )}

                            {podeGerenciarEstoque && (
                              <>
                                <DropdownMenuSeparator />

                                <DropdownMenuItem
                                  variant="destructive"
                                  onClick={() =>
                                    setExcluindo(
                                      veiculo,
                                    )
                                  }
                                >
                                  <Trash2 />
                                  Excluir
                                </DropdownMenuItem>
                              </>
                            )}
                          </DropdownMenuContent>
                        </DropdownMenu>
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            </Table>
          </div>

          <div className="text-muted-foreground flex items-center justify-between border-t px-4 py-2 text-[12px]">
            <span>
              {podeGerenciarEstoque
                ? "Clique duas vezes em uma linha para editar."
                : "Consulte os veículos disponíveis e registre vendas."}
            </span>

            <span>
              {Object.entries(ROTULO_STATUS).map(
                ([status, rotulo]) => (
                  <span
                    key={status}
                    className="ml-3"
                  >
                    <span className="tabular text-foreground font-medium">
                      {contagem(status as Status)}
                    </span>{" "}
                    {rotulo.toLowerCase()}
                  </span>
                ),
              )}
            </span>
          </div>
        </div>
      )}

      {podeGerenciarEstoque && (
        <VeiculoSheet
          aberto={sheetAberto}
          onOpenChange={fecharSheet}
          veiculo={editando}
          statusInicial={statusNovo}
          onSalvo={recarregar}
        />
      )}

      <VeiculoDetalhesSheet
        aberto={visualizando !== null}
        onOpenChange={(aberto) => {
          if (!aberto) {
            setVisualizando(null)
          }
        }}
        veiculo={visualizando}
        onEditar={
          podeGerenciarEstoque
            ? (veiculo) => {
                setVisualizando(null)
                setEditando(veiculo)
              }
            : undefined
        }
        onRegistrarVenda={(veiculo) => {
          setVisualizando(null)
          vender(veiculo)
        }}
        reserva={visualizando ? reservas.get(visualizando.id) : undefined}
        reservaDeOutroVendedor={perfilVendedor && visualizando?.status === "reservado" && !reservas.has(visualizando.id)}
        onReservar={setReservando}
        onCancelarReserva={setCancelandoReserva}
      />

      <ReservaDialog
        veiculo={reservando}
        onOpenChange={(aberto) => {
          if (!aberto) setReservando(null)
        }}
        onReservado={recarregar}
      />

      <CancelarReservaDialog
        reserva={cancelandoReserva}
        onOpenChange={(aberto) => {
          if (!aberto) setCancelandoReserva(null)
        }}
        onCancelada={recarregar}
      />

      {podeGerenciarEstoque && (
        <ExcluirDialog
          veiculo={excluindo}
          onOpenChange={(aberto) => {
            if (!aberto) {
              setExcluindo(null)
            }
          }}
          onExcluido={recarregar}
        />
      )}
    </div>
  )
}
