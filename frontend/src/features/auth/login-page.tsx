import { useRef, useState } from "react"
import {
  Eye,
  EyeOff,
} from "lucide-react"
import { toast } from "sonner"

import { useAuth } from "@/auth-context"
import { AutoSystemLogo } from "@/components/autosystem-logo"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"

export function LoginPage() {
  const [orientacaoSenha, setOrientacaoSenha] = useState(false)
  const { entrar, avisoLogout, transicaoPendente, logoutIncerto, confirmarSaida } = useAuth()
  const submissao = useRef(false)

  const [email, setEmail] =
    useState("")

  const [senha, setSenha] =
    useState("")

  const [
    mostrarSenha,
    setMostrarSenha,
  ] = useState(false)

  const [carregando, setCarregando] =
    useState(false)

  const fazerLogin = async (
    evento: React.FormEvent
  ) => {
    evento.preventDefault()
    if (submissao.current || transicaoPendente || logoutIncerto) return

    if (!email.trim()) {
      toast.error(
        "Informe seu e-mail."
      )
      return
    }

    if (!senha) {
      toast.error(
        "Informe sua senha."
      )
      return
    }

    submissao.current = true
    setCarregando(true)

    const resultado = await entrar(
      email,
      senha
    )

    setCarregando(false)
    submissao.current = false

    if (!resultado.sucesso) {
      toast.error(
        resultado.mensagem ??
          "Não foi possível entrar."
      )
      return
    }

    toast.success(
      "Login realizado com sucesso."
    )
  }

  return (
    <main className="grid min-h-dvh grid-rows-[auto_1fr] bg-[#FDFDFD] text-[#101928] dark:bg-background dark:text-foreground lg:grid-cols-[680fr_664fr] lg:grid-rows-1">
      {/* Os limites preservam a prancha de 872 px; dvh comprime espaços antes de reduzir conteúdo. */}
      <section aria-label="AutoSystem — gestão automotiva" className="min-w-0 bg-[#101928] px-6 py-6 text-[#FDFDFD] lg:flex lg:flex-col lg:px-14 lg:pt-[clamp(24px,calc(6dvh_-_4.32px),48px)] lg:pb-[clamp(24px,calc(12dvh_-_36.64px),68px)]">
        <AutoSystemLogo variant="login" decorative className="w-[213px]" />
        <h1 className="sr-only lg:not-sr-only lg:mt-[clamp(24px,calc(30dvh_-_165.6px),96px)] lg:text-[clamp(1.75rem,3.125vw,2.625rem)] lg:leading-[1.2857] lg:font-semibold lg:tracking-[-0.02em]">
          Sua operação automotiva,<br className="hidden xl:block" /> em um só lugar.
        </h1>
        <p className="mt-3 text-sm text-[#8F99AA] lg:mt-[clamp(12px,calc(10dvh_-_63.2px),24px)] lg:text-lg lg:leading-[26px]">
          Estoque, vendas e gestão trabalhando juntos.
        </p>
        <ol className="hidden space-y-4 lg:mt-[clamp(24px,calc(30dvh_-_171.6px),90px)] lg:block">
          {[
            ["01", "Estoque", "Disponibilidade em uma só visão."],
            ["02", "Vendas", "Cada negociação, acompanhada."],
            ["03", "Financeiro", "Clareza para decidir o próximo passo."],
          ].map(([numero, titulo, descricao], indice) => (
            <li key={numero} className={`flex min-h-[clamp(72px,calc(10dvh_+_6.8px),94px)] w-[calc(100%_-_84px)] max-w-[470px] items-center gap-10 rounded-2xl px-6 py-4 ${indice === 1 ? "ml-[42px] bg-[#0361F5]" : `bg-[#1D2635] ${indice === 2 ? "ml-[84px]" : ""}`}`}>
              <span aria-hidden="true" className={`text-sm ${indice === 1 ? "text-white" : "text-[#1496FC]"}`}>{numero}</span>
              <div className="min-w-0">
                <h2 className="text-lg leading-6 font-semibold">{titulo}</h2>
                <p className={`mt-1 text-[13px] leading-[18px] ${indice === 1 ? "text-white" : "text-[#8F99AA]"}`}>{descricao}</p>
              </div>
            </li>
          ))}
        </ol>
        <p className="mt-auto hidden pt-[clamp(24px,calc(10dvh_-_39.2px),48px)] text-[11px] leading-4 text-[#8F99AA] lg:block">AUTOSYSTEM · SUA GESTÃO EM MOVIMENTO</p>
      </section>

      <section aria-labelledby="login-titulo" className="flex min-w-0 items-start justify-center px-6 py-10 sm:px-10 lg:items-center lg:px-12 lg:py-[clamp(24px,6dvh,64px)]">
        <div className="w-full max-w-[400px]">
          <h2 id="login-titulo" className="text-[30px] leading-[38px] font-semibold tracking-[-0.02em]">Bem-vindo de volta</h2>
          <p className="mt-2 text-sm leading-6 text-[#565C67] dark:text-muted-foreground">Entre para acessar seu espaço de trabalho.</p>

          <form onSubmit={fazerLogin} className="mt-7">
            <div className="space-y-2">
              <Label htmlFor="login-email" className="text-sm leading-5 font-normal">E-mail</Label>
              <Input id="login-email" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="voce@empresa.com.br" className="h-11 border-[#8F99AA] bg-transparent text-base shadow-none placeholder:text-[#565C67] md:text-sm dark:border-input dark:placeholder:text-muted-foreground" autoFocus />
            </div>
            <div className="mt-6 space-y-2">
              <Label htmlFor="login-senha" className="text-sm leading-5 font-normal">Senha</Label>
              <div className="relative">
                <Input id="login-senha" type={mostrarSenha ? "text" : "password"} autoComplete="current-password" value={senha} onChange={(e) => setSenha(e.target.value)} placeholder="••••••••" className="h-11 border-[#8F99AA] bg-transparent pr-12 text-base shadow-none placeholder:text-[#565C67] md:text-sm dark:border-input dark:placeholder:text-muted-foreground" />
                <button type="button" onClick={() => setMostrarSenha(atual => !atual)} className="absolute inset-y-0 right-0 flex w-11 items-center justify-center rounded-md text-[#565C67] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring dark:text-muted-foreground" aria-label={mostrarSenha ? "Ocultar senha" : "Mostrar senha"} aria-pressed={mostrarSenha}>
                  {mostrarSenha ? <EyeOff aria-hidden="true" className="size-4" /> : <Eye aria-hidden="true" className="size-4" />}
                </button>
              </div>
            </div>
            <button type="button" aria-expanded={orientacaoSenha} aria-controls="login-orientacao-senha" onClick={() => setOrientacaoSenha(atual => !atual)} className="mt-4 min-h-11 rounded-sm text-left text-sm text-[#0361F5] underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring dark:text-[#1496FC]">Esqueci minha senha</button>
            <p id="login-orientacao-senha" role="status" hidden={!orientacaoSenha} className="mt-2 text-sm leading-6 text-[#565C67] dark:text-muted-foreground">Para redefinir sua senha, procure o administrador responsável pela sua empresa.</p>
            <Button type="submit" className="mt-4 h-12 w-full bg-[#0361F5] text-white hover:bg-[#0361F5]/90" disabled={carregando || transicaoPendente || logoutIncerto}>
              {carregando ? "Entrando..." : "Entrar na minha conta"}
            </Button>
          </form>

          {avisoLogout && <p role="status" className="mt-5 text-sm text-[#565C67] dark:text-muted-foreground">{avisoLogout}</p>}
          {logoutIncerto && <Button type="button" variant="outline" className="mt-3 min-h-11 w-full" disabled={transicaoPendente} onClick={() => void confirmarSaida()}>Verificar saída no servidor</Button>}

          <div className="mt-7 border-t border-[#E4E7EC] pt-7 dark:border-border">
            <p className="text-[13px] leading-5">Ainda não tem acesso?</p>
            <p className="mt-1 text-[13px] leading-5 text-[#565C67] dark:text-muted-foreground">Solicite um convite ao administrador da sua empresa.</p>
          </div>
        </div>
      </section>
    </main>
  )
}
