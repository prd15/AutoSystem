import { useState } from "react"
import {
  Bell,
  ChevronLeft,
  ChevronRight,
  LogOut,
  Monitor,
  Moon,
  PanelLeft,
  Search,
  Sun,
} from "lucide-react"

import { ROTAS, useApp, type Rota } from "@/app-context"
import { useAuth, type PerfilUsuario } from "@/auth-context"
import { Segmented } from "@/components/segmented"
import { AutoSystemLogo } from "@/components/autosystem-logo"
import { useTheme } from "@/components/theme-provider"
import { Avatar, AvatarFallback } from "@/components/ui/avatar"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/components/ui/tooltip"
import { useContagemClientes } from "./use-contagem-clientes"
import { useVendas } from "@/features/vendas/vendas-context"
import { useConsorcios } from "@/features/consorcios/use-consorcios"
import { FinanciamentosProvider, useFinanciamentos } from "@/features/financiamentos/use-financiamentos"
import { ResumoFinanceiroProvider, useResumoFinanceiro } from "@/features/financeiro/resumo-financeiro-context"
import { teclaMod } from "@/lib/plataforma"
import { cn } from "@/lib/utils"

function iniciaisDoNome(nome: string) {
  const partes = nome
    .trim()
    .split(/\s+/)
    .filter(Boolean)

  if (partes.length === 0) {
    return "US"
  }

  if (partes.length === 1) {
    return partes[0]!.slice(0, 2).toUpperCase()
  }

  return `${partes[0]![0]}${partes[partes.length - 1]![0]}`.toUpperCase()
}

function nomeDoPerfil(perfil: PerfilUsuario) {
  switch (perfil) {
    case "admin":
      return "Administrador"
    case "gerente":
      return "Gerente"
    case "vendedor":
      return "Vendedor"
  }
}

const GRUPOS: Array<{
  nome: string
  rotas: Rota[]
}> = [
  {
    nome: "Operação",
    rotas: [
      "visao-geral",
      "estoque",
      "vendas",
      "clientes",
    ],
  },
  {
    nome: "Gestão",
    rotas: [
      "funcionarios",
      "consorcios",
      "financiamentos",
      "financeiro",
      "relatorios",
    ],
  },
  {
    nome: "Sistema",
    rotas: ["configuracoes"],
  },
]

function Logo({
  compacto,
}: {
  compacto?: boolean
}) {
  const { temaResolvido } = useTheme()
  return (
    <div className="min-w-0 px-2">
      {compacto ? <AutoSystemLogo variant="symbol" className="w-9" />
        : <AutoSystemLogo background={temaResolvido} className="w-40" />}
    </div>
  )
}

function ItemNav({
  rota,
  compacto,
  contagem,
}: {
  rota: Rota
  compacto: boolean
  contagem?: number | null
}) {
  const {
    rota: atual,
    navegar,
  } = useApp()

  const meta = ROTAS[rota]
  const ativo = atual === rota
  const Icone = meta.icone

  const botao = (
    <button
      type="button"
      onClick={() => navegar(rota)}
      aria-current={
        ativo ? "page" : undefined
      }
      className={cn(
        "ease-mac group flex h-8 w-full items-center gap-2.5 rounded-[7px] px-2 text-[13px] font-medium transition-colors duration-150 outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50",
        ativo
          ? "bg-sidebar-accent text-sidebar-accent-foreground"
          : "text-sidebar-foreground/80 hover:bg-sidebar-accent/60 hover:text-sidebar-foreground",
        compacto &&
          "justify-center px-0"
      )}
    >
      <Icone
        className={cn(
          "size-4 shrink-0",
          ativo
            ? "text-primary"
            : "text-sidebar-foreground/60 group-hover:text-sidebar-foreground/80",
          meta.emBreve &&
            "opacity-70"
        )}
      />

      {!compacto && (
        <>
          <span
            className={cn(
              "truncate",
              meta.emBreve &&
                "text-sidebar-foreground/60"
            )}
          >
            {meta.titulo}
          </span>

          {meta.emBreve ? (
            <span className="text-muted-foreground/80 ml-auto rounded-full border border-current/20 px-1.5 py-px text-[10px] font-medium">
              breve
            </span>
          ) : contagem !==
              undefined &&
            contagem !== null ? (
            <span className="tabular text-muted-foreground ml-auto text-[12px]">
              {contagem}
            </span>
          ) : null}
        </>
      )}
    </button>
  )

  if (!compacto) {
    return botao
  }

  return (
    <Tooltip>
      <TooltipTrigger asChild>
        {botao}
      </TooltipTrigger>

      <TooltipContent side="right">
        {meta.titulo}
      </TooltipContent>
    </Tooltip>
  )
}

function SeletorTema({
  compacto,
}: {
  compacto: boolean
}) {
  const { tema, setTema } =
    useTheme()

  if (compacto) {
    return (
      <Button
        variant="ghost"
        size="icon-sm"
        aria-label="Alternar tema"
        onClick={() =>
          setTema(
            tema === "dark"
              ? "light"
              : "dark"
          )
        }
      >
        <Sun className="size-4 dark:hidden" />
        <Moon className="hidden size-4 dark:block" />
      </Button>
    )
  }

  return (
    <Segmented
      aria-label="Tema"
      size="sm"
      valor={tema}
      onChange={setTema}
      className="w-full [&>button]:flex-1 [&>button]:justify-center"
      opcoes={[
        {
          valor: "light",
          rotulo: (
            <Sun className="size-3.5" />
          ),
        },
        {
          valor: "dark",
          rotulo: (
            <Moon className="size-3.5" />
          ),
        },
        {
          valor: "system",
          rotulo: (
            <Monitor className="size-3.5" />
          ),
        },
      ]}
    />
  )
}

export function AppShell({
  acoes,
  children,
}: {
  acoes?: React.ReactNode
  children: React.ReactNode
}) {
  const { usuario } = useAuth()
  const escopo = `${usuario?.id}:${usuario?.perfil}:${usuario?.funcionarioId}`
  return (
    <FinanciamentosProvider key={escopo}>
      <ResumoFinanceiroProvider>
        <ConteudoAppShell acoes={acoes}>{children}</ConteudoAppShell>
      </ResumoFinanceiroProvider>
    </FinanciamentosProvider>
  )
}

function ConteudoAppShell({ acoes, children }: { acoes?: React.ReactNode; children: React.ReactNode }) {
  const contagemClientes = useContagemClientes()
  const listaFinanciamentos = useFinanciamentos()
  const resumoFinanceiro = useResumoFinanceiro()

  const {
    rota,
    setPaleta,
    navegar,
    rotasPermitidas,
  } = useApp()

  const { usuario, sair } =
    useAuth()

  const nomeUsuario =
    usuario?.nome ?? "Usuário"

  const iniciaisUsuario =
    iniciaisDoNome(nomeUsuario)

  const perfilUsuario = usuario
    ? nomeDoPerfil(usuario.perfil)
    : "Usuário"

  const [
    compacto,
    setCompacto,
  ] = useState(false)

  const meta = ROTAS[rota]
  const { indicadores, erroIndicadores, recarregarIndicadores } = useVendas()
  const { consorcios, carregado } = useConsorcios()
  const reservados = erroIndicadores ? undefined : indicadores?.reservados

  const contagens: Partial<
    Record<Rota, number>
  > = {
    estoque:
      erroIndicadores ? undefined : indicadores?.veiculos_em_estoque,
    vendas:
      erroIndicadores ? undefined : indicadores?.vendas_no_mes,
    clientes:
      contagemClientes.total,
    consorcios:
      carregado ? consorcios.length : undefined,
    financiamentos:
      listaFinanciamentos.carregando || listaFinanciamentos.erro
        ? undefined
        : listaFinanciamentos.dados.length,
    financeiro:
      resumoFinanceiro.carregando || resumoFinanceiro.erro ? undefined : resumoFinanceiro.dados?.pendentes,
  }

  return (
    <div className="bg-background flex h-svh overflow-hidden">
      <aside
        className={cn(
          "vibrancy border-sidebar-border ease-mac hidden shrink-0 flex-col border-r transition-[width] duration-300 md:flex",
          compacto
            ? "w-[68px]"
            : "w-[236px]"
        )}
      >
        <div
          className={cn(
            "flex h-[60px] items-center border-b border-sidebar-border/60",
            compacto
              ? "justify-center px-2"
              : "justify-between pr-2 pl-3"
          )}
        >
          <Logo
            compacto={compacto}
          />

          {!compacto && (
            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="Recolher barra lateral"
              onClick={() =>
                setCompacto(true)
              }
              className="text-muted-foreground"
            >
              <PanelLeft className="size-4" />
            </Button>
          )}
        </div>

        <div className="pb-2" />

        <nav className="scroll-mac flex flex-1 flex-col gap-4 overflow-y-auto px-3 pb-2">
          {GRUPOS.map((g) => {
            const rotasVisiveis =
              g.rotas.filter((r) =>
                rotasPermitidas.includes(r)
              )

            if (rotasVisiveis.length === 0) {
              return null
            }

            return (
              <div
                key={g.nome}
                className="flex flex-col gap-px"
              >
                {!compacto && (
                  <p className="text-muted-foreground/80 px-2 pb-1 text-[11px] font-semibold tracking-[0.02em]">
                    {g.nome}
                  </p>
                )}

                {rotasVisiveis.map((r) => (
                  <ItemNav
                    key={r}
                    rota={r}
                    compacto={compacto}
                    contagem={contagens[r]}
                  />
                ))}
              </div>
            )
          })}
        </nav>

        <div className="border-sidebar-border flex flex-col gap-2 border-t p-3">
          <div
            className={cn(
              "flex items-center gap-2",
              compacto &&
                "justify-center"
            )}
          >
            <Tooltip>
              <TooltipTrigger asChild>
                <Avatar className="size-8">
                  <AvatarFallback className="bg-gradient-to-br from-[oklch(0.75_0.12_60)] to-[oklch(0.62_0.18_25)] text-[11px] font-semibold text-white">
                    {iniciaisUsuario}
                  </AvatarFallback>
                </Avatar>
              </TooltipTrigger>

              {compacto && (
                <TooltipContent side="right">
                  <div>
                    <p className="font-medium">
                      {nomeUsuario}
                    </p>
                    <p className="text-muted-foreground text-[11px]">
                      {perfilUsuario}
                    </p>
                  </div>
                </TooltipContent>
              )}
            </Tooltip>

            {!compacto && (
              <div className="min-w-0 flex-1 leading-tight">
                <p className="truncate text-[13px] font-medium">
                  {nomeUsuario}
                </p>
                <p className="text-muted-foreground truncate text-[11px]">
                  {perfilUsuario}
                </p>
              </div>
            )}

            {!compacto && (
              <div className="flex items-center gap-0.5">

                <Tooltip>
                  <TooltipTrigger asChild>
                    <Button
                      variant="ghost"
                      size="icon-sm"
                      aria-label="Sair do sistema"
                      className="text-muted-foreground"
                      onClick={sair}
                    >
                      <LogOut className="size-3.5" />
                    </Button>
                  </TooltipTrigger>

                  <TooltipContent>
                    Sair do sistema
                  </TooltipContent>
                </Tooltip>
              </div>
            )}
          </div>

          <SeletorTema
            compacto={compacto}
          />

          {compacto && (
            <>

              <Tooltip>
                <TooltipTrigger asChild>
                  <Button
                    variant="ghost"
                    size="icon-sm"
                    aria-label="Sair do sistema"
                    className="text-muted-foreground mx-auto"
                    onClick={sair}
                  >
                    <LogOut className="size-3.5" />
                  </Button>
                </TooltipTrigger>

                <TooltipContent side="right">
                  Sair do sistema
                </TooltipContent>
              </Tooltip>

              <Button
                variant="ghost"
                size="icon-sm"
                aria-label="Expandir barra lateral"
                onClick={() =>
                  setCompacto(false)
                }
                className="text-muted-foreground mx-auto"
              >
                <PanelLeft className="size-4" />
              </Button>
            </>
          )}
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="bg-background/85 flex h-[60px] shrink-0 items-center gap-2 border-b px-4 backdrop-blur sm:px-6">
          <div className="hidden items-center gap-0.5 md:flex">
            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="Voltar"
              className="text-muted-foreground"
              onClick={() =>
                window.history.back()
              }
            >
              <ChevronLeft className="size-4" />
            </Button>

            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="Avançar"
              className="text-muted-foreground"
              onClick={() =>
                window.history.forward()
              }
            >
              <ChevronRight className="size-4" />
            </Button>
          </div>

          <div className="min-w-0">
            <h1 className="truncate text-[15px] font-semibold tracking-[-0.01em]">
              {meta.titulo}
            </h1>
          </div>

          <div className="ml-auto flex items-center gap-2">
            <button
              type="button"
              onClick={() =>
                setPaleta(true)
              }
              className="bg-muted/70 text-muted-foreground hover:bg-muted dark:bg-white/6 dark:hover:bg-white/10 hidden h-8 w-56 items-center gap-2 rounded-[8px] px-2.5 text-[13px] transition-colors outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50 sm:flex"
            >
              <Search className="size-3.5" />
              <span className="flex-1 text-left">
                Buscar
              </span>
              <kbd className="bg-card text-muted-foreground rounded-[5px] px-1.5 py-px font-sans text-[11px] shadow-[0_0_0_1px_rgb(0_0_0/0.08)]">
                {teclaMod()} K
              </kbd>
            </button>

            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="Buscar"
              className="text-muted-foreground sm:hidden"
              onClick={() =>
                setPaleta(true)
              }
            >
              <Search className="size-4" />
            </Button>

            {acoes}

            <Tooltip>
              <TooltipTrigger
                asChild
              >
                <Button
                  variant="ghost"
                  size="icon-sm"
                  aria-label="Notificações"
                  className="text-muted-foreground relative"
                  onClick={() =>
                    navegar(
                      "estoque"
                    )
                  }
                >
                  <Bell className="size-4" />

                  {reservados !== undefined && reservados > 0 && (
                    <span className="bg-warning-solid absolute top-1.5 right-1.5 size-1.5 rounded-full" />
                  )}
                </Button>
              </TooltipTrigger>

              <TooltipContent>
                {reservados === undefined ? "Reservas indisponíveis" : `${reservados} ${reservados === 1 ? "reserva aguardando" : "reservas aguardando"}`}
              </TooltipContent>
            </Tooltip>

            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon-sm"
                  className="text-muted-foreground md:hidden"
                  aria-label="Abrir menu do usuário"
                >
                  <Avatar className="size-7">
                    <AvatarFallback className="text-[10px] font-semibold">
                      {iniciaisUsuario}
                    </AvatarFallback>
                  </Avatar>
                </Button>
              </DropdownMenuTrigger>

              <DropdownMenuContent align="end" className="w-56">
                <DropdownMenuLabel>
                  <div className="flex flex-col gap-1">
                    <span className="truncate">{nomeUsuario}</span>
                    <span className="text-muted-foreground text-xs font-normal">
                      {perfilUsuario}
                    </span>
                  </div>
                </DropdownMenuLabel>

                <DropdownMenuSeparator />

                <DropdownMenuItem onSelect={() => void sair()}>
                  <LogOut className="size-4" />
                  Sair do sistema
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </div>
        </header>

        <div className="scroll-mac flex gap-1 overflow-x-auto border-b px-3 py-2 md:hidden">
          {GRUPOS[0]!.rotas
            .filter((r) =>
              rotasPermitidas.includes(r)
            )
            .map((r) => {
              const Icone =
                ROTAS[r].icone

              return (
                <Button
                  key={r}
                  variant={
                    rota === r
                      ? "secondary"
                      : "ghost"
                  }
                  size="sm"
                  onClick={() =>
                    navegar(r)
                  }
                >
                  <Icone className="size-4" />
                  {
                    ROTAS[r]
                      .titulo
                  }
                </Button>
              )
            }
          )}
        </div>

        <main className="scroll-mac min-h-0 flex-1 overflow-y-auto">
          <div className="mx-auto w-full max-w-[1600px] p-4 sm:p-6">
            {erroIndicadores && <div role="alert" className="mb-4 flex items-center gap-2 text-sm"><p>Não foi possível atualizar os contadores de estoque e vendas: {erroIndicadores}</p><Button size="sm" variant="outline" onClick={recarregarIndicadores}>Atualizar indicadores</Button></div>}
            {contagemClientes.erro && <div role="alert" className="mb-4 flex items-center gap-2 text-sm"><p>Não foi possível atualizar o contador de clientes: {contagemClientes.erro}</p><Button size="sm" variant="outline" onClick={contagemClientes.recarregar}>Atualizar contador de clientes</Button></div>}
            {resumoFinanceiro.erro && <div role="alert" className="mb-4 flex flex-wrap items-center gap-2 text-sm"><p>Não foi possível atualizar o contador financeiro: {resumoFinanceiro.erro}</p><Button size="sm" variant="outline" disabled={resumoFinanceiro.carregando} onClick={() => void resumoFinanceiro.recarregar()}>Atualizar contador financeiro</Button></div>}
            {children}
          </div>
        </main>
      </div>
    </div>
  )
}
