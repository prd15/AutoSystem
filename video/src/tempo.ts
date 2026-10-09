/** Linha do tempo do vídeo, em quadros (30 por segundo, 20 segundos). */
export const FPS = 30
export const DURACAO = 20 * FPS

export const ABERTURA = { inicio: 0, duracao: 80 }
export const JANELA = { inicio: 64, duracao: 476 }
export const ENCERRAMENTO = { inicio: 516, duracao: DURACAO - 516 }

/** Seções dentro da janela, em quadros relativos ao início dela. */
export const SECOES = {
  visaoGeral: { inicio: 0, duracao: 180 },
  estoque: { inicio: 180, duracao: 150 },
  financeiro: { inicio: 330, duracao: 146 },
} as const
