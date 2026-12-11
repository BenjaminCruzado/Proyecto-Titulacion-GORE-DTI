import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  CategoriaCreada, CategoriaEliminada, CategoriaInduccion, FichaInduccion,
  PaginaFichasInduccion, VistaPreviaEliminacionCategoria,
} from '../models/induccion.model';

export interface FichaRequest {
  titulo: string;
  bajadaResumen: string;
  categoriaIds: number[];
  urlManualExterno: string | null;
  estadoFicha: 'Borrador' | 'Publicado';
}

@Injectable({ providedIn: 'root' })
export class InduccionApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/induccion';

  categorias() {
    return this.http.get<CategoriaInduccion[]>(`${this.base}/categorias`);
  }

  crearCategoria(nombreCategoria: string) {
    return this.http.post<CategoriaCreada>(`${this.base}/categorias`, { nombreCategoria });
  }

  renombrarCategoria(id: number, nombreCategoria: string) {
    return this.http.put<CategoriaInduccion>(`${this.base}/categorias/${id}`, { nombreCategoria });
  }

  vistaPreviaEliminarCategoria(id: number) {
    return this.http.get<VistaPreviaEliminacionCategoria>(`${this.base}/categorias/${id}/fichas-asociadas`);
  }

  eliminarCategoria(id: number, revision: string) {
    return this.http.delete<CategoriaEliminada>(`${this.base}/categorias/${id}`, {
      headers: { 'If-Match': `"${revision}"` },
    });
  }

  fichas(filters: { q?: string; categoriaId?: number; sinCategoria?: boolean; estado?: string; page?: number; size?: number }) {
    let params = new HttpParams().set('page', filters.page ?? 0).set('size', filters.size ?? 24);
    if (filters.q?.trim()) params = params.set('q', filters.q.trim());
    if (filters.categoriaId !== undefined) params = params.set('categoriaId', filters.categoriaId);
    if (filters.sinCategoria) params = params.set('sinCategoria', true);
    if (filters.estado) params = params.set('estado', filters.estado);
    return this.http.get<PaginaFichasInduccion>(`${this.base}/fichas`, { params });
  }

  crearFicha(request: FichaRequest) {
    return this.http.post<FichaInduccion>(`${this.base}/fichas`, request);
  }

  editarFicha(id: number, request: FichaRequest) {
    return this.http.put<FichaInduccion>(`${this.base}/fichas/${id}`, request);
  }

  cambiarEstado(id: number, estadoFicha: 'Borrador' | 'Publicado') {
    return this.http.patch<FichaInduccion>(`${this.base}/fichas/${id}/estado`, { estadoFicha });
  }

  eliminarFicha(id: number) {
    return this.http.delete<void>(`${this.base}/fichas/${id}`);
  }
}
