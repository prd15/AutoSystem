import {
  BarChart3,
  Bell,
  PanelLeft,
  Plus,
  Car,
  ChevronLeft,
  ChevronRight,
  Handshake,
  Landmark,
  LayoutGrid,
  Receipt,
  Search,
  Settings,
  Users,
  Wallet,
} from "lucide-react"
import { interpolate } from "remotion"

import { cn } from "@/lib/utils"
import { Logo } from "./logo"

/** Itens da barra lateral, na mesma ordem e com os mesmos ícones do app-shell. */
const GRUPOS = [
  {
    nome: "Operação",
    itens: [
      { id: "visao-geral", titulo: "Visão geral", icone: LayoutGrid },
      { id: "estoque", titulo: "Estoque", icone: Car, qtd: 11 },
      { id: "vendas", titulo: "Vendas", icone: Receipt, qtd: 4 },
      { id: "clientes", titulo: "Clientes", icone: Users, qtd: 5 },
    ],
  },
  {
    nome: "Gestão",
    itens: [
      { id: "funcionarios", titulo: "Funcionários", icone: Users },
      { id: "consorcios", titulo: "Consórcios", icone: Handshake, qtd: 2 },
      { id: "financiamentos", titulo: "Financiamentos", icone: Landmark, qtd: 3 },
      { id: "financeiro", titulo: "Gestão Financeira", icone: Wallet, qtd: 8 },
      { id: "relatorios", titulo: "Relatórios", icone: BarChart3 },
    ],
  },
  {
    nome: "Sistema",
    itens: [{ id: "configuracoes", titulo: "Configurações", icone: Settings }],
  },
] as const

export type RotaVideo = (typeof GRUPOS)[number]["itens"][number]["id"]

// Medidas do componente "Aqua / Sidebar": item de 32 px + 1 px de vão, grupos a 16 px.
const ALTURA_ITEM = 33
const ALTURA_GRUPO = 20.5

/** Posição vertical de cada item na barra lateral, para a seleção deslizar. */
const POSICAO: Record<string, number> = (() => {
  const mapa: Record<string, number> = {}
  let y = 0
  for (const grupo of GRUPOS) {
    y += ALTURA_GRUPO
    for (const item of grupo.itens) {
      mapa[item.id] = y
      y += ALTURA_ITEM
    }
    y += 16
  }
  return mapa
})()

/**
 * Janela do AutoSystem: barra lateral translúcida, barra de título e área de
 * conteúdo. `selecao` é uma lista de [quadro, rota] e a seleção desliza entre elas.
 */
export function Janela({
  frame,
  selecao,
  titulo,
  children,
}: {
  frame: number
  selecao: [number, RotaVideo][]
  titulo: React.ReactNode
  children: React.ReactNode
}) {
  const quadros = selecao.map(([q]) => q)
  const posicoes = selecao.map(([, rota]) => POSICAO[rota]!)
  const ySelecao =
    selecao.length === 1
      ? posicoes[0]!
      : interpolate(frame, quadros, posicoes, {
          extrapolateLeft: "clamp",
          extrapolateRight: "clamp",
        })
  const ativa = selecao.reduce<RotaVideo>((rota, [q, r]) => (frame >= q ? r : rota), selecao[0]![1])

  return (
    <div className="bg-background shadow-window flex h-[860px] w-[1440px] overflow-hidden rounded-[14px]">
      <aside className="bg-sidebar border-sidebar-border flex w-[236px] shrink-0 flex-col border-r">
        <div className="flex h-[52px] items-center justify-between px-3">
          <div className="flex gap-2 px-1">
            {["#ff5f57", "#febc2e", "#28c840"].map((cor) => (
              <span key={cor} className="size-3 rounded-full" style={{ background: cor }} />
            ))}
          </div>
          <PanelLeft className="text-muted-foreground mr-2 size-4" />
        </div>
        <div className="flex h-[44px] items-center gap-2.5 px-4 pb-3">
          <Logo />
          <div>
            <p className="text-[13px] leading-[16.25px] font-semibold tracking-[-0.01em]">AutoSystem</p>
            <p className="text-muted-foreground text-[11px] leading-[13.75px]">Concessionária Central</p>
          </div>
        </div>

        <nav className="relative mx-3">
          <div
            className="bg-sidebar-accent absolute inset-x-0 rounded-[7px]"
            style={{ top: ySelecao, height: ALTURA_ITEM - 1 }}
          />
          {GRUPOS.map((grupo) => (
            <div key={grupo.nome} className="mb-4">
              <p
                className="text-muted-foreground px-2 pb-1 text-[11px] leading-[16.5px] font-semibold tracking-[0.02em]"
                style={{ height: ALTURA_GRUPO }}
              >
                {grupo.nome}
              </p>
              {grupo.itens.map((item) => {
                const Icone = item.icone
                return (
                  <div
                    key={item.id}
                    className="relative mb-px flex items-center gap-2.5 px-2 text-[13px] font-medium"
                    style={{ height: ALTURA_ITEM - 1 }}
                  >
                    <Icone className={cn("size-4", ativa === item.id ? "text-foreground" : "text-muted-foreground")} />
                    <span className="flex-1">{item.titulo}</span>
                    {"qtd" in item && (
                      <span className="text-muted-foreground tabular text-[12px]">{item.qtd}</span>
                    )}
                  </div>
                )
              })}
            </div>
          ))}
        </nav>

        <div className="border-sidebar-border mt-auto flex items-center gap-2 border-t px-3 py-3">
          <div
            className="flex size-8 items-center justify-center rounded-full text-[11px] font-semibold text-white"
            style={{ background: "linear-gradient(135deg, #e59b5b, #de4e4b)" }}
          >
            AD
          </div>
          <div>
            <p className="text-[13px] leading-[16.25px] font-medium">Administrador</p>
            <p className="text-muted-foreground text-[11px] leading-[13.75px]">Admin</p>
          </div>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-[52px] shrink-0 items-center gap-2 border-b px-4">
          <div className="text-muted-foreground flex">
            <span className="flex size-8 items-center justify-center"><ChevronLeft className="size-4" /></span>
            <span className="flex size-8 items-center justify-center"><ChevronRight className="size-4" /></span>
          </div>
          <div className="relative h-[22.5px] flex-1 text-[15px] font-semibold tracking-[-0.01em]">{titulo}</div>
          <div className="text-muted-foreground flex h-8 w-56 items-center gap-2 rounded-lg px-2.5 text-[13px]" style={{ background: "rgb(44 48 54 / 0.7)" }}>
            <Search className="size-3.5" />
            <span className="flex-1">Buscar</span>
            <span className="bg-card hairline rounded-[5px] px-1.5 text-[11px]">⌘K</span>
          </div>
          <div className="bg-primary text-primary-foreground flex h-8 items-center gap-1.5 rounded-lg px-2.5 text-[14px] font-medium">
            <Plus className="size-4" />
            Cadastrar veículo
          </div>
          <span className="relative flex size-8 items-center justify-center">
            <Bell className="text-muted-foreground size-4" />
            <span className="bg-warning-solid absolute top-1.5 left-5 size-1.5 rounded-full" />
          </span>
        </header>
        <main className="relative min-h-0 flex-1">{children}</main>
      </div>
    </div>
  )
}
