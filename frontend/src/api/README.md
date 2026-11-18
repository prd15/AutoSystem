# `src/api` — camada de acesso ao back-end

Funções tipadas, uma por endpoint, seguindo `docs/04-contrato-de-api.md`.

Todos os dados de negócio, inclusive os contadores e a paleta, vêm desta camada.
O store do protótipo foi removido. Opções estáticas ficam em `src/lib/opcoes.ts`.
Tema continua local; usuários, senhas e configurações de negócio não são persistidos no navegador.

| Arquivo | Conteúdo |
|---|---|
| `client.ts` | `fetch` com base `/api`, JSON, query string, `ApiError` com `status`, `campos` e `dados` |
| `tipos.ts` | DTOs de transporte. Dinheiro é `Decimal` (`number` no JSON); toda data é `DataISO` (`yyyy-mm-dd`), sem hora — inclusive `criado_em` e `atualizado_em` |
| `veiculos.ts`, `clientes.ts`, `vendas.ts`, `reservas.ts`, `parceiros.ts`, `usuarios.ts`, `indicadores.ts` | Recursos tipados da API |
| `financeiro.ts` | Lançamentos, resumo, comissões e financiamentos |
| `auth.ts` | Login, sessão atual, logout, atualização de conta e alteração de senha |
| `configuracoes.ts` | GET/PUT de concessionária, parâmetros comerciais e financeiros; somente Admin salva |
| `sessao.ts` | Geração que descarta respostas e efeitos de sessões anteriores |

## Padrão para ligar uma tela à API

O padrão adotado no Estoque é `useEffect + AbortController`.

1. A leitura da API fica em um `useEffect`.
2. Toda requisição de leitura que aceitar `AbortSignal` deve ser cancelada no cleanup
   do efeito para evitar que uma resposta antiga atualize a tela.
3. A tela deve representar separadamente os estados de carregamento, erro e lista vazia.
4. Valores monetários são transportados como `number` no JSON. Não é necessária
   conversão entre string decimal e `number` na camada de API.
5. Nos formulários, `ApiError.message` deve ser exibido ao usuário e `ApiError.campos`
   deve alimentar os erros dos respectivos campos.
6. Conflitos retornados pelo servidor devem ser tratados pelo `status` e, quando
   necessário, pelos dados adicionais disponíveis em `ApiError.dados`.
7. Depois de criar, editar ou excluir um recurso, a tela deve recarregar os dados pela
   API. Não deve assumir que o estado local representa o estado persistido no servidor.
8. Não reintroduzir o store: Oxlint bloqueia seus imports. Estado de formulário, respostas da API e travas de requisições podem permanecer em React.

Exemplo de leitura:

```ts
import { useEffect, useState } from "react"

import { ApiError, veiculosApi, type VeiculoDTO } from "@/api"

const [lista, setLista] = useState<VeiculoDTO[]>([])
const [carregando, setCarregando] = useState(true)
const [erro, setErro] = useState<string | null>(null)

useEffect(() => {
  const controller = new AbortController()

  const carregar = async () => {
    setCarregando(true)
    setErro(null)

    try {
      const resposta = await veiculosApi.listar(
        { busca, status },
        controller.signal,
      )

      if (!controller.signal.aborted) {
        setLista(resposta.itens)
      }
    } catch (e) {
      if (controller.signal.aborted) return

      setErro(
        e instanceof ApiError
          ? e.message
          : "Não foi possível carregar os dados.",
      )
    } finally {
      if (!controller.signal.aborted) {
        setCarregando(false)
      }
    }
  }

  void carregar()

  return () => controller.abort()
}, [busca, status])
```

Exemplo de mutação:

```ts
try {
  await veiculosApi.atualizar(id, dados)
  await recarregar()
} catch (e) {
  if (e instanceof ApiError) {
    toast.error(e.message)
    setErros(e.campos)
  }
}
```

## Piloto: Estoque

A tela de Estoque é a referência inicial para a migração das demais telas.

Ela deve:

- carregar veículos pela `veiculosApi`;
- enviar filtros e ordenação para a API;
- representar carregamento, erro e resultado vazio;
- criar e editar veículos pela API;
- excluir pela API e tratar `409` quando houver venda vinculada;
- usar os erros de campo enviados pelo servidor nos formulários;
- recarregar a listagem depois de uma mutação concluída;
- manter o vendedor sem ações administrativas de cadastro, edição e exclusão;
- não depender de `@/data/store` para dados de veículos.

## Usuários

A camada de usuários acompanha os endpoints disponíveis no back-end:

- `usuariosApi.listar(busca)` → `GET /api/usuarios`
- `usuariosApi.obter(id)` → `GET /api/usuarios/{id}`
- `usuariosApi.criar(dados)` → `POST /api/usuarios`

Os perfis aceitos são `ADMIN`, `GERENTE` e `VENDEDOR`. No cadastro, `perfil` é opcional;
quando não informado, o back-end assume `VENDEDOR`. A senha é enviada apenas no cadastro
e nunca faz parte de `UsuarioDTO`.

## Configuração

| Variável | Onde | Padrão |
|---|---|---|
| `VITE_API_URL` | `vite.config.ts` (proxy em dev) | `http://localhost:8080` |
| `VITE_API_BASE` | `client.ts` (prefixo das rotas) | `/api` |

Copie `.env.example` para `.env.local` para sobrescrever.
