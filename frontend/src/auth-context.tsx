import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react"

import {
  ApiError,
  authApi,
  type UsuarioSessaoDTO,
} from "@/api"
import { store } from "@/data/store"
import { iniciarTransicaoDeSessao, pertenceASessaoAtual } from "@/api/sessao"

export type PerfilUsuario =
  | "admin"
  | "gerente"
  | "vendedor"

export type Usuario = {
  id: number
  funcionarioId: number | null
  funcionario?: UsuarioSessaoDTO["funcionario"]
  nome: string
  email: string
  senha: string
  perfil: PerfilUsuario
  ativo: boolean
}

type ResultadoLogin = {
  sucesso: boolean
  mensagem?: string
}

type ResultadoUsuario = {
  sucesso: boolean
  mensagem?: string
  usuario?: Usuario
}

type AuthContexto = {
  usuario: Usuario | null
  autenticado: boolean

  entrar: (
    email: string,
    senha: string
  ) => Promise<ResultadoLogin>

  sair: () => Promise<void>

  atualizarConta: (dados: {
    nome: string
    email: string
  }) => {
    sucesso: boolean
    mensagem?: string
  }

  alterarSenha: (
    senhaAtual: string,
    novaSenha: string
  ) => {
    sucesso: boolean
    mensagem?: string
  }

  usuarioDoFuncionario: (
    funcionarioId: number
  ) => Usuario | null

  criarUsuarioParaFuncionario: (
    funcionarioId: number,
    dados: {
      email: string
      senha: string
      perfil: PerfilUsuario
      ativo?: boolean
    }
  ) => ResultadoUsuario

  atualizarUsuarioDoFuncionario: (
    funcionarioId: number,
    dados: {
      nome?: string
      email?: string
      perfil?: PerfilUsuario
      ativo?: boolean
    }
  ) => ResultadoUsuario

  redefinirSenhaDoFuncionario: (
    funcionarioId: number,
    novaSenha: string
  ) => ResultadoUsuario
}

const AuthContext =
  createContext<AuthContexto | null>(
    null
  )

const CHAVE_USUARIOS =
  "autosystem.usuarios"

function perfilDoCargo(
  cargo: string
): PerfilUsuario {
  if (cargo === "gerente") {
    return "gerente"
  }

  if (cargo === "vendedor") {
    return "vendedor"
  }

  return "admin"
}

function usuariosIniciais(): Usuario[] {
  const funcionarios =
    store.funcionarios()

  const ativos =
    funcionarios.filter(
      (funcionario) =>
        funcionario.status ===
        "ativo"
    )

  const administrador: Usuario = {
    id: 1,
    funcionarioId: null,
    nome: "Administrador",
    email: "admin@autosystem.com.br",
    senha: "123456",
    perfil: "admin",
    ativo: true,
  }

  const usuariosDosFuncionarios = ativos.map(
    (funcionario, index): Usuario => ({
      id: index + 2,
      funcionarioId: funcionario.id,
      nome: funcionario.nome,
      email:
        funcionario.email ||
        `usuario${index + 1}@autosystem.com.br`,
      senha: "123456",
      perfil: perfilDoCargo(
        funcionario.cargo
      ),
      ativo: true,
    })
  )

  return [
    administrador,
    ...usuariosDosFuncionarios,
  ]
}

function carregarUsuarios(): Usuario[] {
  try {
    const salvo =
      localStorage.getItem(
        CHAVE_USUARIOS
      )

    if (salvo) {
      const dados = JSON.parse(
        salvo
      ) as Usuario[]

      if (
        Array.isArray(dados) &&
        dados.length > 0
      ) {
        return dados
      }
    }
  } catch {
    // Usa os dados iniciais.
  }

  const iniciais =
    usuariosIniciais()

  try {
    localStorage.setItem(
      CHAVE_USUARIOS,
      JSON.stringify(iniciais)
    )
  } catch {
    // O sistema continua funcionando
    // mesmo sem armazenamento local.
  }

  return iniciais
}

function emailNormalizado(
  email: string
) {
  return email
    .trim()
    .toLowerCase()
}

function proximoId(
  usuarios: Usuario[]
) {
  if (usuarios.length === 0) {
    return 1
  }

  return (
    Math.max(
      ...usuarios.map(
        (item) => item.id
      )
    ) + 1
  )
}

function usuarioDaSessao(
  dados: UsuarioSessaoDTO
): Usuario {
  return {
    id: dados.id,
    funcionarioId:
      dados.funcionario_id,
    funcionario: dados.funcionario,
    nome: dados.nome,
    email: dados.email,
    senha: "",
    perfil: dados.perfil,
    ativo: dados.ativo,
  }
}

export function AuthProvider({
  children,
}: {
  children: ReactNode
}) {
  const usuariosCarregados =
    useMemo(
      () => carregarUsuarios(),
      []
    )

  const [usuarios, setUsuarios] =
    useState<Usuario[]>(
      usuariosCarregados
    )

  const [usuarioId, setUsuarioId] =
    useState<number | null>(null)

  const [restaurandoSessao, setRestaurandoSessao] =
    useState(true)

  const [falhaConexao, setFalhaConexao] =
    useState(false)

  const [tentativaSessao, setTentativaSessao] =
    useState(0)

  useEffect(() => {
    let ativo = true
    const origem = iniciarTransicaoDeSessao()

    setRestaurandoSessao(true)
    setFalhaConexao(false)

    authApi.eu()
      .then((dados) => {
        if (!ativo || !pertenceASessaoAtual(origem)) return

        const usuarioServidor =
          usuarioDaSessao(dados)

        setUsuarios((atuais) => [
          ...atuais.filter(
            (item) =>
              item.id !==
              usuarioServidor.id
          ),
          usuarioServidor,
        ])
        setUsuarioId(
          usuarioServidor.id
        )
      })
      .catch((erro: unknown) => {
        if (!ativo || !pertenceASessaoAtual(origem)) return

        if (
          erro instanceof ApiError &&
          erro.status === 401
        ) {
          setUsuarioId(null)
          return
        }

        setFalhaConexao(true)
      })
      .finally(() => {
        if (ativo && pertenceASessaoAtual(origem)) {
          setRestaurandoSessao(false)
        }
      })

    return () => {
      ativo = false
    }
  }, [tentativaSessao])

  const usuario = useMemo(
    () =>
      usuarios.find(
        (item) =>
          item.id === usuarioId &&
          item.ativo
      ) ?? null,
    [usuarios, usuarioId]
  )

  const salvarUsuarios = (
    novosUsuarios: Usuario[]
  ) => {
    setUsuarios(novosUsuarios)

    try {
      localStorage.setItem(
        CHAVE_USUARIOS,
        JSON.stringify(
          novosUsuarios
        )
      )
    } catch {
      // Mantém os dados apenas
      // durante a sessão atual.
    }
  }

  const entrar = async (
    email: string,
    senha: string
  ): Promise<ResultadoLogin> => {
    const origem = iniciarTransicaoDeSessao()
    try {
      const dados =
        await authApi.login(
          email,
          senha
        )

      if (!pertenceASessaoAtual(origem)) {
        return { sucesso: false, mensagem: "Esta tentativa de login foi encerrada." }
      }
      const usuarioServidor =
        usuarioDaSessao(dados)

      setUsuarios((atuais) => [
        ...atuais.filter(
          (item) =>
            item.id !==
            usuarioServidor.id
        ),
        usuarioServidor,
      ])
      setUsuarioId(
        usuarioServidor.id
      )

      return {
        sucesso: true,
      }
    } catch (erro) {
      return {
        sucesso: false,
        mensagem:
          erro instanceof ApiError
            ? erro.message
            : "Não foi possível entrar.",
      }
    }
  }

  const sair = async () => {
    const origem = iniciarTransicaoDeSessao()
    try {
      await authApi.logout()
    } catch {
      // A sessão local também deve ser encerrada
      // se o servidor estiver indisponível.
    } finally {
      if (pertenceASessaoAtual(origem)) setUsuarioId(null)
    }
  }

  const atualizarConta = (
    dados: {
      nome: string
      email: string
    }
  ) => {
    if (!usuario) {
      return {
        sucesso: false,
        mensagem:
          "Nenhum usuário autenticado.",
      }
    }

    const nome =
      dados.nome.trim()

    const email =
      emailNormalizado(
        dados.email
      )

    if (!nome) {
      return {
        sucesso: false,
        mensagem:
          "Informe o nome do usuário.",
      }
    }

    if (!email) {
      return {
        sucesso: false,
        mensagem:
          "Informe o e-mail do usuário.",
      }
    }

    const emailEmUso =
      usuarios.some(
        (item) =>
          item.id !== usuario.id &&
          emailNormalizado(
            item.email
          ) === email
      )

    if (emailEmUso) {
      return {
        sucesso: false,
        mensagem:
          "Este e-mail já está sendo utilizado.",
      }
    }

    const novosUsuarios =
      usuarios.map((item) =>
        item.id === usuario.id
          ? {
              ...item,
              nome,
              email,
            }
          : item
      )

    salvarUsuarios(
      novosUsuarios
    )

    return {
      sucesso: true,
    }
  }

  const alterarSenha = (
    senhaAtual: string,
    novaSenha: string
  ) => {
    if (!usuario) {
      return {
        sucesso: false,
        mensagem:
          "Nenhum usuário autenticado.",
      }
    }

    if (
      usuario.senha !== senhaAtual
    ) {
      return {
        sucesso: false,
        mensagem:
          "A senha atual está incorreta.",
      }
    }

    if (
      novaSenha.length < 6
    ) {
      return {
        sucesso: false,
        mensagem:
          "A nova senha deve ter pelo menos 6 caracteres.",
      }
    }

    if (
      novaSenha === senhaAtual
    ) {
      return {
        sucesso: false,
        mensagem:
          "A nova senha deve ser diferente da senha atual.",
      }
    }

    const novosUsuarios =
      usuarios.map((item) =>
        item.id === usuario.id
          ? {
              ...item,
              senha: novaSenha,
            }
          : item
      )

    salvarUsuarios(
      novosUsuarios
    )

    return {
      sucesso: true,
    }
  }

  const usuarioDoFuncionario = (
    funcionarioId: number
  ) => {
    return (
      usuarios.find(
        (item) =>
          item.funcionarioId ===
          funcionarioId
      ) ?? null
    )
  }

  const criarUsuarioParaFuncionario = (
    funcionarioId: number,
    dados: {
      email: string
      senha: string
      perfil: PerfilUsuario
      ativo?: boolean
    }
  ): ResultadoUsuario => {
    const funcionario =
      store.obterFuncionario(
        funcionarioId
      )

    if (!funcionario) {
      return {
        sucesso: false,
        mensagem:
          "Funcionário não encontrado.",
      }
    }

    const jaPossuiUsuario =
      usuarios.some(
        (item) =>
          item.funcionarioId ===
          funcionarioId
      )

    if (jaPossuiUsuario) {
      return {
        sucesso: false,
        mensagem:
          "Este funcionário já possui acesso ao sistema.",
      }
    }

    const email =
      emailNormalizado(
        dados.email
      )

    if (!email) {
      return {
        sucesso: false,
        mensagem:
          "Informe o e-mail de acesso.",
      }
    }

    const emailEmUso =
      usuarios.some(
        (item) =>
          emailNormalizado(
            item.email
          ) === email
      )

    if (emailEmUso) {
      return {
        sucesso: false,
        mensagem:
          "Este e-mail já está sendo utilizado por outro usuário.",
      }
    }

    if (
      dados.senha.length < 6
    ) {
      return {
        sucesso: false,
        mensagem:
          "A senha inicial deve ter pelo menos 6 caracteres.",
      }
    }

    const novoUsuario: Usuario = {
      id: proximoId(usuarios),
      funcionarioId,
      nome: funcionario.nome,
      email,
      senha: dados.senha,
      perfil: dados.perfil,
      ativo:
        dados.ativo ?? true,
    }

    salvarUsuarios([
      ...usuarios,
      novoUsuario,
    ])

    return {
      sucesso: true,
      usuario: novoUsuario,
    }
  }

  const atualizarUsuarioDoFuncionario = (
    funcionarioId: number,
    dados: {
      nome?: string
      email?: string
      perfil?: PerfilUsuario
      ativo?: boolean
    }
  ): ResultadoUsuario => {
    const existente =
      usuarioDoFuncionario(
        funcionarioId
      )

    if (!existente) {
      return {
        sucesso: false,
        mensagem:
          "Este funcionário não possui acesso ao sistema.",
      }
    }

    const nome =
      dados.nome !== undefined
        ? dados.nome.trim()
        : existente.nome

    const email =
      dados.email !== undefined
        ? emailNormalizado(
            dados.email
          )
        : existente.email

    if (!nome) {
      return {
        sucesso: false,
        mensagem:
          "Informe o nome do usuário.",
      }
    }

    if (!email) {
      return {
        sucesso: false,
        mensagem:
          "Informe o e-mail de acesso.",
      }
    }

    const emailEmUso =
      usuarios.some(
        (item) =>
          item.id !== existente.id &&
          emailNormalizado(
            item.email
          ) === email
      )

    if (emailEmUso) {
      return {
        sucesso: false,
        mensagem:
          "Este e-mail já está sendo utilizado por outro usuário.",
      }
    }

    const atualizado: Usuario = {
      ...existente,
      nome,
      email,
      perfil:
        dados.perfil ??
        existente.perfil,
      ativo:
        dados.ativo ??
        existente.ativo,
    }

    const novosUsuarios =
      usuarios.map((item) =>
        item.id === existente.id
          ? atualizado
          : item
      )

    salvarUsuarios(
      novosUsuarios
    )

    if (
      usuarioId === existente.id &&
      !atualizado.ativo
    ) {
      sair()
    }

    return {
      sucesso: true,
      usuario: atualizado,
    }
  }

  const redefinirSenhaDoFuncionario = (
    funcionarioId: number,
    novaSenha: string
  ): ResultadoUsuario => {
    const existente =
      usuarioDoFuncionario(
        funcionarioId
      )

    if (!existente) {
      return {
        sucesso: false,
        mensagem:
          "Este funcionário não possui acesso ao sistema.",
      }
    }

    if (
      novaSenha.length < 6
    ) {
      return {
        sucesso: false,
        mensagem:
          "A nova senha deve ter pelo menos 6 caracteres.",
      }
    }

    const atualizado: Usuario = {
      ...existente,
      senha: novaSenha,
    }

    const novosUsuarios =
      usuarios.map((item) =>
        item.id === existente.id
          ? atualizado
          : item
      )

    salvarUsuarios(
      novosUsuarios
    )

    return {
      sucesso: true,
      usuario: atualizado,
    }
  }

  if (restaurandoSessao) {
    return null
  }

  if (falhaConexao) {
    return (
      <main className="flex min-h-screen items-center justify-center p-4 text-center">
        <div>
          <h1 className="text-lg font-semibold">
            Não foi possível falar com o servidor
          </h1>

          <button
            type="button"
            className="mt-4 rounded-md border px-4 py-2 text-sm font-medium"
            onClick={() =>
              setTentativaSessao(
                (atual) => atual + 1
              )
            }
          >
            Tentar de novo
          </button>
        </div>
      </main>
    )
  }

  return (
    <AuthContext.Provider
      value={{
        usuario,
        autenticado:
          usuario !== null,
        entrar,
        sair,
        atualizarConta,
        alterarSenha,
        usuarioDoFuncionario,
        criarUsuarioParaFuncionario,
        atualizarUsuarioDoFuncionario,
        redefinirSenhaDoFuncionario,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const contexto =
    useContext(AuthContext)

  if (!contexto) {
    throw new Error(
      "useAuth precisa estar dentro de AuthProvider"
    )
  }

  return contexto
}
