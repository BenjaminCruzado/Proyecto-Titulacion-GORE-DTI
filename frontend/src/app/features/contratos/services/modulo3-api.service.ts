import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface Pagina<T>{contenido:T[];pagina:number;tamano:number;totalElementos:number;totalPaginas:number}
export interface EstadoLicitacion{id:number;nombre:string;orden:number}
export interface TipoContrato{id:number;nombre:string;descripcion:string|null;activo:boolean}
export interface CatalogosM3{estadosLicitacion:EstadoLicitacion[];tiposContrato:TipoContrato[];estadosContrato:string[];tiposGarantia:string[];estadosGarantia:string[]}
export interface ProveedorM3{idProveedor:number;rut:string;razonSocial:string;correoContacto:string|null}
export type ProveedorPayload=Pick<ProveedorM3,'rut'|'razonSocial'|'correoContacto'>;
export interface Licitacion{ id:number;numeroLicitacionId:string;nombreLicitacion:string;estado:string;idEstadoLicitacion:number;urlExpedienteDigital:string|null;fechaPublicacion:string|null;fechaCierre:string|null;fechaAdjudicacion:string|null;fechaResolucionAdjudicacion:string|null;numeroResolucionAdjudicacion:string|null;presupuestoEstimado:number|null;montoAdjudicado:number|null;idFuncionarioRegistro:number;fechaRegistro:string;idContrato:number|null;numeroContrato:string|null;habilitada:boolean;idExpedienteOrigen?:number|null;contratos?:ContratoRelacionado[] }
export type LicitacionPayload=Omit<Licitacion,'id'|'estado'|'idFuncionarioRegistro'|'fechaRegistro'|'idContrato'|'numeroContrato'|'habilitada'|'idExpedienteOrigen'|'contratos'>;
export interface Contrato{id:number;numeroContrato:string;nombreContrato:string;idTipoContrato:number;tipoContrato:string;idProveedor:number;rutProveedor:string;razonSocialProveedor:string;correoProveedor:string|null;montoTotal:number|null;fechaInicio:string;fechaTermino:string;idLicitacion:number|null;numeroLicitacionId:string|null;nombreLicitacion:string|null;idContratoOrigen:number|null;numeroContratoOrigen:string|null;tipoRelacionOrigen?:'RENOVACION'|'REVALIDACION'|'OTRA'|null;permiteRenovacion:boolean;diasAlertaContrato:number;estadoContrato:string;idFuncionarioRegistro:number;fechaRegistro:string|null;contratosPosteriores:ContratoRelacionado[];habilitada:boolean;idExpedienteOrigen?:number|null}
export interface ContratoRelacionado{id:number;numeroContrato:string;nombreContrato:string;fechaInicio:string;fechaTermino:string;estado:string}
export type ContratoPayload=Pick<Contrato,'numeroContrato'|'nombreContrato'|'idTipoContrato'|'idProveedor'|'montoTotal'|'fechaInicio'|'fechaTermino'|'idLicitacion'|'idContratoOrigen'|'permiteRenovacion'|'diasAlertaContrato'|'estadoContrato'|'tipoRelacionOrigen'>;
export interface Garantia{id:number;idContrato:number;tipoGarantia:string;otroInstrumento:string|null;codigoDocumento:string;entidadEmisora:string;montoGarantizado:number|null;fechaVencimiento:string;diasAlertaGarantia:number;estadoGarantia:string;diasRestantes:number;habilitada:boolean}
export type GarantiaPayload=Pick<Garantia,'tipoGarantia'|'otroInstrumento'|'codigoDocumento'|'entidadEmisora'|'montoGarantizado'|'fechaVencimiento'|'diasAlertaGarantia'|'estadoGarantia'>;
export interface Alerta{id:number;tipoEvento:string;categoria:string;prioridad:string;idLicitacion:number|null;numeroLicitacionId:string|null;idContrato:number|null;numeroContrato:string|null;idGarantia:number|null;codigoGarantia:string|null;fechaReferencia:string;fechaGeneracion:string;titulo:string;motivo:string;estado:string;revisadaEn:string|null;resueltaEn:string|null;notaResolucion:string|null}
export interface ConfiguracionAlertas{diasAnticipacionCierreLicitacion:number;diasAnticipacionContrato:number;diasAnticipacionGarantia:number;actualizadoEn:string}

@Injectable({providedIn:'root'})
export class Modulo3ApiService{
  private readonly http=inject(HttpClient);
  private params(filters:Record<string,string|number|boolean|null|undefined>):HttpParams{let p=new HttpParams();for(const [k,v] of Object.entries(filters))if(v!==null&&v!==undefined&&v!=='')p=p.set(k,String(v));return p;}
  catalogos():Observable<CatalogosM3>{return this.http.get<CatalogosM3>('/api/modulo3/catalogos');}
  proveedores(q=''):Observable<ProveedorM3[]>{return this.http.get<ProveedorM3[]>('/api/proveedores',{params:this.params({q})});}
  crearProveedor(x:ProveedorPayload):Observable<ProveedorM3>{return this.http.post<ProveedorM3>('/api/modulo3/proveedores',x);}
  licitaciones(f:{q?:string;estado?:number;conContrato?:boolean;habilitada?:boolean;page?:number;size?:number}={}):Observable<Pagina<Licitacion>>{return this.http.get<Pagina<Licitacion>>('/api/licitaciones',{params:this.params(f)});}
  licitacion(id:number):Observable<Licitacion>{return this.http.get<Licitacion>(`/api/licitaciones/${id}`);}
  crearLicitacion(x:LicitacionPayload):Observable<Licitacion>{console.info('[M3 API] POST /api/licitaciones');return this.http.post<Licitacion>('/api/licitaciones',x);}
  editarLicitacion(id:number,x:LicitacionPayload,lease?:{token:string;generacion:number}):Observable<Licitacion>{return this.http.put<Licitacion>(`/api/licitaciones/${id}`,x,{headers:this.leaseHeaders(lease)});}
  habilitarLicitacion(id:number,habilitada:boolean):Observable<Licitacion>{return this.http.put<Licitacion>(`/api/licitaciones/${id}/habilitada`,{habilitada});}
  contratos(f:{q?:string;proveedor?:number;tipo?:number;estado?:string;licitacion?:number;habilitada?:boolean;page?:number;size?:number}={}):Observable<Pagina<Contrato>>{return this.http.get<Pagina<Contrato>>('/api/contratos',{params:this.params(f)});}
  contrato(id:number):Observable<Contrato>{return this.http.get<Contrato>(`/api/contratos/${id}`);}
  crearContrato(x:ContratoPayload):Observable<Contrato>{console.info('[M3 API] POST /api/contratos');return this.http.post<Contrato>('/api/contratos',x);}
  editarContrato(id:number,x:ContratoPayload,lease?:{token:string;generacion:number}):Observable<Contrato>{return this.http.put<Contrato>(`/api/contratos/${id}`,x,{headers:this.leaseHeaders(lease)});}
  habilitarContrato(id:number,habilitada:boolean):Observable<Contrato>{return this.http.put<Contrato>(`/api/contratos/${id}/habilitada`,{habilitada});}
  garantias(id:number,habilitada=true):Observable<Garantia[]>{return this.http.get<Garantia[]>(`/api/contratos/${id}/garantias`,{params:this.params({habilitada})});}
  habilitarGarantia(id:number,garantiaId:number,habilitada:boolean):Observable<Garantia>{return this.http.put<Garantia>(`/api/contratos/${id}/garantias/${garantiaId}/habilitada`,{habilitada});}
  crearGarantia(id:number,x:GarantiaPayload):Observable<Garantia>{return this.http.post<Garantia>(`/api/contratos/${id}/garantias`,x);}
  editarGarantia(id:number,garantiaId:number,x:GarantiaPayload):Observable<Garantia>{return this.http.put<Garantia>(`/api/contratos/${id}/garantias/${garantiaId}`,x);}
  alertas(f:{categoria?:string;tipo?:string;estado?:string;page?:number;size?:number}={}):Observable<Pagina<Alerta>>{return this.http.get<Pagina<Alerta>>('/api/alertas',{params:this.params(f)});}
  configuracionAlertas():Observable<ConfiguracionAlertas>{return this.http.get<ConfiguracionAlertas>('/api/alertas/configuracion');}
  actualizarConfiguracion(diasAnticipacionCierreLicitacion:number,diasAnticipacionContrato:number,diasAnticipacionGarantia:number):Observable<ConfiguracionAlertas>{return this.http.put<ConfiguracionAlertas>('/api/alertas/configuracion',{diasAnticipacionCierreLicitacion,diasAnticipacionContrato,diasAnticipacionGarantia});}
  resumenAlertas():Observable<{total:number;vencidas:number}>{return this.http.get<{total:number;vencidas:number}>('/api/alertas/resumen');}
  revisarAlerta(id:number):Observable<void>{return this.http.post<void>(`/api/alertas/${id}/revisada`,{});}
  resolverAlerta(id:number,nota:string):Observable<void>{return this.http.post<void>(`/api/alertas/${id}/resolver`,{nota});}
  private leaseHeaders(lease?:{token:string;generacion:number}):HttpHeaders{let h=new HttpHeaders();if(lease)h=h.set('X-Expediente-Lock-Token',lease.token).set('X-Expediente-Lock-Generation',String(lease.generacion));return h;}
}
