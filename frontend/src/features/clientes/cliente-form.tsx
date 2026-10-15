import { erroNome, nomeCompleto } from "@/lib/validacoes-cadastro"
import { Field } from "@/components/field"
import { Input } from "@/components/ui/input"
import { mascaraCPF, mascaraTelefone } from "@/lib/format"
import { cn } from "@/lib/utils"

export type ClienteFormDados = {
  nome: string
  sobrenome?: string
  cpf: string
  telefone: string
  email: string
}

export const clienteVazio: ClienteFormDados = {
  nome: "",
  sobrenome: "",
  cpf: "",
  telefone: "",
  email: "",
}

function cpfValido(cpf: string) {
  const d = cpf.replace(/\D/g, "")

  if (d.length !== 11 || /^(\d)\1+$/.test(d)) {
    return false
  }

  const calc = (n: number) => {
    let soma = 0

    for (let i = 0; i < n; i++) {
      soma += Number(d[i]) * (n + 1 - i)
    }

    const r = (soma * 10) % 11

    return r === 10 ? 0 : r
  }

  return calc(9) === Number(d[9]) && calc(10) === Number(d[10])
}

export function separarNomeCompleto(nomeCompleto: string) {
  const partes = nomeCompleto.trim().split(/\s+/).filter(Boolean)

  return {
    nome: partes[0] ?? "",
    sobrenome: partes.slice(1).join(" "),
  }
}

export function validarCliente(
  c: ClienteFormDados,
  _ignorarId?: number,
  cpfOriginal?: string
): Partial<Record<keyof ClienteFormDados, string>> {
  const e: Partial<Record<keyof ClienteFormDados, string>> = {}

  const mensagemNome = erroNome(nomeCompleto(c.nome, c.sobrenome))
  if (mensagemNome) e.nome = mensagemNome

  const cpfAtual = c.cpf.replace(/\D/g, "")
  const cpfAnterior = cpfOriginal?.replace(/\D/g, "")
  const cpfFoiAlterado = !cpfAnterior || cpfAtual !== cpfAnterior

  if (!c.cpf.trim()) {
    e.cpf = "Informe o CPF."
  } else if (cpfFoiAlterado && !cpfValido(c.cpf)) {
    e.cpf = "CPF inválido. Confira os dígitos."
  }

  if (!c.telefone.trim()) {
    e.telefone = "Informe o telefone."
  } else if (!/^(?:\D*\d){10,11}\D*$/.test(c.telefone) || c.telefone.length > 20) {
    e.telefone = "Telefone incompleto. Inclua o DDD."
  }

  if (
    c.email.trim() &&
    !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(c.email.trim())
  ) {
    e.email = "E-mail em formato inválido."
  }

  if (c.email.length > 100) e.email = "O e-mail deve ter no máximo 100 caracteres."
  return e
}

/**
 * Campos de cliente.
 * Usado no cadastro completo e no cadastro rápido dentro da venda.
 */
export function ClienteForm({
  dados,
  onChange,
  erros,
  compacto,
}: {
  dados: ClienteFormDados
  onChange: (d: ClienteFormDados) => void
  erros: Partial<Record<keyof ClienteFormDados, string>>
  compacto?: boolean
}) {
  const set = <K extends keyof ClienteFormDados>(k: K, v: string) => {
    onChange({
      ...dados,
      [k]: v,
    })
  }

  const h = compacto ? "h-9" : "h-10"

  return (
    <div className={cn("grid gap-4", "sm:grid-cols-2")}>
      <Field label="Nome" erro={erros.nome}>
        {(p) => (
          <Input
            {...p}
            className={cn("bg-card", h)}
            value={dados.nome}
            onChange={(e) => set("nome", e.target.value)}
            placeholder="Marina"
            maxLength={100}
            autoComplete="given-name"
            autoFocus
          />
        )}
      </Field>

      <Field label="Sobrenome" erro={erros.sobrenome} opcional>
        {(p) => (
          <Input
            {...p}
            className={cn("bg-card", h)}
            value={dados.sobrenome ?? ""}
            onChange={(e) => set("sobrenome", e.target.value)}
            placeholder="Alves Ribeiro"
            maxLength={100}
            autoComplete="family-name"
          />
        )}
      </Field>

      <Field label="CPF" erro={erros.cpf}>
        {(p) => (
          <Input
            {...p}
            inputMode="numeric"
            className={cn("bg-card tabular", h)}
            value={dados.cpf}
            onChange={(e) => set("cpf", mascaraCPF(e.target.value))}
            placeholder="000.000.000-00"
            autoComplete="off"
          />
        )}
      </Field>

      <Field label="Telefone" erro={erros.telefone}>
        {(p) => (
          <Input
            {...p}
            inputMode="numeric"
            className={cn("bg-card tabular", h)}
            value={dados.telefone}
            onChange={(e) =>
              set("telefone", mascaraTelefone(e.target.value))
            }
            placeholder="(11) 90000-0000"
            autoComplete="tel"
          />
        )}
      </Field>

      <Field
        label="E-mail"
        erro={erros.email}
        opcional
        className="sm:col-span-2"
      >
        {(p) => (
          <Input
            {...p}
            type="email"
            className={cn("bg-card", h)}
            value={dados.email}
            onChange={(e) => set("email", e.target.value)}
            placeholder="nome@email.com"
            maxLength={100}
            autoComplete="email"
          />
        )}
      </Field>
    </div>
  )
}
