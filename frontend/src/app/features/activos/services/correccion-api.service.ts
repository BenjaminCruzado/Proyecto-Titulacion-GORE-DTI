import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Subject, tap } from 'rxjs';
import { HojaVida, PaginaCorrecciones, SolicitudCorreccion } from '../models/correccion.model';

@Injectable({ providedIn: 'root' })
export class CorreccionApiService {
  private readonly http=inject(HttpClient);
  readonly pendientesActualizados=new Subject<void>();
  pendientes(page=0,size=20):Observable<PaginaCorrecciones>{return this.http.get<PaginaCorrecciones>('/api/correcciones-asignacion/pendientes',{params:new HttpParams().set('page',page).set('size',size)});}
  historial(page=0,size=20):Observable<PaginaCorrecciones>{return this.http.get<PaginaCorrecciones>('/api/correcciones-asignacion/historial',{params:new HttpParams().set('page',page).set('size',size)});}
  solicitar(idAsignacion:number,motivo:string):Observable<SolicitudCorreccion>{return this.http.post<SolicitudCorreccion>('/api/correcciones-asignacion',{idAsignacion,motivo}).pipe(tap(()=>this.pendientesActualizados.next()));}
  resolver(id:number,decision:'APROBAR'|'RECHAZAR',motivoRechazo?:string):Observable<unknown>{return this.http.post(`/api/correcciones-asignacion/${id}/resolver`,{decision,motivoRechazo}).pipe(tap(()=>this.pendientesActualizados.next()));}
  hojaVida(idActivo:number):Observable<HojaVida>{return this.http.get<HojaVida>(`/api/activos/${idActivo}/hoja-vida`);}
  activo(idActivo:number):Observable<any>{return this.http.get(`/api/activos/${idActivo}`);}
}
