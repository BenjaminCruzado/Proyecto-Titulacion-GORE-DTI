import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, catchError, debounceTime, map, of, switchMap, timer } from 'rxjs';
import { ActivoApiService } from '../services/activo-api.service';
import { Activo, ActivoRequest, CatalogosActivo, CategoriaEquipo, Dashboard, DetalleComputador, InterfazRed } from '../models/activo.model';
import { AsignacionDialogComponent } from '../components/asignacion-dialog.component';
import { ActivoEspecificacionesDialogComponent } from '../components/activo-especificaciones-dialog.component';
import { OperacionBodegaDialogComponent } from '../../bodega/components/operacion-bodega-dialog.component';
import { UbicacionBodega } from '../../bodega/models/bodega.model';
import { ActivoAsignado } from '../../funcionarios/models/funcionario.model';

interface FormActivo {
  idTipoEquipo: number | null; categoriaEquipo: 'Principal' | 'Accesorio' | null; marca: string; modelo: string;
  numeroSerie: string; identificadorVisual: string; fechaIngreso: string;
  idProcesador: number | null; memoriaRamGb: number | null; almacenamientoDisco: number | null;
  sistemaOperativo: string; versionSo: string; antivirus: string; interfacesRed: InterfazRed[];
  comentarioModificacion: string; conservarDetalleComputador: string;
}
type CampoCatalogo = 'marca'|'modelo'|'memoriaRamGb'|'almacenamientoDisco'|'sistemaOperativo'|'versionSo'|'antivirus';
type CampoPersonalizable = CampoCatalogo|'tipo'|'procesador';
interface ConsultaSerie { marca:string; numeroSerie:string; excluirActivoId:number|null; llave:string; }
type ResultadoSerie = { llave:string; disponible:boolean; error?:string } | null;

@Component({ selector: 'app-activos-page', standalone: true, imports: [CommonModule, FormsModule, RouterLink, AsignacionDialogComponent, OperacionBodegaDialogComponent, ActivoEspecificacionesDialogComponent],
  templateUrl: './activos-page.component.html', styleUrl: './activos-page.component.scss' })
export class ActivosPageComponent implements OnInit {
  private readonly api=inject(ActivoApiService); private readonly destroyRef=inject(DestroyRef); private readonly route=inject(ActivatedRoute); readonly auth=inject(AuthService);
  private readonly searchInput=new Subject<string>(); private readonly reload=new Subject<void>();
  readonly catalogos=signal<CatalogosActivo|null>(null); readonly dashboard=signal<Dashboard|null>(null);
  readonly resultados=signal<any>(null); readonly cargando=signal(false); readonly error=signal(''); readonly aviso=signal('');
  readonly q=signal(''); readonly tipoId=signal<number|null>(null); readonly categoria=signal('Principal'); readonly pagina=signal(0);
  readonly showForm=signal(false); readonly saving=signal(false); readonly editId=signal<number|null>(null);
  readonly activoParaIngresoBodega=signal<Activo|null>(null); readonly ubicacionesBodega=signal<UbicacionBodega[]>([]);
  readonly activoSeleccionado=signal<Activo|null>(null); readonly classificationMode=signal(false);
  readonly activoEspecificaciones=signal<ActivoAsignado|null>(null); readonly ultimaObservacionEspecificaciones=signal<string|null>(null);
  readonly panelPersonalizado=signal<CampoPersonalizable|null>(null); readonly borradorOpcion=signal('');
  procesadorDraft={marca:'',modeloFamilia:'',modeloEspecifico:''}; readonly errorPersonalizado=signal('');
  readonly nombreNuevoTipo=signal(''); readonly requiereDetalleNuevoTipo=signal(false); readonly creandoTipo=signal(false);
  readonly categoriaNuevoTipo=signal<CategoriaEquipo|null>(null);
  readonly creandoProcesador=signal(false);
  readonly serieComprobando=signal(false); readonly serieDuplicada=signal(false); readonly errorValidacionSerie=signal('');
  private baselineEdicion:string|null=null;
  readonly dialogoAsignacion=signal<'asignar'|'devolver'|null>(null); readonly activoParaAsignar=signal<Activo|null>(null);
  private readonly consultasSerie=new Subject<ConsultaSerie|null>();
  form:FormActivo=this.nuevoForm();
  constructor(){
    this.searchInput.pipe(debounceTime(300),takeUntilDestroyed(this.destroyRef)).subscribe(v=>{this.q.set(v.trim());this.pagina.set(0);this.reload.next();});
    this.reload.pipe(switchMap(()=>{this.cargando.set(true);this.error.set('');return this.api.stock({q:this.q(),tipoId:this.tipoId(),categoria:this.categoria(),page:this.pagina(),size:20}).pipe(catchError(e=>{this.error.set(this.errorHttp(e,'No se pudo cargar el stock.'));return of(null);}));}),takeUntilDestroyed(this.destroyRef)).subscribe(v=>{this.cargando.set(false);if(v)this.resultados.set(v);});
    this.consultasSerie.pipe(switchMap(consulta=>{
      if(!consulta)return of(null);
      return timer(350).pipe(switchMap(()=>this.api.validarSerie(consulta.marca,consulta.numeroSerie,consulta.excluirActivoId)),
        map(resultado=>({llave:consulta.llave,disponible:resultado.disponible} as ResultadoSerie)),
        catchError(()=>of({llave:consulta.llave,disponible:false,error:'No se pudo comprobar la disponibilidad del número de serie. Reintenta antes de guardar.'} as ResultadoSerie)));
    }),takeUntilDestroyed(this.destroyRef)).subscribe(resultado=>{
      if(!resultado||resultado.llave!==this.llaveSerieActual())return;
      this.serieComprobando.set(false);this.errorValidacionSerie.set(resultado.error??'');
      this.serieDuplicada.set(!resultado.error&&!resultado.disponible);
    });
  }
  ngOnInit():void{
    this.refrescarCatalogos();
    this.refrescarDashboard();this.reload.next();
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params=>{const id=Number(params.get('editar'));if(id>0&&this.puedeGestionar())this.api.obtener(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:a=>this.abrirEdicion(a),error:e=>this.error.set(this.errorHttp(e,'No se pudo abrir el activo para edición.'))});});
  }
  buscar(event:Event):void{this.searchInput.next((event.target as HTMLInputElement).value);}
  filtrarTipo(v:string):void{this.tipoId.set(v?Number(v):null);this.pagina.set(0);this.reload.next();}
  filtrarCategoria(v:string):void{this.categoria.set(v);this.pagina.set(0);this.reload.next();}
  cambiarPagina(page:number):void{const max=this.resultados()?.totalPaginas??0;if(page>=0&&page<max){this.pagina.set(page);this.reload.next();}}
  filtrarDesdeGrafico(tipo:string):void{const t=this.catalogos()?.tiposEquipo.find(x=>x.nombre===tipo);this.tipoId.set(t?.id??null);this.pagina.set(0);this.reload.next();}
  abrirEspecificaciones(activo:Activo,event?:Event):void{
    if(event?.target instanceof HTMLElement && event.target.closest('button,a'))return;
    if(event instanceof KeyboardEvent && event.key===' ')event.preventDefault();
    const selection=window.getSelection();
    if(selection?.toString().trim())return;
    this.activoEspecificaciones.set({
      idActivo:activo.idActivo,idAsignacion:0,identificadorVisual:activo.identificadorVisual,tipoEquipo:activo.tipoEquipo,
      requiereDetalleComputador:activo.requiereDetallePc,categoria:activo.categoriaEquipo==='Accesorio'?'Accesorio':'Principal',
      marca:activo.marca,modelo:activo.modelo,numeroSerie:activo.numeroSerie,estadoOperativo:activo.estadoOperativo,
      fechaIngreso:activo.fechaIngreso,fechaEntrega:'',ubicacionBodega:activo.ubicacionBodega,
      detalleComputador:activo.detalleComputador?{
        marcaProcesador:activo.detalleComputador.marcaProcesador??null,modeloFamiliaProcesador:activo.detalleComputador.modeloFamiliaProcesador??null,
        modeloEspecificoProcesador:activo.detalleComputador.modeloEspecificoProcesador??null,memoriaRamGb:activo.detalleComputador.memoriaRamGb??null,
        almacenamientoDisco:activo.detalleComputador.almacenamientoDisco??null,sistemaOperativo:activo.detalleComputador.sistemaOperativo??null,
        versionSo:activo.detalleComputador.versionSo??null,antivirus:activo.detalleComputador.antivirus??null,
      }:null,
      interfacesRed:(activo.interfacesRed??[]).map(i=>({tipoInterfaz:i.tipoInterfaz,direccionMac:i.direccionMac,direccionIp:i.direccionIp})),
    });
    this.ultimaObservacionEspecificaciones.set(null);
    this.api.historial(activo.idActivo,0,1,'movimientos').pipe(catchError(()=>of(null)),takeUntilDestroyed(this.destroyRef))
      .subscribe(pagina=>this.ultimaObservacionEspecificaciones.set(this.extraerUltimaObservacion(pagina?.contenido?.[0]?.observacion??null)));
  }
  private extraerUltimaObservacion(valor:string|null):string|null{
    if(!valor?.trim())return null;
    return valor.match(/(?:^|\n)Motivo:\s*([^\n]+)/i)?.[1]?.trim()||valor.trim();
  }
  cerrarEspecificaciones():void{this.activoEspecificaciones.set(null);this.ultimaObservacionEspecificaciones.set(null);}
  abrirAsignacion(activo:Activo):void{if(!this.puedeGestionar())return;this.activoParaAsignar.set(activo);this.dialogoAsignacion.set('asignar');}
  cerrarAsignacion():void{this.dialogoAsignacion.set(null);this.activoParaAsignar.set(null);}
  asignacionGuardada():void{this.cerrarAsignacion();this.reload.next();this.refrescarDashboard();}
  abrirAlta():void{this.editId.set(null);this.baselineEdicion=null;this.activoSeleccionado.set(null);this.classificationMode.set(false);this.form=this.nuevoForm();this.cancelarPanelPersonalizado();this.cancelarValidacionSerie();this.showForm.set(true);this.aviso.set('');}
  abrirEdicion(a:Activo):void{this.cancelarValidacionSerie();this.editId.set(a.idActivo);this.activoSeleccionado.set(a);this.classificationMode.set(false);this.form=this.desdeActivo(a);this.baselineEdicion=this.snapshotEdicion();this.cancelarPanelPersonalizado();this.showForm.set(true);this.aviso.set('');this.validarNumeroSerie();}
  abrirClasificacion(a:Activo):void{this.editId.set(a.idActivo);this.activoSeleccionado.set(a);this.classificationMode.set(true);this.form=this.desdeActivo(a);this.baselineEdicion=null;this.cancelarPanelPersonalizado();this.cancelarValidacionSerie();this.showForm.set(true);this.aviso.set('');}
  cerrar():void{if(!this.saving()){this.showForm.set(false);this.activoSeleccionado.set(null);this.baselineEdicion=null;}}
  abrirIngresoBodega(activo:Activo):void{if(!this.puedeGestionar())return;this.error.set('');this.activoParaIngresoBodega.set(activo);this.ubicacionesBodega.set([]);}
  cerrarIngresoBodega():void{this.activoParaIngresoBodega.set(null);this.ubicacionesBodega.set([]);}
  ingresoBodegaGuardado():void{this.cerrarIngresoBodega();this.reload.next();this.refrescarDashboard();}
  formularioEditado():boolean{return this.editId()!==null&&!this.classificationMode()&&this.baselineEdicion!==null&&this.snapshotEdicion()!==this.baselineEdicion;}
  private snapshotEdicion():string{const {comentarioModificacion:_comentario,...datos}=this.form;return JSON.stringify(datos);}
  agregarInterfaz():void{this.form.interfacesRed=[...this.form.interfacesRed,{tipoInterfaz:this.catalogos()?.estadosInterfaz[0]??'Ethernet',direccionMac:'',direccionIp:null}];}
  seleccionarTipoEquipo(value:number|null):void{
    this.form.idTipoEquipo=value;
    const tipo=this.catalogos()?.tiposEquipo.find(item=>item.id===value);
    this.form.categoriaEquipo=tipo?.categoriaPredeterminada??null;
    if(this.form.categoriaEquipo!=='Principal')this.form.interfacesRed=[];
    this.cancelarPanelPersonalizado();
  }
  cambiarCategoria(value:CategoriaEquipo):void{
    if(!this.form.idTipoEquipo)return;
    this.form.categoriaEquipo=value;
    if(value==='Accesorio')this.form.interfacesRed=[];
  }
  abrirPanelPersonalizado(campo:CampoPersonalizable):void{this.panelPersonalizado.set(campo);this.borradorOpcion.set('');this.errorPersonalizado.set('');if(campo==='tipo')this.categoriaNuevoTipo.set(null);if(campo==='procesador')this.procesadorDraft={marca:'',modeloFamilia:'',modeloEspecifico:''};}
  cancelarPanelPersonalizado():void{this.panelPersonalizado.set(null);this.borradorOpcion.set('');this.procesadorDraft={marca:'',modeloFamilia:'',modeloEspecifico:''};this.errorPersonalizado.set('');this.nombreNuevoTipo.set('');this.requiereDetalleNuevoTipo.set(false);this.categoriaNuevoTipo.set(null);}
  confirmarOpcion(campo:CampoCatalogo):void{
    const raw=this.borradorOpcion().trim();if(!raw){this.errorPersonalizado.set('Escribe un valor antes de agregar la opción.');return;}
    if(campo==='memoriaRamGb'||campo==='almacenamientoDisco'){
      const number=Number(raw);if(!Number.isInteger(number)||number<1){this.errorPersonalizado.set('Ingresa un número entero mayor que cero.');return;}
      const key=campo==='memoriaRamGb'?'memoriasRam':'almacenamientos';const options=this.catalogos()?.opciones[key]??[];const existing=options.find(v=>Number(v)===number);if(!existing)this.actualizarOpciones(key,[...options,String(number)]);
      if(campo==='memoriaRamGb')this.form.memoriaRamGb=number;else this.form.almacenamientoDisco=number;
    }else{
      const key=this.claveOpciones(campo);const options=this.catalogos()?.opciones[key]??[];const existing=options.find(v=>v.trim().toLocaleLowerCase()===raw.toLocaleLowerCase());const value=existing??raw;
      if(!existing)this.actualizarOpciones(key,[...options,value]);
      switch(campo){case'marca':this.form.marca=value;this.validarNumeroSerie();break;case'modelo':this.form.modelo=value;break;case'sistemaOperativo':this.form.sistemaOperativo=value;break;case'versionSo':this.form.versionSo=value;break;case'antivirus':this.form.antivirus=value;break;}
    }
    this.panelPersonalizado.set(null);this.borradorOpcion.set('');this.errorPersonalizado.set('');
  }
  private claveOpciones(campo:CampoCatalogo):'marcas'|'modelos'|'memoriasRam'|'almacenamientos'|'sistemasOperativos'|'versionesSo'|'antivirus'{switch(campo){case'marca':return'marcas';case'modelo':return'modelos';case'memoriaRamGb':return'memoriasRam';case'almacenamientoDisco':return'almacenamientos';case'sistemaOperativo':return'sistemasOperativos';case'versionSo':return'versionesSo';case'antivirus':return'antivirus';}}
  private actualizarOpciones(key:'marcas'|'modelos'|'memoriasRam'|'almacenamientos'|'sistemasOperativos'|'versionesSo'|'antivirus',values:string[]):void{const current=this.catalogos();if(current)this.catalogos.set({...current,opciones:{...current.opciones,[key]:values.sort((a,b)=>a.localeCompare(b,'es'))}});}
  numeroOpcion(value:string|number):number|null{return value===''?null:Number(value);}
  opcionesCampo(campo:CampoCatalogo):(string|number)[]{
    const opciones=this.catalogos()?.opciones?.[this.claveOpciones(campo)]??[];
    const actual=(this.form as any)[campo] as string|number|null|undefined;
    if(actual===null||actual===undefined||actual==='')return opciones;
    const actualTexto=String(actual);const indice=opciones.findIndex(v=>v.trim().toLocaleLowerCase()===actualTexto.trim().toLocaleLowerCase());
    if(indice<0)return [...opciones,actual];
    return opciones.map((v,i)=>i===indice?actual:v);
  }
  puedeAgregarOpciones():boolean{return this.editId()===null||this.activoSeleccionado()?.estadoOperativo!=='Dado de Baja';}
  puedeAgregarTipo():boolean{return this.puedeAgregarOpciones()&&(this.editId()===null||this.classificationMode()||this.activoSeleccionado()?.estadoOperativo!=='Asignado');}
  validarNumeroSerie():void{
    const marca=this.form.marca.trim(),numeroSerie=this.form.numeroSerie.trim();
    this.serieDuplicada.set(false);this.errorValidacionSerie.set('');
    if(!marca||!numeroSerie||this.classificationMode()){
      this.serieComprobando.set(false);this.consultasSerie.next(null);return;
    }
    const consulta:ConsultaSerie={marca,numeroSerie,excluirActivoId:this.editId(),llave:JSON.stringify([marca,numeroSerie,this.editId()])};
    this.serieComprobando.set(true);this.consultasSerie.next(consulta);
  }
  private cancelarValidacionSerie():void{this.serieComprobando.set(false);this.serieDuplicada.set(false);this.errorValidacionSerie.set('');this.consultasSerie.next(null);}
  private llaveSerieActual():string{return JSON.stringify([this.form.marca.trim(),this.form.numeroSerie.trim(),this.editId()]);}
  crearTipoPersonalizado():void{
    const nombre=this.nombreNuevoTipo().trim();if(!nombre){this.errorPersonalizado.set('Escribe el nombre del nuevo tipo de equipo.');return;}
    const categoria=this.categoriaNuevoTipo();if(!categoria){this.errorPersonalizado.set('Selecciona Principal o Accesorio para el nuevo tipo.');return;}
    const existente=this.catalogos()?.tiposEquipo.find(t=>t.nombre.trim().toLocaleLowerCase()===nombre.toLocaleLowerCase());if(existente){this.seleccionarTipoEquipo(existente.id);return;}
    this.creandoTipo.set(true);this.api.crearTipo(nombre,this.requiereDetalleNuevoTipo(),categoria).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next:tipo=>{const actual=this.catalogos();if(actual)this.catalogos.set({...actual,tiposEquipo:[...actual.tiposEquipo,tipo].sort((a,b)=>a.nombre.localeCompare(b.nombre,'es'))});this.creandoTipo.set(false);this.seleccionarTipoEquipo(tipo.id);},
      error:e=>{this.creandoTipo.set(false);this.errorPersonalizado.set(this.errorHttp(e,'No se pudo agregar el tipo de equipo.'));}
    });
  }
  crearProcesadorPersonalizado():void{
    const draft=this.procesadorDraft;const marca=draft.marca.trim(),modeloFamilia=draft.modeloFamilia.trim(),modeloEspecifico=draft.modeloEspecifico.trim();
    if(!marca||!modeloFamilia){this.errorPersonalizado.set('Completa la marca y la familia/modelo del procesador.');return;}
    const existente=this.catalogos()?.procesadores.find(p=>p.modeloFamilia.trim().toLocaleLowerCase()===modeloFamilia.toLocaleLowerCase());if(existente){this.form.idProcesador=existente.id;this.cancelarPanelPersonalizado();return;}
    this.creandoProcesador.set(true);this.api.crearProcesador({marca,modeloFamilia,modeloEspecifico:modeloEspecifico||null}).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:procesador=>{const actual=this.catalogos();if(actual)this.catalogos.set({...actual,procesadores:[...actual.procesadores,procesador].sort((a,b)=>a.marca.localeCompare(b.marca,'es')||a.modeloFamilia.localeCompare(b.modeloFamilia,'es'))});this.form.idProcesador=procesador.id;this.creandoProcesador.set(false);this.cancelarPanelPersonalizado();},error:e=>{this.creandoProcesador.set(false);this.errorPersonalizado.set(this.errorHttp(e,'No se pudo agregar el procesador.'));}});
  }
  quitarInterfaz(index:number):void{this.form.interfacesRed=this.form.interfacesRed.filter((_,i)=>i!==index);}
  targetRequiereDetalle():boolean{return !!this.catalogos()?.tiposEquipo.find(t=>t.id===this.form.idTipoEquipo)?.requiereDetallePc;}
  guardar():void{
    if(this.editId()!==null&&!this.classificationMode()&&!this.formularioEditado())return;
    if(this.panelPersonalizado()){this.errorPersonalizado.set('Confirma o cancela la opción nueva antes de guardar el activo.');return;}
    if(this.serieComprobando()||this.serieDuplicada()||this.errorValidacionSerie())return;
    if(!this.validar())return;this.saving.set(true);this.aviso.set('');
    const payload=this.payload();const id=this.editId();
    const request=this.classificationMode()&&id!==null
      ?this.api.corregirClasificacion(id,{idTipoEquipo:payload.idTipoEquipo,categoriaEquipo:payload.categoriaEquipo,comentario:payload.comentarioModificacion??'',conservarDetalleComputador:payload.conservarDetalleComputador??null,detalleComputador:payload.detalleComputador})
      :id===null?this.api.crear(payload):this.api.editar(id,payload);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:()=>{this.saving.set(false);this.showForm.set(false);this.aviso.set(id===null?'Activo registrado correctamente.':this.classificationMode()?'Clasificación corregida; la asignación se conservó.':'Cambios guardados correctamente.');this.reload.next();this.refrescarDashboard();this.refrescarCatalogos();},error:e=>{this.saving.set(false);this.error.set(this.errorHttp(e,'No se pudo guardar el activo.'));}});
  }
  private validar():boolean{
    if(!this.form.idTipoEquipo||!this.form.marca.trim()||!this.form.modelo.trim()||!this.form.fechaIngreso||!this.form.categoriaEquipo){this.error.set('Completa tipo, categoría, marca, modelo y fecha de ingreso.');return false;}
    if(this.form.categoriaEquipo==='Principal'&&!this.form.numeroSerie.trim()){this.error.set('El número de serie es obligatorio para los equipos Principales.');return false;}
    if(this.targetRequiereDetalle()&&(!this.form.idProcesador||!this.form.memoriaRamGb||!this.form.almacenamientoDisco)){this.error.set('Completa procesador, memoria RAM y almacenamiento para este tipo de equipo.');return false;}
    if(this.form.interfacesRed.some(i=>!i.tipoInterfaz)){this.error.set('Selecciona el tipo para cada interfaz de red.');return false;}
    if(this.classificationMode()&&!this.form.comentarioModificacion.trim()){this.error.set('El comentario es obligatorio para corregir la clasificación asignada.');return false;}
    if(this.activoSeleccionado()?.detalleComputador&&!this.targetRequiereDetalle()&&this.form.conservarDetalleComputador===''){this.error.set('Indica si deseas conservar o eliminar las especificaciones de computador antes de cambiar/guardar el tipo.');return false;}
    this.error.set('');return true;
  }
  private payload():ActivoRequest{
    const esAlta=this.editId()===null;
    let detalle:DetalleComputador|null=this.form.idProcesador&&this.form.memoriaRamGb&&this.form.almacenamientoDisco?{
      idProcesador:this.form.idProcesador,memoriaRamGb:this.form.memoriaRamGb,almacenamientoDisco:this.form.almacenamientoDisco,
      sistemaOperativo:this.form.sistemaOperativo||null,versionSo:this.form.versionSo||null,antivirus:this.form.antivirus||null}:null;
    if(this.activoSeleccionado()?.detalleComputador&&!this.targetRequiereDetalle()&&this.form.conservarDetalleComputador==='false')detalle=null;
    const p:ActivoRequest={idTipoEquipo:this.form.idTipoEquipo!,categoriaEquipo:this.form.categoriaEquipo!,marca:esAlta?this.valorCanonicoRequired('marcas',this.form.marca):this.form.marca.trim(),modelo:esAlta?this.valorCanonicoRequired('modelos',this.form.modelo):this.form.modelo.trim(),numeroSerie:this.form.numeroSerie.trim()||null,identificadorVisual:this.form.identificadorVisual.trim()||null,fechaIngreso:this.form.fechaIngreso,detalleComputador:detalle?{...detalle,sistemaOperativo:esAlta?this.valorCanonico('sistemasOperativos',detalle.sistemaOperativo):detalle.sistemaOperativo,versionSo:esAlta?this.valorCanonico('versionesSo',detalle.versionSo):detalle.versionSo,antivirus:esAlta?this.valorCanonico('antivirus',detalle.antivirus):detalle.antivirus}:null,interfacesRed:this.form.categoriaEquipo==='Accesorio'?[]:this.form.interfacesRed.map(x=>({...x,direccionMac:x.direccionMac.trim(),direccionIp:x.direccionIp?.trim()||null})),comentarioModificacion:this.form.comentarioModificacion.trim()||null};
    const current=this.activoSeleccionado();if(current?.detalleComputador&&!this.targetRequiereDetalle()&&!detalle)p.conservarDetalleComputador=this.form.conservarDetalleComputador===''?null:this.form.conservarDetalleComputador==='true';
    return p;
  }
  private desdeActivo(a:Activo):FormActivo{return {idTipoEquipo:a.idTipoEquipo,categoriaEquipo:a.categoriaEquipo==='Principal'||a.categoriaEquipo==='Accesorio'?a.categoriaEquipo:null,marca:a.marca,modelo:a.modelo,numeroSerie:a.numeroSerie??'',identificadorVisual:a.identificadorVisual??'',fechaIngreso:a.fechaIngreso,idProcesador:a.detalleComputador?.idProcesador??null,memoriaRamGb:a.detalleComputador?.memoriaRamGb??null,almacenamientoDisco:a.detalleComputador?.almacenamientoDisco??null,sistemaOperativo:a.detalleComputador?.sistemaOperativo??'',versionSo:a.detalleComputador?.versionSo??'',antivirus:a.detalleComputador?.antivirus??'',interfacesRed:a.interfacesRed.map(i=>({...i})),comentarioModificacion:'',conservarDetalleComputador:''};}
  private nuevoForm():FormActivo{return {idTipoEquipo:null,categoriaEquipo:null,marca:'',modelo:'',numeroSerie:'',identificadorVisual:'',fechaIngreso:this.fechaActualLocal(),idProcesador:null,memoriaRamGb:null,almacenamientoDisco:null,sistemaOperativo:'',versionSo:'',antivirus:'',interfacesRed:[],comentarioModificacion:'',conservarDetalleComputador:''};}
  private fechaActualLocal():string{const now=new Date();now.setMinutes(now.getMinutes()-now.getTimezoneOffset());return now.toISOString().slice(0,10);}
  private valorCanonico(campo:'marcas'|'modelos'|'sistemasOperativos'|'versionesSo'|'antivirus',value:string|null):string|null{if(!value?.trim())return null;const opciones=this.catalogos()?.opciones?.[campo]??[];return opciones.find(v=>v.trim().toLocaleLowerCase()===value.trim().toLocaleLowerCase())??value.trim();}
  private valorCanonicoRequired(campo:'marcas'|'modelos',value:string):string{return this.valorCanonico(campo,value)??value.trim();}
  private refrescarDashboard():void{this.api.dashboard().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:d=>this.dashboard.set(d),error:e=>this.error.set(this.errorHttp(e,'No se pudo actualizar el dashboard.'))});}
  private refrescarCatalogos():void{this.api.catalogos().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:v=>this.catalogos.set(v),error:e=>this.error.set(this.errorHttp(e,'No se pudieron actualizar los catálogos.'))});}
  private errorHttp(e:unknown,fallback:string):string{if(e instanceof HttpErrorResponse){const detail=e.error?.detail??e.error?.message;if(e.status===403)return 'Tu usuario no tiene permiso para administrar activos.';if(e.status===409||e.status===400)return detail||'La operación fue rechazada por una validación de integridad.';return detail||fallback;}return fallback;}
  porcentaje(value:number):number{const max=Math.max(1,...(this.dashboard()?.porTipo??[]).map(x=>x.cantidad));return Math.max(2,Math.round(value/max*100));}
  puedeGestionar():boolean{return this.auth.usuario()?.rol==='PersonalDTI'||this.auth.usuario()?.rol==='JefeDTI';}
}
