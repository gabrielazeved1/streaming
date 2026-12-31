export type Role = 'ADMIN' | 'USER';

export interface UserResponse {
  id: number;
  name: string;
  email: string;
  role: Role;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresAt: string;
  user: UserResponse;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface FieldError {
  field: string;
  message: string;
}

export interface ValidationProblem {
  title: string;
  status: number;
  detail: string;
  errors?: FieldError[];
}
