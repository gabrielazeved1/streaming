import { convertToParamMap } from '@angular/router';
import { fromQueryParams, toQueryParams } from './catalog-query';

describe('catalog query', () => {
  it('uses the defaults without parameters', () => {
    expect(fromQueryParams(convertToParamMap({}))).toEqual({ search: '', genreId: null, page: 0 });
  });

  it('reads search, genre and the 1-based page', () => {
    expect(fromQueryParams(convertToParamMap({ busca: 'nosferatu', genero: '3', pagina: '2' }))).toEqual({
      search: 'nosferatu',
      genreId: 3,
      page: 1,
    });
  });

  it('trims the search', () => {
    expect(fromQueryParams(convertToParamMap({ busca: '  sprite  ' })).search).toBe('sprite');
  });

  it.each(['abc', '0', '-1', '1.5', ''])('ignores the invalid page "%s"', (pagina) => {
    expect(fromQueryParams(convertToParamMap({ pagina })).page).toBe(0);
  });

  it.each(['x', '0', '-2', '2.5'])('ignores the invalid genre "%s"', (genero) => {
    expect(fromQueryParams(convertToParamMap({ genero })).genreId).toBeNull();
  });

  it('writes only the parameters that are set, with the page in base 1', () => {
    expect(toQueryParams({ search: 'nosferatu', genreId: 3, page: 1 })).toEqual({
      busca: 'nosferatu',
      genero: 3,
      pagina: 2,
    });
  });

  it('leaves out empty search, missing genre and the first page', () => {
    expect(toQueryParams({ search: '  ', genreId: null, page: 0 })).toEqual({});
  });
});
