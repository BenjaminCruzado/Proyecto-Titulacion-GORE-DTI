import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { LicitacionesPageComponent } from './licitaciones-page.component';

describe('Integración del formulario de licitación con el cliente HTTP',()=>{
  let http:HttpTestingController;

  beforeEach(()=>{
    TestBed.configureTestingModule({
      imports:[LicitacionesPageComponent],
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

  it('envía por POST los datos del formulario, recibe el alta y actualiza la lista',async()=>{
    const fixture=TestBed.createComponent(LicitacionesPageComponent);
    fixture.detectChanges();

    http.expectOne('/api/modulo3/catalogos').flush({
      estadosLicitacion:[{id:1,nombre:'Publicada',orden:1}],tiposContrato:[],estadosContrato:[],tiposGarantia:[],estadosGarantia:[],
    });
    http.expectOne(request=>request.url==='/api/licitaciones'&&request.method==='GET').flush({
      contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0,
    });

    const component=fixture.componentInstance;
    component.abrirCrear();
    Object.assign(component.form,{
      numeroLicitacionId:'E2E-FRONT-001',
      nombreLicitacion:'Servicio de prueba extremo a extremo',
      idEstadoLicitacion:1,
      fechaCierre:'2026-12-31',
    });
    fixture.detectChanges();

    const submit=fixture.nativeElement.querySelector('.dialog footer button.primary') as HTMLButtonElement;
    const form=fixture.nativeElement.querySelector('.dialog form') as HTMLFormElement;
    expect(submit.disabled).toBe(false);
    expect(submit.form).toBe(form);
    submit.click();

    const create=http.expectOne('/api/licitaciones');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual(expect.objectContaining({
      numeroLicitacionId:'E2E-FRONT-001',
      nombreLicitacion:'Servicio de prueba extremo a extremo',
      idEstadoLicitacion:1,
      urlExpedienteDigital:null,
      fechaPublicacion:null,
      fechaCierre:'2026-12-31',
      presupuestoEstimado:null,
      montoAdjudicado:null,
    }));
    create.flush({
      id:41,numeroLicitacionId:'E2E-FRONT-001',nombreLicitacion:'Servicio de prueba extremo a extremo',
      estado:'Publicada',idEstadoLicitacion:1,urlExpedienteDigital:null,fechaPublicacion:null,fechaCierre:'2026-12-31',
      fechaAdjudicacion:null,fechaResolucionAdjudicacion:null,numeroResolucionAdjudicacion:null,
      presupuestoEstimado:null,montoAdjudicado:null,idFuncionarioRegistro:7,fechaRegistro:'2026-12-17T12:00:00Z',
      idContrato:null,numeroContrato:null,contratos:[],
    });

    http.expectOne(request=>request.url==='/api/licitaciones'&&request.method==='GET').flush({
      contenido:[{id:41,numeroLicitacionId:'E2E-FRONT-001',nombreLicitacion:'Servicio de prueba extremo a extremo',estado:'Publicada',idEstadoLicitacion:1}],
      pagina:0,tamano:20,totalElementos:1,totalPaginas:1,
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.formOpen()).toBe(false);
    expect(component.rows()[0].numeroLicitacionId).toBe('E2E-FRONT-001');
    expect(fixture.nativeElement.textContent).toContain('Licitación registrada.');
    fixture.destroy();
  });
});
