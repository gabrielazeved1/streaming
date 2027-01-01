export type AgeRating = 'L' | '10' | '12' | '14' | '16' | '18';

export interface Genre {
  id: number;
  name: string;
}

export interface MovieSummary {
  id: number;
  title: string;
  releaseYear: number;
  ageRating: AgeRating;
  genres: Genre[];
  coverUrl: string | null;
}

export interface MovieDetail {
  id: number;
  title: string;
  synopsis: string;
  releaseYear: number;
  ageRating: AgeRating;
  durationSeconds: number | null;
  genres: Genre[];
  coverUrl: string | null;
  hasVideo: boolean;
}

export interface Playback {
  title: string;
  hlsUrl: string;
  durationSeconds: number | null;
  resumePositionSeconds: number;
}

export interface ContinueWatchingItem {
  movieId: number;
  title: string;
  coverUrl: string | null;
  durationSeconds: number;
  positionSeconds: number;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
