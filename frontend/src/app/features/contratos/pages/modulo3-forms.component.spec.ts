import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Modulo3ApiService } from '../services/modulo3-api.service';
import { ContratosPageComponent } from './contratos-page.component';
import { LicitacionesPageComponent } from './licitaciones-page.component';

const page={contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0};

describe('Formularios de licitaciones y contratos',()=>{
  let api:Record<string,ReturnType<typeof vi.fn>>;
  beforeEach(()=>{
    api={
      catalogos:vi.fn().mockReturnValue(of({estadosLicitacion:[{id:1,nombre:'Publicada',orden:1},{id:2,nombre:'Recepción de ofertas',orden:2},{id:3,nombre:'En evaluación',orden:3},{id:4,nombre:'Adjudicada',orden:4},{id:5,nombre:'Desierta',orden:5},{id:6,nombre:'Revocada',orden:6}],tiposContrato:[{id:2,nombre:'Servicios',descripcion:null,activo:true}],estadosContrato:['En Ejecucion'],tiposGarantia:[],estadosGarantia:[]})),
      licitaciones:vi.fn().mockReturnValue(of(page)),licitacion:vi.fn().mockReturnValue(of({id:10})),crearLicitacion:vi.fn().mockReturnValue(of({id:10})),editarLicitacion:vi.fn().mockReturnValue(of({id:10})),
      contratos:vi.fn().mockReturnValue(of(page)),contrato:vi.fn().mockReturnValue(of({id:20})),proveedores:vi.fn().mockReturnValue(of([{idProveedor:3,rut:'1-9',razonSocial:'Proveedor',correoContacto:null}])),crearContrato:vi.fn().mockReturnValue(of({id:20})),editarContrato:vi.fn().mockReturnValue(of({id:20})),
      garantias:vi.fn().mockReturnValue(of([])),crearGarantia:vi.fn().mockReturnValue(of({id:30})),editarGarantia:vi.fn().mockReturnValue(of({id:30})),
    };
    TestBed.configureTestingModule({imports:[LicitacionesPageComponent,ContratosPageComponent],providers:[provideRouter([]),{provide:Modulo3ApiService,useValue:api},{provide:ActivatedRoute,useValue:{snapshot:{data:{manualOnly:false}},paramMap:of(convertToParamMap({}))}}]});
  });

  it('no envía una licitación incompleta y muestra sus errores después de interactuar',()=>{
    const fixture=TestBed.createComponent(LicitacionesPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();fixture.detectChanges();
    const form=fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement;
    form.dispatchEvent(new FocusEvent('focusout',{bubbles:true}));fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement).disabled).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('No se puede guardar. Revisa los campos indicados');
    expect(fixture.nativeElement.textContent).toContain('Ingresa el ID Mercado Público.');
    expect(api['crearLicitacion']).not.toHaveBeenCalled();fixture.destroy();
  });

  it('el submit activado por el botón envía una licitación válida y recarga la lista',()=>{
    const fixture=TestBed.createComponent(LicitacionesPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    Object.assign(fixture.componentInstance.form,{numeroLicitacionId:'ID-2026-1',nombreLicitacion:'Servicio de prueba',idEstadoLicitacion:1,fechaCierre:'2026-12-31'});fixture.detectChanges();
    const form=fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement;const submit=fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement;expect(submit.type).toBe('button');expect(submit.form).toBe(form);expect(submit.disabled).toBe(false);
    const enviar=vi.spyOn(fixture.componentInstance,'enviar');submit.click();fixture.detectChanges();
    expect(enviar).toHaveBeenCalledOnce();
    expect(api['crearLicitacion']).toHaveBeenCalledWith(expect.objectContaining({numeroLicitacionId:'ID-2026-1',idEstadoLicitacion:1,urlExpedienteDigital:null}));
    expect(api['licitaciones']).toHaveBeenCalledTimes(2);expect(fixture.nativeElement.textContent).toContain('Licitación registrada.');fixture.destroy();
  });

  it('detecta URL inválida y fechas incompatibles sin enviar la licitación',()=>{
    const fixture=TestBed.createComponent(LicitacionesPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    Object.assign(fixture.componentInstance.form,{numeroLicitacionId:'ID-1',nombreLicitacion:'Licitación',idEstadoLicitacion:1,urlExpedienteDigital:'www.mercadopublico.cl',fechaPublicacion:'2026-04-10',fechaCierre:'2026-04-09'});fixture.componentInstance.activarValidaciones();fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement).disabled).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Ingresa una URL completa que comience con http:// o https://');
    expect(fixture.nativeElement.textContent).toContain('La fecha de cierre no puede ser anterior a la publicación.');
    expect(api['crearLicitacion']).not.toHaveBeenCalled();fixture.destroy();
  });

  it('conserva los datos y muestra el error devuelto por el backend al guardar la licitación',()=>{
    api['crearLicitacion'].mockReturnValue(throwError(()=>({error:{detail:'El ID Mercado Público ya existe.'}})));
    const fixture=TestBed.createComponent(LicitacionesPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();Object.assign(fixture.componentInstance.form,{numeroLicitacionId:'ID-1',nombreLicitacion:'Licitación',idEstadoLicitacion:1,fechaCierre:'2026-12-31'});fixture.detectChanges();
    (fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement).requestSubmit();fixture.detectChanges();
    expect(fixture.componentInstance.formOpen()).toBe(true);expect(fixture.componentInstance.form.numeroLicitacionId).toBe('ID-1');expect(fixture.nativeElement.querySelector('.dialog form [role="alert"]')?.textContent).toContain('El ID Mercado Público ya existe.');fixture.destroy();
  });

  it('muestra antecedentes de adjudicación solo cuando el estado es Adjudicada',async()=>{
    const render=async(id:number)=>{const f=TestBed.createComponent(LicitacionesPageComponent);f.detectChanges();f.componentInstance.abrirCrear();f.componentInstance.form.idEstadoLicitacion=id;f.detectChanges();await f.whenStable();f.detectChanges();return f;};
    const recepcion=await render(2);expect(recepcion.nativeElement.textContent).toContain('Los antecedentes de adjudicación estarán disponibles cuando el estado sea Adjudicada.');expect(recepcion.nativeElement.textContent).not.toContain('Fecha de adjudicación');recepcion.destroy();
    const adjudicada=await render(4);expect(adjudicada.componentInstance.estadoSeleccionado()).toBe('adjudicada');expect(adjudicada.componentInstance.mostrarDatosAdjudicacion()).toBe(true);expect(adjudicada.nativeElement.textContent).toContain('Antecedentes de adjudicación');expect(adjudicada.nativeElement.textContent).toContain('Fecha de adjudicación');expect(adjudicada.nativeElement.textContent).toContain('Número de resolución de adjudicación');adjudicada.destroy();
    const desierta=await render(5);expect(desierta.nativeElement.textContent).toContain('El proceso se registra como desierto.');expect(desierta.nativeElement.textContent).not.toContain('Fecha de adjudicación');desierta.destroy();
    const revocada=await render(6);expect(revocada.nativeElement.textContent).toContain('El proceso se registra como revocado.');expect(revocada.nativeElement.textContent).not.toContain('Fecha de adjudicación');revocada.destroy();
  });

  it('omite los datos de adjudicación al guardar un proceso que no está adjudicado',()=>{
    const fixture=TestBed.createComponent(LicitacionesPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    Object.assign(fixture.componentInstance.form,{numeroLicitacionId:'ID-2026-2',nombreLicitacion:'Servicio de prueba',idEstadoLicitacion:2,fechaPublicacion:'2026-06-01',fechaCierre:'2026-07-01',fechaAdjudicacion:'2026-05-01',fechaResolucionAdjudicacion:'2026-04-01',numeroResolucionAdjudicacion:'RES-1',montoAdjudicado:-1000});
    fixture.detectChanges();(fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement).requestSubmit();fixture.detectChanges();
    expect(api['crearLicitacion']).toHaveBeenCalledWith(expect.objectContaining({idEstadoLicitacion:2,fechaAdjudicacion:null,fechaResolucionAdjudicacion:null,numeroResolucionAdjudicacion:null,montoAdjudicado:null}));
    fixture.destroy();
  });

  it('no envía un contrato incompleto y señala los campos requeridos',()=>{
    const fixture=TestBed.createComponent(ContratosPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();fixture.detectChanges();fixture.componentInstance.activarValidaciones();fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement).disabled).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Ingresa el número de contrato.');expect(fixture.nativeElement.textContent).toContain('Selecciona un proveedor.');
    expect(api['crearContrato']).not.toHaveBeenCalled();fixture.destroy();
  });

  it('el submit activado por el botón envía un contrato válido y recarga la lista',()=>{
    const fixture=TestBed.createComponent(ContratosPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    Object.assign(fixture.componentInstance.form,{numeroContrato:'CT-2026-1',nombreContrato:'Contrato de prueba',idTipoContrato:2,idProveedor:3,fechaInicio:'2026-01-01',fechaTermino:'2026-12-31',estadoContrato:'En Ejecucion',diasAlertaContrato:60});fixture.detectChanges();
    const form=fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement;const submit=fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement;expect(submit.type).toBe('button');expect(submit.form).toBe(form);expect(submit.disabled).toBe(false);
    const enviar=vi.spyOn(fixture.componentInstance,'enviar');submit.click();fixture.detectChanges();
    expect(enviar).toHaveBeenCalledOnce();expect(api['crearContrato']).toHaveBeenCalledWith(expect.objectContaining({numeroContrato:'CT-2026-1',idTipoContrato:2,idProveedor:3}));expect(api['contratos']).toHaveBeenCalledWith(expect.objectContaining({page:0,size:20}));expect(fixture.nativeElement.textContent).toContain('Contrato registrado.');fixture.destroy();
  });

  it('valida montos y fechas del contrato, y conserva datos ante error del backend',()=>{
    api['crearContrato'].mockReturnValue(throwError(()=>({error:{message:'El número de contrato ya existe.'}})));
    const fixture=TestBed.createComponent(ContratosPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    Object.assign(fixture.componentInstance.form,{numeroContrato:'CT-1',nombreContrato:'Contrato',idTipoContrato:2,idProveedor:3,fechaInicio:'2026-12-01',fechaTermino:'2026-11-30',estadoContrato:'En Ejecucion',diasAlertaContrato:60,montoTotal:-1});fixture.componentInstance.activarValidaciones();fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement).disabled).toBe(true);expect(api['crearContrato']).not.toHaveBeenCalled();
    fixture.componentInstance.form.fechaInicio='2026-01-01';fixture.componentInstance.form.fechaTermino='2026-12-31';fixture.componentInstance.form.montoTotal=100;fixture.detectChanges();
    (fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement).requestSubmit();fixture.detectChanges();
    expect(api['crearContrato']).toHaveBeenCalled();expect(fixture.componentInstance.formOpen()).toBe(true);expect(fixture.componentInstance.form.numeroContrato).toBe('CT-1');expect(fixture.nativeElement.textContent).toContain('El número de contrato ya existe.');fixture.destroy();
  });
});
