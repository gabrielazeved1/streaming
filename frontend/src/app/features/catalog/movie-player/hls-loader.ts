import { InjectionToken } from '@angular/core';
import type Hls from 'hls.js';

export type HlsClass = typeof Hls;

// import dinâmico para o hls.js ficar no chunk do player, e token para os testes trocarem por um falso
export const HLS_LOADER = new InjectionToken<() => Promise<HlsClass>>('HLS_LOADER', {
  factory: () => () => import('hls.js/light').then((m) => m.default),
});
