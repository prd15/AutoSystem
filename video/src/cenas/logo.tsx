/** Ícone da marca como no Figma: bloco com degradê #2E91FF → #0A54DD e o carro em branco. */
export function Logo({ tamanho = 32 }: { tamanho?: number }) {
  return (
    <div
      className="relative flex shrink-0 items-center justify-center"
      style={{
        width: tamanho,
        height: tamanho,
        borderRadius: tamanho * 0.28,
        background: "linear-gradient(180deg, #2e91ff, #0a54dd)",
        boxShadow: "inset 0 1px 0 rgb(255 255 255 / 0.35), 0 1px 1px rgb(0 0 0 / 0.2)",
      }}
    >
      <svg viewBox="6 9 20 17" width={tamanho * 0.62} height={tamanho * 0.62}>
        <path
          d="M8 19l2.2-5.5A2 2 0 0 1 12.1 12h7.8a2 2 0 0 1 1.9 1.5L24 19v4a1 1 0 0 1-1 1h-1.5a1 1 0 0 1-1-1v-1h-9v1a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1v-4zm3.2-1h9.6l-1.3-3.4H12.5L11.2 18zm-.7 3.5a1.3 1.3 0 1 0 0-2.6 1.3 1.3 0 0 0 0 2.6zm11 0a1.3 1.3 0 1 0 0-2.6 1.3 1.3 0 0 0 0 2.6z"
          fill="#fdfdfd"
        />
      </svg>
    </div>
  )
}
