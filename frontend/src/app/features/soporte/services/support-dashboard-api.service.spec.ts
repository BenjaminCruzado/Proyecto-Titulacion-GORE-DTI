import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { SupportDashboardApiService } from './support-dashboard-api.service';

describe('SupportDashboardApiService', () => {
  let api: SupportDashboardApiService;
  let http: HttpTestingController;
  beforeEach(() => { TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});api=TestBed.inject(SupportDashboardApiService);http=TestBed.inject(HttpTestingController); });
  afterEach(() => http.verify());
  it('requests aggregate metrics with the inclusive selected date range', () => {
    api.dashboard('2026-10-01','2026-10-31').subscribe();
    const request=http.expectOne(r=>r.url==='/api/support/dashboard'&&r.params.get('fechaDesde')==='2026-10-01'&&r.params.get('fechaHasta')==='2026-10-31');
    expect(request.request.method).toBe('GET');request.flush({});
  });
});
