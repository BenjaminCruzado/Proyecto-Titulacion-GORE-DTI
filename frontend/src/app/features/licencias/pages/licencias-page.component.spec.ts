import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { Licencia, Proveedor } from '../models/licencia.model';
import { LicenciaApiService } from '../services/licencia-api.service';
import { LicenciasPageComponent } from './licencias-page.component';

describe('LicenciasPageComponent',()=>{
  const emptyPage={contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0};
  const provider:Proveedor={idProveedor:7,rut:'11.111.111-1',razonSocial:'Proveedor Uno',correoContacto:null};
  let api:Record<string,ReturnType<typeof vi.fn>>;let currentUser:any;
  beforeEach(()=>{
    api={listar:vi.fn().mockReturnValue(of(emptyPage)),inactivas:vi.fn().mockReturnValue(of(emptyPage)),alertas:vi.fn().mockReturnValue(of(emptyPage)),inactivar:vi.fn(),reactivar:vi.fn(),obtener:vi.fn(),historial:vi.fn().mockReturnValue(of(emptyPage)),proveedores:vi.fn().mockReturnValue(of([])),crear:vi.fn(),editar:vi.fn(),renovar:vi.fn(),cambiarDiasMasivo:vi.fn()};
    currentUser=signal({idFuncionario:1,rol:'PersonalDTI',nombre:'DTI'});
    TestBed.configureTestingModule({imports:[LicenciasPageComponent],providers:[provideRouter([]),{provide:ActivatedRoute,useValue:{paramMap:of(convertToParamMap({}))}},{provide:AuthService,useValue:{usuario:currentUser}},{provide:LicenciaApiService,useValue:api}]});
  });
  it('muestra listado vacío y permite gestionar con PersonalDTI',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();
    expect(fixture.componentInstance.puedeGestionar()).toBe(true);expect(api['listar']).toHaveBeenCalled();
    fixture.componentInstance.abrirCrear();expect(fixture.componentInstance.formularioAbierto()).toBe(true);expect(fixture.componentInstance.form.diasAlertaPrevia).toBe(30);fixture.destroy();
  });
  it('aplica búsqueda, proveedor y estado en las vistas activas e inactivas',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.q.set('Autodesk');page.proveedorId.set(7);page.estado.set('Vigente');page.aplicarFiltros();
    expect(api['listar']).toHaveBeenLastCalledWith({q:'Autodesk',estado:'Vigente',proveedorId:7,page:0,size:20});
    page.cambiarVista('inactivas');
    expect(api['inactivas']).toHaveBeenLastCalledWith({q:'Autodesk',estado:'Vigente',proveedorId:7,page:0,size:20});fixture.destroy();
  });
  it('clasifica los días restantes con el umbral configurado y los estados prioritarios',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    const license:Licencia={idLicencia:1,nombreSoftware:'Suite',tipoLicencia:'Suscripción',cantidadTotal:1,fechaInicio:'2026-01-01',fechaVencimiento:'2026-02-01',diasAlertaPrevia:30,diasRestantes:20,estadoVigencia:'Por Vencer',activa:true,proveedor:provider};
    expect(page.etiquetaEstado({...license,diasRestantes:20})).toBe('Por vencer');
    expect(page.etiquetaEstado({...license,diasRestantes:31})).toBe('Vigente');
    expect(page.etiquetaEstado({...license,diasRestantes:13})).toBe('Alerta <14');
    expect(page.etiquetaEstado({...license,diasRestantes:-1})).toBe('Vencida');
    expect(page.etiquetaEstado({...license,activa:false})).toBe('Inactiva');fixture.destroy();
  });
  it('muestra en el historial el evento de entrada al rango de alerta',()=>{
    const event={idHistorialLicencia:3,fechaEvento:'2026-12-18T08:00:00Z',tipoEvento:'Alerta_Generada',
      detalleObservacion:'La licencia ingresó al rango de alerta.',idFuncionario:null,funcionario:null};
    api['historial'].mockReturnValue(of({contenido:[event],pagina:0,tamano:10,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();
    const license:Licencia={idLicencia:9,nombreSoftware:'Suite de prueba',tipoLicencia:'Suscripción',cantidadTotal:4,
      fechaInicio:'2026-01-01',fechaVencimiento:'2027-01-01',diasAlertaPrevia:30,diasRestantes:43,
      estadoVigencia:'Vigente',activa:true,proveedor:provider};
    fixture.componentInstance.abrirFicha(license);fixture.detectChanges();
    expect(api['historial']).toHaveBeenLastCalledWith(9,0,10);
    expect(fixture.nativeElement.textContent).toContain('Alerta Generada');
    expect(fixture.nativeElement.textContent).toContain('La licencia ingresó al rango de alerta.');fixture.destroy();
  });
  it('mantiene a Practicante en modo de consulta y no abre formularios de escritura',()=>{
    currentUser.set({idFuncionario:2,rol:'Practicante',nombre:'Practicante'});
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();fixture.componentInstance.abrirCrear();
    expect(fixture.componentInstance.puedeGestionar()).toBe(false);expect(fixture.componentInstance.formularioAbierto()).toBe(false);fixture.destroy();
  });
  it('exige confirmación del cambio masivo y valida entero no negativo',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCambioMasivo();page.diasMasivos=-1;page.prepararCambioMasivo();expect(page.confirmarMasivo()).toBe(false);
    page.diasMasivos=0;page.prepararCambioMasivo();expect(page.confirmarMasivo()).toBe(true);expect(api['cambiarDiasMasivo']).not.toHaveBeenCalled();fixture.destroy();
  });
  it('usa un único campo de búsqueda integrado y muestra la selección en el mismo control',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCrear();fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('input[name="qProveedor"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('select[name="proveedor"]')).toBeNull();
    page.proveedores.set([provider]);page.abrirSelectorProveedor();page.seleccionarProveedor(provider);
    fixture.detectChanges();expect(page.form.idProveedor).toBe(provider.idProveedor);expect(fixture.nativeElement.querySelector('input[name="qProveedor"]').value).toBe(`${provider.razonSocial} · ${provider.rut}`);
    expect(fixture.nativeElement.querySelector('.selected-provider')).toBeNull();
    page.abrirSelectorProveedor();page.seleccionarProveedor({...provider,idProveedor:8,razonSocial:'Proveedor Dos'});
    expect(page.form.idProveedor).toBe(8);expect(page.proveedorSeleccionado()).toBe('Proveedor Dos');fixture.destroy();
  });
  it('abre con proveedores existentes, acota la altura con scroll y cierra fuera o con Escape',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCrear();const providers=Array.from({length:8},(_,index)=>({...provider,idProveedor:index+1,razonSocial:`Proveedor ${index+1}`}));
    page.proveedoresIniciales.set(providers);page.proveedores.set(providers);fixture.detectChanges();
    const input=fixture.nativeElement.querySelector('input[name="qProveedor"]') as HTMLInputElement;input.dispatchEvent(new FocusEvent('focus',{bubbles:true}));fixture.detectChanges();
    let menu=fixture.nativeElement.querySelector('.supplier-options') as HTMLElement;
    expect(menu.querySelectorAll('.supplier-option').length).toBe(8);expect(menu.textContent).not.toContain('Buscando proveedores');
    expect(getComputedStyle(menu).overflowY).toBe('auto');expect(Number.parseFloat(getComputedStyle(menu).maxHeight)).toBe(224);
    expect(getComputedStyle(menu).position).toBe('absolute');expect(getComputedStyle(menu).zIndex).toBe('3');
    menu.dispatchEvent(new MouseEvent('click',{bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).not.toBeNull();
    input.dispatchEvent(new MouseEvent('click',{bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).not.toBeNull();
    input.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).toBeNull();
    page.abrirSelectorProveedor();fixture.detectChanges();fixture.nativeElement.querySelector('form').dispatchEvent(new MouseEvent('click',{bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).toBeNull();
    page.abrirSelectorProveedor();fixture.detectChanges();fixture.nativeElement.querySelector('.dialog header').dispatchEvent(new MouseEvent('click',{bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).toBeNull();
    page.abrirSelectorProveedor();fixture.detectChanges();document.body.dispatchEvent(new MouseEvent('click',{bubbles:true}));fixture.detectChanges();expect(fixture.nativeElement.querySelector('.supplier-options')).toBeNull();fixture.destroy();
  });
  it('mantiene la opción de alta debajo del selector y fuera de la lista',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCrear();page.abrirSelectorProveedor();fixture.detectChanges();
    const section=fixture.nativeElement.querySelector('.supplier-section');const combo=fixture.nativeElement.querySelector('.supplier-combobox');const addLink=section.querySelector('.field-help');const quantity=fixture.nativeElement.querySelector('input[name="cantidad"]');
    expect(getComputedStyle(section).display).toBe('grid');expect(addLink?.textContent).toContain('Registrar proveedor nuevo');expect(getComputedStyle(addLink).justifySelf).toBe('start');
    expect(combo.contains(addLink)).toBe(false);expect(addLink.compareDocumentPosition(quantity)&Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();expect(fixture.nativeElement.querySelector('.supplier-options .supplier-add-option')).toBeNull();fixture.destroy();
  });
  it('consulta proveedores al filtrar mientras se escribe, con espera breve para agrupar entradas',()=>{
    vi.useFakeTimers();
    try{
      api['proveedores'].mockReturnValue(of([provider]));
      const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
      page.abrirCrear();api['proveedores'].mockClear();page.buscarProveedores('Proveedor');page.buscarProveedores('Proveedor Uno');vi.advanceTimersByTime(250);
      expect(api['proveedores']).toHaveBeenCalledTimes(1);expect(api['proveedores']).toHaveBeenCalledWith('Proveedor Uno');expect(page.proveedores()).toEqual([provider]);fixture.destroy();
    }finally{vi.useRealTimers();}
  });
  it('muestra un mensaje cuando la búsqueda no tiene coincidencias',()=>{
    vi.useFakeTimers();
    try{
      const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
      page.abrirCrear();page.abrirSelectorProveedor();api['proveedores'].mockClear().mockReturnValue(of([]));page.buscarProveedores('sin coincidencias');vi.advanceTimersByTime(250);fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('.supplier-option-message')?.textContent).toContain('No se encontraron proveedores');fixture.destroy();
    }finally{vi.useRealTimers();}
  });
  it('cancelar el alta del proveedor conserva proveedor seleccionado y los datos de licencia',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCrear();page.proveedores.set([provider]);page.seleccionarProveedor(provider);
    page.form.nombreSoftware='Suite de prueba';page.form.cantidadTotal=12;page.form.fechaInicio='2026-01-01';
    page.abrirAltaProveedor();page.form.rutProveedor='22.222.222-2';page.form.razonSocial='Temporal';
    page.cancelarAltaProveedor();
    expect(page.form.idProveedor).toBe(provider.idProveedor);expect(page.form.crearProveedor).toBe(false);
    expect(page.form.rutProveedor).toBe('');expect(page.form.nombreSoftware).toBe('Suite de prueba');expect(page.form.cantidadTotal).toBe(12);expect(page.form.fechaInicio).toBe('2026-01-01');
    expect(page.panelProveedorNuevo()).toBe(false);expect(api['crear']).not.toHaveBeenCalled();fixture.destroy();
  });
  it('confirma un proveedor nuevo y lo envía asociado al registrar la licencia',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    const saved:Licencia={idLicencia:9,nombreSoftware:'Suite de prueba',tipoLicencia:'Suscripción',cantidadTotal:4,fechaInicio:'2026-01-01',fechaVencimiento:'2027-01-01',diasAlertaPrevia:30,diasRestantes:43,estadoVigencia:'Vigente',activa:true,proveedor:{...provider,idProveedor:10,rut:'22.222.222-2',razonSocial:'Proveedor Nuevo'}};
    api['crear'].mockReturnValue(of(saved));page.abrirCrear();page.form.nombreSoftware='Suite de prueba';page.form.tipoLicencia='Suscripción';page.form.cantidadTotal=4;page.form.fechaInicio='2026-01-01';page.form.fechaVencimiento='2027-01-01';page.form.diasAlertaPrevia=30;
    page.abrirAltaProveedor();page.form.rutProveedor=' 22.222.222-2 ';page.form.razonSocial=' Proveedor Nuevo ';page.form.correoContacto=' contacto@example.cl ';
    page.confirmarAltaProveedor();expect(page.form.crearProveedor).toBe(true);expect(page.proveedorSeleccionado()).toContain('Proveedor Nuevo');
    expect(page.formValido()).toBe(true);page.enviarFormulario();
    expect(api['crear']).toHaveBeenCalledWith(expect.objectContaining({proveedorNuevo:{rut:'22222222-2',razonSocial:'Proveedor Nuevo',correoContacto:'contacto@example.cl'},nombreSoftware:'Suite de prueba'}));
    expect(page.formularioAbierto()).toBe(false);fixture.destroy();
  });
  it('no confirma proveedor nuevo si faltan RUT o razón social',()=>{
    const fixture=TestBed.createComponent(LicenciasPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.abrirCrear();page.abrirAltaProveedor();page.form.rutProveedor='123';page.confirmarAltaProveedor();
    expect(page.panelProveedorNuevo()).toBe(true);expect(page.form.crearProveedor).toBe(false);expect(page.errorProveedor()).toContain('Ingresa un RUT válido');fixture.destroy();
  });
});
