type LogoProps = {
  className?: string
  decorative?: boolean
} & (
  | { variant?: "full"; background: "light" | "dark" }
  | { variant: "symbol"; background?: never }
  | { variant: "wordmark"; background: "dark" }
  | { variant: "login"; background?: never }
)

/** O fundo efetivo é informado pelo contexto, inclusive em painéis de tema fixo. */
export function AutoSystemLogo(props: LogoProps) {
  const variant = props.variant ?? "full"
  const asset = variant === "login" ? "logo-login" : variant === "symbol" ? "symbol" : variant === "wordmark" ? "wordmark-dark" : `logo-${props.background}`
  const [width, height] = variant === "login" ? [213, 34] : variant === "symbol" ? [251, 139.361] : variant === "wordmark" ? [420, 82]
    : props.background === "dark" ? [334, 65.3062] : [694, 138.361]

  return <img src={`/brand/${asset}.svg`} width={width} height={height}
    alt={props.decorative ? "" : "AutoSystem"} aria-hidden={props.decorative ? true : undefined}
    className={`block h-auto max-w-full ${props.className ?? ""}`} draggable={false} />
}
