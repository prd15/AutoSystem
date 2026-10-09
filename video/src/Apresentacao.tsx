import "@fontsource-variable/inter"
import { AbsoluteFill, interpolate, Sequence, spring, useCurrentFrame } from "remotion"

import { entrada, progresso } from "./anim"
import { Abertura, Encerramento } from "./cenas/marca"
import { Cursor, type Passo } from "./cenas/cursor"
import { Estoque, QUADRO_VENDA } from "./cenas/estoque"
import { Financeiro } from "./cenas/financeiro"
import { Janela, type RotaVideo } from "./cenas/janela"
import { VisaoGeral } from "./cenas/visao-geral"
import { ABERTURA, ENCERRAMENTO, FPS, JANELA, SECOES } from "./tempo"

const { visaoGeral, estoque, financeiro } = SECOES
const TROCA_ESTOQUE = estoque.inicio
const TROCA_FINANCEIRO = financeiro.inicio

const SELECAO: [number, RotaVideo][] = [
  [TROCA_ESTOQUE - 8, "visao-geral"],
  [TROCA_ESTOQUE, "estoque"],
  [TROCA_FINANCEIRO - 8, "estoque"],
  [TROCA_FINANCEIRO, "financeiro"],
]

/** Coordenadas na janela (1440 × 860): itens da barra lateral e o status do 1º veículo. */
const PASSOS: Passo[] = [
  { em: TROCA_ESTOQUE - 40, x: 620, y: 520 },
  { em: TROCA_ESTOQUE - 8, x: 92, y: 165, clique: true },
  { em: TROCA_ESTOQUE + QUADRO_VENDA - 6, x: 1360, y: 256, clique: true },
  { em: TROCA_FINANCEIRO - 8, x: 120, y: 400, clique: true },
  { em: TROCA_FINANCEIRO + 40, x: 700, y: 640 },
]

const LEGENDAS = [
  { inicio: visaoGeral.inicio, texto: "Os indicadores do mês num só painel" },
  { inicio: estoque.inicio, texto: "Estoque com status por cor e venda em um clique" },
  { inicio: financeiro.inicio, texto: "Fluxo de caixa e comissões sempre em dia" },
]

const TITULOS = ["Visão geral", "Estoque", "Gestão Financeira"]

export function Apresentacao() {
  const frame = useCurrentFrame()
  return (
    <AbsoluteFill className="font-sans text-foreground" style={{ background: "var(--azul-marinho)" }}>
      <Fundo frame={frame} />
      <Sequence from={ABERTURA.inicio} durationInFrames={ABERTURA.duracao}>
        <Abertura />
      </Sequence>
      <Sequence from={JANELA.inicio} durationInFrames={JANELA.duracao}>
        <CenaJanela />
      </Sequence>
      <Sequence from={ENCERRAMENTO.inicio} durationInFrames={ENCERRAMENTO.duracao}>
        <Encerramento duracao={ENCERRAMENTO.duracao} />
      </Sequence>
    </AbsoluteFill>
  )
}

/** Fundo azul-marinho da marca com brilhos do azul principal e do azul de apoio. */
function Fundo({ frame }: { frame: number }) {
  const t = frame / FPS
  return (
    <AbsoluteFill style={{ overflow: "hidden" }}>
      <div
        className="absolute rounded-full"
        style={{ width: 900, height: 900, left: -200 + Math.sin(t * 0.5) * 60, top: -300 + Math.cos(t * 0.4) * 40, background: "rgb(3 97 245 / 0.45)", filter: "blur(140px)" }}
      />
      <div
        className="absolute rounded-full"
        style={{ width: 800, height: 800, right: -200 + Math.cos(t * 0.45) * 60, bottom: -300 + Math.sin(t * 0.35) * 50, background: "rgb(20 150 252 / 0.3)", filter: "blur(140px)" }}
      />
    </AbsoluteFill>
  )
}

function CenaJanela() {
  const f = useCurrentFrame()
  const chegada = spring({ frame: f, fps: FPS, config: { damping: 22, stiffness: 90, mass: 1.1 } })
  const saida = progresso(f, JANELA.duracao - 26, JANELA.duracao)
  const zoom = interpolate(f, [0, JANELA.duracao], [1.1, 1.16])
  const escala = (0.78 + chegada * 0.22) * zoom * (1 - saida * 0.18)
  const inclinacao = (1 - chegada) * 22

  const secao = f >= financeiro.inicio ? 2 : f >= estoque.inicio ? 1 : 0

  return (
    <AbsoluteFill className="items-center justify-center" style={{ perspective: 2400 }}>
      <div
        className="relative"
        style={{
          transform: `translateY(${(1 - chegada) * 160 - 18}px) scale(${escala}) rotateX(${inclinacao}deg)`,
          opacity: Math.min(chegada * 1.6, 1) * (1 - saida),
          filter: `blur(${saida * 10}px)`,
        }}
      >
        <Janela frame={f} selecao={SELECAO} titulo={<Titulo f={f} secao={secao} />}>
          <Secao inicio={visaoGeral.inicio} duracao={visaoGeral.duracao}>
            <VisaoGeral />
          </Secao>
          <Secao inicio={estoque.inicio} duracao={estoque.duracao}>
            <Estoque />
          </Secao>
          <Secao inicio={financeiro.inicio} duracao={financeiro.duracao} ultima>
            <Financeiro />
          </Secao>
        </Janela>
        <Cursor frame={f} passos={PASSOS} aparece={TROCA_ESTOQUE - 56} some={TROCA_FINANCEIRO + 50} />
      </div>
      <Legenda f={f} />
    </AbsoluteFill>
  )
}

/** Conteúdo de uma seção: começa no seu quadro e sai em fade antes da próxima. */
function Secao({ inicio, duracao, ultima, children }: { inicio: number; duracao: number; ultima?: boolean; children: React.ReactNode }) {
  const f = useCurrentFrame()
  const local = f - inicio
  const saida = ultima ? 0 : progresso(local, duracao - 8, duracao)
  return (
    <Sequence from={inicio} durationInFrames={duracao} layout="none">
      <div className="absolute inset-0" style={{ opacity: 1 - saida, transform: `translateY(${saida * -10}px)` }}>
        {children}
      </div>
    </Sequence>
  )
}

function Titulo({ f, secao }: { f: number; secao: number }) {
  const inicio = [visaoGeral.inicio, estoque.inicio, financeiro.inicio][secao]!
  const p = progresso(f, inicio, inicio + 10)
  return (
    <span className="absolute left-0" style={{ opacity: p, transform: `translateY(${(1 - p) * 6}px)` }}>
      {TITULOS[secao]}
    </span>
  )
}

function Legenda({ f }: { f: number }) {
  const atual = [...LEGENDAS].reverse().find((l) => f >= l.inicio)!
  const p = entrada(f, atual.inicio + 14)
  const saida = progresso(f, JANELA.duracao - 30, JANELA.duracao - 14)
  return (
    <div
      className="glass shadow-pop absolute bottom-[34px] left-1/2 rounded-full px-7 py-3.5 text-[26px] font-semibold tracking-[-0.01em]"
      style={{ opacity: p * (1 - saida), transform: `translateX(-50%) translateY(${(1 - p) * 20}px)` }}
    >
      {atual.texto}
    </div>
  )
}
