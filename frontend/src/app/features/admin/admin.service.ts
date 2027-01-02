import { HttpClient, HttpEvent, HttpEventType, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, filter, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Page } from '../catalog/catalog.models';
import { AdminMovie, MovieRequest, MovieStatus, UploadState } from './admin.models';

// o arquivo vai como corpo cru: o backend grava aos poucos, sem multipart
const RAW_BODY = { 'Content-Type': 'application/octet-stream' };

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);
  private readonly moviesUrl = `${environment.apiBaseUrl}/admin/movies`;

  list(status: MovieStatus | null, page: number): Observable<Page<AdminMovie>> {
    let params = new HttpParams();
    if (status) {
      params = params.set('status', status);
    }
    params = params.set('page', page);
    return this.http.get<Page<AdminMovie>>(this.moviesUrl, { params });
  }

  get(id: number): Observable<AdminMovie> {
    return this.http.get<AdminMovie>(`${this.moviesUrl}/${id}`);
  }

  create(request: MovieRequest): Observable<AdminMovie> {
    return this.http.post<AdminMovie>(this.moviesUrl, request);
  }

  update(id: number, request: MovieRequest): Observable<AdminMovie> {
    return this.http.put<AdminMovie>(`${this.moviesUrl}/${id}`, request);
  }

  remove(id: number): Observable<void> {
    return this.http.delete<void>(`${this.moviesUrl}/${id}`);
  }

  uploadCover(id: number, file: File): Observable<void> {
    return this.http.post<void>(`${this.moviesUrl}/${id}/cover`, file, { headers: RAW_BODY });
  }

  uploadVideo(id: number, file: File): Observable<UploadState> {
    return this.http
      .post<{ movieId: number; status: MovieStatus }>(`${this.moviesUrl}/${id}/video`, file, {
        headers: RAW_BODY,
        observe: 'events',
        reportProgress: true,
      })
      .pipe(
        filter((event) => event.type === HttpEventType.UploadProgress || event.type === HttpEventType.Response),
        map((event) => toUploadState(event)),
      );
  }
}

function toUploadState(event: HttpEvent<{ movieId: number; status: MovieStatus }>): UploadState {
  if (event.type === HttpEventType.UploadProgress) {
    const percent = event.total ? Math.round((event.loaded / event.total) * 100) : 0;
    return { kind: 'progress', percent: Math.min(100, percent) };
  }
  if (event.type === HttpEventType.Response && event.body) {
    return { kind: 'done', status: event.body.status };
  }
  throw new Error('evento de envio inesperado');
}
