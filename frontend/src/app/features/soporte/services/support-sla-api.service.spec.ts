import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SupportSlaApiService } from './support-sla-api.service';

describe('SupportSlaApiService',()=>{
  let api:SupportSlaApiService;let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});api=TestBed.inject(SupportSlaApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('consults and updates SLA configuration plus audit history',()=>{
    api.configuration().subscribe();http.expectOne('/api/support/sla-config').flush({});
    api.history().subscribe();http.expectOne('/api/support/sla-config/history').flush([]);
    const update={horasMaximasAsignacion:2,porcentajeAlertaPreventiva:80,horasResolucionBaja:24,horasResolucionMedia:12,horasResolucionAlta:8,horasResolucionCritica:4};
    api.update(update).subscribe();const request=http.expectOne('/api/support/sla-config');expect(request.request.method).toBe('PUT');expect(request.request.body).toEqual(update);request.flush({});
  });
  it('queries current alerts independently of the dashboard date range',()=>{
    api.alerts().subscribe();const request=http.expectOne('/api/support/alerts');expect(request.request.method).toBe('GET');expect(request.request.params.keys()).toEqual([]);request.flush({ticketsConAlertas:1,alertas:[]});
  });
});
