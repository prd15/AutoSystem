# Vídeo de apresentação (Remotion)

Motion graphics de 20 segundos do AutoSystem para o site. Feito com [Remotion](https://www.remotion.dev):
cada quadro é um componente React, renderizado num Chrome headless e juntado em vídeo.

- **1920 × 1080, 30 fps, 20 s, sem áudio.** Abre e fecha no mesmo fundo, então roda em loop sem corte.
- **Identidade visual:** "AutoSystem · Aqua · Design System 03" do Figma (Foundations, tema Dark).
  Os tokens estão em `src/estilo.css`, com os mesmos nomes do `frontend/src/index.css`.
- **Componentes reais do front:** `KpiCard`, `StatusBadge`, `VeiculoTile` e `CorSwatch` vêm de
  `../frontend/src` pelo alias `@/`. As telas usam dados fictícios (`src/dados.ts`), sem back-end.

## Rodar

```bash
cd video
npm install
npm run studio   # editor com linha do tempo em http://localhost:3000
npm run render   # gera out/autosystem.mp4, out/autosystem.webm e out/autosystem-capa.jpg
```

Não precisa instalar o `frontend/`: as dependências dos componentes importados saem do
`node_modules` daqui (`remotion.config.ts`). Na primeira renderização o Remotion baixa o Chrome
Headless Shell dele.

## Estrutura

| Arquivo | O que é |
|---|---|
| `src/tempo.ts` | Linha do tempo: quadros de cada cena |
| `src/Apresentacao.tsx` | Composição: fundo, câmera da janela, cursor e legendas |
| `src/cenas/marca.tsx` | Abertura e encerramento com o logo |
| `src/cenas/janela.tsx` | Janela do app: barra lateral e header do Figma |
| `src/cenas/visao-geral.tsx`, `estoque.tsx`, `financeiro.tsx` | Conteúdo de cada tela |
| `src/dados.ts` | Dados fictícios |

Regra do Remotion: toda animação sai de `useCurrentFrame()`. Transição CSS, `animation` e
animação de biblioteca de gráfico não funcionam na renderização.

## Licença

O Remotion é gratuito para pessoas físicas, empresas de até 3 pessoas e organizações sem fins
lucrativos. Confira em https://www.remotion.dev/license antes de publicar.

## No site

Use o MP4 e o WebM no tema do WordPress, com a capa como `poster`, em autoplay, sem som e em loop.
