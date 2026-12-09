import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, Subject, tap } from 'rxjs';
import { EventoLicencia, Licencia, LicenciaPayload, Pagina, Proveedor, RenovacionPayload } from '../models/licencia.model';

@Injectable({ providedIn: 'root' })
export class LicenciaApiService {
  private readonly http=inject(HttpClient);
  readonly alertasActualizadas=new Subject<void>();
  listar(filtros: {q?:string;software?:string;proveedorId?:number;tipo?:string;estado?:string;page?:number;size?:number}={}):Observable<Pagina<Licencia>> {
    let params=new HttpParams();
    for(const [key,value] of Object.entries(filtros)) if(value!==undefined&&value!==null&&value!=='') params=params.set(key,String(value));
    return this.http.get<Pagina<Licencia>>('/api/licencias',{params});
  }
  inactivas(filtros: {q?:string;software?:string;proveedorId?:number;tipo?:string;estado?:string;page?:number;size?:number}={}):Observable<Pagina<Licencia>> {
    let params=new HttpParams();
    for(const [key,value] of Object.entries(filtros)) if(value!==undefined&&value!==null&&value!=='') params=params.set(key,String(value));
    return this.http.get<Pagina<Licencia>>('/api/licencias/inactivas',{params});
  }
  alertas(page=0,size=20):Observable<Pagina<Licencia>> { return this.http.get<Pagina<Licencia>>('/api/licencias/alertas',{params:new HttpParams().set('page',page).set('size',size)}); }
  obtener(id:number):Observable<Licencia>{return this.http.get<Licencia>(`/api/licencias/${id}`);}
  historial(id:number,page=0,size=20):Observable<Pagina<EventoLicencia>>{return this.http.get<Pagina<EventoLicencia>>(`/api/licencias/${id}/historial`,{params:new HttpParams().set('page',page).set('size',size)});}
  proveedores(q=''):Observable<Proveedor[]>{return this.http.get<Proveedor[]>('/api/proveedores',{params:new HttpParams().set('q',q)});}
  crear(payload:LicenciaPayload):Observable<Licencia>{return this.http.post<Licencia>('/api/licencias',payload).pipe(tap(()=>this.alertasActualizadas.next()));}
  editar(id:number,payload:LicenciaPayload):Observable<Licencia>{return this.http.put<Licencia>(`/api/licencias/${id}`,payload).pipe(tap(()=>this.alertasActualizadas.next()));}
  renovar(id:number,payload:RenovacionPayload):Observable<Licencia>{return this.http.post<Licencia>(`/api/licencias/${id}/renovacion`,payload).pipe(tap(()=>this.alertasActualizadas.next()));}
  reactivar(id:number,payload:RenovacionPayload):Observable<Licencia>{return this.http.post<Licencia>(`/api/licencias/${id}/reactivacion`,payload).pipe(tap(()=>this.alertasActualizadas.next()));}
  inactivar(id:number,observacion:string):Observable<Licencia>{return this.http.post<Licencia>(`/api/licencias/${id}/inactivacion`,{observacion}).pipe(tap(()=>this.alertasActualizadas.next()));}
  cambiarDiasMasivo(diasAlertaPrevia:number):Observable<{diasAlertaPrevia:number;licenciasActualizadas:number}>{return this.http.put<{diasAlertaPrevia:number;licenciasActualizadas:number}>('/api/licencias/alertas/dias',{diasAlertaPrevia}).pipe(tap(()=>this.alertasActualizadas.next()));}
}
