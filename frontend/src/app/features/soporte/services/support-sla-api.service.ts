import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { SupportAlertSummary, SupportSlaAudit, SupportSlaConfiguration, SupportSlaConfigurationUpdate } from '../models/support-sla.model';

@Injectable({providedIn:'root'})
export class SupportSlaApiService {
  private readonly http=inject(HttpClient);
  configuration():Observable<SupportSlaConfiguration>{return this.http.get<SupportSlaConfiguration>('/api/support/sla-config');}
  history():Observable<SupportSlaAudit[]>{return this.http.get<SupportSlaAudit[]>('/api/support/sla-config/history');}
  update(value:SupportSlaConfigurationUpdate):Observable<SupportSlaConfiguration>{return this.http.put<SupportSlaConfiguration>('/api/support/sla-config',value);}
  alerts():Observable<SupportAlertSummary>{return this.http.get<SupportAlertSummary>('/api/support/alerts');}
  ticketListUrl(filter:string):string{return `/mesa-soporte/tickets?alerta=${encodeURIComponent(filter)}`;}
}
