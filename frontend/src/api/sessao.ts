// Identifica o ciclo de autenticação, inclusive um novo login da mesma conta.
// Requisições antigas podem terminar, mas seu 401 não invalida a sessão nova.
let geracao = 0

export function geracaoDaSessao() {
  return geracao
}

export function iniciarTransicaoDeSessao() {
  return ++geracao
}

export function pertenceASessaoAtual(origem: number) {
  return origem === geracao
}
