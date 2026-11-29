import { User } from '../types';
import { API_ENDPOINTS, apiRequest } from './apiConfig';

export interface AuthResponse {
  message?: string;
  user?: User;
  error?: string;
  redirectTo?: string;
  csrfToken?: string;
}

class AuthService {

  public async getSession(): Promise<User | null> {
    const result = await apiRequest<{ user?: User }>(API_ENDPOINTS.AUTH.ME);
    return result.data?.user || null;
  }

  public async login(
    email: string,
    password: string,
    rememberMe: boolean = false
  ): Promise<AuthResponse> {

    const result = await apiRequest<AuthResponse>(API_ENDPOINTS.AUTH.LOGIN, {
      method: 'POST',
      headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
      },
      body: JSON.stringify({ email, password, rememberMe })
    });
    return result.data || { error: result.error || 'Authentication failed' };
  }

  public async adminLogin(
    email: string,
    password: string
  ): Promise<AuthResponse> {

    const result = await apiRequest<AuthResponse>(API_ENDPOINTS.AUTH.ADMIN_LOGIN, {
      method: 'POST',
      headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
      },
      body: JSON.stringify({ email, password })
    });
    return result.data || { error: result.error || 'Admin authentication failed' };
  }

  public async register(
    name: string,
    email: string,
    password: string,
    confirmPassword: string
  ): Promise<AuthResponse> {

    const result = await apiRequest<AuthResponse>(API_ENDPOINTS.AUTH.REGISTER, {
      method: 'POST',
      headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
      },
      body: JSON.stringify({ name, email, password, confirmPassword })
    });
    return result.data || { error: result.error || 'Registration failed' };
  }

  public async logout(): Promise<void> {
    const result = await apiRequest<{ success?: boolean }>(
      API_ENDPOINTS.AUTH.LOGOUT,
      { method: 'POST' }
    );
    if (result.error) {
      console.error('Logout error:', result.error);
    }
  }

}

export const authService = new AuthService();
