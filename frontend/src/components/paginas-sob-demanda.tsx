import { AlertTriangle, RefreshCw } from "lucide-react"
import { Component, lazy, Suspense } from "react"
import { EmptyState } from "@/components/empty-state"
import { Button } from "@/components/ui/button"
import { Skeleton } from "@/components/ui/skeleton"

// Cada página vira um chunk próprio, baixado só quando a rota é aberta.
// Fica fora do App.tsx porque o teste de vendas carrega o App.tsx com um
// React simulado, sem lazy nem Suspense.
export const VisaoGeralPage = lazy(() =>
  import("@/features/visao-geral/visao-geral-page").then((m) => ({ default: m.VisaoGeralPage })),
)
export const EstoquePage = lazy(() =>
  import("@/features/estoque/estoque-page").then((m) => ({ default: m.EstoquePage })),
)
export const VendasPage = lazy(() =>
  import("@/features/vendas/vendas-page").then((m) => ({ default: m.VendasPage })),
)
export const ClientesPage = lazy(() =>
  import("@/features/clientes/clientes-page").then((m) => ({ default: m.ClientesPage })),
)
export const FuncionariosPage = lazy(() =>
  import("@/features/funcionarios/funcionarios-page").then((m) => ({ default: m.FuncionariosPage })),
)
export const ConsorciosPage = lazy(() =>
  import("@/features/consorcios/consorcios-page").then((m) => ({ default: m.ConsorciosPage })),
)
export const FinanciamentosPage = lazy(() =>
  import("@/features/financiamentos/financiamentos-page").then((m) => ({ default: m.FinanciamentosPage })),
)
export const FinanceiroPage = lazy(() =>
  import("@/features/financeiro/financeiro-page").then((m) => ({ default: m.FinanceiroPage })),
)
export const RelatoriosPage = lazy(() =>
  import("@/features/relatorios/relatorios-page").then((m) => ({ default: m.RelatoriosPage })),
)
export const ConfiguracoesPage = lazy(() =>
  import("@/features/configuracoes/configuracoes-page").then((m) => ({ default: m.ConfiguracoesPage })),
)

function CarregandoPagina() {
  return (
    <div className="space-y-4" aria-busy="true">
      <p role="status" className="sr-only">Carregando página...</p>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Skeleton className="h-24" />
        <Skeleton className="h-24" />
        <Skeleton className="h-24" />
        <Skeleton className="h-24" />
      </div>
      <Skeleton className="h-72" />
    </div>
  )
}

// Se o chunk da página não baixar (rede caiu, deploy novo trocou os arquivos),
// mostra o erro dentro da janela em vez de deixar a aplicação em branco.
// O lazy guarda a falha, então só recarregar a página tenta o import de novo.
class FalhaAoCarregarPagina extends Component<{ children: React.ReactNode }, { falhou: boolean }> {
  state = { falhou: false }

  static getDerivedStateFromError() {
    return { falhou: true }
  }

  render() {
    if (!this.state.falhou) return this.props.children
    return (
      <div role="alert">
        <EmptyState
          icone={AlertTriangle}
          titulo="Não foi possível carregar esta página."
          descricao="Verifique a conexão e recarregue para tentar de novo."
          acao={
            <Button size="sm" onClick={() => window.location.reload()}>
              <RefreshCw className="size-4" />
              Recarregar
            </Button>
          }
        />
      </div>
    )
  }
}

// Usar com key={rota}: ao trocar de rota o erro de uma página não fica preso nas outras.
export function PaginaSobDemanda({ children }: { children: React.ReactNode }) {
  return (
    <FalhaAoCarregarPagina>
      <Suspense fallback={<CarregandoPagina />}>{children}</Suspense>
    </FalhaAoCarregarPagina>
  )
}
