import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ContratosPageComponent } from './contratos-page.component';

describe('Integración del formulario de contrato con el cliente HTTP',()=>{
  let http:HttpTestingController;
  const paginaVacia={contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0};

  beforeEach(()=>{
    TestBed.configureTestingModule({
      imports:[ContratosPageComponent],
      providers:[
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {provide:ActivatedRoute,useValue:{snapshot:{data:{manualOnly:false}},paramMap:of(convertToParamMap({}))}},
      ],
    });
    http=TestBed.inject(HttpTestingController);
  });

  afterEach(()=>http.verify());

  it('al hacer clic envía el contrato por POST y actualiza la lista',async()=>{
    const fixture=TestBed.createComponent(ContratosPageComponent);
    fixture.detectChanges();

    http.expectOne('/api/modulo3/catalogos').flush({
      estadosLicitacion:[],tiposContrato:[{id:2,nombre:'Servicios',descripcion:null,activo:true}],
      estadosContrato:['En Ejecucion'],tiposGarantia:[],estadosGarantia:[],
    });
    http.expectOne('/api/proveedores').flush([
      {idProveedor:3,rut:'1-9',razonSocial:'Proveedor de prueba',correoContacto:null},
    ]);
    http.expectOne(request=>request.url==='/api/licitaciones'&&request.params.get('conContrato')==='false').flush(paginaVacia);
    http.expectOne(request=>request.url==='/api/contratos'&&request.params.get('size')==='100').flush(paginaVacia);
    http.expectOne(request=>request.url==='/api/contratos'&&request.params.get('size')==='20').flush(paginaVacia);

    const component=fixture.componentInstance;
    component.abrirCrear();
    Object.assign(component.form,{
      numeroContrato:'CT-E2E-001',nombreContrato:'Servicio de integración para prueba',
      idTipoContrato:2,idProveedor:3,fechaInicio:'2026-12-17',fechaTermino:'2027-12-17',
      estadoContrato:'En Ejecucion',diasAlertaContrato:60,
    });
    fixture.detectChanges();

    const save=fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement;
    expect(save.disabled).toBe(false);
    save.click();

    const create=http.expectOne('/api/contratos');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual(expect.objectContaining({
      numeroContrato:'CT-E2E-001',nombreContrato:'Servicio de integración para prueba',
      idTipoContrato:2,idProveedor:3,fechaInicio:'2026-12-17',fechaTermino:'2027-12-17',
      estadoContrato:'En Ejecucion',diasAlertaContrato:60,
    }));
    create.flush({
      id:71,numeroContrato:'CT-E2E-001',nombreContrato:'Servicio de integración para prueba',
      idTipoContrato:2,idProveedor:3,fechaInicio:'2026-12-17',fechaTermino:'2027-12-17',
      estadoContrato:'En Ejecucion',diasAlertaContrato:60,permiteRenovacion:false,
    });

    const contratoCreado={id:71,numeroContrato:'CT-E2E-001',nombreContrato:'Servicio de integración para prueba',
      razonSocialProveedor:'Proveedor de prueba',rutProveedor:'1-9',idTipoContrato:2,nombreTipoContrato:'Servicios',
      idProveedor:3,fechaInicio:'2026-12-17',fechaTermino:'2027-12-17',estadoContrato:'En Ejecucion',
      montoTotal:null,idLicitacion:null,numeroLicitacionId:null,permiteRenovacion:false,diasAlertaContrato:60};
    http.expectOne(request=>request.url==='/api/contratos'&&request.params.get('size')==='20').flush({
      ...paginaVacia,contenido:[contratoCreado],
      totalElementos:1,totalPaginas:1,
    });
    http.expectOne(request=>request.url==='/api/licitaciones'&&request.params.get('conContrato')==='false').flush(paginaVacia);
    http.expectOne(request=>request.url==='/api/contratos'&&request.params.get('size')==='100').flush({
      ...paginaVacia,contenido:[contratoCreado],
      totalElementos:1,totalPaginas:1,
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.formOpen()).toBe(false);
    expect(component.rows()[0].numeroContrato).toBe('CT-E2E-001');
    expect(fixture.nativeElement.textContent).toContain('Contrato registrado.');
    fixture.destroy();
  });
});
