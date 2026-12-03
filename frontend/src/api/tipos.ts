/**
 * Tipos do contrato HTTP (`docs/contrato-de-api.md`).
 *
 * São o formato de transporte usado entre o front e a API.
 * Dinheiro trafega como número no JSON e datas em formato ISO.
 *
 * Estes DTOs independem das constantes de apresentação e refletem o servidor.
 */

/** Valor decimal transportado como número no JSON, ex.: 129900.00. */
export type Decimal = number;
export type ContaEntrada = { nome: string; email: string };
export type SenhaEntrada = { senha_atual: string; nova_senha: string };
export type ConfiguracoesDTO = {
  concessionaria: { nome: string; cnpj: string | null; telefone: string | null; email: string | null; cidade: string | null; uf: string | null };
  comercial: { comissao_padrao: Decimal; limite_desconto: Decimal; comissao_maxima: Decimal; venda_dias_retroativos: number; venda_acrescimo_maximo: Decimal; prazo_reserva_dias: number };
  financeiro: { dia_pagamento_comissao: number; prazo_primeira_parcela: number; desconto_primeira_parcela: Decimal };
  consorcio: LimitesConsorcioDTO;
};
export type LimitesConsorcioDTO = { lance_fixo_minimo: Decimal; lance_fixo_maximo: Decimal; lance_embutido_maximo: Decimal; desconto_primeira_parcela: Decimal };
export type ConfiguracoesEntrada = ConfiguracoesDTO;

/** Data ISO sem hora: "2026-09-10". */
export type DataISO = string;

export type StatusFuncionario = "ativo" | "inativo";

export type CargoFuncionario =
  | "gerente"
  | "vendedor"
  | "financeiro"
  | "administrativo"
  | "mecanico";

export type Status = "disponivel" | "reservado" | "vendido";

export type Combustivel =
  | "gasolina"
  | "etanol"
  | "flex"
  | "diesel"
  | "hibrido"
  | "eletrico";

export type Cambio =
  | "manual"
  | "automatico"
  | "automatizado"
  | "cvt";

export type TipoLancamento = "entrada" | "saida";

export type StatusLancamento = "pago" | "pendente";

export type CategoriaLancamento =
  | "venda"
  | "compra_veiculo"
  | "comissao"
  | "despesa_fixa"
  | "oficina"
  | "marketing"
  | "impostos"
  | "financiamento"
  | "outros"
  | "subsidio";

export type FormaPagamento =
  | "pix"
  | "transferencia"
  | "boleto"
  | "cartao"
  | "dinheiro"
  | "financiamento"
  | "consorcio";

/** Formas aceitas pelo POST /api/vendas. */
export type TipoPagamentoVenda =
  | "avista"
  | "financiamento"
  | "consorcio";

/** Formato único de erro do back-end. */
export type ErroApi = {
  erro: string;
  campos?: Record<string, string>;
};

/* ----------------------------------------------------------------------------
   Usuários
   ---------------------------------------------------------------------------- */

/** Perfis aceitos pela API de usuários. */
export type PerfilUsuario = "ADMIN" | "GERENTE" | "VENDEDOR";

/**
 * Usuário devolvido pela API.
 *
 * A senha nunca faz parte da resposta.
 * Os campos de data/hora seguem o snake_case configurado globalmente no back.
 */
export type UsuarioDTO = {
  id: number;
  nome: string;
  email: string;
  perfil: PerfilUsuario;
  ativo: boolean;
  criado_em: string;
  atualizado_em: string;
};

/**
 * Corpo aceito pelo POST /api/usuarios.
 *
 * Quando perfil não é informado, o backend assume VENDEDOR.
 */
export type UsuarioEntrada = {
  nome: string;
  email: string;
  senha: string;
  perfil?: PerfilUsuario;
};

/** Perfil devolvido pelos endpoints da sessão, em minúsculas. */
export type PerfilUsuarioSessao = Lowercase<PerfilUsuario>;

export type PerfilAcesso = PerfilUsuarioSessao;

export type CargoFuncionarioSessao = CargoFuncionario;

/** Usuário devolvido por POST /api/auth/login e GET /api/auth/eu. */
export type UsuarioSessaoDTO = {
  id: number;
  nome: string;
  email: string;
  perfil: PerfilUsuarioSessao;
  ativo: boolean;
  funcionario_id: number | null;
  funcionario: {
    id: number;
    nome: string;
    cargo: CargoFuncionarioSessao;
    comissao: Decimal;
  } | null;
};

/* ----------------------------------------------------------------------------
   Funcionários
   ---------------------------------------------------------------------------- */

export type AcessoDTO = {
  email: string;
  perfil: PerfilAcesso;
  ativo: boolean;
};

export type AcessoEntrada = {
  email: string;
  senha: string;
  perfil?: PerfilAcesso;
  ativo?: boolean;
};

export type AcessoAtualizacaoEntrada = { email: string; perfil: PerfilAcesso; ativo: boolean };
export type SenhaAcessoEntrada = { nova_senha: string };

export type FuncionarioDTO = {
  id: number;
  nome: string;
  cpf: string;
  telefone: string;
  email: string | null;
  cargo: CargoFuncionario;
  comissao: Decimal;
  status: StatusFuncionario;
  data_admissao: DataISO;
  acesso: AcessoDTO | null;
};

export type FuncionarioEntrada = {
  nome: string;
  cpf: string;
  telefone: string;
  email: string | null;
  cargo: CargoFuncionario;
  comissao?: Decimal | null;
  status?: StatusFuncionario;
  data_admissao: DataISO;
};

/** Corpo completo exigido pelo PUT para preservar o estado atual do registro. */
export type FuncionarioAtualizacaoEntrada = Omit<
  FuncionarioEntrada,
  "comissao" | "status"
> & {
  comissao: Decimal;
  status: StatusFuncionario;
};

export type VendedorAtivoDTO = Pick<
  FuncionarioDTO,
  "id" | "nome" | "comissao"
>;

/* ----------------------------------------------------------------------------
   Veículos
   ---------------------------------------------------------------------------- */

export type VeiculoDTO = {
  id: number;
  marca: string;
  modelo: string;
  ano: number;
  cor: string;
  quilometragem: number;
  preco: Decimal;
  placa: string | null;
  status: Status;
  versao: string | null;
  combustivel: Combustivel | null;
  cambio: Cambio | null;
  criado_em: DataISO;
  atualizado_em?: DataISO;
  /** Calculado no servidor para não depender do relógio do cliente. */
  dias_em_estoque?: number;
};

export type VeiculoEntrada = {
  marca: string;
  modelo: string;
  ano: number;
  cor: string;
  quilometragem: number;
  preco: Decimal;
  placa: string | null;
  status: Status;
  versao?: string | null;
  combustivel?: Combustivel | null;
  cambio?: Cambio | null;
};

export type OrdemVeiculos =
  | "veiculo"
  | "ano"
  | "quilometragem"
  | "preco"
  | "status"
  | "dias";

export type FiltroVeiculos = {
  busca?: string;
  status?: Status;
  marca?: string;
  preco_min?: Decimal;
  preco_max?: Decimal;
  ordem?: OrdemVeiculos;
  dir?: "asc" | "desc";
  vendavel?: boolean;
  pagina?: number;
  tamanho?: number;
};

export type ListaVeiculosDTO = {
  itens: VeiculoDTO[];
  total: number;
  resumo: {
    valor_em_estoque: Decimal;
    por_status: Record<Status, number>;
  };
};

/** Corpo do 409 em DELETE /veiculos/{id} quando há venda. */
export type ExclusaoBloqueadaDTO = {
  venda: {
    id: number;
    data_venda: DataISO;
    valor_venda: Decimal;
    cliente: string;
  };
};

/* ----------------------------------------------------------------------------
   Clientes
   ---------------------------------------------------------------------------- */

export type ClienteDTO = {
  id: number;
  nome: string;
  cpf: string;
  telefone: string;
  email: string | null;
  criado_em: DataISO;
  compras: number;
  total_gasto: Decimal;
  ultima_compra: DataISO | null;
};

export type ClienteEntrada = {
  nome: string;
  cpf: string;
  telefone: string;
  email: string | null;
};

/* ----------------------------------------------------------------------------
   Vendas
   ---------------------------------------------------------------------------- */

/** Item de GET /api/vendas. `vendedor` é o nome do funcionário vinculado. */
export type VendaDTO = {
  id: number;
  data_venda: DataISO;
  vendedor: string;
  valor_venda: Decimal;
  forma_pagamento: TipoPagamentoVenda;
  financiamento_id: number | null;
  consorcio_id: number | null;
  /** valor_venda − preco de tabela: negativo é desconto, positivo é acima da tabela. */
  diferenca: Decimal;
  veiculo: Pick<
    VeiculoDTO,
    "id" | "marca" | "modelo" | "ano" | "placa" | "preco"
  >;
  cliente: Pick<ClienteDTO, "id" | "nome">;
  criado_em: DataISO;
};

/**
 * GET /api/vendas/{id} e a `venda` da resposta dos POST: o item da listagem
 * com o contrato e a cota usados (null quando a forma não os usa).
 */
export type VendaDetalheDTO = VendaDTO & {
  financiamento: FinanciamentoVendaDTO | null;
  consorcio: ConsorcioDTO | null;
};

/** Cliente da venda: um cadastrado (`cliente_id`) OU um novo (`cliente`), nunca os dois. */
export type ClienteDaVenda =
  | { cliente_id: number; cliente?: never }
  | { cliente: ClienteEntrada; cliente_id?: never };

/**
 * Corpo aceito pelo POST /api/vendas.
 *
 * O cliente novo do cadastro rápido vai embutido em `cliente` e é criado na
 * mesma transação da venda. `financiamento_id` é obrigatório quando a forma é
 * financiamento e `consorcio_id` quando é consórcio; à vista não leva nenhum.
 */
export type VendaEntrada = ClienteDaVenda & {
  veiculo_id: number;
  vendedor: string;
  valor_venda: Decimal;
  data_venda: DataISO;
  forma_pagamento: TipoPagamentoVenda;
  financiamento_id?: number | null;
  consorcio_id?: number | null;
};

/** Contrato criado junto com a venda (POST /api/vendas/com-financiamento). */
export type FinanciamentoDaVendaEntrada = {
  /** Banco parceiro ativo. */
  banco_id: number;
  /** Igual ao valor_venda (tolerância de R$ 0,01). */
  valor_veiculo: Decimal;
  entrada: Decimal;
  parcelas: number;
  taxa_mensal: Decimal; // 0.0189
  inicio: DataISO;
};

/** Corpo do POST /api/vendas/com-financiamento: a forma é sempre financiamento. */
export type VendaComFinanciamentoEntrada = ClienteDaVenda & {
  veiculo_id: number;
  vendedor: string;
  valor_venda: Decimal;
  data_venda: DataISO;
  financiamento: FinanciamentoDaVendaEntrada;
};

/** Resposta 201 dos POST de venda: a venda e os KPIs já recalculados. */
export type VendaRegistradaDTO = {
  venda: VendaDetalheDTO;
  indicadores: IndicadoresDTO;
};

/* ----------------------------------------------------------------------------
   Indicadores
   ---------------------------------------------------------------------------- */

export type IndicadoresDTO = {
  veiculos_em_estoque: number;
  disponiveis: number;
  reservados: number;
  valor_estoque: Decimal;
  vendas_no_mes: number;
  vendas_mes_anterior: number;
  faturamento_mes: Decimal;
  faturamento_mes_anterior: Decimal;
};

export type FaturamentoMensalDTO = {
  mes: string; // "2026-09"
  rotulo: string; // "set"
  faturamento: Decimal;
  vendas: number;
};

export type EstoquePorMarcaDTO = {
  marca: string;
  quantidade: number;
  valor: Decimal;
};

/* ----------------------------------------------------------------------------
   Financeiro
   ---------------------------------------------------------------------------- */

export type LancamentoDTO = {
  id: number;
  tipo: TipoLancamento;
  categoria: CategoriaLancamento;
  descricao: string;
  valor: Decimal;
  data: DataISO;
  status: StatusLancamento;
  forma: FormaPagamento | null;
  venda_id: number | null;
  veiculo_id: number | null;
  vendedor: string | null;
};

export type LancamentoEntrada = Omit<
  LancamentoDTO,
  "id" | "venda_id" | "vendedor"
>;

export type FiltroLancamentos = {
  de?: DataISO;
  ate?: DataISO;
  tipo?: TipoLancamento;
  categoria?: CategoriaLancamento;
  status?: StatusLancamento | "atrasado";
  busca?: string;
};

export type ResumoFinanceiroDTO = {
  entradas: Decimal;
  saidas: Decimal;
  saldo: Decimal;
  a_receber: Decimal;
  a_pagar: Decimal;
  atrasados: number;
  pendentes: number;
  previsto_entradas: Decimal;
  previsto_saidas: Decimal;
};

export type FluxoMensalDTO = {
  mes: string;
  rotulo: string;
  entradas: Decimal;
  saidas: Decimal;
  saldo: Decimal;
  acumulado: Decimal;
};

export type SaidaPorCategoriaDTO = {
  categoria: CategoriaLancamento;
  valor: Decimal;
};

export type ComissaoVendedorDTO = {
  vendedor: string;
  vendas: number;
  faturamento: Decimal;
  gerada: Decimal;
  paga: Decimal;
  pendente: Decimal;
  itens: LancamentoDTO[];
};

export type StatusFinanciamento = "em_analise" | "aprovado" | "aguardando_primeira_parcela" | "primeira_parcela_paga" | "cancelado";

export type FinanciamentoDTO = {
  cliente_id: number;
  veiculo_id: number;
  vendedor: string | null;
  valor_veiculo: Decimal;
  valor_total_financiamento: Decimal;
  status: StatusFinanciamento;
  id: number;
  banco_id: number;
  /** Nome do banco parceiro do contrato, mesmo que ele tenha sido inativado depois. */
  banco: string;
  valor_financiado: Decimal;
  entrada: Decimal;
  parcelas: number;
  taxa_mensal: Decimal; // 0.0189
  valor_parcela: Decimal;
  /** Vencimento da 1ª parcela. */
  inicio: DataISO;
  /** Percentual gravado na criação do contrato (5 = 5%). */
  desconto_primeira_parcela: Decimal;
  primeira_parcela_com_desconto: Decimal;
  /** Nulos até a confirmação e nos contratos convertidos do histórico. */
  primeira_parcela_paga_em: DataISO | null;
  primeira_parcela_desconto: Decimal | null;
  primeira_parcela_valor_pago: Decimal | null;
  em_atraso: boolean;
  dias_em_atraso: number;
  veiculo: Pick<
    VeiculoDTO,
    "id" | "marca" | "modelo" | "ano" | "cor" | "placa"
  >;
  cliente: Pick<ClienteDTO, "id" | "nome">;
};

/** Contrato completo, como GET /api/financiamentos devolve (e o detalhe da venda embute). */
export type FinanciamentoVendaDTO = FinanciamentoDTO;

/** Cota de consórcio, como GET /api/consorcios devolve (e o detalhe da venda embute). */
export type ConsorcioDTO = {
  id: number;
  numero_cota: number;
  cliente_id: number;
  vendedor: string | null;
  /** Administradora com que a cota foi feita, mesmo que o grupo mude depois. */
  administradora_id: number;
  administradora: string;
  grupo: string;
  valor_carta: Decimal;
  taxa_administracao: Decimal;
  fundo_reserva: Decimal;
  seguro: Decimal;
  valor_total_plano: Decimal;
  parcelas: number;
  valor_parcela: Decimal;
  data_adesao: DataISO;
  vencimento_primeira_parcela: DataISO;
  /** Percentual gravado na adesão (5 = 5%). */
  desconto_primeira_parcela: Decimal;
  primeira_parcela_com_desconto: Decimal;
  /** Nulos até a confirmação e nas cotas convertidas do histórico. */
  primeira_parcela_paga_em: DataISO | null;
  primeira_parcela_desconto: Decimal | null;
  primeira_parcela_valor_pago: Decimal | null;
  em_atraso: boolean;
  dias_em_atraso: number;
  /** `ativo` = 1ª parcela confirmada. */
  status: "em_analise" | "aguardando_primeira_parcela" | "ativo" | "contemplado" | "cancelado" | "encerrado";
  tipo_lance: "sem_lance" | "livre" | "fixo" | "embutido";
  valor_lance: Decimal | null;
  percentual_lance: Decimal | null;
  credito_liquido: Decimal;
  veiculo_id: number | null;
  cliente: Pick<ClienteDTO, "id" | "nome">;
};

export type StatusConsorcio = ConsorcioDTO["status"];
export type StatusConsorcioEditavel = Exclude<StatusConsorcio, "encerrado">;
export type ConsorcioEntrada = {
  cliente_id: number;
  vendedor?: string | null;
  /** A administradora não vai no corpo: é a do grupo. */
  grupo: string;
  valor_carta: Decimal;
  parcelas: number;
  data_adesao: DataISO;
  vencimento_primeira_parcela?: DataISO;
  status?: StatusConsorcioEditavel;
  tipo_lance: ConsorcioDTO["tipo_lance"];
  valor_lance: Decimal | null;
  percentual_lance?: Decimal | null;
};
export type GrupoConsorcioDTO = {
  codigo: string;
  descricao: string;
  limite_carta: Decimal;
  taxa_administracao: Decimal;
  fundo_reserva: Decimal;
  seguro: Decimal;
  lance_fixo_percentual: Decimal;
  lance_embutido_maximo: Decimal;
  /** Nulos enquanto o grupo não tem administradora vinculada. */
  administradora_id: number | null;
  administradora: string | null;
  administradora_ativa: boolean | null;
};

export type FinanciamentoEntrada = {
  valor_veiculo: Decimal;
  vendedor?: string | null;
  status?: Extract<StatusFinanciamento, "em_analise" | "aprovado" | "aguardando_primeira_parcela"> | null;
  cliente_id: number;
  veiculo_id: number;
  banco_id: number;
  valor_financiado: Decimal;
  entrada: Decimal;
  parcelas: number;
  taxa_mensal: Decimal;
  inicio: DataISO;
};

export type SimulacaoEntrada = {
  valor_veiculo: Decimal;
  entrada: Decimal;
  parcelas: number;
  taxa_mensal: Decimal;
};

export type SimulacaoDTO = {
  financiado: Decimal;
  parcela: Decimal;
  total: Decimal;
  juros: Decimal;
  cet_anual: Decimal;
  /** Percentual atual das Configurações e a 1ª parcela com ele. */
  desconto_primeira_parcela: Decimal;
  primeira_parcela_com_desconto: Decimal;
  tabela: Array<{
    n: number;
    parcela: Decimal;
    juros: Decimal;
    amortizacao: Decimal;
    saldo: Decimal;
  }>;
};

/* ----------------------------------------------------------------------------
 * Reservas (docs/contrato-de-api.md, seção Reservas)
 * -------------------------------------------------------------------------- */

export type StatusReserva = "ativa" | "convertida" | "cancelada" | "expirada";

export type ReservaDTO = {
  id: number;
  status: StatusReserva;
  /** Último dia em que a reserva vale (inclusive). */
  valida_ate: DataISO;
  /** Só na ativa: 0 = vence hoje. Nas demais, null. */
  dias_restantes: number | null;
  valor_sinal: Decimal;
  motivo_cancelamento: string | null;
  vendedor_id: number;
  vendedor: string;
  veiculo: { id: number; marca: string; modelo: string; ano: number; placa: string | null; preco: Decimal };
  cliente: { id: number; nome: string };
  criado_em: DataISO;
};

export type ReservaEntrada = {
  veiculo_id: number;
  cliente_id: number;
  valor_sinal: Decimal;
  /** Admin e gerente informam; para o vendedor a API usa o próprio. */
  vendedor_id?: number;
  /** Ausente = hoje + comercial.prazo_reserva_dias. */
  valida_ate?: DataISO;
};

export type FiltroReservas = {
  status?: StatusReserva;
  vendedor_id?: number;
  veiculo_id?: number;
};

/* ----------------------------------------------------------------------------
 * Instituições parceiras (docs/contrato-de-api.md, seção Instituições parceiras)
 * -------------------------------------------------------------------------- */

export type TipoParceiro = "banco" | "administradora";

export type ParceiroDTO = {
  id: number;
  nome: string;
  tipo: TipoParceiro;
  /** Só os 14 caracteres, sem máscara. */
  cnpj: string | null;
  ativo: boolean;
};

export type ParceiroEntrada = {
  nome: string;
  tipo: TipoParceiro;
  cnpj: string | null;
  ativo: boolean;
};

export type FiltroParceiros = {
  tipo?: TipoParceiro;
  ativo?: boolean;
};
