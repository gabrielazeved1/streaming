import { STATUS_BADGE, STATUS_LABEL } from './movie-status';

describe('movie status', () => {
  it('labels the four statuses in portuguese', () => {
    expect(STATUS_LABEL).toEqual({
      DRAFT: 'Rascunho',
      PROCESSING: 'Em conversão',
      READY: 'Disponível',
      FAILED: 'Falhou',
    });
  });

  it('gives each status its own badge color', () => {
    expect(new Set(Object.values(STATUS_BADGE)).size).toBe(4);
  });
});
