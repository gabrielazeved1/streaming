import { MovieStatus } from './admin.models';

export const STATUS_LABEL: Record<MovieStatus, string> = {
  DRAFT: 'Rascunho',
  PROCESSING: 'Em conversão',
  READY: 'Disponível',
  FAILED: 'Falhou',
};

export const STATUS_BADGE: Record<MovieStatus, string> = {
  DRAFT: 'bg-zinc-700 text-zinc-200',
  PROCESSING: 'bg-amber-500/20 text-amber-300',
  READY: 'bg-emerald-500/20 text-emerald-300',
  FAILED: 'bg-red-500/20 text-red-300',
};

// a conversão de um filme leva minutos, então 5 s dão a sensação de tempo real sem pesar no servidor (fr-029)
export const POLL_INTERVAL_MS = 5000;
