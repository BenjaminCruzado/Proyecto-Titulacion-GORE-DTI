import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { EstadoSolicitud, FiltroTipoSolicitud, SolicitudDetalle, SolicitudPagina, SolicitudPreparacion } from '../models/solicitud.model';

@Injectable({ providedIn: 'root' })
export class SolicitudesApiService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/solicitudes-ficha';

  listar(filtros: { q: string; tipo: FiltroTipoSolicitud; page: number; size: number }): Observable<SolicitudPagina> {
    let params = new HttpParams().set('page', filtros.page).set('size', filtros.size);
    if (filtros.q.trim()) params = params.set('q', filtros.q.trim());
    if (filtros.tipo) params = params.set('tipo', filtros.tipo);
    return this.http.get<SolicitudPagina>(this.url, { params });
  }

  obtener(id: number): Observable<SolicitudDetalle> {
    return this.http.get<SolicitudDetalle>(`${this.url}/${id}`);
  }

  obtenerProgreso(id: number): Observable<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }> {
    return this.http.get<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(`${this.url}/${id}/progreso`);
  }

  guardarProgreso(id: number, progreso: SolicitudPreparacion): Observable<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }> {
    return this.http.put<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(
      `${this.url}/${id}/progreso`, { datosJsonPreparacion: progreso });
  }

  guardarUsuarioPreparacion(id: number, revision: number, usuario: SolicitudPreparacion['usuario']): Observable<{
    idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud;
  }> {
    return this.http.put<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(
      `${this.url}/${id}/progreso/usuario`, { revision, usuario });
  }

  aprobar(id: number): Observable<{ idSolicitud: number; codigoSolicitud: string; estadoSolicitud: EstadoSolicitud;
    idFuncionario: number; idAuditoria: number; fechaProcesamiento: string }> {
    return this.http.post<{ idSolicitud: number; codigoSolicitud: string; estadoSolicitud: EstadoSolicitud;
      idFuncionario: number; idAuditoria: number; fechaProcesamiento: string }>(`${this.url}/${id}/aprobar`, undefined);
  }
}
