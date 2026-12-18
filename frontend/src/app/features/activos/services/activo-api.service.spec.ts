import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivoApiService } from './activo-api.service';

describe('ActivoApiService RF-ACT-02', () => {
  let service: ActivoApiService; let http: HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});service=TestBed.inject(ActivoApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('solicita el stock con filtros dinámicos',()=>{
    service.stock({q:'Dell',tipoId:4,categoria:'Principal',page:1,size:20}).subscribe();
    const req=http.expectOne(r=>r.url==='/api/activos/stock');
    expect(req.request.params.get('q')).toBe('Dell');expect(req.request.params.get('tipoId')).toBe('4');expect(req.request.params.get('categoria')).toBe('Principal');req.flush({contenido:[],pagina:1,tamano:20,totalElementos:0,totalPaginas:0});
  });
  it('carga catálogos y opciones existentes desde el endpoint actual',()=>{
    service.catalogos().subscribe(value=>expect(value.opciones.marcas).toEqual(['Dell']));
    const req=http.expectOne('/api/activos/catalogos');expect(req.request.method).toBe('GET');req.flush({tiposEquipo:[],categorias:[],procesadores:[],estadosInterfaz:[],opciones:{marcas:['Dell'],modelos:[],memoriasRam:[],almacenamientos:[],sistemasOperativos:[],versionesSo:[],antivirus:[]}});
  });
  it('usa POST para registrar un activo con sus especificaciones e interfaces técnicas',()=>{
    const body={idTipoEquipo:4,categoriaEquipo:'Principal',marca:'Dell',modelo:'OptiPlex',numeroSerie:'SN-55',identificadorVisual:'ACT-55',fechaIngreso:'2026-12-18',detalleComputador:{idProcesador:8,memoriaRamGb:16,almacenamientoDisco:512,sistemaOperativo:'Windows',versionSo:'11',antivirus:'Defender'},interfacesRed:[{tipoInterfaz:'Ethernet',direccionMac:'AA:BB:CC:DD:EE:FF',direccionIp:'192.0.2.55'}],comentarioModificacion:null,conservarDetalleComputador:null};
    service.crear(body).subscribe();const req=http.expectOne('/api/activos');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual(body);req.flush({idActivo:55});
  });
  it('crea tipos con una categoría predeterminada obligatoria',()=>{
    service.crearTipo('Tablet',false,'Accesorio').subscribe();const req=http.expectOne('/api/activos/tipos-equipo');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual({nombre:'Tablet',requiereDetallePc:false,categoriaPredeterminada:'Accesorio'});req.flush({id:20,nombre:'Tablet',requiereDetallePc:false,categoriaPredeterminada:'Accesorio'});
  });
  it('crea procesadores reutilizando el catálogo existente',()=>{
    const payload={marca:'Intel',modeloFamilia:'Core Ultra 7',modeloEspecifico:'155H'};service.crearProcesador(payload).subscribe();const req=http.expectOne('/api/activos/procesadores');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual(payload);req.flush({id:31,...payload});
  });
  it('usa PUT para editar y envía interfaces completas más comentario',()=>{
    const body={idTipoEquipo:4,categoriaEquipo:'Principal',marca:'Marca',modelo:'X',numeroSerie:'SN',identificadorVisual:'ID',fechaIngreso:'2026-01-01',detalleComputador:null,interfacesRed:[{idInterfaz:8,tipoInterfaz:'Ethernet',direccionMac:'AA:BB:CC:DD:EE:FF',direccionIp:null}],comentarioModificacion:'Ajuste'};
    service.editar(12,body).subscribe();const req=http.expectOne('/api/activos/12');expect(req.request.method).toBe('PUT');expect(req.request.body).toEqual(body);req.flush({});
  });
  it('consulta disponibilidad de serie por marca y excluye el activo editado',()=>{
    service.validarSerie('Lenovo','ABC123',12).subscribe(result=>expect(result.disponible).toBe(true));
    const req=http.expectOne(r=>r.url==='/api/activos/validar-serie');expect(req.request.method).toBe('GET');
    expect(req.request.params.get('marca')).toBe('Lenovo');expect(req.request.params.get('numeroSerie')).toBe('ABC123');expect(req.request.params.get('excluirActivoId')).toBe('12');
    req.flush({disponible:true});
  });
  it('usa la corrección controlada para activos asignados',()=>{
    const payload={idTipoEquipo:8,categoriaEquipo:'Accesorio',comentario:'Clasificación incorrecta',conservarDetalleComputador:false,detalleComputador:null};
    service.corregirClasificacion(12,payload).subscribe();const req=http.expectOne('/api/activos/12/clasificacion');expect(req.request.method).toBe('PATCH');expect(req.request.body).toEqual(payload);req.flush({});
  });
  it('separa la consulta de modificaciones técnicas en historial',()=>{
    service.historial(12,0,20,'tecnicas').subscribe();const req=http.expectOne(r=>r.url==='/api/activos/12/historial');expect(req.request.params.get('clase')).toBe('tecnicas');req.flush({contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0});
  });
});
