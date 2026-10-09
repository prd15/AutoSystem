import path from "node:path"
import { Config } from "@remotion/cli/config"
import { enableTailwind } from "@remotion/tailwind-v4"

Config.setVideoImageFormat("jpeg")
Config.setOverwriteOutput(true)

Config.overrideWebpackConfig((config) => {
  const comTailwind = enableTailwind(config)
  return {
    ...comTailwind,
    resolve: {
      ...comTailwind.resolve,
      // Os componentes vêm de ../frontend/src: o alias @/ é o mesmo do Vite, e as
      // dependências deles (react, clsx, lucide...) saem do node_modules daqui,
      // para não carregar duas cópias do React nem exigir npm install no front.
      alias: {
        ...(comTailwind.resolve?.alias ?? {}),
        "@": path.resolve(process.cwd(), "../frontend/src"),
      },
      modules: [path.resolve(process.cwd(), "node_modules"), "node_modules"],
    },
  }
})
