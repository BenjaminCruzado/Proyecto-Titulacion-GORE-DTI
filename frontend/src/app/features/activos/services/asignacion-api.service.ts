import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PaginaActivos } from '../models/activo.model';
import { DevolucionActivoRequest, PaginaAsignaciones } from '../models/asignacion.model';

@Injectable({ providedIn: 'root' })
export class AsignacionApiService {
  private readonly http = inject(HttpClient);

  listarVigentes(q: string, page = 0, size = 20, soloComputadores = false): Observable<PaginaAsignaciones> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (soloComputadores) params = params.set('soloComputadores', true);
    if (q.trim()) params = params.set('q', q.trim());
    return this.http.get<PaginaAsignaciones>('/api/asignaciones/vigentes', { params });
  }

  asignables(q = '', page = 0, size = 100): Observable<PaginaActivos> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (q.trim()) params = params.set('q', q.trim());
    return this.http.get<PaginaActivos>('/api/activos/stock', { params });
  }

  asignar(idFuncionario: number, idActivo: number): Observable<unknown> {
    return this.http.post(`/api/funcionarios/${idFuncionario}/equipamiento/asignaciones`, { idActivo });
  }

  devolver(idAsignacion: number, request: DevolucionActivoRequest): Observable<unknown> {
    return this.http.post(`/api/asignaciones/${idAsignacion}/devolucion`, request);
  }
}
