import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { temLetra } from "@/lib/validacoes-cadastro"
import { useLayoutEffect, useRef, useState } from "react"
import { ArrowDownLeft, ArrowUpRight } from "lucide-react"
import { toast } from "sonner"

import {
  ApiError,
  financeiroApi,
  veiculosApi,
  type CategoriaLancamento,
  type FormaPagamento,
  type LancamentoDTO,
  type LancamentoEntrada,
  type StatusLancamento,
  type TipoLancamento,
  type VeiculoDTO,
} from "@/api"
import { Field } from "@/components/field"
import { useErrosFormulario } from "@/components/use-erros-formulario"
import { Segmented } from "@/components/segmented"
import { Button } from "@/components/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select"
import { hojeISO, mascaraMoeda, moeda, moedaCampo, paraNumero } from "@/lib/format"
import { lancamentoAutomatico, origemLancamento } from "./lancamento-origem"

type Form = {
  tipo: TipoLancamento
  categoria: CategoriaLancamento
  descricao: string
  valor: string
  data: string
  status: StatusLancamento
  forma: FormaPagamento | ""
  veiculo_id: string
}

type EstadoVeiculos =
  | { situacao: "loading" }
  | { situacao: "success"; itens: VeiculoDTO[] }
  | { situacao: "error"; mensagem: string }

type Erros = Partial<Record<keyof Form, string>>

const vazio = (): Form => ({
  tipo: "saida",
  categoria: "despesa_fixa",
  descricao: "",
  valor: "",
  data: hojeISO(),
  status: "pendente",
  forma: "",
  veiculo_id: "",
})

const CATEGORIAS_POR_TIPO: Record<TipoLancamento, CategoriaLancamento[]> = {
  entrada: ["venda", "oficina", "financiamento", "outros"],
  saida: ["compra_veiculo", "comissao", "despesa_fixa", "oficina", "marketing", "impostos", "outros"],
}

const ROTULO_CATEGORIA: Record<CategoriaLancamento, string> = {
  venda: "Venda de veículo",
  compra_veiculo: "Compra de veículo",
  comissao: "Comissão",
  despesa_fixa: "Despesa fixa",
  oficina: "Oficina e peças",
  marketing: "Marketing",
  impostos: "Impostos e taxas",
  financiamento: "Parcela de financiamento",
  subsidio: "Subsídio da 1ª parcela",
  outros: "Outros",
}

const ROTULO_FORMA: Record<FormaPagamento, string> = {
  pix: "Pix",
  transferencia: "Transferência",
  boleto: "Boleto",
  cartao: "Cartão",
  dinheiro: "Dinheiro",
  financiamento: "Financiamento",
  consorcio: "Consórcio",
}

function validar(f: Form): Erros {
  const e: Erros = {}
  if (!f.descricao.trim()) e.descricao = "Descreva o lançamento."
  else if (f.descricao.length > 200) e.descricao = "A descrição deve ter no máximo 200 caracteres."
  else if (!temLetra(f.descricao)) e.descricao = "A descrição deve ter pelo menos uma letra."
  const valor = paraNumero(f.valor)
  if (f.valor.trim() === "") e.valor = "Informe o valor."
  else if (valor === null || valor <= 0) e.valor = "O valor deve ser maior que zero."
  if (!f.data) e.data = "Informe a data."
  if (f.status === "pago" && !f.forma) e.forma = "Informe como foi pago."
  return e
}

/** Cadastro e edição de lançamento manual do fluxo de caixa. */
export function LancamentoDialog({
  aberto,
  onOpenChange,
  lancamento,
  onSalvo,
}: {
  aberto: boolean
  onOpenChange: (v: boolean) => void
  lancamento: LancamentoDTO | null
  onSalvo: () => void
}) {
  const editando = lancamento !== null
  const automatico = lancamento !== null && lancamentoAutomatico(lancamento)
  const [form, setForm] = useState<Form>(vazio)
  const [erros, setErros] = useErrosFormulario(form)
  const [salvando, setSalvando] = useState(false)
  const tentativa = useRef(0)
  const trava = useRef(false)
  useLayoutEffect(() => {
    trava.current = false
    tentativa.current++
    setSalvando(false)
    return () => { tentativa.current++ }
  }, [aberto, lancamento])
  const [estadoVeiculos, setEstadoVeiculos] = useState<EstadoVeiculos>({ situacao: "loading" })
  const [tentativaVeiculos, setTentativaVeiculos] = useState(0)

  useLayoutEffect(() => {
    if (aberto) {
      setForm(
        lancamento
          ? {
              tipo: lancamento.tipo,
              categoria: lancamento.categoria,
              descricao: lancamento.descricao,
              valor: moedaCampo(lancamento.valor),
              data: lancamento.data,
              status: lancamento.status,
              forma: lancamento.forma ?? "",
              veiculo_id: lancamento.veiculo_id !== null ? String(lancamento.veiculo_id) : "",
            }
          : vazio()
      )
      setErros({})
    }
  }, [aberto, lancamento, setErros])

  useLayoutEffect(() => {
    if (!aberto) return

    const controller = new AbortController()
    setEstadoVeiculos({ situacao: "loading" })

    veiculosApi
      .listar({}, controller.signal)
      .then((resposta) => {
        if (!controller.signal.aborted) setEstadoVeiculos({ situacao: "success", itens: resposta.itens })
      })
      .catch((erro) => {
        if (controller.signal.aborted || (erro instanceof DOMException && erro.name === "AbortError")) return
        setEstadoVeiculos({
          situacao: "error",
          mensagem: erro instanceof ApiError ? erro.message : "Tente novamente em instantes.",
        })
      })

    return () => controller.abort()
  }, [aberto, tentativaVeiculos])

  const veiculos = estadoVeiculos.situacao === "success" ? estadoVeiculos.itens : []
  const veiculoAtualAusente = form.veiculo_id !== "" && !veiculos.some((v) => String(v.id) === form.veiculo_id)

  const set = <K extends keyof Form>(k: K, v: Form[K]) => setForm((f) => ({ ...f, [k]: v }))

  const salvar = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!aberto || trava.current) return
    const origem = geracaoDaSessao()
    const numeroTentativa = ++tentativa.current
    const vigente = () => tentativa.current === numeroTentativa && pertenceASessaoAtual(origem)

    const encontrados = validar(form)
    setErros(atuais => ({ ...atuais, ...encontrados }))
    if (Object.keys(encontrados).length > 0) return

    const dados: LancamentoEntrada = {
      tipo: form.tipo,
      categoria: form.categoria,
      descricao: form.descricao.trim(),
      valor: paraNumero(form.valor)!,
      data: form.data,
      status: form.status,
      forma: form.status === "pago" ? (form.forma as FormaPagamento) : null,
      veiculo_id: form.veiculo_id ? Number(form.veiculo_id) : null,
    }

    trava.current = true
    setSalvando(true)

    try {
      if (lancamento) {
        await financeiroApi.lancamentos.atualizar(lancamento.id, dados)
        if (!vigente()) return
        toast.success("Lançamento atualizado", { description: dados.descricao })
      } else {
        await financeiroApi.lancamentos.criar(dados)
        if (!vigente()) return
        toast.success(dados.tipo === "entrada" ? "Entrada lançada" : "Saída lançada", {
          description: `${dados.descricao} · ${moeda(dados.valor)}`,
        })
      }

      onSalvo()
      onOpenChange(false)
    } catch (erro) {
      if (!vigente()) return
      if (erro instanceof ApiError) {
        const errosServidor: Erros = {}
        const campos = erro.campos

        if (campos.tipo) errosServidor.tipo = campos.tipo
        if (campos.categoria) errosServidor.categoria = campos.categoria
        if (campos.descricao) errosServidor.descricao = campos.descricao
        if (campos.valor) errosServidor.valor = campos.valor
        if (campos.data) errosServidor.data = campos.data
        if (campos.status) errosServidor.status = campos.status
        if (campos.forma) errosServidor.forma = campos.forma
        if (campos.veiculo_id || campos.veiculoId) {
          errosServidor.veiculo_id = campos.veiculo_id ?? campos.veiculoId
        }

        if (Object.keys(errosServidor).length > 0) {
          setErros((atuais) => ({ ...atuais, ...errosServidor }))
        }

        toast.error(
          lancamento
            ? "Não foi possível atualizar o lançamento"
            : "Não foi possível criar o lançamento",
          { description: erro.message }
        )
      } else {
        toast.error(
          lancamento
            ? "Não foi possível atualizar o lançamento"
            : "Não foi possível criar o lançamento",
          { description: "Tente novamente em instantes." }
        )
      }
    } finally {
      if (vigente()) { trava.current = false; setSalvando(false) }
    }
  }

  return (
    <Dialog
      open={aberto}
      onOpenChange={(proximo) => {
        if (!salvando) onOpenChange(proximo)
      }}
    >
      <DialogContent className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[540px]">
        <form onSubmit={salvar} noValidate>
          <DialogHeader className="border-b px-6 py-5">
            <DialogTitle className="text-[17px] tracking-[-0.01em]">
              {editando ? "Editar lançamento" : "Novo lançamento"}
            </DialogTitle>
            <DialogDescription className="text-[13px]">
              {automatico
                ? `${origemLancamento(lancamento)}: só status, forma e data podem mudar.`
                : "Entrada ou saída do caixa. Pendente entra em contas a pagar ou receber."}
            </DialogDescription>
          </DialogHeader>

          <div className="scroll-mac max-h-[65svh] space-y-5 overflow-y-auto px-6 py-5">
            <Segmented
              aria-label="Tipo"
              valor={form.tipo}
              onChange={(t) => {
                if (automatico || salvando) return
                set("tipo", t)
                if (!CATEGORIAS_POR_TIPO[t].includes(form.categoria)) set("categoria", CATEGORIAS_POR_TIPO[t][0]!)
              }}
              className={`w-full [&>button]:flex-1 [&>button]:justify-center ${automatico || salvando ? "pointer-events-none opacity-60" : ""}`}
              opcoes={[
                { valor: "entrada", rotulo: "Entrada", icone: ArrowDownLeft },
                { valor: "saida", rotulo: "Saída", icone: ArrowUpRight },
              ]}
            />

            <Field label="Descrição" erro={erros.descricao}>
              {(p) => (
                <Input
                  {...p}
                  className="bg-card h-10"
                  value={form.descricao}
                  onChange={(e) => set("descricao", e.target.value)}
                  placeholder={form.tipo === "entrada" ? "Serviço de oficina, repasse…" : "Aluguel, folha, peças…"}
                  disabled={automatico || salvando}
                  autoFocus={!editando}
                />
              )}
            </Field>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Categoria" erro={erros.categoria}>
                {(p) => (
                  <Select value={form.categoria} onValueChange={(v) => set("categoria", v as CategoriaLancamento)} disabled={automatico || salvando}>
                    <SelectTrigger id={p.id} className="bg-card h-10 w-full">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent className="glass shadow-pop">
                      {/* Subsídio só nasce na confirmação da 1ª parcela: aparece ao abrir um, nunca como opção nova. */}
                      {(form.categoria === "subsidio" ? [...CATEGORIAS_POR_TIPO[form.tipo], form.categoria] : CATEGORIAS_POR_TIPO[form.tipo]).map((c) => (
                        <SelectItem key={c} value={c}>
                          {ROTULO_CATEGORIA[c]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>
              <Field label="Valor" erro={erros.valor}>
                {(p) => (
                  <div className="relative">
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">R$</span>
                    <Input
                      {...p}
                      inputMode="numeric"
                      className="bg-card tabular h-10 pl-9"
                      value={form.valor}
                      onChange={(e) => set("valor", mascaraMoeda(e.target.value))}
                      placeholder="0,00"
                      disabled={automatico || salvando}
                    />
                  </div>
                )}
              </Field>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field label={form.status === "pago" ? "Data do pagamento" : "Vencimento"} erro={erros.data}>
                {(p) => (
                  <Input {...p} type="date" className="bg-card tabular h-10" value={form.data} onChange={(e) => set("data", e.target.value)} disabled={salvando} />
                )}
              </Field>
              <Field label="Situação" erro={erros.status}>
                {() => (
                  <Segmented
                    aria-label="Situação"
                    valor={form.status}
                    onChange={(s) => {
                      if (!salvando) set("status", s)
                    }}
                    className={`h-10 w-full [&>button]:h-8 [&>button]:flex-1 [&>button]:justify-center ${salvando ? "pointer-events-none opacity-60" : ""}`}
                    opcoes={[
                      { valor: "pendente", rotulo: form.tipo === "entrada" ? "A receber" : "A pagar" },
                      { valor: "pago", rotulo: form.tipo === "entrada" ? "Recebido" : "Pago" },
                    ]}
                  />
                )}
              </Field>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Forma de pagamento" erro={erros.forma} opcional={form.status !== "pago"}>
                {(p) => (
                  <Select value={form.forma || "nenhuma"} onValueChange={(v) => set("forma", v === "nenhuma" ? "" : (v as FormaPagamento))} disabled={salvando}>
                    <SelectTrigger id={p.id} className="bg-card h-10 w-full" aria-invalid={p["aria-invalid"]}>
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent className="glass shadow-pop">
                      <SelectItem value="nenhuma">Não informada</SelectItem>
                      {(Object.keys(ROTULO_FORMA) as FormaPagamento[]).map((f) => (
                        <SelectItem key={f} value={f}>
                          {ROTULO_FORMA[f]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>
              <Field label="Veículo vinculado" erro={erros.veiculo_id} opcional dica="Custo de compra entra na margem da venda.">
                {(p) => (
                  <>
                    <Select value={form.veiculo_id || "nenhum"} onValueChange={(v) => set("veiculo_id", v === "nenhum" ? "" : v)} disabled={automatico || salvando || estadoVeiculos.situacao !== "success"}>
                      <SelectTrigger id={p.id} className="bg-card h-10 w-full">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent className="glass shadow-pop">
                        <SelectItem value="nenhum">Nenhum</SelectItem>
                        {veiculoAtualAusente && (
                          <SelectItem value={form.veiculo_id}>Veículo #{form.veiculo_id} (vínculo preservado)</SelectItem>
                        )}
                        {veiculos.map((v) => (
                          <SelectItem key={v.id} value={String(v.id)}>
                            {v.marca} {v.modelo} · {v.ano}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                    {estadoVeiculos.situacao === "loading" && <p role="status" className="text-muted-foreground text-xs">Carregando veículos...</p>}
                    {estadoVeiculos.situacao === "success" && veiculos.length === 0 && <p className="text-muted-foreground text-xs">Nenhum veículo retornado pela API.</p>}
                    {estadoVeiculos.situacao === "error" && (
                      <div role="alert" className="space-y-2 text-xs">
                        <p className="text-destructive">Não foi possível carregar os veículos: {estadoVeiculos.mensagem}</p>
                        <Button type="button" size="sm" variant="outline" onClick={() => setTentativaVeiculos((valor) => valor + 1)}>Tentar novamente</Button>
                      </div>
                    )}
                  </>
                )}
              </Field>
            </div>
          </div>

          <DialogFooter className="border-t px-6 py-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={salvando}>
              Cancelar
            </Button>
            <Button type="submit" className="min-w-28" disabled={salvando}>
              {salvando ? "Salvando..." : editando ? "Salvar" : "Lançar"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
