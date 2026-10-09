import { AbsoluteFill, interpolate, useCurrentFrame } from "remotion"

import { entrada, progresso } from "../anim"
import { Logo } from "./logo"

/** Logo + nome, usado na abertura e no encerramento. */
function Marca({ f, frase, subfrase }: { f: number; frase: string; subfrase?: string }) {
  const logo = entrada(f, 0)
  const nome = progresso(f, 8, 30)
  const linha = progresso(f, 18, 40)
  const linha2 = progresso(f, 26, 48)

  return (
    <div className="flex flex-col items-center gap-7">
      <div className="flex items-center gap-6">
        <div style={{ transform: `scale(${logo}) rotate(${(1 - logo) * -20}deg)`, opacity: logo }}>
          <Logo tamanho={128} />
        </div>
        <div style={{ clipPath: `inset(0 ${(1 - nome) * 100}% 0 0)` }}>
          <p
            className="text-[104px] leading-none font-semibold tracking-[-0.04em]"
            style={{ transform: `translateX(${(1 - nome) * -30}px)` }}
          >
            AutoSystem
          </p>
        </div>
      </div>
      <p
        className="text-muted-foreground text-[34px] font-medium tracking-[-0.01em]"
        style={{ opacity: linha, transform: `translateY(${(1 - linha) * 16}px)` }}
      >
        {frase}
      </p>
      {subfrase && (
        <p
          className="text-apoio text-[24px] font-medium"
          style={{ opacity: linha2, transform: `translateY(${(1 - linha2) * 12}px)` }}
        >
          {subfrase}
        </p>
      )}
    </div>
  )
}

export function Abertura() {
  const f = useCurrentFrame()
  const saida = progresso(f, 58, 78)
  return (
    <AbsoluteFill
      className="items-center justify-center"
      style={{ opacity: 1 - saida, transform: `scale(${1 + saida * 0.12})`, filter: `blur(${saida * 8}px)` }}
    >
      <Marca f={f} frase="Gestão completa para concessionárias" />
    </AbsoluteFill>
  )
}

export function Encerramento({ duracao }: { duracao: number }) {
  const f = useCurrentFrame()
  const fim = interpolate(f, [duracao - 12, duracao], [1, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  })
  return (
    <AbsoluteFill className="items-center justify-center" style={{ opacity: fim }}>
      <Marca f={f - 6} frase="Estoque, vendas e financeiro em um só lugar." subfrase="Do cadastro do veículo à comissão do vendedor" />
    </AbsoluteFill>
  )
}
