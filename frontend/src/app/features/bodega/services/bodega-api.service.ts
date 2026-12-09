import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ActivoBodega, ActivoBodegaDetalle, CandidatoIngreso, CatalogosBodega, MetricasBodega,
  OperacionBodega, Pagina, ResultadoOperacion,
} from '../models/bodega.model';

@Injectable({ providedIn: 'root' })
export class BodegaApiService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/bodega';

  listar(filtros: { q: string; ubicacionId: number | null; categoria: string; tipoEquipo: string; estado: string; page: number; size: number }): Observable<Pagina<ActivoBodega>> {
    let params = new HttpParams().set('page', filtros.page).set('size', filtros.size);
    if (filtros.q.trim()) params = params.set('q', filtros.q.trim());
    if (filtros.ubicacionId !== null) params = params.set('ubicacionId', filtros.ubicacionId);
    if (filtros.categoria) params = params.set('categoria', filtros.categoria);
    if (filtros.tipoEquipo) params = params.set('tipoEquipo', filtros.tipoEquipo);
    if (filtros.estado) params = params.set('estado', filtros.estado);
    return this.http.get<Pagina<ActivoBodega>>(`${this.url}/activos`, { params });
  }

  candidatosIngreso(q: string): Observable<CandidatoIngreso[]> {
    return this.http.get<CandidatoIngreso[]>(`${this.url}/activos/candidatos-ingreso`, { params: new HttpParams().set('q', q) });
  }
  detalle(id: number): Observable<ActivoBodegaDetalle> { return this.http.get<ActivoBodegaDetalle>(`${this.url}/activos/${id}`); }
  catalogos(): Observable<CatalogosBodega> { return this.http.get<CatalogosBodega>(`${this.url}/catalogos`); }
  metricas(categoria = ''): Observable<MetricasBodega> {
    if (!categoria) return this.http.get<MetricasBodega>(`${this.url}/metricas`);
    return this.http.get<MetricasBodega>(`${this.url}/metricas`, { params: new HttpParams().set('categoria', categoria) });
  }

  operar(tipo: OperacionBodega, idActivo: number | null, payload: Record<string, unknown>): Observable<ResultadoOperacion> {
    switch (tipo) {
      case 'ingreso': return this.http.post<ResultadoOperacion>(`${this.url}/ingresos`, payload);
      case 'traslado': return this.http.post<ResultadoOperacion>(`${this.url}/activos/${idActivo}/traslados`, payload);
      case 'reparacion': return this.http.post<ResultadoOperacion>(`${this.url}/activos/${idActivo}/reparacion`, payload);
      case 'cierre-reparacion': return this.http.post<ResultadoOperacion>(`${this.url}/activos/${idActivo}/reparacion/cierre`, payload);
      case 'salida-stock': return this.http.post<ResultadoOperacion>(`${this.url}/activos/${idActivo}/salida-stock`, payload);
      case 'baja': return this.http.post<ResultadoOperacion>(`${this.url}/activos/${idActivo}/baja`, payload);
    }
  }
}
