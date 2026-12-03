/** Espelha commons/Formatos.java; não transforma o texto digitado. */
export const nomePessoaValido = (valor: string) => /^\s*\p{L}[\p{L} .'’-]*$/u.test(valor)
export const temLetra = (valor: string) => /^.*\p{L}.*$/u.test(valor)
export const corValida = (valor: string) => /^\s*\p{L}[\p{L} -]*$/u.test(valor)
export const nomeCompleto = (nome: string, sobrenome = "") => [nome.trim(), sobrenome.trim()].filter(Boolean).join(" ")

export function erroNome(valor: string) {
  if (!valor.trim()) return "Informe o nome."
  if (valor.length > 100) return "O nome deve ter no máximo 100 caracteres."
  if (!nomePessoaValido(valor)) return "Use letras, espaços, hífen, apóstrofos ou ponto no nome."
}

export function erroComissao(valor: number, teto: number, original?: number) {
  if (!Number.isFinite(valor) || valor < 0 || valor > 100) return "Informe uma comissão entre 0 e 100%."
  if (Math.abs(valor * 100 - Math.round(valor * 100)) > 0.000001) return "A comissão deve ter no máximo duas casas decimais."
  // Compara centavos de percentual, preservando a exceção histórica do servidor.
  const arredondada = Math.floor(valor * 100 + 0.50000001) / 100
  if (arredondada > teto && arredondada !== original) return `A comissão não pode passar de ${teto.toFixed(2).replace(".", ",")}%.`
}

/** Aritmética de calendário sem conversão da data civil para o fuso do navegador. */
export function somarDiasISO(data: string, dias: number) {
  const resultado = new Date(`${data}T12:00:00Z`)
  resultado.setUTCDate(resultado.getUTCDate() + dias)
  return resultado.toISOString().slice(0, 10)
}

export function erroAdesao(data: string, hoje: string, editando: boolean) {
  if (!data) return "Informe a data de adesão."
  if (!editando && data < hoje) return "A data de adesão não pode ser anterior a hoje."
}

export function erroPrimeiraParcela(data: string, hoje: string, prazo: number) {
  if (!data) return "Informe a data da primeira parcela."
  if (data <= hoje) return "A data da primeira parcela deve ser depois de hoje."
  const limite = somarDiasISO(hoje, prazo)
  if (data > limite) return `A primeira parcela deve ser em até ${prazo} dias (até ${limite.split("-").reverse().join("/")}).`
}

export function errosLimitesVenda(data: string, valor: number | null, preco: number, hoje: string, dias: number, acrescimo: number) {
  const erros: Record<string, string> = {}
  const minima = somarDiasISO(hoje, -dias)
  if (!data) erros.data = "Informe a data da venda."
  else if (data > hoje) erros.data = "A data da venda não pode ser futura."
  else if (data < minima) erros.data = `A venda pode ser retroativa em até ${dias} dias (desde ${minima.split("-").reverse().join("/")}).`
  const tetoCentavos = Math.floor(Math.round(preco * 100) * (100 + acrescimo) / 100 + 0.50000001)
  if (valor !== null && Math.round(valor * 100) > tetoCentavos) erros.valor = `O valor da venda pode exceder o preço do veículo em até ${acrescimo.toFixed(2).replace(".", ",")}%.`
  return erros
}

/** Mesmas regras e frases do POST /api/reservas (docs/contrato-de-api.md): validade opcional, entre hoje e hoje + prazo. */
export function erroValidadeReserva(data: string, hoje: string, prazo: number) {
  if (!data) return
  if (data < hoje) return "A validade da reserva não pode estar no passado."
  const limite = somarDiasISO(hoje, prazo)
  if (data > limite) return `A reserva pode valer no máximo ${prazo} dias (até ${limite.split("-").reverse().join("/")}).`
}

/** Sinal obrigatório e maior que zero, em centavos; o teto (preço do veículo) fica com a API. */
export function erroSinalReserva(centavos: number | null) {
  if (centavos === null) return "Informe o valor do sinal."
  if (centavos <= 0) return "O sinal deve ser maior que zero."
}

/** CNPJ de parceiro é opcional: 12 letras ou números e 2 dígitos, como no POST /api/parceiros. */
export function erroCnpjParceiro(valor: string) {
  const limpo = valor.toUpperCase().replace(/[^0-9A-Z]/g, "")
  if (limpo && !/^[0-9A-Z]{12}[0-9]{2}$/.test(limpo)) return "CNPJ inválido: informe os 14 caracteres (ex.: 12.345.678/0001-90)."
}

/** Desconto da 1ª parcela digitado com vírgula: de 0 a 10%, até duas casas (docs/contrato-de-api.md, Configurações). */
export function erroDescontoPrimeiraParcela(valor: string, produto: "financiamento" | "consórcio") {
  if (!/^\d{1,3}(?:,\d{1,2})?$/.test(valor) || Number(valor.replace(",", ".")) > 10) return `O desconto da 1ª parcela do ${produto} deve ficar entre 0% e 10%.`
}

/** Mesmas regras e frases da API para o vencimento da 1ª parcela da cota. */
export function erroVencimentoCota(vencimento: string, adesao: string, prazo: number) {
  if (vencimento < adesao) return "O vencimento da 1ª parcela não pode ser anterior à data de adesão."
  const limite = somarDiasISO(adesao, prazo)
  if (vencimento > limite) return `O vencimento da 1ª parcela deve ser em até ${prazo} dias depois da adesão (até ${limite.split("-").reverse().join("/")}).`
}
