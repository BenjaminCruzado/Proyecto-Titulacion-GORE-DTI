import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of, switchMap, tap } from 'rxjs';

export interface UsuarioAutenticado {
  idFuncionario: number;
  correoInstitucional: string;
  nombre: string;
  rol: 'PersonalDTI' | 'JefeDTI' | 'Practicante';
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly base = '/api/auth';
  readonly usuario = signal<UsuarioAutenticado | null>(null);
  constructor(private readonly http: HttpClient) {}

  cargarUsuario(): Observable<UsuarioAutenticado> {
    return this.http.get<UsuarioAutenticado>(`${this.base}/me`).pipe(tap(user => this.usuario.set(user)));
  }

  login(correo: string, password: string): Observable<UsuarioAutenticado> {
    return this.csrf().pipe(switchMap(() => this.http.post<UsuarioAutenticado>(`${this.base}/login`, { correo, password })),
      tap(user => this.usuario.set(user)));
  }

  solicitarCodigo(correo: string): Observable<{ mensaje: string }> {
    return this.csrf().pipe(switchMap(() => this.http.post<{ mensaje: string }>(`${this.base}/verification/request`, { correo })));
  }

  verificarCodigo(correo: string, codigo: string): Observable<void> {
    return this.csrf().pipe(switchMap(() => this.http.post<void>(`${this.base}/verification/verify`, { correo, codigo })));
  }

  establecerPassword(correo: string, password: string, confirmacion: string): Observable<void> {
    return this.csrf().pipe(switchMap(() => this.http.post<void>(`${this.base}/password/initial`, { correo, password, confirmacion })));
  }

  establecerPasswordVerificada(correo: string, codigo: string, password: string): Observable<void> {
    return this.csrf().pipe(switchMap(() => this.http.post<void>(`${this.base}/password/initial/verified`, { correo, codigo, password })));
  }

  logout(): Observable<void> {
    return this.csrf().pipe(switchMap(() => this.http.post<void>(`${this.base}/logout`, {})),
      catchError(() => of(void 0)), tap(() => this.usuario.set(null)));
  }

  private csrf(): Observable<unknown> { return this.http.get(`${this.base}/csrf`).pipe(map(() => void 0)); }
}
