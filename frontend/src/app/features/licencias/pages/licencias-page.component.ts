import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, HostListener, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { EventoLicencia, Licencia, LicenciaPayload, Pagina, Proveedor } from '../models/licencia.model';
import { LicenciaApiService } from '../services/licencia-api.service';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap, tap } from 'rxjs';

type ModoFormulario='crear'|'editar'|'renovar'|'reactivar';
type Formulario={nombreSoftware:string;tipoLicencia:string;idProveedor:number|null;crearProveedor:boolean;rutProveedor:string;razonSocial:string;correoContacto:string;cantidadTotal:number;fechaInicio:string;fechaVencimiento:string;diasAlertaPrevia:number;observacion:string};
const formularioVacio=():Formulario=>({nombreSoftware:'',tipoLicencia:'',idProveedor:null,crearProveedor:false,rutProveedor:'',razonSocial:'',correoContacto:'',cantidadTotal:1,fechaInicio:'',fechaVencimiento:'',diasAlertaPrevia:30,observacion:''});

@Component({selector:'app-licencias-page',standalone:true,imports:[CommonModule,FormsModule],
  templateUrl:'./licencias-page.component.html',styleUrl:'./licencias-page.component.scss'})
export class LicenciasPageComponent implements OnInit {
  readonly auth=inject(AuthService);private readonly api=inject(LicenciaApiService);private readonly route=inject(ActivatedRoute);private readonly router=inject(Router);private readonly destroyRef=inject(DestroyRef);
  private readonly cambioFiltros$=new Subject<void>();
  readonly pagina=signal<Pagina<Licencia>|null>(null);readonly proveedores=signal<Proveedor[]>([]);readonly proveedoresIniciales=signal<Proveedor[]>([]);readonly eventos=signal<Pagina<EventoLicencia>|null>(null);
  readonly totalPaginasHistorial=computed(()=>this.eventos()?.totalPaginas??0);
  readonly detalle=signal<Licencia|null>(null);readonly cargando=signal(false);readonly cargandoHistorial=signal(false);readonly historialModalAbierto=signal(false);readonly errorHistorial=signal('');readonly guardando=signal(false);readonly error=signal('');readonly aviso=signal('');
  readonly licenciaRenovacion=signal<Licencia|null>(null);
  readonly licenciaEdicionOriginal=signal<Licencia|null>(null);
  readonly licenciaInactivacion=signal<Licencia|null>(null);readonly modalInactivacionAbierto=signal(false);readonly errorInactivacion=signal('');observacionInactivacion='';
  readonly vista=signal<'licencias'|'inactivas'>('licencias');readonly formularioAbierto=signal(false);readonly modoFormulario=signal<ModoFormulario>('crear');form=formularioVacio();
  readonly licenciaId=signal<number|null>(null);readonly paginaActual=signal(0);readonly paginaHistorial=signal(0);readonly q=signal('');readonly estado=signal('');readonly proveedorId=signal<number|null>(null);
  readonly panelMasivo=signal(false);readonly confirmarMasivo=signal(false);diasMasivos=30;
  readonly proveedorDropdownAbierto=signal(false);readonly panelProveedorNuevo=signal(false);readonly buscandoProveedores=signal(false);readonly errorProveedor=signal('');
  qProveedor='';
  private readonly busquedaProveedor$=new Subject<string>();
  private seleccionProveedorAnterior:Pick<Formulario,'idProveedor'|'crearProveedor'|'rutProveedor'|'razonSocial'|'correoContacto'>|null=null;
  @ViewChild('supplierCombo') private supplierCombo?:ElementRef<HTMLElement>;
  readonly pageSize=20;
  ngOnInit():void{
    this.cambioFiltros$.pipe(debounceTime(300),takeUntilDestroyed(this.destroyRef)).subscribe(()=>this.aplicarFiltros());
    this.busquedaProveedor$.pipe(debounceTime(250),distinctUntilChanged(),tap(()=>{this.buscandoProveedores.set(true);this.errorProveedor.set('');}),switchMap(q=>this.api.proveedores(q).pipe(catchError(()=>{this.errorProveedor.set('No se pudieron cargar los proveedores. Intenta nuevamente.');return of([]);}))),takeUntilDestroyed(this.destroyRef)).subscribe(p=>{this.proveedores.set(p);this.buscandoProveedores.set(false);});
    this.refrescarProveedores();
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params=>{
      const raw=params.get('id');const id=raw?Number(raw):null;
      if(id&&Number.isInteger(id)&&id>0){this.licenciaId.set(id);this.cargarDetalle(id);}else{this.licenciaId.set(null);this.detalle.set(null);this.eventos.set(null);this.cargarListado();}
    });
  }
  puedeGestionar():boolean{return this.auth.usuario()?.rol==='PersonalDTI'||this.auth.usuario()?.rol==='JefeDTI';}
  estadoVisual(item:Licencia):Licencia['estadoVigencia']|'Inactiva'{if(!item.activa)return 'Inactiva';if(item.diasRestantes<0)return 'Vencida';if(item.diasRestantes<14)return 'Alerta <14';if(item.diasRestantes<=item.diasAlertaPrevia)return 'Por Vencer';return 'Vigente';}
  etiquetaEstado(item:Licencia):string{const estado=this.estadoVisual(item);return estado==='Por Vencer'?'Por vencer':estado;}
  filas():Licencia[]{return this.pagina()?.contenido??[];}
  programarFiltros():void{this.cambioFiltros$.next();}
  cargarListado():void{this.cargando.set(true);this.error.set('');const filtros={q:this.q(),estado:this.estado(),proveedorId:this.proveedorId()??undefined,page:this.paginaActual(),size:this.pageSize};const request=this.vista()==='inactivas'?this.api.inactivas(filtros):this.api.listar(filtros);request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>{this.pagina.set(p);this.cargando.set(false);},error:e=>{this.error.set(this.mensajeError(e,'No se pudieron cargar las licencias.'));this.cargando.set(false);}});}
  cambiarVista(v:'licencias'|'inactivas'):void{this.vista.set(v);this.paginaActual.set(0);this.cargarListado();}
  aplicarFiltros():void{this.paginaActual.set(0);this.cargarListado();}
  cambiarPagina(delta:number):void{const next=this.paginaActual()+delta;if(next>=0&&next<(this.pagina()?.totalPaginas??0)){this.paginaActual.set(next);this.cargarListado();}}
  cargarDetalle(id:number):void{this.cargando.set(true);this.error.set('');this.api.obtener(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:d=>{this.detalle.set(d);this.incluirProveedor(d.proveedor);this.cargando.set(false);this.paginaHistorial.set(0);this.cargarHistorial(id);},error:e=>{this.error.set(this.mensajeError(e,'No se pudo cargar la ficha de la licencia.'));this.cargando.set(false);}});}
  cargarHistorial(id:number=this.licenciaId()??this.detalle()?.idLicencia??0):void{if(!id)return;this.cargandoHistorial.set(true);this.errorHistorial.set('');this.api.historial(id,this.paginaHistorial(),10).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>{this.eventos.set(p);this.cargandoHistorial.set(false);},error:e=>{this.errorHistorial.set(this.mensajeError(e,'No se pudo cargar el historial.'));this.cargandoHistorial.set(false);}});}
  cambiarPaginaHistorial(delta:number):void{const next=this.paginaHistorial()+delta;if(next>=0&&next<(this.eventos()?.totalPaginas??0)){this.paginaHistorial.set(next);this.cargarHistorial();}}
  abrirCrear():void{if(!this.puedeGestionar())return;this.licenciaRenovacion.set(null);this.licenciaEdicionOriginal.set(null);this.qProveedor='';this.form= formularioVacio();this.modoFormulario.set('crear');this.formularioAbierto.set(true);this.error.set('');this.refrescarProveedores();}
  abrirEditar(item:Licencia):void{if(!this.puedeGestionar())return;this.historialModalAbierto.set(false);this.licenciaRenovacion.set(null);this.licenciaEdicionOriginal.set(item);this.incluirProveedor(item.proveedor);this.qProveedor=`${item.proveedor.razonSocial} · ${item.proveedor.rut}`;this.form={...formularioVacio(),nombreSoftware:item.nombreSoftware,tipoLicencia:item.tipoLicencia,idProveedor:item.proveedor.idProveedor,cantidadTotal:item.cantidadTotal,fechaInicio:item.fechaInicio,fechaVencimiento:item.fechaVencimiento,diasAlertaPrevia:item.diasAlertaPrevia};this.modoFormulario.set('editar');this.formularioAbierto.set(true);this.error.set('');this.refrescarProveedores();}
  abrirRenovar(item:Licencia):void{if(!this.puedeGestionar())return;this.historialModalAbierto.set(false);this.licenciaEdicionOriginal.set(null);this.licenciaRenovacion.set(item);this.form={...formularioVacio(),nombreSoftware:item.nombreSoftware,tipoLicencia:item.tipoLicencia,idProveedor:item.proveedor.idProveedor,cantidadTotal:item.cantidadTotal,fechaInicio:'',fechaVencimiento:'',diasAlertaPrevia:item.diasAlertaPrevia};this.modoFormulario.set('renovar');this.formularioAbierto.set(true);this.error.set('');}
  abrirReactivar(item:Licencia):void{if(!this.puedeGestionar()||item.activa)return;this.historialModalAbierto.set(false);this.licenciaEdicionOriginal.set(null);this.licenciaRenovacion.set(item);this.form={...formularioVacio(),nombreSoftware:item.nombreSoftware,tipoLicencia:item.tipoLicencia,idProveedor:item.proveedor.idProveedor,cantidadTotal:item.cantidadTotal,fechaInicio:'',fechaVencimiento:'',diasAlertaPrevia:item.diasAlertaPrevia};this.modoFormulario.set('reactivar');this.formularioAbierto.set(true);this.error.set('');}
  cancelarFormulario():void{if(this.guardando())return;this.formularioAbierto.set(false);this.panelProveedorNuevo.set(false);this.proveedorDropdownAbierto.set(false);this.error.set('');}
  cerrarFormularioSiFondo(event:MouseEvent):void{if(event.target===event.currentTarget)this.cancelarFormulario();}
  enviarFormulario():void{
    if(!this.puedeGestionar()||this.guardando()||!this.formValido())return;
    const mode=this.modoFormulario();const id=mode==='editar'?this.licenciaEdicionOriginal()?.idLicencia:mode==='renovar'||mode==='reactivar'?this.licenciaRenovacion()?.idLicencia:this.licenciaId()??this.detalle()?.idLicencia;
    const payload:LicenciaPayload={nombreSoftware:this.form.nombreSoftware.trim(),tipoLicencia:this.form.tipoLicencia.trim(),cantidadTotal:Number(this.form.cantidadTotal),fechaInicio:this.form.fechaInicio,fechaVencimiento:this.form.fechaVencimiento,diasAlertaPrevia:Number(this.form.diasAlertaPrevia),observacion:this.form.observacion.trim()||undefined};
    if(mode==='crear'){if(this.form.crearProveedor)payload.proveedorNuevo={rut:this.form.rutProveedor.trim(),razonSocial:this.form.razonSocial.trim(),correoContacto:this.form.correoContacto.trim()||undefined};else if(this.form.idProveedor)payload.idProveedor=this.form.idProveedor;}
    else if(this.form.idProveedor)payload.idProveedor=this.form.idProveedor;
    this.guardando.set(true);this.error.set('');
    const renovacion={fechaInicio:payload.fechaInicio,fechaVencimiento:payload.fechaVencimiento,cantidadTotal:payload.cantidadTotal,diasAlertaPrevia:payload.diasAlertaPrevia,observacion:payload.observacion};
    const request=mode==='crear'?this.api.crear(payload):mode==='editar'?this.api.editar(id!,payload):mode==='reactivar'?this.api.reactivar(id!,renovacion):this.api.renovar(id!,renovacion);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:result=>{this.guardando.set(false);this.formularioAbierto.set(false);this.aviso.set(mode==='crear'?'Licencia registrada correctamente.':mode==='editar'?'Cambios guardados correctamente.':mode==='reactivar'?'Licencia reactivada correctamente.':'Renovación registrada correctamente.');this.refrescarProveedores();if(mode==='crear'||mode==='reactivar'){this.vista.set('licencias');this.paginaActual.set(0);this.cargarListado();}else if(id){this.cargarDetalle(id);this.api.alertas(0,1).subscribe();}},error:e=>{this.guardando.set(false);this.error.set(this.mensajeError(e,'No se pudo guardar la licencia.'));}});
  }
  abrirCambioMasivo():void{if(!this.puedeGestionar())return;this.diasMasivos=30;this.confirmarMasivo.set(false);this.panelMasivo.set(true);this.error.set('');}
  prepararCambioMasivo():void{if(!Number.isInteger(Number(this.diasMasivos))||Number(this.diasMasivos)<0){this.error.set('Ingresa un número entero igual o mayor que cero.');return;}this.error.set('');this.confirmarMasivo.set(true);}
  cancelarMasivo():void{if(this.guardando())return;this.panelMasivo.set(false);this.confirmarMasivo.set(false);this.error.set('');}
  confirmarCambioMasivo():void{if(!this.puedeGestionar()||!this.confirmarMasivo()||this.guardando())return;this.guardando.set(true);this.error.set('');this.api.cambiarDiasMasivo(Number(this.diasMasivos)).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:r=>{this.guardando.set(false);this.panelMasivo.set(false);this.confirmarMasivo.set(false);this.aviso.set(`Cambio aplicado. ${r.licenciasActualizadas} licencias actualizadas.`);this.cargarListado();if(this.licenciaId())this.cargarDetalle(this.licenciaId()!);},error:e=>{this.guardando.set(false);this.error.set(this.mensajeError(e,'No se pudo aplicar el cambio masivo. No se guardaron cambios.'));}});}
  abrirFicha(item:Licencia):void{this.detalle.set(item);this.paginaHistorial.set(0);this.eventos.set(null);this.errorHistorial.set('');this.historialModalAbierto.set(true);this.cargarHistorial(item.idLicencia);}
  abrirInactivacion(item:Licencia):void{if(!this.puedeGestionar()||!item.activa)return;this.licenciaInactivacion.set(item);this.observacionInactivacion='';this.errorInactivacion.set('');this.modalInactivacionAbierto.set(true);}
  cancelarInactivacion():void{if(this.guardando())return;this.modalInactivacionAbierto.set(false);this.licenciaInactivacion.set(null);this.errorInactivacion.set('');this.observacionInactivacion='';}
  confirmarInactivacion():void{const item=this.licenciaInactivacion();const observacion=this.observacionInactivacion.trim();if(!this.puedeGestionar()||!item||this.guardando())return;if(!observacion){this.errorInactivacion.set('Ingresa una observación para inactivar la licencia.');return;}this.guardando.set(true);this.errorInactivacion.set('');this.api.inactivar(item.idLicencia,observacion).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:()=>{this.guardando.set(false);this.modalInactivacionAbierto.set(false);this.licenciaInactivacion.set(null);this.observacionInactivacion='';this.aviso.set('La licencia se marcó como inactiva.');this.paginaActual.set(0);this.cargarListado();},error:e=>{this.guardando.set(false);this.errorInactivacion.set(this.mensajeError(e,'No se pudo inactivar la licencia.'));}});}
  cerrarHistorialModal():void{this.historialModalAbierto.set(false);this.paginaHistorial.set(0);this.eventos.set(null);this.errorHistorial.set('');}
  abrirDesdeFila(item:Licencia,event:MouseEvent):void{if(event.target instanceof HTMLElement&&event.target.closest('button,a'))return;if(event.button!==0)return;if(window.getSelection()?.toString().trim())return;this.abrirFicha(item);}
  volverListado():void{this.paginaHistorial.set(0);void this.router.navigate(['/licencias']);}
  refrescarProveedores():void{this.buscandoProveedores.set(true);this.api.proveedores('').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:p=>{this.proveedoresIniciales.set(p);this.proveedores.set(p);this.buscandoProveedores.set(false);},error:()=>{this.proveedoresIniciales.set([]);this.proveedores.set([]);this.errorProveedor.set('No se pudieron cargar los proveedores.');this.buscandoProveedores.set(false);}});}
  buscarProveedores(q:string=this.qProveedor):void{this.qProveedor=q;this.form.idProveedor=null;this.form.crearProveedor=false;this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.buscandoProveedores.set(true);this.errorProveedor.set('');this.busquedaProveedor$.next(q.trim());}
  abrirSelectorProveedor(event?:Event):void{if(this.panelProveedorNuevo())return;this.proveedorDropdownAbierto.set(true);if(this.form.idProveedor!==null||this.form.crearProveedor){const selected=this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)??this.proveedoresIniciales().find(p=>p.idProveedor===this.form.idProveedor)??this.detalle()?.proveedor;this.proveedores.set(selected&&!this.proveedoresIniciales().some(p=>p.idProveedor===selected.idProveedor)?[selected,...this.proveedoresIniciales()]:this.proveedoresIniciales());(event?.target as HTMLInputElement|undefined)?.select();}else if(!this.qProveedor){this.proveedores.set(this.proveedoresIniciales());}}
  cerrarSelectorProveedor():void{this.proveedorDropdownAbierto.set(false);}
  @HostListener('document:click',['$event']) cerrarSelectorAlHacerClickFuera(event:MouseEvent):void{const combo=this.supplierCombo?.nativeElement;const dentro=!!combo&&!!event.target&&combo.contains(event.target as Node);if(!dentro)this.cerrarSelectorProveedor();}
  @HostListener('document:keydown.escape') cerrarSelectorConEscape():void{if(this.modalInactivacionAbierto()){this.cancelarInactivacion();return;}if(this.historialModalAbierto()){this.cerrarHistorialModal();return;}this.cerrarSelectorProveedor();}
  seleccionarProveedor(proveedor:Proveedor):void{this.form.idProveedor=proveedor.idProveedor;this.form.crearProveedor=false;this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.qProveedor=`${proveedor.razonSocial} · ${proveedor.rut}`;this.proveedorDropdownAbierto.set(false);this.panelProveedorNuevo.set(false);this.errorProveedor.set('');this.incluirProveedor(proveedor);}
  abrirAltaProveedor():void{if(this.modoFormulario()!=='crear')return;this.seleccionProveedorAnterior={idProveedor:this.form.idProveedor,crearProveedor:this.form.crearProveedor,rutProveedor:this.form.rutProveedor,razonSocial:this.form.razonSocial,correoContacto:this.form.correoContacto};this.form.rutProveedor='';this.form.razonSocial='';this.form.correoContacto='';this.proveedorDropdownAbierto.set(false);this.panelProveedorNuevo.set(true);this.errorProveedor.set('');}
  confirmarAltaProveedor():void{
    const error=this.errorValidacionProveedor();
    if(error){this.errorProveedor.set(error);return;}
    this.form.idProveedor=null;this.form.crearProveedor=true;this.form.rutProveedor=this.rutProveedorCanonico(this.form.rutProveedor);this.form.razonSocial=this.form.razonSocial.trim();this.form.correoContacto=this.form.correoContacto.trim();this.panelProveedorNuevo.set(false);this.seleccionProveedorAnterior=null;this.qProveedor=`${this.form.razonSocial} · ${this.form.rutProveedor}`;this.errorProveedor.set('');
  }
  cancelarAltaProveedor():void{if(this.seleccionProveedorAnterior){Object.assign(this.form,this.seleccionProveedorAnterior);}this.seleccionProveedorAnterior=null;this.form.rutProveedor=this.form.crearProveedor?this.form.rutProveedor:'';if(!this.form.crearProveedor){this.form.razonSocial='';this.form.correoContacto='';}this.panelProveedorNuevo.set(false);this.errorProveedor.set('');}
  proveedorSeleccionado():string{if(this.form.crearProveedor)return `${this.form.razonSocial} · ${this.form.rutProveedor}`;return this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)?.razonSocial??this.detalle()?.proveedor.razonSocial??'';}
  proveedorRutSeleccionado():string{return this.proveedores().find(p=>p.idProveedor===this.form.idProveedor)?.rut??this.detalle()?.proveedor.rut??'';}
  private incluirProveedor(provider:Proveedor):void{if(!this.proveedores().some(p=>p.idProveedor===provider.idProveedor))this.proveedores.update(items=>[provider,...items]);}
  formValido():boolean{if(!this.form.nombreSoftware.trim()||!this.form.tipoLicencia.trim()||!this.form.fechaInicio||!this.form.fechaVencimiento||!Number.isInteger(Number(this.form.cantidadTotal))||Number(this.form.cantidadTotal)<1||!Number.isInteger(Number(this.form.diasAlertaPrevia))||Number(this.form.diasAlertaPrevia)<0||this.form.fechaVencimiento<this.form.fechaInicio)return false;const supplierOk=this.modoFormulario()!=='crear'||(this.form.crearProveedor?this.proveedorNuevoValido():!!this.form.idProveedor);return supplierOk;}
  formularioModificado():boolean{const original=this.licenciaEdicionOriginal();if(this.modoFormulario()!=='editar'||!original)return true;return this.form.nombreSoftware.trim()!==original.nombreSoftware||this.form.tipoLicencia.trim()!==original.tipoLicencia||this.form.idProveedor!==original.proveedor.idProveedor||Number(this.form.cantidadTotal)!==original.cantidadTotal||this.form.fechaInicio!==original.fechaInicio||this.form.fechaVencimiento!==original.fechaVencimiento||Number(this.form.diasAlertaPrevia)!==original.diasAlertaPrevia||!!this.form.observacion.trim();}
  proveedorNuevoValido():boolean{return !this.errorValidacionProveedor();}
  correoProveedorValido():boolean{const email=this.form.correoContacto.trim();return !email||(email.length<=100&&/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email));}
  rutProveedorFormatoValido():boolean{return !this.errorValidacionRUT();}
  errorValidacionRUT():string{
    const rut=this.rutProveedorCanonico(this.form.rutProveedor);
    if(!rut)return '';
    if(rut.length>30)return 'El RUT no puede superar 30 caracteres.';
    if(!/^\d{7,8}-[\dkK]$/.test(rut))return 'Ingresa un RUT válido, por ejemplo 12.345.678-9.';
    const [cuerpo,dv]=rut.split('-');
    let suma=0,factor=2;
    for(let i=cuerpo.length-1;i>=0;i--){suma+=Number(cuerpo[i])*factor;factor=factor===7?2:factor+1;}
    const resto=11-(suma%11);const verificador=resto===11?'0':resto===10?'K':String(resto);
    return dv===verificador?'':'El dígito verificador del RUT no es válido.';
  }
  private errorValidacionProveedor():string{
    if(!this.form.rutProveedor.trim())return 'Ingresa el RUT del proveedor.';
    const errorRut=this.errorValidacionRUT();if(errorRut)return errorRut;
    if(!this.form.razonSocial.trim())return 'Ingresa la razón social del proveedor.';
    if(this.form.razonSocial.trim().length>150)return 'La razón social no puede superar 150 caracteres.';
    if(!this.correoProveedorValido())return 'Ingresa un correo de contacto válido o deja el campo vacío.';
    return '';
  }
  private rutProveedorCanonico(valor:string):string{const rut=valor.trim().replace(/[.\s]/g,'').toUpperCase();const sinGuion=rut.replace(/-/g,'');return /^\d{7,8}[\dK]$/.test(sinGuion)?`${sinGuion.slice(0,-1)}-${sinGuion.slice(-1)}`:rut;}
  private mensajeError(e:any,fallback:string):string{return e?.error?.detail||e?.error?.message||fallback;}
}
