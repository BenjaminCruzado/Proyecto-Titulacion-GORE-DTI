import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { ActivoApiService } from '../services/activo-api.service';
import { AsignacionApiService } from '../services/asignacion-api.service';
import { ActivosPageComponent } from './activos-page.component';

describe('ActivosPageComponent formulario RF-ACT-02', () => {
  const api = { catalogos: vi.fn(), dashboard: vi.fn(), stock: vi.fn(), crearTipo: vi.fn(), crearProcesador: vi.fn(), crear: vi.fn(), editar: vi.fn(), validarSerie: vi.fn() };
  const asignacionesApi = { listarVigentes: vi.fn(), asignables: vi.fn(), asignar: vi.fn(), devolver: vi.fn() };
  beforeEach(() => {
    api.crearTipo.mockReset(); api.crearProcesador.mockReset(); api.crear.mockReset(); api.editar.mockReset(); api.validarSerie.mockReset().mockReturnValue(of({ disponible:true }));
    api.catalogos.mockReturnValue(of({ tiposEquipo: [{ id: 1, nombre: 'Notebook', requiereDetallePc: true, categoriaPredeterminada:'Principal' }], categorias: ['Principal','Accesorio'], procesadores: [], estadosInterfaz: ['Ethernet'], opciones: { marcas: ['Dell'], modelos: ['Latitude'], memoriasRam: ['8'], almacenamientos: ['256'], sistemasOperativos: ['Windows'], versionesSo: ['11'], antivirus: ['Defender'] } }));
    api.dashboard.mockReturnValue(of({ totalStock: 0, porTipo: [] }));
    api.stock.mockReturnValue(of({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 }));
    api.crearTipo.mockReturnValue(of({ id: 8, nombre: 'Tablet', requiereDetallePc: false, categoriaPredeterminada:'Accesorio' }));
    api.crearProcesador.mockReturnValue(of({ id: 31, marca: 'Intel', modeloFamilia: 'Core Ultra 7', modeloEspecifico: '155H' }));
    api.crear.mockReturnValue(of({ idActivo: 5 }));
    api.editar.mockReturnValue(of({ idActivo: 5 }));
    asignacionesApi.listarVigentes.mockReturnValue(of({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 }));
    asignacionesApi.asignables.mockReturnValue(of({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 }));
    asignacionesApi.asignar.mockReturnValue(of({})); asignacionesApi.devolver.mockReturnValue(of({}));
    TestBed.configureTestingModule({ imports: [ActivosPageComponent], providers: [
      provideRouter([]), { provide: ActivoApiService, useValue: api },
      { provide: AsignacionApiService, useValue: asignacionesApi },
      { provide: AuthService, useValue: { usuario: () => ({ rol: 'PersonalDTI' }) } },
      { provide: ActivatedRoute, useValue: { queryParamMap: of(convertToParamMap({})), snapshot: { queryParamMap: convertToParamMap({}) } } },
    ] });
  });

  it('envía al stock la búsqueda y los filtros de tipo y categoría seleccionados', async () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance;
    api.stock.mockClear();
    component.buscar({ target: { value: 'SERIE-RF-ACT-02' } } as unknown as Event);
    await new Promise(resolve => setTimeout(resolve, 350));
    expect(api.stock).toHaveBeenLastCalledWith({ q: 'SERIE-RF-ACT-02', tipoId: null, categoria: 'Principal', page: 0, size: 20 });
    component.filtrarTipo('4');
    component.filtrarCategoria('Accesorio');
    expect(api.stock).toHaveBeenLastCalledWith({ q: 'SERIE-RF-ACT-02', tipoId: 4, categoria: 'Accesorio', page: 0, size: 20 });
    fixture.destroy();
  });

  it('oculta interfaces al cambiar la categoría a Accesorio y muestra ayuda de valor personalizado', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.seleccionarTipoEquipo(1); component.cambiarCategoria('Accesorio'); fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).not.toContain('Interfaces de red');
    expect(component.form.categoriaEquipo).toBe('Accesorio');
    expect(text).toContain('+ Agregar otra opción');
    expect(text).toContain('+ Agregar otro tipo');
    expect(text).toContain('La categoría se guarda en este activo');
    fixture.destroy();
  });

  it('prefija la categoría del tipo seleccionado, pero guarda la elección individual del activo', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance;
    component.catalogos.update(c=>c?{...c,tiposEquipo:[...c.tiposEquipo,{id:2,nombre:'Mouse',requiereDetallePc:false,categoriaPredeterminada:'Accesorio'}]}:c);
    component.abrirAlta(); component.seleccionarTipoEquipo(2);
    expect(component.form.categoriaEquipo).toBe('Accesorio');
    component.cambiarCategoria('Principal');
    Object.assign(component.form,{marca:'Dell',modelo:'Latitude',numeroSerie:'SERIE-2'});
    component.guardar();
    expect(api.crear).toHaveBeenCalledWith(expect.objectContaining({idTipoEquipo:2,categoriaEquipo:'Principal'}));
    fixture.destroy();
  });

  it('crea el tipo personalizado y lo deja seleccionado en el formulario', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.form.idTipoEquipo = 1; component.abrirPanelPersonalizado('tipo'); component.nombreNuevoTipo.set('Tablet'); component.categoriaNuevoTipo.set('Accesorio'); component.crearTipoPersonalizado(); fixture.detectChanges();
    expect(api.crearTipo).toHaveBeenCalledWith('Tablet', false, 'Accesorio');
    expect(component.form.idTipoEquipo).toBe(8);
    expect(component.catalogos()?.tiposEquipo.some(t => t.id === 8)).toBe(true);
    expect(component.panelPersonalizado()).toBeNull();
    fixture.destroy();
  });

  it.each([
    ['marca','Marca anterior','Marca nueva','marcas'],['modelo','Modelo anterior','Modelo nuevo','modelos'],
    ['memoriaRamGb',8,'16','memoriasRam'],['almacenamientoDisco',256,'512','almacenamientos'],
    ['sistemaOperativo','Windows','Ubuntu','sistemasOperativos'],['versionSo','11','24.04','versionesSo'],['antivirus','Defender','ClamAV','antivirus'],
  ] as const)('confirma una opción de %s, la selecciona y la agrega localmente', (campo, anterior, nueva, catalogo) => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); (component.form as any)[campo] = anterior;
    component.abrirPanelPersonalizado(campo); component.borradorOpcion.set(String(nueva)); component.confirmarOpcion(campo);
    expect((component.form as any)[campo]).toBe(campo === 'memoriaRamGb' || campo === 'almacenamientoDisco' ? Number(nueva) : nueva);
    expect((component.catalogos()?.opciones as any)[catalogo]).toContain(String(nueva));
    expect(component.panelPersonalizado()).toBeNull(); fixture.destroy();
  });

  it.each([
    ['marca','Marca anterior','Marca nueva'],['modelo','Modelo anterior','Modelo nuevo'],
    ['memoriaRamGb',8,'16'],['almacenamientoDisco',256,'512'],['sistemaOperativo','Windows','Ubuntu'],
    ['versionSo','11','24.04'],['antivirus','Defender','ClamAV'],
  ] as const)('cancelar la opción de %s conserva la selección y no incorpora el borrador', (campo, anterior, borrador) => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); (component.form as any)[campo] = anterior;
    component.abrirPanelPersonalizado(campo); component.borradorOpcion.set(String(borrador)); component.cancelarPanelPersonalizado();
    expect((component.form as any)[campo]).toBe(anterior); expect(component.panelPersonalizado()).toBeNull();
    fixture.destroy();
  });

  it('reutiliza valores existentes ignorando mayúsculas en vez de duplicarlos', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.abrirPanelPersonalizado('sistemaOperativo');
    component.borradorOpcion.set('WINDOWS'); component.confirmarOpcion('sistemaOperativo');
    expect(component.form.sistemaOperativo).toBe('Windows'); expect(component.catalogos()?.opciones.sistemasOperativos).toEqual(['Windows']);
    fixture.destroy();
  });

  it('exige confirmar o cancelar el panel antes de guardar el activo', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.abrirPanelPersonalizado('marca'); component.borradorOpcion.set('Marca sin confirmar'); component.guardar();
    expect(api.crear).not.toHaveBeenCalled(); expect(component.panelPersonalizado()).toBe('marca');
    expect(component.errorPersonalizado()).toContain('Confirma o cancela'); fixture.destroy();
  });

  it('procesador: confirma al catálogo existente y queda seleccionado', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.abrirPanelPersonalizado('procesador');
    component.procesadorDraft={marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'}; component.crearProcesadorPersonalizado(); fixture.detectChanges();
    expect(api.crearProcesador).toHaveBeenCalledWith({marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'});
    expect(component.form.idProcesador).toBe(31); expect(component.catalogos()?.procesadores.some(p=>p.id===31)).toBe(true);
    fixture.destroy();
  });

  it('cancelar procesador o tipo no llama al backend y conserva la selección previa', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.form.idTipoEquipo=1; component.form.idProcesador=4;
    component.abrirPanelPersonalizado('procesador'); component.procesadorDraft={marca:'AMD',modeloFamilia:'Ryzen 9',modeloEspecifico:''}; component.cancelarPanelPersonalizado();
    component.abrirPanelPersonalizado('tipo'); component.nombreNuevoTipo.set('Tablet'); component.cancelarPanelPersonalizado();
    expect(api.crearProcesador).not.toHaveBeenCalled(); expect(api.crearTipo).not.toHaveBeenCalled();
    expect(component.form.idTipoEquipo).toBe(1); expect(component.form.idProcesador).toBe(4);
    fixture.destroy();
  });

  it('guarda un valor personalizado y recarga las opciones para futuros registros', () => {
    const inicial = { tiposEquipo: [{ id: 2, nombre: 'Mouse', requiereDetallePc: false, categoriaPredeterminada:'Accesorio' }], categorias: ['Principal','Accesorio'], procesadores: [], estadosInterfaz: ['Ethernet'], opciones: { marcas: ['Dell'], modelos: ['M185'], memoriasRam: [], almacenamientos: [], sistemasOperativos: [], versionesSo: [], antivirus: [] } };
    const actualizado = { ...inicial, opciones: { ...inicial.opciones, marcas: ['Dell','Marca nueva'] } };
    api.catalogos.mockReset().mockReturnValueOnce(of(inicial)).mockReturnValueOnce(of(actualizado));
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.abrirAlta(); component.form.idTipoEquipo = 2; component.form.categoriaEquipo = 'Accesorio';
    component.abrirPanelPersonalizado('marca'); component.borradorOpcion.set('Marca nueva'); component.confirmarOpcion('marca'); component.form.modelo = 'Modelo nuevo'; component.guardar(); fixture.detectChanges();
    expect(api.crear).toHaveBeenCalledWith(expect.objectContaining({ marca: 'Marca nueva', modelo: 'Modelo nuevo', interfacesRed: [] }));
    expect(component.catalogos()?.opciones.marcas).toContain('Marca nueva');
    fixture.destroy();
  });

  const activoBase = (estadoOperativo = 'Disponible') => ({ idActivo: 5, identificadorVisual: 'DTI-5', idTipoEquipo: 1, tipoEquipo: 'Notebook', requiereDetallePc: true, categoriaEquipo: 'Principal', marca: 'Dell', modelo: 'Latitude', numeroSerie: 'SN-5', estadoOperativo, fechaIngreso: '2025-01-15', idBodega: null, ubicacionBodega: null, detalleComputador: { idProcesador: 4, memoriaRamGb: 8, almacenamientoDisco: 256, sistemaOperativo: 'Windows', versionSo: '11', antivirus: 'Defender' }, interfacesRed: [] });

  it.each([
    ['marca','Dell','Lenovo'],['modelo','Latitude','ThinkPad'],['memoriaRamGb',8,'16'],
    ['almacenamientoDisco',256,'512'],['sistemaOperativo','Windows','Ubuntu'],
    ['versionSo','11','24.04'],['antivirus','Defender','ClamAV'],
  ] as const)('edición: confirma opción personalizada de %s y la conserva seleccionada', (campo, anterior, nueva) => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion(activoBase() as any); (component.form as any)[campo] = anterior;
    component.abrirPanelPersonalizado(campo); component.borradorOpcion.set(String(nueva)); component.confirmarOpcion(campo);
    expect((component.form as any)[campo]).toBe(campo === 'memoriaRamGb' || campo === 'almacenamientoDisco' ? Number(nueva) : nueva);
    expect(component.panelPersonalizado()).toBeNull(); fixture.destroy();
  });

  it.each([
    ['marca','Dell','Marca temporal'],['modelo','Latitude','Modelo temporal'],['memoriaRamGb',8,'16'],
    ['almacenamientoDisco',256,'512'],['sistemaOperativo','Windows','Linux'],
    ['versionSo','11','12'],['antivirus','Defender','Antivirus temporal'],
  ] as const)('edición: cancelar opción de %s conserva el valor anterior', (campo, anterior, borrador) => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion(activoBase() as any); (component.form as any)[campo] = anterior;
    component.abrirPanelPersonalizado(campo); component.borradorOpcion.set(String(borrador)); component.cancelarPanelPersonalizado();
    expect((component.form as any)[campo]).toBe(anterior); expect(component.panelPersonalizado()).toBeNull();
    expect((component.catalogos()?.opciones as any)[component['claveOpciones'](campo)]).not.toContain(String(borrador)); fixture.destroy();
  });

  it('edición: agrega procesador existente por el endpoint de catálogo y cancelar no genera solicitud', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion(activoBase() as any); component.form.idProcesador=4; component.abrirPanelPersonalizado('procesador');
    component.procesadorDraft={marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'}; component.cancelarPanelPersonalizado();
    expect(api.crearProcesador).not.toHaveBeenCalled(); expect(component.form.idProcesador).toBe(4);
    component.abrirPanelPersonalizado('procesador'); component.procesadorDraft={marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'}; component.crearProcesadorPersonalizado();
    expect(api.crearProcesador).toHaveBeenCalledWith({marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'});
    expect(component.form.idProcesador).toBe(31); fixture.destroy();
  });

  it('edición: crea tipo permitido y lo selecciona; oculta el cambio de tipo en activo asignado', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion(activoBase() as any); expect(component.puedeAgregarTipo()).toBe(true);
    component.form.idTipoEquipo=1; component.abrirPanelPersonalizado('tipo'); component.nombreNuevoTipo.set('Tipo cancelado'); component.categoriaNuevoTipo.set('Accesorio'); component.cancelarPanelPersonalizado();
    expect(api.crearTipo).not.toHaveBeenCalled(); expect(component.form.idTipoEquipo).toBe(1);
    component.abrirPanelPersonalizado('tipo'); component.nombreNuevoTipo.set('Estación de trabajo'); component.requiereDetalleNuevoTipo.set(true); component.categoriaNuevoTipo.set('Principal'); component.crearTipoPersonalizado();
    expect(api.crearTipo).toHaveBeenCalledWith('Estación de trabajo', true, 'Principal'); expect(component.form.idTipoEquipo).toBe(8);
    component.abrirEdicion(activoBase('Asignado') as any); fixture.detectChanges(); expect(component.puedeAgregarTipo()).toBe(false);
    expect(fixture.nativeElement.textContent).not.toContain('+ Agregar otro tipo');
    component.abrirEdicion(activoBase('En Bodega') as any); expect(component.puedeAgregarTipo()).toBe(true);
    component.abrirEdicion(activoBase('En Mantención') as any); expect(component.puedeAgregarTipo()).toBe(true);
    component.abrirEdicion(activoBase('Dado de Baja') as any); expect(component.puedeAgregarTipo()).toBe(false);
    expect(component.puedeAgregarOpciones()).toBe(false); fixture.destroy();
  });

  it('edición: persiste opciones confirmadas y envía el comentario para el historial técnico', async () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion(activoBase() as any); component.abrirPanelPersonalizado('marca'); component.borradorOpcion.set('Lenovo'); component.confirmarOpcion('marca');
    await new Promise(resolve=>setTimeout(resolve,400));
    component.form.memoriaRamGb=16; component.form.almacenamientoDisco=512; component.form.sistemaOperativo='Ubuntu';
    component.form.versionSo='24.04'; component.form.antivirus='ClamAV';
    component.form.comentarioModificacion='Actualización de equipo'; component.guardar();
    expect(api.editar).toHaveBeenCalledWith(5, expect.objectContaining({
      marca:'Lenovo', comentarioModificacion:'Actualización de equipo',
      detalleComputador: expect.objectContaining({ memoriaRamGb:16, almacenamientoDisco:512, sistemaOperativo:'Ubuntu', versionSo:'24.04', antivirus:'ClamAV' })
    }));
    expect(component.aviso()).toContain('Cambios guardados'); fixture.destroy();
  });

  it('edición: mantiene visible la opción personalizada y el valor actual aunque difieran solo en mayúsculas', () => {
    const fixture = TestBed.createComponent(ActivosPageComponent); fixture.detectChanges(); const component = fixture.componentInstance;
    component.abrirEdicion({ ...activoBase(), marca:'DELL' } as any);
    expect(component.opcionesCampo('marca').filter(v=>String(v).toLowerCase()==='dell')).toHaveLength(1);
    expect(component.opcionesCampo('marca')).toContain('DELL'); fixture.destroy();
  });

  it('bloquea alta mientras verifica o si la serie ya existe, y habilita al quedar disponible tras cambiar marca', async () => {
    api.validarSerie.mockReturnValue(of({ disponible:false }));
    const fixture=TestBed.createComponent(ActivosPageComponent);fixture.detectChanges();const component=fixture.componentInstance;
    component.abrirAlta();component.catalogos.update(c=>c?{...c,tiposEquipo:[...c.tiposEquipo,{id:2,nombre:'Mouse',requiereDetallePc:false,categoriaPredeterminada:'Accesorio'}]}:c);
    component.form.idTipoEquipo=2;component.form.categoriaEquipo='Accesorio';component.form.marca='Lenovo';component.form.modelo='Mouse';component.form.numeroSerie='ABC123';
    component.validarNumeroSerie();fixture.detectChanges();
    let submit=fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(component.serieComprobando()).toBe(true);expect(submit.disabled).toBe(true);
    await new Promise(resolve=>setTimeout(resolve,400));fixture.detectChanges();
    expect(component.serieDuplicada()).toBe(true);expect(fixture.nativeElement.textContent).toContain('ya está registrado para la marca seleccionada');
    component.guardar();expect(api.crear).not.toHaveBeenCalled();
    api.validarSerie.mockReturnValue(of({ disponible:true }));component.form.marca='HP';component.validarNumeroSerie();fixture.detectChanges();
    expect(component.serieComprobando()).toBe(true);submit=fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;expect(submit.disabled).toBe(true);
    await new Promise(resolve=>setTimeout(resolve,400));fixture.detectChanges();
    expect(api.validarSerie).toHaveBeenLastCalledWith('HP','ABC123',null);expect(component.serieDuplicada()).toBe(false);expect(component.serieComprobando()).toBe(false);
    submit=fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;expect(submit.disabled).toBe(false);
    component.guardar();expect(api.crear).toHaveBeenCalledWith(expect.objectContaining({marca:'HP',numeroSerie:'ABC123'}));fixture.destroy();
  });

  it('consulta la serie del activo al editar excluyendo su propio ID y omite la consulta para serie vacía', async () => {
    const fixture=TestBed.createComponent(ActivosPageComponent);fixture.detectChanges();const component=fixture.componentInstance;
    component.abrirEdicion(activoBase() as any);await new Promise(resolve=>setTimeout(resolve,400));
    expect(api.validarSerie).toHaveBeenCalledWith('Dell','SN-5',5);expect(component.serieDuplicada()).toBe(false);
    component.form.categoriaEquipo='Accesorio';component.form.numeroSerie='';api.validarSerie.mockClear();component.validarNumeroSerie();
    expect(component.serieComprobando()).toBe(false);expect(api.validarSerie).not.toHaveBeenCalled();fixture.destroy();
  });
});
