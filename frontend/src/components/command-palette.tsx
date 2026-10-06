import { useEffect, useState } from "react"
import { veiculosApi, type VeiculoDTO } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import {
  Calculator,
  Car,
  Landmark,
  Moon,
  Plus,
  Receipt,
  Sun,
  UserPlus,
} from "lucide-react"

import {
  ROTAS,
  useApp,
  type Rota,
} from "@/app-context"

import { useAuth } from "@/auth-context"

import { StatusDot } from "@/components/status-badge"

import { useTheme } from "@/components/theme-provider"

import {
  CommandDialog,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
  CommandSeparator,
  CommandShortcut,
} from "@/components/ui/command"

import { ROTULO_STATUS } from "@/lib/opcoes"

import { moedaCurta } from "@/lib/format"

/**
 * Paleta ⌘K no estilo Spotlight: navegar, disparar ações e pular direto para
 * um veículo pelo nome ou pela placa.
 */
export function CommandPalette() {

  const {
    paleta,
    rotasPermitidas,
    setPaleta,
    navegar,
    setNovoVeiculo,
    setVenda,
    setNovoCliente,
    setNovoLancamento,
    setSimulador,
    setBuscaEstoque,
  } = useApp()

  const { usuario } = useAuth()

  const {
    temaResolvido,
    setTema,
  } = useTheme()

  const podeGerenciarEstoque =
    usuario?.perfil === "admin" ||
    usuario?.perfil === "gerente"

  const fechar = () => setPaleta(false)

  const ir = (r: Rota) => {
    navegar(r)
    fechar()
  }

  const rotasAtivas = (
    Object.keys(ROTAS) as Rota[]
  ).filter(
    (r) => rotasPermitidas.includes(r) && !ROTAS[r].emBreve
  )

  const [busca, setBusca] = useState("")
  const [tentativa, setTentativa] = useState(0)
  const [abertura, setAbertura] = useState({ paleta, geracao: 0 })
  const geracaoAbertura = abertura.paleta === paleta ? abertura.geracao : abertura.geracao + 1
  if (abertura.paleta !== paleta) setAbertura({ paleta, geracao: geracaoAbertura })
  const sessao = geracaoDaSessao()
  const identidade = JSON.stringify([geracaoAbertura, tentativa, sessao, usuario?.id, usuario?.perfil])
  const [resultado, setResultado] = useState<{ identidade: string; dados?: VeiculoDTO[]; erro?: string } | null>(null)
  useEffect(() => {
    if (!paleta) return
    const controller = new AbortController()
    const timer = setTimeout(() => {
      // A API filtra marca/modelo/placa separadamente. A paleta usa o texto
      // combinado (incluindo ano/status), filtrado pelo cmdk sobre a lista real.
      veiculosApi.listar(undefined, controller.signal).then(lista => {
        if (!controller.signal.aborted && pertenceASessaoAtual(sessao)) setResultado({ identidade, dados: lista.itens })
      }).catch((erro: unknown) => {
        if (!controller.signal.aborted && pertenceASessaoAtual(sessao)) setResultado({ identidade, erro: erro instanceof Error ? erro.message : "Não foi possível buscar os veículos." })
      })
    }, 200)
    return () => { clearTimeout(timer); controller.abort() }
  }, [identidade, paleta, sessao])
  const atual = resultado?.identidade === identidade
  const veiculos = atual ? resultado.dados ?? [] : []
  const erroVeiculos = atual ? resultado.erro : undefined

  return (
    <CommandDialog
      open={paleta}
      onOpenChange={setPaleta}
      title="Buscar e executar"
      description="Navegue entre telas, crie registros ou encontre um veículo"
      showCloseButton={false}
      className="glass shadow-pop top-[18%] translate-y-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[600px]"
    >
      <CommandInput
        value={busca}
        onValueChange={setBusca}
        placeholder="Buscar veículo, tela ou ação…"
        className="h-12 text-[15px]"
      />

      <CommandList className="scroll-mac max-h-[380px]">
        <CommandEmpty>
          Nada encontrado.
        </CommandEmpty>

        <CommandGroup heading="Ações">
          {podeGerenciarEstoque && (
            <CommandItem
              onSelect={() => {
                navegar("estoque")
                setNovoVeiculo(true)
                fechar()
              }}
            >
              <Plus />
              Cadastrar veículo
              <CommandShortcut>
                N
              </CommandShortcut>
            </CommandItem>
          )}

          <CommandItem
            onSelect={() => {
              navegar("vendas")
              setVenda(true)
              fechar()
            }}
          >
            <Receipt />
            Registrar venda
            <CommandShortcut>
              V
            </CommandShortcut>
          </CommandItem>

          <CommandItem
            onSelect={() => {
              navegar("clientes")
              setNovoCliente(true)
              fechar()
            }}
          >
            <UserPlus />
            Novo cliente
          </CommandItem>

          {rotasPermitidas.includes("financeiro") && <CommandItem
            onSelect={() => {
              navegar("financeiro")
              setNovoLancamento(true)
              fechar()
            }}
          >
            <Landmark />
            Novo lançamento no caixa
          </CommandItem>}

          {rotasPermitidas.includes("financeiro") && <CommandItem
            onSelect={() => {
              navegar("financeiro")
              setSimulador(true)
              fechar()
            }}
          >
            <Calculator />
            Simular financiamento
          </CommandItem>}

          <CommandItem
            onSelect={() => {
              setTema(
                temaResolvido === "dark"
                  ? "light"
                  : "dark"
              )
              fechar()
            }}
          >
            {temaResolvido === "dark" ? (
              <Sun />
            ) : (
              <Moon />
            )}

            {temaResolvido === "dark"
              ? "Tema claro"
              : "Tema escuro"}
          </CommandItem>
        </CommandGroup>

        <CommandSeparator />

        <CommandGroup heading="Ir para">
          {rotasAtivas.map((r) => {
            const Icone =
              ROTAS[r].icone

            return (
              <CommandItem
                key={r}
                value={`tela ${ROTAS[r].titulo}`}
                onSelect={() => ir(r)}
              >
                <Icone />

                {ROTAS[r].titulo}

                <span className="text-muted-foreground ml-auto text-xs">
                  {ROTAS[r].descricao}
                </span>
              </CommandItem>
            )
          })}
        </CommandGroup>

        <CommandSeparator />

        {!atual && paleta && <p role="status" className="p-3 text-sm">Carregando veículos...</p>}
        {erroVeiculos && <div role="alert" className="p-3 text-sm"><p>{erroVeiculos}</p><button type="button" onClick={() => setTentativa(atual => atual + 1)}>Tentar novamente</button></div>}
        {atual && !erroVeiculos && veiculos.length === 0 && <p role="status" className="p-3 text-sm">Nenhum veículo encontrado.</p>}
        <CommandGroup heading="Veículos">
          {veiculos.map((v) => (
            <CommandItem
              key={v.id}
              value={`${v.marca} ${v.modelo} ${v.placa} ${v.ano} ${ROTULO_STATUS[v.status]}`}
              onSelect={() => {
                setBuscaEstoque(
                  v.placa?.trim() || v.modelo
                )
                ir("estoque")
              }}
            >
              <Car />

              <span className="truncate">
                {v.marca} {v.modelo}
              </span>

              <span className="text-muted-foreground tabular text-xs">
                {v.ano}
              </span>

              <span className="ml-auto flex items-center gap-2 text-xs">
                <span className="tabular text-muted-foreground">
                  {moedaCurta(v.preco)}
                </span>

                <StatusDot
                  status={v.status}
                />
              </span>
            </CommandItem>
          ))}
        </CommandGroup>
      </CommandList>
    </CommandDialog>
  )
}
