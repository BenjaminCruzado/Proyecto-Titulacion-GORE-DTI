import { Component, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Modulo3ApiService, Licitacion, LicitacionPayload, EstadoLicitacion, Pagina } from '../services/modulo3-api.service';

type LicitacionForm={numeroLicitacionId:string;nombreLicitacion:string;idEstadoLicitacion:number|null;urlExpedienteDigital:string;fechaPublicacion:string;fechaCierre:string;fechaAdjudicacion:string;fechaResolucionAdjudicacion:string;numeroResolucionAdjudicacion:string;presupuestoEstimado:number|null;montoAdjudicado:number|null};
const vacio=():LicitacionForm=>({numeroLicitacionId:'',nombreLicitacion:'',idEstadoLicitacion:null,urlExpedienteDigital:'',fechaPublicacion:'',fechaCierre:'',fechaAdjudicacion:'',fechaResolucionAdjudicacion:'',numeroResolucionAdjudicacion:'',presupuestoEstimado:null,montoAdjudicado:null});

@Component({selector:'app-licitaciones-page',standalone:true,imports:[FormsModule,CurrencyPipe],templateUrl:'./licitaciones-page.component.html',styleUrls:['./modulo3-pages.scss']})
export class LicitacionesPageComponent implements OnInit{
  readonly manualOnly:boolean;
  readonly rows=signal<Licitacion[]>([]);readonly page=signal<Pagina<Licitacion>|null>(null);readonly estados=signal<EstadoLicitacion[]>([]);readonly detail=signal<Licitacion|null>(null);
  readonly busy=signal(false);readonly saving=signal(false);readonly error=signal('');readonly notice=signal('');readonly formOpen=signal(false);readonly editingId=signal<number|null>(null);readonly validacionActiva=signal(false);
  readonly pageNo=signal(0);q='';stateFilter:number|null=null;contractFilter='';enabledFilter=true;form=LicitacionesPageComponent.newForm();private detailId:number|null=null;
  constructor(private readonly api:Modulo3ApiService,private readonly route:ActivatedRoute,private readonly router:Router){this.manualOnly=!!route.snapshot.data['manualOnly'];}
  ngOnInit():void{this.api.catalogos().subscribe({next:c=>this.estados.set(c.estadosLicitacion),error:e=>this.error.set(this.message(e,'No se pudieron cargar los catálogos.'))});this.route.paramMap.subscribe(p=>{const raw=p.get('id');this.detailId=raw?Number(raw):null;if(this.detailId){this.cargarDetalle(this.detailId);}else{this.detail.set(null);this.cargarLista();}});}
  cargarLista():void{this.busy.set(true);this.error.set('');this.api.licitaciones({q:this.q.trim()||undefined,estado:this.stateFilter??undefined,conContrato:this.contractFilter===''?undefined:this.contractFilter==='true',habilitada:this.enabledFilter,page:this.pageNo(),size:20}).subscribe({next:r=>{this.page.set(r);this.rows.set(r.contenido);this.busy.set(false);},error:e=>{this.busy.set(false);this.error.set(this.message(e,'No se pudieron cargar las licitaciones.'));}});}
  cambiarVigencia(habilitada:boolean):void{this.enabledFilter=habilitada;this.pageNo.set(0);this.cargarLista();}
  alternarVigencia(item:Licitacion):void{this.api.habilitarLicitacion(item.id,!item.habilitada).subscribe({next:()=>{this.notice.set(item.habilitada?'Licitación inhabilitada.':'Licitación habilitada.');this.cargarLista();},error:e=>this.error.set(this.message(e,'No se pudo cambiar la vigencia.'))});}
  buscar():void{this.pageNo.set(0);this.cargarLista();}
  cambiarPagina(step:number):void{const next=this.pageNo()+step;if(next<0||next>=(this.page()?.totalPaginas??1))return;this.pageNo.set(next);this.cargarLista();}
  abrirDetalle(item:Licitacion):void{void this.router.navigate(this.manualOnly?['/contratos-licitaciones/prueba/licitaciones',item.id]:['/contratos-licitaciones/licitaciones',item.id]);}
  cargarDetalle(id:number):void{this.busy.set(true);this.error.set('');this.api.licitacion(id).subscribe({next:x=>{this.detail.set(x);this.busy.set(false);},error:e=>{this.busy.set(false);this.error.set(this.message(e,'No se pudo cargar la licitación.'));}});}
  volver():void{this.notice.set('');void this.router.navigate([this.manualOnly?'/contratos-licitaciones/prueba/licitaciones':'/contratos-licitaciones/licitaciones']);}
  abrirCrear():void{this.editingId.set(null);this.form=LicitacionesPageComponent.newForm();this.form.idEstadoLicitacion=this.estados()[0]?.id??null;this.validacionActiva.set(false);this.formOpen.set(true);this.error.set('');}
  abrirEditar(x:Licitacion):void{if(x.idExpedienteOrigen){if(this.manualOnly){this.error.set('Esta licitación está vinculada a un expediente con revisión asistida y no se puede editar desde el registro manual.');return;}void this.router.navigate(['/contratos-licitaciones/expedientes',x.idExpedienteOrigen,'revisar'],{queryParams:{licitacion:x.id}});return;}this.editingId.set(x.id);this.form={numeroLicitacionId:x.numeroLicitacionId,nombreLicitacion:x.nombreLicitacion,idEstadoLicitacion:x.idEstadoLicitacion,urlExpedienteDigital:x.urlExpedienteDigital??'',fechaPublicacion:x.fechaPublicacion??'',fechaCierre:x.fechaCierre??'',fechaAdjudicacion:x.fechaAdjudicacion??'',fechaResolucionAdjudicacion:x.fechaResolucionAdjudicacion??'',numeroResolucionAdjudicacion:x.numeroResolucionAdjudicacion??'',presupuestoEstimado:x.presupuestoEstimado,montoAdjudicado:x.montoAdjudicado};this.validacionActiva.set(false);this.formOpen.set(true);this.error.set('');}
  estadoSeleccionado():string{return this.estados().find(x=>x.id===this.form.idEstadoLicitacion)?.nombre.trim().toLocaleLowerCase('es-CL')??'';}
  mostrarDatosAdjudicacion():boolean{return this.estadoSeleccionado()==='adjudicada';}
  mensajeEstado():string{
    const estado=this.estadoSeleccionado();
    if(estado==='desierta')return 'El proceso se registra como desierto. Los antecedentes de adjudicación no corresponden a este estado.';
    if(estado==='revocada')return 'El proceso se registra como revocado. Los antecedentes de adjudicación no corresponden a este estado.';
    if(estado)return 'Los antecedentes de adjudicación estarán disponibles cuando el estado sea Adjudicada.';
    return 'Selecciona el estado actual del proceso para mostrar los campos que correspondan.';
  }
  cancelar():void{this.formOpen.set(false);this.error.set('');this.validacionActiva.set(false);}
  activarValidaciones():void{this.validacionActiva.set(true);}
  registrarSubmit():void{console.info('[M3][Licitaciones] inicio del flujo de guardado');this.enviar();}
  enviar():void{
    console.info('[M3][Licitaciones] entrada a enviar()');
    if(this.saving()){console.warn('[M3][Licitaciones] envío detenido: ya hay una solicitud en curso');return;}
    this.validacionActiva.set(true);this.error.set('');
    const f=this.form;
    const adjudicada=this.mostrarDatosAdjudicacion();
    const validacion={idMercadoPublico:!!f.numeroLicitacionId.trim()&&f.numeroLicitacionId.trim().length<=100,nombre:!!f.nombreLicitacion.trim()&&f.nombreLicitacion.trim().length<=255,estado:f.idEstadoLicitacion!==null,url:this.urlValida(f.urlExpedienteDigital),fechas:!!f.fechaCierre&&!this.fechaCierreInvalida()&&(!adjudicada||(!this.fechaAdjudicacionInvalida()&&!this.fechaResolucionInvalida())),montos:this.montoValido(f.presupuestoEstimado)&&(!adjudicada||this.montoValido(f.montoAdjudicado))};
    const valido=this.valido();
    console.info('[M3][Licitaciones] resultado de validación', {valido,...validacion});
    if(!valido){console.warn('[M3][Licitaciones] POST omitido: formulario inválido');this.error.set('No se puede guardar. Revisa los campos indicados');return;}
    const payload:LicitacionPayload={numeroLicitacionId:f.numeroLicitacionId.trim(),nombreLicitacion:f.nombreLicitacion.trim(),idEstadoLicitacion:f.idEstadoLicitacion!,urlExpedienteDigital:f.urlExpedienteDigital.trim()||null,fechaPublicacion:f.fechaPublicacion||null,fechaCierre:f.fechaCierre||null,fechaAdjudicacion:adjudicada?(f.fechaAdjudicacion||null):null,fechaResolucionAdjudicacion:adjudicada?(f.fechaResolucionAdjudicacion||null):null,numeroResolucionAdjudicacion:adjudicada?(f.numeroResolucionAdjudicacion.trim()||null):null,presupuestoEstimado:f.presupuestoEstimado,montoAdjudicado:adjudicada?f.montoAdjudicado:null};
    this.saving.set(true);const id=this.editingId();const endpoint=id?`/api/licitaciones/${id}`:'/api/licitaciones';
    console.info('[M3][Licitaciones] invocando servicio HTTP', {metodo:id?'PUT':'POST',endpoint});
    const request=id?this.api.editarLicitacion(id,payload):this.api.crearLicitacion(payload);
    request.subscribe({next:x=>{console.info('[M3][Licitaciones] respuesta HTTP exitosa');this.saving.set(false);this.formOpen.set(false);this.notice.set(id?'Licitación actualizada.':'Licitación registrada.');if(this.detailId)this.cargarDetalle(x.id);else this.cargarLista();},error:e=>{console.error('[M3][Licitaciones] error HTTP', {status:e?.status,mensaje:this.message(e,'No se pudo guardar.')});this.saving.set(false);this.error.set(this.message(e,'No se pudo guardar. Verifica que el ID Mercado Público no esté duplicado.'));}});
  }
  valido():boolean{const f=this.form;const adjudicada=this.mostrarDatosAdjudicacion();return !!f.numeroLicitacionId.trim()&&f.numeroLicitacionId.trim().length<=100&&!!f.nombreLicitacion.trim()&&f.nombreLicitacion.trim().length<=255&&f.idEstadoLicitacion!==null&&!!f.fechaCierre&&(f.urlExpedienteDigital.trim()===''||this.urlValida(f.urlExpedienteDigital))&&(f.fechaPublicacion===''||f.fechaCierre>=f.fechaPublicacion)&&(!adjudicada||((f.fechaPublicacion===''||f.fechaAdjudicacion===''||f.fechaAdjudicacion>=f.fechaPublicacion)&&(f.fechaAdjudicacion===''||f.fechaResolucionAdjudicacion===''||f.fechaResolucionAdjudicacion>=f.fechaAdjudicacion)&&this.montoValido(f.montoAdjudicado)))&&this.montoValido(f.presupuestoEstimado);}
  urlValida(value:string):boolean{const normalized=value.trim();if(!normalized)return true;if(normalized.length>500)return false;try{const url=new URL(normalized);return url.protocol==='http:'||url.protocol==='https:';}catch{return false;}}
  fechaCierreInvalida():boolean{return !!this.form.fechaPublicacion&&!!this.form.fechaCierre&&this.form.fechaCierre<this.form.fechaPublicacion;}
  fechaAdjudicacionInvalida():boolean{return !!this.form.fechaPublicacion&&!!this.form.fechaAdjudicacion&&this.form.fechaAdjudicacion<this.form.fechaPublicacion;}
  fechaResolucionInvalida():boolean{return !!this.form.fechaAdjudicacion&&!!this.form.fechaResolucionAdjudicacion&&this.form.fechaResolucionAdjudicacion<this.form.fechaAdjudicacion;}
  estadoNombre(id:number):string{return this.estados().find(x=>x.id===id)?.nombre??'—';}
  abrirContrato(id?:number):void{const target=id??this.detail()?.idContrato;if(target)void this.router.navigate(['/contratos-licitaciones/contratos',target]);}
  fecha(value:string|null):string{return value?value.split('-').reverse().join('-'):'—';}
  montoValido(x:number|null):boolean{return x===null||Number.isFinite(x)&&x>=0&&Math.abs(x*100-Math.round(x*100))<1e-8;}
  private message(e:any,fallback:string):string{return e?.error?.detail||e?.error?.message||fallback;}
  private static newForm():LicitacionForm{return vacio();}
}
