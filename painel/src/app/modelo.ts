export type Status =
  | 'CRIADO' | 'COLETADO' | 'EM_TRANSITO' | 'NO_CENTRO' | 'SAIU_PARA_ENTREGA' | 'COM_OCORRENCIA' | 'ENTREGUE' | 'DEVOLVIDO';

export interface Envio {
  envioId: string;
  transportadora: string | null;
  cidadeDestino: string | null;
  status: Status;
  tentativas: number;
  ultimoEventoEm: string | null;
}

export interface Pagina {
  envios: Envio[];
  proxima: string | null;
}

export interface Fato {
  versao: number;
  tipo: string;
  ocorridoEm: string;
  tardio: boolean;
  status: Status;
  dados: { local?: string; motivo?: string; cidadeDestino?: string };
}

export interface Detalhe {
  envio: Envio;
  linhaDoTempo: Fato[];
}

export interface Aviso {
  tipo: string;
  situacao: 'PENDENTE' | 'ENVIANDO' | 'ENVIADO' | 'REVISAO';
  atualizadoEm: string;
}

export interface Alerta {
  status: Status;
  desde: string;
  criadoEm: string;
}

export const STATUS: Record<Status, string> = {
  CRIADO: 'Aguardando coleta',
  COLETADO: 'Coletado',
  EM_TRANSITO: 'Em trânsito',
  NO_CENTRO: 'No centro de distribuição',
  SAIU_PARA_ENTREGA: 'Saiu para entrega',
  COM_OCORRENCIA: 'Com ocorrência',
  ENTREGUE: 'Entregue',
  DEVOLVIDO: 'Devolvido',
};

const TRANSPORTADORAS: Record<string, string> = { veloz: 'Veloz', rotasul: 'Rota Sul' };

const MOTIVOS: Record<string, string> = {
  DESTINATARIO_AUSENTE: 'Destinatário ausente',
  ENDERECO_NAO_ENCONTRADO: 'Endereço não encontrado',
  AVARIA: 'Avaria na encomenda',
};

const FATOS: Record<string, string> = {
  Registrado: 'Envio cadastrado',
  Coletado: 'Coletado pela transportadora',
  EmTransito: 'Em trânsito',
  ChegouAoCentro: 'Chegou ao centro de distribuição',
  SaiuParaEntrega: 'Saiu para entrega',
  Entregue: 'Entregue',
  DevolucaoSolicitada: 'Devolução solicitada pela Miranda',
  Devolvido: 'Devolvido ao remetente',
};

const nome = (tipo: string) => tipo.split('.').at(-1) ?? tipo;

/** Um tipo novo aparece pelo nome técnico, em vez de quebrar a tela. */
export function tituloDoFato(fato: Pick<Fato, 'tipo' | 'dados'>): string {
  const tipo = nome(fato.tipo);
  return tipo === 'Ocorrencia' ? (MOTIVOS[fato.dados.motivo ?? ''] ?? 'Ocorrência') : (FATOS[tipo] ?? tipo);
}

export function tituloDoAviso(aviso: Aviso): string {
  return ({ SaiuParaEntrega: 'Saiu para entrega', Ocorrencia: 'Ocorrência', Entregue: 'Entrega', DevolucaoSolicitada: 'Devolução ao remetente' } as
    Record<string, string>)[nome(aviso.tipo)] ?? nome(aviso.tipo);
}

export const SITUACAO: Record<Aviso['situacao'], string> = {
  PENDENTE: 'na fila', ENVIANDO: 'enviando', ENVIADO: 'enviado', REVISAO: 'em revisão',
};

export function transportadora(envio: Envio): string {
  return TRANSPORTADORAS[envio.transportadora ?? ''] ?? envio.transportadora ?? 'Não informada';
}

const FORMATO = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' });

export function quando(instante: string | null): string {
  return instante ? FORMATO.format(new Date(instante)) : 'Sem eventos ainda';
}

export const finalizado = (status: Status) => status === 'ENTREGUE' || status === 'DEVOLVIDO';
