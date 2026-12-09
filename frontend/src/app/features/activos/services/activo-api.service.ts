import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Activo, ActivoRequest, CatalogosActivo, CategoriaEquipo, Dashboard, PaginaActivos, Procesador, TipoEquipo } from '../models/activo.model';
import { EventoHistorialActivo, Pagina } from '../../bodega/models/bodega.model';

@Injectable({ providedIn: 'root' })
export class ActivoApiService {
  private readonly http = inject(HttpClient);
  historial(idActivo: number, page = 0, size = 20, clase = 'todos'): Observable<Pagina<EventoHistorialActivo>> {
    const params = new HttpParams().set('page', page).set('size', size).set('clase', clase);
    return this.http.get<Pagina<EventoHistorialActivo>>(`/api/activos/${idActivo}/historial`, { params });
  }
  catalogos(): Observable<CatalogosActivo> { return this.http.get<CatalogosActivo>('/api/activos/catalogos'); }
  stock(filtro: { q: string; tipoId: number | null; categoria: string; page: number; size: number }): Observable<PaginaActivos> {
    let params = new HttpParams().set('page', filtro.page).set('size', filtro.size);
    if (filtro.q.trim()) params = params.set('q', filtro.q.trim());
    if (filtro.tipoId !== null) params = params.set('tipoId', filtro.tipoId);
    if (filtro.categoria) params = params.set('categoria', filtro.categoria);
    return this.http.get<PaginaActivos>('/api/activos/stock', { params });
  }
  dashboard(): Observable<Dashboard> { return this.http.get<Dashboard>('/api/activos/dashboard'); }
  obtener(id: number): Observable<Activo> { return this.http.get<Activo>(`/api/activos/${id}`); }
  validarSerie(marca: string, numeroSerie: string, excluirActivoId: number | null): Observable<{ disponible: boolean }> {
    let params = new HttpParams().set('marca', marca).set('numeroSerie', numeroSerie);
    if (excluirActivoId !== null) params = params.set('excluirActivoId', excluirActivoId);
    return this.http.get<{ disponible: boolean }>('/api/activos/validar-serie', { params });
  }
  crear(payload: ActivoRequest): Observable<Activo> { return this.http.post<Activo>('/api/activos', payload); }
  crearTipo(nombre: string, requiereDetallePc: boolean, categoriaPredeterminada: CategoriaEquipo): Observable<TipoEquipo> { return this.http.post<TipoEquipo>('/api/activos/tipos-equipo', { nombre, requiereDetallePc, categoriaPredeterminada }); }
  crearProcesador(payload: { marca: string; modeloFamilia: string; modeloEspecifico: string | null }): Observable<Procesador> { return this.http.post<Procesador>('/api/activos/procesadores', payload); }
  editar(id: number, payload: ActivoRequest): Observable<Activo> { return this.http.put<Activo>(`/api/activos/${id}`, payload); }
  corregirClasificacion(id: number, payload: { idTipoEquipo: number; categoriaEquipo: string; comentario: string; conservarDetalleComputador: boolean | null; detalleComputador: ActivoRequest['detalleComputador'] }): Observable<Activo> {
    return this.http.patch<Activo>(`/api/activos/${id}/clasificacion`, payload);
  }
}
