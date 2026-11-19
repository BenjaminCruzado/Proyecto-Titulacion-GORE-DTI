import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, HostListener, OnInit, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { EventoLicencia, Licencia, LicenciaPayload, Pagina, Proveedor } from '../models/licencia.model';
import { LicenciaApiService } from '../services/licencia-api.service';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap, tap } from 'rxjs';

type ModoFormulario='crear'|'editar'|'renovar';
type Formulario={nombreSoftware:string;tipoLicencia:string;idProveedor:number|null;crearProveedor:boolean;rutProveedor:string;razonSocial:string;correoContacto:string;cantidadTotal:number;fechaInicio:string;fechaVencimiento:string;diasAlertaPrevia:number;observacion:string};
const formularioVacio=():Formulario=>({nombreSoftware:'',tipoLicencia:'',idProveedor:null,crearProveedor:false,rutProveedor:'',razonSocial:'',correoContacto:'',cantidadTotal:1,fechaInicio:'',fechaVencimiento:'',diasAlertaPrevia:30,observacion:''});

@Component({selector:'app-licencias-page',standalone:true,imports:[CommonModule,FormsModule],
  templateUrl:'./licencias-page.component.html',styleUrl:'./licencias-page.component.scss'})
export class LicenciasPageComponent implements OnInit {
  readonly auth=inject(AuthService);private readonly api=inject(LicenciaApiService);private readonly route=inject(ActivatedRoute);private readonly router=inject(Router);private readonly destroyRef=inject(DestroyRef);
  readonly pagina=signal<Pagina<Licencia>|null>(null);readonly proveedores=signal<Proveedor[]>([]);readonly proveedoresIniciales=signal<Proveedor[]>([]);readonly eventos=signal<Pagina<EventoLicencia>|null>(null);
  readonly detalle=signal<Licencia|null>(null);readonly cargando=signal(false);readonly guardando=signal(false);readonly error=signal('');readonly aviso=signal('');
  readonly vista=signal<'licencias'|'alertas'>('licencias');readonly formularioAbierto=signal(false);readonly modoFormulario=signal<ModoFormulario>('crear');form=formularioVacio();
  readonly licenciaId=signal<number|null>(null);readonly paginaActual=signal(0);readonly paginaHistorial=signal(0);readonly q=signal('');readonly software=signal('');readonly tipo=signal('');readonly estado=signal('');readonly proveedorId=signal<number|null>(null);
  readonly panelMasivo=signal(false);readonly confirmarMasivo=signal(false);diasMasivos=30;
  readonly proveedorDropdownAbierto=signal(false);readonly panelProveedorNuevo=signal(false);readonly buscandoProveedores=signal(false);readonly errorProveedor=signal('');
  qProveedor='';
  private readonly busquedaProveedor$=new Subject<string>();
  private seleccionProveedorAnterior:Pick<Formulario,'idProveedor'|'crearProveedor'|'rutProveedor'|'razonSocial'|'correoContacto'>|null=null;
  @ViewChild('supplierCombo') private supplierCombo?:ElementRef<HTMLElement>;
  readonly pageSize=20;
  ngOnInit():void{
    this.busquedaProveedor$.pipe(debounceTime(250),distinctUntilChanged(),tap(()=>{this.buscandoProveedores.set(true);this.errorProveedor.set('');}),switchMap(q=>this.api.proveedores(q).pipe(catchError(()=>{this.errorProveedor.set('No se pudieron cargar los proveedores. Intenta nuevamente.');return of([]);}))),takeUntilDestroyed(this.destroyRef)).subscribe(p=>{this.proveedores.set(p);this.buscandoProveedores.set(false);});
    this.refrescarProveedores();
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params=>{
      const raw=params.get('id');const id=raw?Number(raw):null;
      if(id&&Number.isInteger(id)&&id>0){this.licenciaId.set(id);this.cargarDetalle(id);}else{this.licenciaId.set(null);this.detalle.set(null);this.eventos.set(null);this.cargarListado();}
    });
  }
  puedeGestionar():boolean{return this.auth.usuario()?.rol==='PersonalDTI';}
  filas():Licencia[]{return this.pagina()?.contenido??[];}
  cargarListado():void{this.cargando.set(true);this.error.set('');const request=this.vista()==='alertas'?this.api.alertas(this.paginaActual(),this.pageSize):this.api.listar({q:this.q(),software:this.software(),tipo:this.tipo(),estado:this.estado(),proveedorId:this.proveedorId()??undefined,page:this.paginaActual(),size:this.pageSize});request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>{this.pagina.set(p);this.cargando.set(false);},error:e=>{this.error.set(this.mensajeError(e,'No se pudieron cargar las licencias.'));this.cargando.set(false);}});}
  cambiarVista(v:'licencias'|'alertas'):void{this.vista.set(v);this.paginaActual.set(0);this.cargarListado();}
  aplicarFiltros():void{this.paginaActual.set(0);this.cargarListado();}
  cambiarPagina(delta:number):void{const next=this.paginaActual()+delta;if(next>=0&&next<(this.pagina()?.totalPaginas??0)){this.paginaActual.set(next);this.cargarListado();}}
  cargarDetalle(id:number):void{this.cargando.set(true);this.error.set('');this.api.obtener(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:d=>{this.detalle.set(d);this.incluirProveedor(d.proveedor);this.cargando.set(false);this.cargarHistorial();},error:e=>{this.error.set(this.mensajeError(e,'No se pudo cargar la ficha de la licencia.'));this.cargando.set(false);}});}
  cargarHistorial():void{const id=this.licenciaId();if(!id)return;this.api.historial(id,this.paginaHistorial(),10).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>this.eventos.set(p),error:e=>this.error.set(this.mensajeError(e,'No se pudo cargar el historial.'))});}
  cambiarPaginaHistorial(delta:number):void{const next=this.paginaHistorial()+delta;if(next>=0&&next<(this.eventos()?.totalPaginas??0)){this.paginaHistorial.set(next);this.cargarHistorial();}}
  abrirCrear():void{if(!this.puedeGestionar())return;this.form= formularioVacio();this.modoFormulario.set('crear');this.formularioAbierto.set(true);this.error.set('');this.refrescarProveedores();}
  abrirEditar(item:Licencia):void{if(!this.puedeGestionar())return;this.incluirProveedor(item.proveedor);this.form={...formularioVacio(),nombreSoftware:item.nombreSoftware,tipoLicencia:item.tipoLicencia,idProveedor:item.proveedor.idProveedor,cantidadTotal:item.cantidadTotal,fechaInicio:item.fechaInicio,fechaVencimiento:item.fechaVencimiento,diasAlertaPrevia:item.diasAlertaPrevia};this.modoFormulario.set('editar');this.formularioAbierto.set(true);this.error.set('');this.refrescarProveedores();}
  abrirRenovar(item:Licencia):void{if(!this.puedeGestionar())return;this.form={...formularioVacio(),nombreSoftware:item.nombreSoftware,tipoLicencia:item.tipoLicencia,idProveedor:item.proveedor.idProveedor,cantidadTotal:item.cantidadTotal,fechaInicio:item.fechaInicio,fechaVencimiento:item.fechaVencimiento,diasAlertaPrevia:item.diasAlertaPrevia};this.modoFormulario.set('renovar');this.formularioAbierto.set(true);this.error.set('');}
  cancelarFormulario():void{if(this.guardando())return;this.formularioAbierto.set(false);this.panelProveedorNuevo.set(false);this.proveedorDropdownAbierto.set(false);this.error.set('');}
  cerrarFormularioSiFondo(event:MouseEvent):void{if(event.target===event.currentTarget)this.cancelarFormulario();}
  enviarFormulario():void{
    if(!this.puedeGestionar()||this.guardando()||!this.formValido())return;
    const mode=this.modoFormulario();const id=this.licenciaId()??this.detalle()?.idLicencia;
    const payload:LicenciaPayload={nombreSoftware:this.form.nombreSoftware.trim(),tipoLicencia:this.form.tipoLicencia.trim(),cantidadTotal:Number(this.form.cantidadTotal),fechaInicio:this.form.fechaInicio,fechaVencimiento:this.form.fechaVencimiento,diasAlertaPrevia:Number(this.form.diasAlertaPrevia),observacion:this.form.observacion.trim()||undefined};
    if(mode==='crear'){if(this.form.crearProveedor)payload.proveedorNuevo={rut:this.form.rutProveedor.trim(),razonSocial:this.form.razonSocial.trim(),correoContacto:this.form.correoContacto.trim()||undefined};else if(this.form.idProveedor)payload.idProveedor=this.form.idProveedor;}
    else if(this.form.idProveedor)payload.idProveedor=this.form.idProveedor;
    this.guardando.set(true);this.error.set('');
    const request=mode==='crear'?this.api.crear(payload):mode==='editar'?this.api.editar(id!,payload):this.api.renovar(id!,{fechaInicio:payload.fechaInicio,fechaVencimiento:payload.fechaVencimiento,cantidadTotal:payload.cantidadTotal,diasAlertaPrevia:payload.diasAlertaPrevia,observacion:payload.observacion});
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:result=>{this.guardando.set(false);this.formularioAbierto.set(false);this.aviso.set(mode==='crear'?'Licencia registrada correctamente.':mode==='editar'?'Cambios guardados correctamente.':'Renovación registrada correctamente.');this.refrescarProveedores();if(mode==='crear'){this.vista.set('licencias');this.paginaActual.set(0);this.cargarListado();}else if(id){this.cargarDetalle(id);this.api.alertas(0,1).subscribe();}},error:e=>{this.guardando.set(false);this.error.set(this.mensajeError(e,'No se pudo guardar la licencia.'));}});
  }
  abrirCambioMasivo():void{if(!this.puedeGestionar())return;this.diasMasivos=30;this.confirmarMasivo.set(false);this.panelMasivo.set(true);this.error.set('');}
  prepararCambioMasivo():void{if(!Number.isInteger(Number(this.diasMasivos))||Number(this.diasMasivos)<0){this.error.set('Ingresa un número entero igual o mayor que cero.');return;}this.error.set('');this.confirmarMasivo.set(true);}
  cancelarMasivo():void{if(this.guardando())return;this.panelMasivo.set(false);this.confirmarMasivo.set(false);this.error.set('');}
  confirmarCambioMasivo():void{if(!this.puedeGestionar()||!this.confirmarMasivo()||this.guardando())return;this.guardando.set(true);this.error.set('');this.api.cambiarDiasMasivo(Number(this.diasMasivos)).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:r=>{this.guardando.set(false);this.panelMasivo.set(false);this.confirmarMasivo.set(false);this.aviso.set(`Cambio aplicado. ${r.licenciasActualizadas} licencias actualizadas.`);this.cargarListado();if(this.licenciaId())this.cargarDetalle(this.licenciaId()!);},error:e=>{this.guardando.set(false);this.error.set(this.mensajeError(e,'No se pudo aplicar el cambio masivo. No se guardaron cambios.'));}});}
  abrirFicha(item:Licencia):void{void this.router.navigate(['/licencias',item.idLicencia]);}
  volverListado():void{this.paginaHistorial.set(0);void this.router.navigate(['/licencias']);}
  refrescarProveedores():void{this.buscandoProveedores.set(true);this.api.proveedores('').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>{this.proveedoresIniciales.set(p);this.proveedores.set(p);this.buscandoProveedores.set(false);},error:()=>{this.proveedoresIniciales.set([]);this.proveedores.set([]);this.errorProveedor.set('No se pudieron cargar los proveedores.');this.buscandoProveedores.set(false);}});}
  buscarProveedores(q:string=this.qProveedor):void{this.qProveedor=q;this.form.idProveedor=null;this.form.crearProveedor=false;this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.buscandoProveedores.set(true);this.errorProveedor.set('');this.busquedaProveedor$.next(q.trim());}
  abrirSelectorProveedor(event?:Event):void{if(this.panelProveedorNuevo())return;this.proveedorDropdownAbierto.set(true);if(this.form.idProveedor!==null||this.form.crearProveedor){const selected=this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)??this.proveedoresIniciales().find(p=>p.idProveedor===this.form.idProveedor)??this.detalle()?.proveedor;this.proveedores.set(selected&&!this.proveedoresIniciales().some(p=>p.idProveedor===selected.idProveedor)?[selected,...this.proveedoresIniciales()]:this.proveedoresIniciales());(event?.target as HTMLInputElement|undefined)?.select();}else if(!this.qProveedor){this.proveedores.set(this.proveedoresIniciales());}}
  cerrarSelectorProveedor():void{this.proveedorDropdownAbierto.set(false);}
  @HostListener('document:click',['$event']) cerrarSelectorAlHacerClickFuera(event:MouseEvent):void{const combo=this.supplierCombo?.nativeElement;const dentro=!!combo&&!!event.target&&combo.contains(event.target as Node);if(!dentro)this.cerrarSelectorProveedor();}
  @HostListener('document:keydown.escape') cerrarSelectorConEscape():void{this.cerrarSelectorProveedor();}
  seleccionarProveedor(proveedor:Proveedor):void{this.form.idProveedor=proveedor.idProveedor;this.form.crearProveedor=false;this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.qProveedor=`${proveedor.razonSocial} · ${proveedor.rut}`;this.proveedorDropdownAbierto.set(false);this.panelProveedorNuevo.set(false);this.errorProveedor.set('');this.incluirProveedor(proveedor);}
  abrirAltaProveedor():void{if(this.modoFormulario()!=='crear')return;this.seleccionProveedorAnterior={idProveedor:this.form.idProveedor,crearProveedor:this.form.crearProveedor,rutProveedor:this.form.rutProveedor,razonSocial:this.form.razonSocial,correoContacto:this.form.correoContacto};this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.proveedorDropdownAbierto.set(false);this.panelProveedorNuevo.set(true);this.errorProveedor.set('');}
  confirmarAltaProveedor():void{if(!this.form.rutProveedor.trim()||!this.form.razonSocial.trim()){this.errorProveedor.set('Ingresa el RUT y la razón social del proveedor.');return;}this.form.idProveedor=null;this.form.crearProveedor=true;this.form.rutProveedor=this.form.rutProveedor.trim();this.form.razonSocial=this.form.razonSocial.trim();this.form.correoContacto=this.form.correoContacto.trim();this.panelProveedorNuevo.set(false);this.seleccionProveedorAnterior=null;this.qProveedor=`${this.form.razonSocial} · ${this.form.rutProveedor}`;this.errorProveedor.set('');}
  cancelarAltaProveedor():void{if(this.seleccionProveedorAnterior){Object.assign(this.form,this.seleccionProveedorAnterior);}this.seleccionProveedorAnterior=null;this.form.rutProveedor=this.form.crearProveedor?this.form.rutProveedor:'';if(!this.form.crearProveedor){this.form.razonSocial='';this.form.correoContacto='';}this.panelProveedorNuevo.set(false);this.errorProveedor.set('');}
  proveedorSeleccionado():string{if(this.form.crearProveedor)return `${this.form.razonSocial} · ${this.form.rutProveedor}`;return this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)?.razonSocial??this.detalle()?.proveedor.razonSocial??'';}
  proveedorRutSeleccionado():string{return this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)?.rut??this.detalle()?.proveedor.rut??'';}
  private incluirProveedor(provider:Proveedor):void{if(!this.proveedores().some(p=>p.idProveedor===provider.idProveedor))this.proveedores.update(items=>[provider,...items]);}
  formValido():boolean{if(!this.form.nombreSoftware.trim()||!this.form.tipoLicencia.trim()||!this.form.fechaInicio||!this.form.fechaVencimiento||!Number.isInteger(Number(this.form.cantidadTotal))||Number(this.form.cantidadTotal)<1||!Number.isInteger(Number(this.form.diasAlertaPrevia))||Number(this.form.diasAlertaPrevia)<0||this.form.fechaVencimiento<this.form.fechaInicio)return false;const supplierOk=this.modoFormulario()!=='crear'||(this.form.crearProveedor?!!this.form.rutProveedor.trim()&&!!this.form.razonSocial.trim():!!this.form.idProveedor);return supplierOk;}
  private mensajeError(e:any,fallback:string):string{return e?.error?.detail||e?.error?.message||fallback;}
}
