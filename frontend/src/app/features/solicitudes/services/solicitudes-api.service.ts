import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, Subject, tap } from 'rxjs';
import { EstadoSolicitud, FiltroTipoSolicitud, SolicitudDetalle, SolicitudPagina, SolicitudPreparacion } from '../models/solicitud.model';

@Injectable({ providedIn: 'root' })
export class SolicitudesApiService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/solicitudes-ficha';
  readonly estadoSolicitudesActualizado = new Subject<void>();

  resumenEstados(): Observable<{ recibidas: number; pendientes: number }> {
    return this.http.get<{ recibidas: number; pendientes: number }>(`${this.url}/resumen-estados`);
  }

  listar(filtros: { q: string; tipo: FiltroTipoSolicitud; page: number; size: number; incluirProcesadas?: boolean }): Observable<SolicitudPagina> {
    let params = new HttpParams().set('page', filtros.page).set('size', filtros.size);
    if (filtros.q.trim()) params = params.set('q', filtros.q.trim());
    if (filtros.tipo) params = params.set('tipo', filtros.tipo);
    if (filtros.incluirProcesadas) params = params.set('incluirProcesadas', 'true');
    return this.http.get<SolicitudPagina>(this.url, { params });
  }

  obtener(id: number): Observable<SolicitudDetalle> {
    return this.http.get<SolicitudDetalle>(`${this.url}/${id}`);
  }

  vistaPreviaDeshabilitacion(id: number): Observable<DeshabilitacionPreview> {
    return this.http.get<DeshabilitacionPreview>(`${this.url}/${id}/deshabilitacion/vista-previa`);
  }

  checklistDeshabilitacion(id: number): Observable<DeshabilitacionChecklist> {
    return this.http.post<DeshabilitacionChecklist>(`${this.url}/${id}/deshabilitacion/checklist/sincronizar`, undefined);
  }

  marcarTareaDeshabilitacion(id: number, tareaId: number, version: number, completada: boolean): Observable<DeshabilitacionChecklist> {
    return this.http.put<DeshabilitacionChecklist>(`${this.url}/${id}/deshabilitacion/checklist/tareas/${tareaId}`, { version, completada });
  }

  ejecutarDeshabilitacion(id: number, snapshotToken: string, revisionChecklist: number, snapshotChecklist: string): Observable<DeshabilitacionResult> {
    return this.http.post<DeshabilitacionResult>(`${this.url}/${id}/deshabilitacion/ejecutar`, { snapshotToken, revisionChecklist, snapshotChecklist }).pipe(
      tap(() => this.estadoSolicitudesActualizado.next()));
  }

  obtenerProgreso(id: number): Observable<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }> {
    return this.http.get<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(`${this.url}/${id}/progreso`);
  }

  guardarProgreso(id: number, progreso: SolicitudPreparacion): Observable<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }> {
    return this.http.put<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(
      `${this.url}/${id}/progreso`, { datosJsonPreparacion: progreso }).pipe(
        tap(() => this.estadoSolicitudesActualizado.next()));
  }

  guardarUsuarioPreparacion(id: number, revision: number, usuario: SolicitudPreparacion['usuario']): Observable<{
    idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud;
  }> {
    return this.http.put<{ idSolicitud: number; datosJsonPreparacion: SolicitudPreparacion; estadoSolicitud: EstadoSolicitud }>(
      `${this.url}/${id}/progreso/usuario`, { revision, usuario }).pipe(
        tap(() => this.estadoSolicitudesActualizado.next()));
  }

  aprobar(id: number): Observable<{ idSolicitud: number; codigoSolicitud: string; estadoSolicitud: EstadoSolicitud;
    idFuncionario: number; idAuditoria: number; fechaProcesamiento: string }> {
    return this.http.post<{ idSolicitud: number; codigoSolicitud: string; estadoSolicitud: EstadoSolicitud;
    idFuncionario: number; idAuditoria: number; fechaProcesamiento: string }>(`${this.url}/${id}/aprobar`, undefined).pipe(
      tap(() => this.estadoSolicitudesActualizado.next()));
  }
}

export interface DeshabilitacionPreview {
  idSolicitud: number;
  codigoSolicitud: string;
  estadoSolicitud: string;
  fechaRecepcion: string;
  datosJsonRecibidos: import('../models/solicitud.model').JsonValue;
  identidad: { rutRecibido: string; nombreRecibido: string; correoInstitucionalRecibido: string;
    idFuncionario: number | null; rutRegistrado: string | null; nombreRegistrado: string | null;
    correoInstitucionalRegistrado: string | null; unidad: string | null; cargo: string | null;
    estadoOperativo: string | null; resultado: string };
  activos: { idAsignacion: number; idActivo: number; identificador: string | null; tipo: string;
    marca: string; modelo: string; numeroSerie: string | null; estadoActivo: string; idBodega: number | null;
    estadoCustodia: string; puedeDevolver: boolean; bloqueo: string | null }[];
  accesos: { idAcceso: number; idSistema: number; codigo: string; categoria: string; subcategoria: string | null;
    nombre: string; estado: string; permisoCarpeta: string | null; perfiles: string | null; accion: string }[];
  gruposCorreo: { idGrupoCorreo: number; nombre: string; correo: string; estado: string }[];
  subordinados: { idFuncionario: number; rut: string; nombre: string; cargo: string }[];
  correccionesPendientes: { idCorreccion: number; idAsignacion: number; idActivo: number; idSolicitante: number; motivo: string }[];
  solicitudesRelacionadas: string[];
  bloqueos: string[];
  identidadVerificada: boolean;
  puedeEjecutar: boolean;
  snapshotToken: string;
}

export interface DeshabilitacionResult {
  idSolicitud: number; codigoSolicitud: string; estadoSolicitud: string; idFuncionario: number;
  idAuditoria: number; fechaProcesamiento: string; activosDevueltos: number; accesosDeshabilitados: number;
  gruposDeshabilitados: number; estadoAnterior: string; estadoNuevo: string; auditoria: import('../models/solicitud.model').JsonValue;
}

export interface DeshabilitacionChecklist {
  idSolicitud: number;
  revision: number;
  snapshotHash: string;
  tareasVigentes: number;
  tareasCompletadas: number;
  permiteAprobar: boolean;
  tareas: DeshabilitacionChecklistTask[];
}

export interface DeshabilitacionChecklistTask {
  idTarea: number;
  clave: string;
  tipoRelacion: 'ACCESO' | 'GRUPO_CORREO' | 'ACTIVO';
  idRelacion: number;
  categoria: string;
  titulo: string;
  detalle: string | null;
  vigente: boolean;
  completada: boolean;
  version: number;
  idFuncionarioUltimaMarca: number | null;
  ultimaMarcaNombre: string | null;
  fechaUltimaMarca: string | null;
  tipoActivo: string | null;
  modeloActivo: string | null;
  numeroSerie: string | null;
}
