import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  FuncionarioDetalle,
  FuncionarioResumen,
  AccesosFuncionario,
  ActualizacionAccesos,
  CambioPermisoCarpeta,
  CambioGrupoCorreo,
  EquipamientoFuncionario,
  EventoHistorialAcceso,
  EventoHistorialActivo,
  Pagina,
  SistemaAcceso,
  SistemaCatalogo,
  GrupoCorreoCatalogo,
  UnidadCategoria,
  UnidadOrganizacional,
  TicketSolicitanteHistorial,
} from '../models/funcionario.model';

@Injectable({ providedIn: 'root' })
export class FuncionarioApiService {
  private readonly http = inject(HttpClient);
  private readonly funcionariosUrl = '/api/funcionarios';
  private readonly unidadesUrl = '/api/unidades-organizacionales';
  private readonly sistemasUrl = '/api/sistemas-institucionales';
  private readonly gruposCorreoUrl = '/api/grupos-correo';

  validarIdentificadores(rut: string, correoInstitucional: string): Observable<{
    rutNormalizado: string; rutValido: boolean; rutExistente: boolean; correoInstitucionalExistente: boolean;
  }> {
    let params = new HttpParams();
    if (rut.trim()) params = params.set('rut', rut.trim());
    if (correoInstitucional.trim()) params = params.set('correoInstitucional', correoInstitucional.trim());
    return this.http.get<{ rutNormalizado: string; rutValido: boolean; rutExistente: boolean; correoInstitucionalExistente: boolean }>(
      `${this.funcionariosUrl}/validar-identificadores`, { params });
  }

  buscarCatalogoSistemas(codigos: string[]): Observable<SistemaCatalogo[]> {
    let params = new HttpParams();
    for (const codigo of codigos) params = params.append('codigos', codigo);
    return this.http.get<SistemaCatalogo[]>(this.sistemasUrl, { params });
  }

  listarPerfilesPlataformas(): Observable<Record<string, string[]>> {
    return this.http.get<Record<string, string[]>>(`${this.sistemasUrl}/perfiles-plataformas`);
  }

  listarPerfilesMethasys(): Observable<SistemaCatalogo[]> {
    return this.http.get<SistemaCatalogo[]>(`${this.sistemasUrl}/methasys`);
  }

  buscarGruposCorreo(correos: string[]): Observable<GrupoCorreoCatalogo[]> {
    let params = new HttpParams();
    for (const correo of correos) params = params.append('correos', correo);
    return this.http.get<GrupoCorreoCatalogo[]>(this.gruposCorreoUrl, { params });
  }

  listarUnidades(categoria?: UnidadCategoria): Observable<UnidadOrganizacional[]> {
    const params = categoria ? new HttpParams().set('categoria', categoria) : new HttpParams();
    return this.http.get<UnidadOrganizacional[]>(this.unidadesUrl, { params });
  }

  listarHijas(idUnidad: number, tipoNivel?: string): Observable<UnidadOrganizacional[]> {
    let params = new HttpParams();
    if (tipoNivel) params = params.set('tipoNivel', tipoNivel);
    return this.http.get<UnidadOrganizacional[]>(`${this.unidadesUrl}/${idUnidad}/hijas`, { params });
  }

  buscarFuncionarios(filtros: {
    q: string;
    unidadId: number | null;
    page: number;
    size: number;
    estadoGrupo?: 'ACTIVOS' | 'INACTIVOS';
  }): Observable<Pagina<FuncionarioResumen>> {
    let params = new HttpParams()
      .set('page', filtros.page)
      .set('size', filtros.size)
      .set('sort', 'primerApellido,asc');
    if (filtros.q) params = params.set('q', filtros.q);
    if (filtros.unidadId !== null) params = params.set('unidadId', filtros.unidadId);
    if (filtros.estadoGrupo) params = params.set('estadoGrupo', filtros.estadoGrupo);
    return this.http.get<Pagina<FuncionarioResumen>>(this.funcionariosUrl, { params });
  }

  buscarCoincidenciasJefatura(q: string, page = 0, size = 10): Observable<Pagina<FuncionarioResumen>> {
    const params = new HttpParams().set('q', q).set('page', page).set('size', size);
    return this.http.get<Pagina<FuncionarioResumen>>(`${this.funcionariosUrl}/busqueda-jefatura`, { params });
  }

  obtenerFuncionario(id: number): Observable<FuncionarioDetalle> {
    return this.http.get<FuncionarioDetalle>(`${this.funcionariosUrl}/${id}`);
  }

  obtenerEquipamiento(id: number): Observable<EquipamientoFuncionario> {
    return this.http.get<EquipamientoFuncionario>(`${this.funcionariosUrl}/${id}/equipamiento`);
  }

  historialTicketsSolicitante(id:number,page=0,size=20):Observable<Pagina<TicketSolicitanteHistorial>> {
    const params=new HttpParams().set('page',page).set('size',size);
    return this.http.get<Pagina<TicketSolicitanteHistorial>>(`/api/support/tickets/requester/${id}`,{params});
  }

  obtenerAccesos(id: number, modo: 'consulta' | 'edicion' = 'consulta'): Observable<AccesosFuncionario> {
    return this.http.get<AccesosFuncionario>(`${this.funcionariosUrl}/${id}/accesos`, {
      params: new HttpParams().set('modo', modo),
    });
  }

  actualizarAccesos(id: number, cambios: {
    idSistema: number;
    estadoAnterior: SistemaAcceso['estadoAcceso'];
    estadoNuevo: SistemaAcceso['estadoAcceso'];
    permisoCarpetaNuevo?: SistemaAcceso['permisoCarpeta'];
  }[], perfiles: {
    idSistema: number;
    perfilesAnteriores: string[];
    perfilesNuevos: string[];
  }[] = [], permisosCarpeta: CambioPermisoCarpeta[] = [], gruposCorreo: CambioGrupoCorreo[] = []): Observable<ActualizacionAccesos> {
    return this.http.patch<ActualizacionAccesos>(`${this.funcionariosUrl}/${id}/accesos`, { cambios, perfiles, permisosCarpeta, gruposCorreo });
  }

  historialAccesos(id: number, page: number, size = 20): Observable<Pagina<EventoHistorialAcceso>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Pagina<EventoHistorialAcceso>>(`${this.funcionariosUrl}/${id}/accesos/historial`, { params });
  }

  historialEquipamiento(id: number, page: number, size = 20): Observable<Pagina<EventoHistorialActivo>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Pagina<EventoHistorialActivo>>(`${this.funcionariosUrl}/${id}/equipamiento/historial`, { params });
  }
}
