import { Composition } from "remotion"

import { Apresentacao } from "./Apresentacao"
import { DURACAO, FPS } from "./tempo"
import "./estilo.css"

export function Root() {
  return (
    <Composition
      id="Apresentacao"
      component={Apresentacao}
      durationInFrames={DURACAO}
      fps={FPS}
      width={1920}
      height={1080}
    />
  )
}
