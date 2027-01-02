import { AgeRating, Genre } from '../catalog/catalog.models';

export type MovieStatus = 'DRAFT' | 'PROCESSING' | 'READY' | 'FAILED';

export interface AdminMovie {
  id: number;
  title: string;
  synopsis: string;
  releaseYear: number;
  ageRating: AgeRating;
  genres: Genre[];
  coverUrl: string | null;
  status: MovieStatus;
  durationSeconds: number | null;
  failureMessage: string | null;
  hasVideo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface MovieRequest {
  title: string;
  synopsis: string;
  releaseYear: number;
  ageRating: AgeRating;
  genreIds: number[];
}

export type UploadState =
  | { kind: 'progress'; percent: number }
  | { kind: 'done'; status: MovieStatus };
