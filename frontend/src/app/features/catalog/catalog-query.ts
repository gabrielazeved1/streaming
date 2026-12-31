import { ParamMap } from '@angular/router';

export interface CatalogQuery {
  search: string;
  genreId: number | null;
  page: number;
}

export type CatalogQueryParams = Partial<Record<'busca' | 'genero' | 'pagina', string | number>>;

// o endereço usa nomes em português e página começando em 1; a api, página começando em 0
export function fromQueryParams(params: ParamMap): CatalogQuery {
  const pagina = positiveInteger(params.get('pagina'));
  return {
    search: (params.get('busca') ?? '').trim(),
    genreId: positiveInteger(params.get('genero')),
    page: pagina === null ? 0 : pagina - 1,
  };
}

export function toQueryParams(query: CatalogQuery): CatalogQueryParams {
  const params: CatalogQueryParams = {};
  const search = query.search.trim();
  if (search) {
    params.busca = search;
  }
  if (query.genreId !== null) {
    params.genero = query.genreId;
  }
  if (query.page > 0) {
    params.pagina = query.page + 1;
  }
  return params;
}

function positiveInteger(value: string | null): number | null {
  return value !== null && /^[1-9]\d*$/.test(value) ? Number(value) : null;
}
