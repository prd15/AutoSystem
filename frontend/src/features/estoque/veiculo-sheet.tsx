import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { corValida, temLetra } from "@/lib/validacoes-cadastro"
import { useEffect, useLayoutEffect, useRef, useState } from "react"
import { toast } from "sonner"

import {
  ApiError,
  veiculosApi,
  type Cambio,
  type Combustivel,
  type VeiculoDTO,
  type VeiculoEntrada,
} from "@/api"
import { Field } from "@/components/field"
import { StatusDot } from "@/components/status-badge"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"
import { moedaCampo, paraNumero } from "@/lib/format"
import { ORDEM_STATUS, ROTULO_STATUS } from "@/lib/opcoes"

type Status = VeiculoDTO["status"]

type Form = {
  marca: string
  modelo: string
  versao: string
  ano: string
  cor: string
  quilometragem: string
  combustivel: Combustivel | ""
  cambio: Cambio | ""
  preco: string
  placa: string
  status: Status
}

type Erros = Partial<Record<keyof Form, string>>

const vazio: Form = {
  marca: "",
  modelo: "",
  versao: "",
  ano: "",
  cor: "",
  quilometragem: "",
  combustivel: "",
  cambio: "",
  preco: "",
  placa: "",
  status: "disponivel",
}

const MARCAS_SUGERIDAS = [
  "Chevrolet",
  "Fiat",
  "Ford",
  "Honda",
  "Hyundai",
  "Jeep",
  "Nissan",
  "Peugeot",
  "Renault",
  "Toyota",
  "Volkswagen",
]

const COMBUSTIVEIS: Array<{
  valor: Combustivel
  rotulo: string
}> = [
  { valor: "gasolina", rotulo: "Gasolina" },
  { valor: "etanol", rotulo: "Etanol" },
  { valor: "flex", rotulo: "Flex" },
  { valor: "diesel", rotulo: "Diesel" },
  { valor: "hibrido", rotulo: "Híbrido" },
  { valor: "eletrico", rotulo: "Elétrico" },
]

const CAMBIOS: Array<{
  valor: Cambio
  rotulo: string
}> = [
  { valor: "manual", rotulo: "Manual" },
  { valor: "automatico", rotulo: "Automático" },
  { valor: "automatizado", rotulo: "Automatizado" },
  { valor: "cvt", rotulo: "CVT" },
]

function deVeiculo(v: VeiculoDTO): Form {
  return {
    marca: v.marca,
    modelo: v.modelo,
    versao: v.versao ?? "",
    ano: String(v.ano),
    cor: v.cor,
    quilometragem: String(v.quilometragem),
    combustivel: v.combustivel ?? "",
    cambio: v.cambio ?? "",
    preco: moedaCampo(v.preco),
    placa: v.placa ?? "",
    status: v.status,
  }
}

function validar(f: Form): Erros {
  const e: Erros = {}
  const anoMax = new Date().getFullYear() + 1

  if (!f.marca.trim()) {
    e.marca = "Informe a marca."
  } else if (f.marca.trim().length > 50) {
    e.marca = "A marca deve ter até 50 caracteres."
  } else if (!temLetra(f.marca)) {
    e.marca = "A marca deve ter pelo menos uma letra."
  }

  if (!f.modelo.trim()) {
    e.modelo = "Informe o modelo."
  } else if (f.modelo.trim().length > 50) {
    e.modelo = "O modelo deve ter até 50 caracteres."
  } else if (!temLetra(f.modelo)) {
    e.modelo = "O modelo deve ter pelo menos uma letra."
  }

  if (f.versao.trim().length > 50) {
    e.versao = "A versão deve ter até 50 caracteres."
  }

  const ano = Number(f.ano)

  if (!f.ano.trim()) {
    e.ano = "Informe o ano."
  } else if (!Number.isInteger(ano) || ano < 1950 || ano > anoMax) {
    e.ano = `O ano deve estar entre 1950 e ${anoMax}.`
  }

  if (!f.cor.trim()) {
    e.cor = "Informe a cor."
  } else if (f.cor.trim().length > 30) {
    e.cor = "A cor deve ter até 30 caracteres."
  } else if (!corValida(f.cor)) {
    e.cor = "A cor deve ter apenas letras, espaços e hífen."
  }

  const km = paraNumero(f.quilometragem)

  if (f.quilometragem.trim() === "") {
    e.quilometragem = "Informe a quilometragem."
  } else if (km === null || km < 0 || !Number.isInteger(km)) {
    e.quilometragem =
      "A quilometragem deve ser um número inteiro igual ou maior que zero."
  }

  const preco = paraNumero(f.preco)

  if (f.preco.trim() === "") {
    e.preco = "Informe o preço."
  } else if (preco === null || preco <= 0) {
    e.preco = "O preço deve ser maior que zero."
  }

  const placa = f.placa.replace(/[^A-Z0-9]/gi, "").toUpperCase()

  if (placa && !/^[A-Z]{3}\d[A-Z0-9]\d{2}$/.test(placa)) {
    e.placa = "Use o formato ABC1D23 ou ABC1234."
  }

  return e
}

function errosDaApi(campos: Record<string, string>): Erros {
  const chaves: Array<keyof Form> = [
    "marca",
    "modelo",
    "versao",
    "ano",
    "cor",
    "quilometragem",
    "combustivel",
    "cambio",
    "preco",
    "placa",
    "status",
  ]

  const erros: Erros = {}

  for (const chave of chaves) {
    const mensagem = campos[chave]

    if (mensagem) {
      erros[chave] = mensagem
    }
  }

  return erros
}

export function VeiculoSheet({
  aberto,
  onOpenChange,
  veiculo,
  statusInicial = "disponivel",
  onSalvo,
}: {
  aberto: boolean
  onOpenChange: (v: boolean) => void
  veiculo: VeiculoDTO | null
  statusInicial?: Status
  onSalvo: () => void | Promise<void>
}) {
  const editando = veiculo !== null
  // Reservado só vem de uma reserva (docs/contrato-de-api.md): o formulário não oferece o status,
  // e um veículo já reservado mantém o status até a reserva ser cancelada.
  const reservado = veiculo?.status === "reservado"

  const [form, setForm] = useState<Form>(vazio)
  const [erros, setErros] = useState<Erros>({})
  const [tocado, setTocado] = useState(false)
  const [salvando, setSalvando] = useState(false)
  const tentativa = useRef(0)
  const trava = useRef(false)
  useLayoutEffect(() => {
    trava.current = false
    tentativa.current++
    return () => { tentativa.current++ }
  }, [aberto, veiculo])

  useEffect(() => {
    if (aberto) {
      setForm(
        veiculo
          ? deVeiculo(veiculo)
          : {
              ...vazio,
              status: statusInicial === "reservado" ? "disponivel" : statusInicial,
            },
      )

      setErros({})
      setTocado(false)
      setSalvando(false)
    }
  }, [aberto, veiculo, statusInicial])

  const campo =
    <K extends keyof Form>(k: K) =>
    (valor: Form[K]) => {
      setForm((f) => {
        const novo = {
          ...f,
          [k]: valor,
        }

        if (tocado) {
          setErros(atuais => ({ ...atuais, [k]: validar(novo)[k] }))
        }

        return novo
      })
    }

  const salvar = async (e: React.FormEvent) => {
    e.preventDefault()

    if (!aberto || trava.current) return
    const origem = geracaoDaSessao()
    const numeroTentativa = ++tentativa.current
    const vigente = () => tentativa.current === numeroTentativa && pertenceASessaoAtual(origem)

    const encontrados = validar(form)

    setErros(atuais => ({ ...atuais, ...encontrados }))
    setTocado(true)

    if (Object.keys(encontrados).length > 0) {
      const primeiro = Object.keys(encontrados)[0]

      if (primeiro) {
        document.getElementById(`campo-${primeiro}`)?.focus()
      }

      return
    }

    const placa = form.placa
      .replace(/[^A-Z0-9]/gi, "")
      .toUpperCase()

    const dados: VeiculoEntrada = {
      marca: form.marca.trim(),
      modelo: form.modelo.trim(),
      versao: form.versao.trim() || null,
      ano: Number(form.ano),
      cor: form.cor.trim(),
      quilometragem: paraNumero(form.quilometragem)!,
      combustivel: form.combustivel || null,
      cambio: form.cambio || null,
      preco: paraNumero(form.preco)!,
      placa: placa || null,
      status: form.status,
    }

    trava.current = true
    setSalvando(true)

    try {
      if (editando) {
        await veiculosApi.atualizar(veiculo.id, dados)
        if (!vigente()) return

        toast.success("Veículo atualizado", {
          description: `${dados.marca} ${dados.modelo}`,
        })
      } else {
        await veiculosApi.criar(dados)
        if (!vigente()) return

        toast.success("Veículo cadastrado", {
          description: `${dados.marca} ${dados.modelo} foi adicionado ao estoque.`,
        })
      }

      onOpenChange(false)
      await onSalvo()
    } catch (erro) {
      if (!vigente()) return
      if (erro instanceof ApiError) {
        const errosCampos = errosDaApi(erro.campos)

        if (Object.keys(errosCampos).length > 0) {
          setErros((atuais) => ({
            ...atuais,
            ...errosCampos,
          }))

          const primeiro = Object.keys(errosCampos)[0]

          if (primeiro) {
            document.getElementById(`campo-${primeiro}`)?.focus()
          }
        }

        toast.error("Não foi possível salvar o veículo", {
          description: erro.message,
        })
      } else {
        toast.error("Não foi possível salvar o veículo", {
          description: "Ocorreu um erro inesperado. Tente novamente.",
        })
      }
    } finally {
      if (vigente()) { trava.current = false; setSalvando(false) }
    }
  }

  return (
    <Sheet open={aberto} onOpenChange={valor => { if (!trava.current) onOpenChange(valor) }}>
      <SheetContent className="glass shadow-pop flex w-full flex-col gap-0 border-l-0 p-0 sm:max-w-[560px]">
        <form
          onSubmit={salvar}
          className="flex h-full flex-col"
          noValidate
        >
          <SheetHeader className="border-b px-6 py-5">
            <SheetTitle className="text-[17px] tracking-[-0.01em]">
              {editando ? "Editar veículo" : "Cadastrar veículo"}
            </SheetTitle>

            <SheetDescription className="text-[13px]">
              {editando
                ? `Alterando ${veiculo.marca} ${veiculo.modelo}. Revise os dados e salve as alterações.`
                : "Preencha as informações do veículo e defina como ele deve entrar no estoque."}
            </SheetDescription>
          </SheetHeader>

          <fieldset disabled={salvando} className="scroll-mac min-w-0 flex-1 space-y-5 overflow-y-auto px-6 py-5">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-marca" label="Marca" erro={erros.marca}>
                {(p) => (
                  <>
                    <Input
                      {...p}
                      id="campo-marca"
                      list="marcas-sugeridas"
                      value={form.marca}
                      onChange={(e) => campo("marca")(e.target.value)}
                      placeholder="Honda"
                      maxLength={50}
                      autoFocus={!editando}
                    />

                    <datalist id="marcas-sugeridas">
                      {MARCAS_SUGERIDAS.map((marca) => (
                        <option
                          key={marca}
                          value={marca}
                        />
                      ))}
                    </datalist>
                  </>
                )}
              </Field>

              <Field id="campo-modelo" label="Modelo" erro={erros.modelo}>
                {(p) => (
                  <Input
                    {...p}
                    id="campo-modelo"
                    value={form.modelo}
                    onChange={(e) => campo("modelo")(e.target.value)}
                    placeholder="Civic"
                    maxLength={50}
                  />
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-versao"
                label="Versão"
                erro={erros.versao}
                opcional
                dica="Ex.: EXL, LTZ, Limited."
              >
                {(p) => (
                  <Input
                    {...p}
                    id="campo-versao"
                    value={form.versao}
                    onChange={(e) => campo("versao")(e.target.value)}
                    placeholder="EXL"
                    maxLength={50}
                  />
                )}
              </Field>

              <Field id="campo-ano" label="Ano" erro={erros.ano}>
                {(p) => (
                  <Input
                    {...p}
                    id="campo-ano"
                    inputMode="numeric"
                    className="tabular"
                    value={form.ano}
                    onChange={(e) =>
                      campo("ano")(
                        e.target.value.replace(/\D/g, "").slice(0, 4),
                      )
                    }
                    placeholder={String(new Date().getFullYear())}
                  />
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-cor" label="Cor" erro={erros.cor}>
                {(p) => (
                  <Input
                    {...p}
                    id="campo-cor"
                    value={form.cor}
                    onChange={(e) => campo("cor")(e.target.value)}
                    placeholder="Prata"
                    maxLength={30}
                  />
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-quilometragem"
                label="Quilometragem"
                erro={erros.quilometragem}
              >
                {(p) => (
                  <div className="relative">
                    <Input
                      {...p}
                      id="campo-quilometragem"
                      inputMode="numeric"
                      className="tabular pr-10"
                      value={form.quilometragem}
                      onChange={(e) =>
                        campo("quilometragem")(
                          e.target.value.replace(/\D/g, ""),
                        )
                      }
                      placeholder="0"
                    />

                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[12px]">
                      km
                    </span>
                  </div>
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-combustivel" label="Combustível" erro={erros.combustivel}>
                {(p) => (
                  <Select
                    value={form.combustivel}
                    onValueChange={(valor) =>
                      campo("combustivel")(valor as Combustivel)
                    }
                  >
                    <SelectTrigger
                      id="campo-combustivel"
                      className="w-full"
                      aria-describedby={p["aria-describedby"]}
                    >
                      <SelectValue placeholder="Selecione" />
                    </SelectTrigger>

                    <SelectContent className="glass shadow-pop">
                      {COMBUSTIVEIS.map((item) => (
                        <SelectItem
                          key={item.valor}
                          value={item.valor}
                        >
                          {item.rotulo}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>

              <Field id="campo-cambio" label="Câmbio" erro={erros.cambio}>
                {(p) => (
                  <Select
                    value={form.cambio}
                    onValueChange={(valor) =>
                      campo("cambio")(valor as Cambio)
                    }
                  >
                    <SelectTrigger
                      id="campo-cambio"
                      className="w-full"
                      aria-describedby={p["aria-describedby"]}
                    >
                      <SelectValue placeholder="Selecione" />
                    </SelectTrigger>

                    <SelectContent className="glass shadow-pop">
                      {CAMBIOS.map((item) => (
                        <SelectItem
                          key={item.valor}
                          value={item.valor}
                        >
                          {item.rotulo}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field id="campo-placa"
                label="Placa"
                erro={erros.placa}
                opcional
                dica="Única quando preenchida."
              >
                {(p) => (
                  <Input
                    {...p}
                    id="campo-placa"
                    className="font-mono uppercase tracking-[0.08em]"
                    value={form.placa}
                    onChange={(e) =>
                      campo("placa")(
                        e.target.value
                          .replace(/[^A-Z0-9]/gi, "")
                          .toUpperCase()
                          .slice(0, 7),
                      )
                    }
                    placeholder="ABC1D23"
                  />
                )}
              </Field>

              <Field id="campo-preco" label="Preço" erro={erros.preco}>
                {(p) => (
                  <div className="relative">
                    <span className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px]">
                      R$
                    </span>

                    <Input
                      {...p}
                      id="campo-preco"
                      inputMode="decimal"
                      className="tabular pl-9"
                      value={form.preco}
                      onChange={(e) => campo("preco")(e.target.value)}
                      onBlur={() => {
                        const numero = paraNumero(form.preco)

                        if (numero !== null) {
                          campo("preco")(moedaCampo(numero))
                        }
                      }}
                      placeholder="0,00"
                    />
                  </div>
                )}
              </Field>
            </div>

            <div className="grid grid-cols-1">
              <Field id="campo-status" label="Status" erro={erros.status} dica={reservado ? "Cancele a reserva para mudar o status." : undefined}>
                {(p) => (
                  <Select
                    value={form.status}
                    disabled={reservado}
                    onValueChange={(valor) =>
                      campo("status")(valor as Status)
                    }
                  >
                    <SelectTrigger
                      id="campo-status"
                      className="w-full"
                      aria-describedby={p["aria-describedby"]}
                    >
                      <SelectValue />
                    </SelectTrigger>

                    <SelectContent className="glass shadow-pop">
                      {(reservado ? (["reservado"] as Status[]) : ORDEM_STATUS.filter((s) => s !== "reservado")).map((status) => (
                        <SelectItem
                          key={status}
                          value={status}
                        >
                          <StatusDot status={status} />
                          {ROTULO_STATUS[status]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              </Field>
            </div>
          </fieldset>

          <SheetFooter className="flex-row items-center justify-end gap-2 border-t px-6 py-4">
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={salvando}
            >
              Cancelar
            </Button>

            <Button
              type="submit"
              className="min-w-28"
              disabled={salvando}
            >
              {salvando
                ? "Salvando..."
                : editando
                  ? "Salvar alterações"
                  : "Cadastrar"}
            </Button>
          </SheetFooter>
        </form>
      </SheetContent>
    </Sheet>
  )
}
