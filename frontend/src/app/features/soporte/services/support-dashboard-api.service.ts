import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SupportDashboard } from '../models/support-dashboard.model';

@Injectable({ providedIn: 'root' })
export class SupportDashboardApiService {
  private readonly http = inject(HttpClient);
  dashboard(from: string, to: string): Observable<SupportDashboard> {
    const params = new HttpParams().set('fechaDesde', from).set('fechaHasta', to);
    return this.http.get<SupportDashboard>('/api/support/dashboard', { params });
  }
}
