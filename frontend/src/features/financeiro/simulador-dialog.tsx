import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useLimitesCadastro } from "@/components/use-limites-cadastro"
import { erroPrimeiraParcela, somarDiasISO } from "@/lib/validacoes-cadastro"
import { useEffect, useLayoutEffect, useRef, useState } from "react"
import { Calculator } from "lucide-react"
import { toast } from "sonner"

import { Field } from "@/components/field"
import { ResumoPrimeiraParcela } from "@/components/resumo-primeira-parcela"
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
import { percentual, taxaMensalContratual } from "@/lib/financeiro"
import { hojeISO, moeda, moedaCampo, moedaCurta, paraNumero } from "@/lib/format"
import { cn } from "@/lib/utils"
import { financeiroApi } from "@/api/financeiro"
import { ApiError } from "@/api/client"
import { atualizarFinanciamentos, mensagemErro, useOpcoesFinanciamento, useSimulacao } from "@/features/financiamentos/use-financiamentos"

const PARCELAS = ["12", "24", "36", "48", "60", "72"] as const

/**
 * Simulador de financiamento (Tabela Price) com opção de registrar o contrato
 * para acompanhar até a 1ª parcela. O valor pode vir de um veículo do estoque.
 */
export function SimuladorDialog({
  aberto,
  onOpenChange,
}: {
  aberto: boolean
  onOpenChange: (v: boolean) => void
}) {
  const { clientes, veiculos, bancos, carregando, erro, recarregar } = useOpcoesFinanciamento(aberto)
  const limites = useLimitesCadastro(aberto)
  const [inicio, setInicio] = useState(somarDiasISO(hojeISO(), 1))
  const [salvando, setSalvando] = useState(false)
  const trava = useRef(false)
  const tentativa = useRef(0)
  useLayoutEffect(() => {
    tentativa.current++
    trava.current = false
    setSalvando(false)
    return () => { tentativa.current++ }
  }, [aberto])
  const [veiculoId, setVeiculoId] = useState("")
  const [valor, setValor] = useState("")
  const [entrada, setEntrada] = useState("")
  const [parcelas, setParcelas] = useState<(typeof PARCELAS)[number]>("48")
  const [taxa, setTaxa] = useState("1,89")
  const [bancoId, setBancoId] = useState("")
  const [clienteId, setClienteId] = useState("")
  const [erros, setErros] = useErrosFormulario({ valor, entrada, taxa, cliente: clienteId, veiculo: veiculoId, banco: bancoId })
  const [errosApi, setErrosApi] = useErrosFormulario({
    valor_veiculo: valor, entrada, parcelas, taxa_mensal: taxa, banco_id: bancoId, inicio, cliente_id: clienteId, veiculo_id: veiculoId,
  })


  useEffect(() => {
    if (aberto) {
      setInicio(somarDiasISO(hojeISO(), 1))
      setVeiculoId("")
      setValor("")
      setEntrada("")
      setParcelas("48")
      setTaxa("1,89")
      setClienteId("")
      setBancoId("")
      setErros({})
      setErrosApi({})
    }
  }, [aberto, setErros, setErrosApi])

  const valorNum = paraNumero(valor) ?? 0
  const entradaNum = paraNumero(entrada) ?? 0
  const taxaNum = taxaMensalContratual(taxa)
  const erroTaxa = taxa && !Number.isFinite(taxaNum)
    ? "Informe uma taxa válida com até quatro casas decimais no percentual."
    : undefined
  const { sim, erro: erroSimulacao, carregando: simulando, recarregar: repetirSimulacao } = useSimulacao(aberto, {
    valor_veiculo: valorNum, entrada: entradaNum, parcelas: Number(parcelas), taxa_mensal: taxaNum,
  }, Boolean(valor && taxa) && Number.isFinite(taxaNum))
  const valido = sim !== null

  const escolherVeiculo = (id: string) => {
    setVeiculoId(id)
    const v = veiculos.find((v) => v.id === Number(id))
    if (v) {
      setValor(moedaCampo(v.preco))
      if (!entrada) setEntrada(moedaCampo(Math.round(v.preco * 0.2)))
    }
  }

  const registrar = async () => {
    if (!aberto || trava.current || !sim || !limites.dados) return
    const origem = geracaoDaSessao()
    const numeroTentativa = ++tentativa.current
    const vigente = () => tentativa.current === numeroTentativa && pertenceASessaoAtual(origem)
    const e: typeof erros = {}
    if (!veiculoId) e.veiculo = "Escolha o veículo para registrar o contrato."
    if (!clienteId) e.cliente = "Escolha o cliente."
    if (!bancoId) e.banco = "Selecione o banco parceiro."
    const mensagemInicio = erroPrimeiraParcela(inicio, hojeISO(), limites.dados.financeiro.prazo_primeira_parcela)
    if (mensagemInicio) { setErrosApi(atuais => ({ ...atuais, inicio: mensagemInicio })); return }
    setErros(atuais => ({ ...atuais, ...e }))
    if (Object.keys(e).length > 0) return
    trava.current = true
    setSalvando(true)
    try {
      const f = await financeiroApi.financiamentos.criar({
        cliente_id: Number(clienteId), veiculo_id: Number(veiculoId), vendedor: null, banco_id: Number(bancoId),
        valor_veiculo: valorNum, valor_financiado: sim.financiado, entrada: entradaNum,
        parcelas: Number(parcelas), taxa_mensal: taxaNum, inicio, status: "em_analise",
      })
      if (!vigente()) return
      atualizarFinanciamentos()
      toast.success("Contrato registrado", { description: `${f.parcelas}× de ${moeda(f.valor_parcela)} · ${f.banco}` })
      onOpenChange(false)
    } catch (e) {
      if (!vigente()) return
      if (e instanceof ApiError) setErrosApi(atuais => ({ ...atuais, ...e.campos }))
      toast.error(mensagemErro(e))
    } finally { if (vigente()) { trava.current = false; setSalvando(false) } }
  }

  return (
    <Dialog open={aberto} onOpenChange={(v) => { if (!salvando) onOpenChange(v) }}>
      <DialogContent className="glass shadow-pop gap-0 overflow-hidden rounded-2xl border-0 p-0 sm:max-w-[760px]">
        <DialogHeader className="border-b px-6 py-5">
          <DialogTitle className="flex items-center gap-2 text-[17px] tracking-[-0.01em]">
            <Calculator className="text-primary size-4.5" />
            Simular financiamento
          </DialogTitle>
          <DialogDescription className="text-[13px]">
            Tabela Price. Ajuste entrada, prazo e taxa e veja a parcela na hora.
          </DialogDescription>
        </DialogHeader>

        <div className="scroll-mac grid max-h-[70svh] gap-6 overflow-y-auto px-6 py-5 md:grid-cols-[1fr_300px]">
          {/* Entradas */}
          <fieldset disabled={salvando || carregando} className="space-y-4">
            {!limites.dados && <p role="status">{limites.erro ?? "Consultando prazo administrativo..."}{limites.erro && <Button onClick={limites.recarregar}>Tentar novamente</Button>}</p>}
            <Field label="Vencimento da 1ª parcela" erro={errosApi.inicio} dica={limites.dados ? `Depois de hoje e em até ${limites.dados.financeiro.prazo_primeira_parcela} dias.` : undefined}>{p => <Input {...p} type="date" min={somarDiasISO(hojeISO(), 1)} max={limites.dados ? somarDiasISO(hojeISO(), limites.dados.financeiro.prazo_primeira_parcela) : undefined} value={inicio} onChange={e => setInicio(e.target.value)} />}</Field>
            {carregando && <p role="status">Carregando clientes e veículos...</p>}
            {erro && <div role="alert">{erro}<Button onClick={recarregar}>Tentar novamente</Button></div>}
            {simulando && <p role="status">Simulando no servidor...</p>}
            {erroSimulacao && <div role="alert" className="text-destructive">{erroSimulacao.mensagem}<Button variant="outline" onClick={repetirSimulacao}>Tentar novamente</Button></div>}
            {Object.entries(errosApi).map(([campo, mensagem]) => <p key={campo} role="alert" className="text-destructive">{campo}: {mensagem}</p>)}
            <Field label="Veículo" erro={errosApi.veiculo_id ?? erros.veiculo} dica="Preenche o valor de tabela e sugere 20% de entrada.">
              {(p) => (
                <Select value={veiculoId || "nenhum"} onValueChange={(v) => v === "nenhum" ? setVeiculoId("") : escolherVeiculo(v)}>
                  <SelectTrigger {...p} className="bg-card h-10 w-full">
                    <SelectValue placeholder="Escolher do estoque" />
                  </SelectTrigger>
                  <SelectContent className="glass shadow-pop">
                    <SelectItem value="nenhum">Sem veículo (valor livre)</SelectItem>
                    {veiculos.map((v) => (
                      <SelectItem key={v.id} value={String(v.id)}>
                        {v.marca} {v.modelo} · {v.ano} · {moedaCurta(v.preco)}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            </Field>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Valor do veículo" erro={errosApi.valor_veiculo ?? erroSimulacao?.campos.valor_veiculo ?? erros.valor}>
                {(p) => (
                  <div className="relative">
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">R$</span>
                    <Input {...p} inputMode="decimal" className="bg-card tabular h-10 pl-9" value={valor} onChange={(e) => setValor(e.target.value)} onBlur={() => { const n = paraNumero(valor); if (n !== null) setValor(moedaCampo(n)) }} placeholder="0,00" />
                  </div>
                )}
              </Field>
              <Field label="Entrada" erro={errosApi.entrada ?? erroSimulacao?.campos.entrada ?? erros.entrada} dica={valorNum > 0 && entradaNum > 0 ? `${percentual(entradaNum / valorNum, 0)} do valor` : undefined}>
                {(p) => (
                  <div className="relative">
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">R$</span>
                    <Input {...p} inputMode="decimal" className="bg-card tabular h-10 pl-9" value={entrada} onChange={(e) => setEntrada(e.target.value)} onBlur={() => { const n = paraNumero(entrada); if (n !== null) setEntrada(moedaCampo(n)) }} placeholder="0,00" />
                  </div>
                )}
              </Field>
            </div>

            <Field label="Prazo">
              {() => (
                <Segmented
                  aria-label="Parcelas"
                  valor={parcelas}
                  onChange={setParcelas}
                  className="w-full [&>button]:flex-1 [&>button]:justify-center"
                  opcoes={PARCELAS.map((n) => ({ valor: n, rotulo: `${n}×` }))}
                />
              )}
            </Field>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Taxa mensal" erro={erroTaxa ?? errosApi.taxa_mensal ?? erroSimulacao?.campos.taxa_mensal ?? erros.taxa} dica={sim ? `≈ ${percentual(sim.cet_anual, 1)} ao ano` : undefined}>
                {(p) => (
                  <div className="relative">
                    <Input {...p} inputMode="decimal" className="bg-card tabular h-10 pr-9" value={taxa} onChange={(e) => setTaxa(e.target.value.replace(/[^\d,.]/g, ""))} placeholder="1,89" />
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[13px]">% a.m.</span>
                  </div>
                )}
              </Field>
              <Field label="Banco" erro={errosApi.banco_id ?? erros.banco} dica={!carregando && !erro && bancos.length === 0 ? "Nenhum banco parceiro ativo." : undefined}>
                {(p) => (
                  <Select value={bancoId} onValueChange={setBancoId}>
                    <SelectTrigger {...p} className="bg-card h-10 w-full">
                      <SelectValue placeholder="Banco parceiro" />
                    </SelectTrigger>
                    <SelectContent className="glass shadow-pop">
                      {bancos.map((b) => (
                        <SelectItem key={b.id} value={String(b.id)}>
                          {b.nome}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>
            </div>

            <Field label="Cliente" erro={errosApi.cliente_id ?? erros.cliente} dica="Necessário só para registrar o contrato.">
              {(p) => (
                <Select value={clienteId || "nenhum"} onValueChange={(v) => setClienteId(v === "nenhum" ? "" : v)}>
                  <SelectTrigger {...p} className="bg-card h-10 w-full">
                    <SelectValue placeholder="Escolher cliente" />
                  </SelectTrigger>
                  <SelectContent className="glass shadow-pop">
                    <SelectItem value="nenhum">Sem cliente</SelectItem>
                    {clientes.map((c) => (
                      <SelectItem key={c.id} value={String(c.id)}>
                        {c.nome}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            </Field>
          </fieldset>

          {/* Resultado */}
          <aside className="bg-card shadow-card flex flex-col rounded-xl p-4">
            <p className="text-muted-foreground text-[12.5px] font-medium">Parcela mensal</p>
            <p className={cn("tabular mt-0.5 text-[28px] leading-8 font-semibold tracking-[-0.02em]", !valido && "text-muted-foreground")}>
              {sim ? moeda(sim.parcela) : "—"}
            </p>
            <p className="text-muted-foreground tabular mt-1 text-[12px]">
              {parcelas} parcelas · {Number.isFinite(taxaNum) ? percentual(taxaNum) : "—"} a.m.
            </p>

            <dl className="mt-4 space-y-2 border-t pt-4 text-[13px]">
              {([
                ["Valor financiado", sim?.financiado],
                ["Total pago", sim?.total],
                ["Juros totais", sim?.juros],
              ] satisfies Array<[string, number | undefined]>).map(([r, v]) => (
                <div key={r} className="flex items-baseline justify-between gap-3">
                  <dt className="text-muted-foreground">{r}</dt>
                  <dd className="tabular font-medium">{v !== undefined ? moeda(v) : "—"}</dd>
                </div>
              ))}
            </dl>

            {sim && (
              <ResumoPrimeiraParcela
                className="mt-4"
                primeira={sim.primeira_parcela_com_desconto}
                demais={sim.parcela}
                desconto={sim.desconto_primeira_parcela}
                instituicao="banco"
                vencimento={inicio}
              />
            )}

            {sim && (
              <div className="mt-4 border-t pt-4">
                <p className="text-muted-foreground mb-2 text-[12px] font-medium">Primeiras parcelas</p>
                <table className="tabular w-full text-[11.5px]">
                  <thead className="text-muted-foreground">
                    <tr>
                      <th className="pb-1 text-left font-medium">Nº</th>
                      <th className="pb-1 text-right font-medium">Juros</th>
                      <th className="pb-1 text-right font-medium">Amort.</th>
                      <th className="pb-1 text-right font-medium">Saldo</th>
                    </tr>
                  </thead>
                  <tbody>
                    {sim.tabela.slice(0, 5).map((l) => (
                      <tr key={l.n} className="border-t border-border/60">
                        <td className="py-1">{l.n}</td>
                        <td className="py-1 text-right">{moedaCurta(l.juros)}</td>
                        <td className="py-1 text-right">{moedaCurta(l.amortizacao)}</td>
                        <td className="py-1 text-right">{moedaCurta(l.saldo)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </aside>
        </div>

        <DialogFooter className="border-t px-6 py-4">
          <Button type="button" variant="outline" disabled={salvando} onClick={() => onOpenChange(false)}>
            Fechar
          </Button>
          <Button type="button" className="min-w-36" disabled={!limites.dados || !valido || salvando || carregando || !!erro} onClick={registrar}>
            Registrar contrato
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
