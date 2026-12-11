import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Observable, of } from 'rxjs';
import { SupportSlaAudit, SupportSlaConfiguration, SupportSlaConfigurationUpdate } from '../models/support-sla.model';
import { SupportSlaApiService } from '../services/support-sla-api.service';
import { SupportSlaConfigurationPageComponent } from './support-sla-configuration-page.component';

describe('SupportSlaConfigurationPageComponent',()=>{
  const config:SupportSlaConfiguration={horasMaximasAsignacion:2,porcentajeAlertaPreventiva:80,horasMaximasResolucion:{Baja:24,Media:12,Alta:8,Critica:4},fechaActualizacion:'2026-12-11T10:00:00Z'};
  const api={configuration:vi.fn(():Observable<SupportSlaConfiguration>=>of(config)),history:vi.fn(():Observable<SupportSlaAudit[]>=>of([])),update:vi.fn((_:SupportSlaConfigurationUpdate):Observable<SupportSlaConfiguration>=>of(config))};
  beforeEach(()=>{api.configuration.mockReset().mockReturnValue(of(config));api.history.mockReset().mockReturnValue(of([]));api.update.mockReset().mockReturnValue(of(config));TestBed.configureTestingModule({imports:[SupportSlaConfigurationPageComponent],providers:[provideRouter([]),{provide:SupportSlaApiService,useValue:api}]});});
  it('initially shows every SLA value as read-only and does not load the hidden audit',()=>{
    const fixture=TestBed.createComponent(SupportSlaConfigurationPageComponent);fixture.detectChanges();
    expect(api.configuration).toHaveBeenCalledOnce();expect(api.history).not.toHaveBeenCalled();expect(fixture.nativeElement.querySelectorAll('input')).toHaveLength(0);
    expect(fixture.nativeElement.textContent).toContain('Plazo máximo inicial');expect(fixture.nativeElement.textContent).toContain('2 horas');expect(fixture.nativeElement.textContent).toContain('80% del plazo');expect(fixture.nativeElement.textContent).toContain('100% del plazo');
    expect(fixture.nativeElement.textContent).toContain('24 horas');expect(fixture.nativeElement.textContent).toContain('12 horas');expect(fixture.nativeElement.textContent).toContain('8 horas');expect(fixture.nativeElement.textContent).toContain('4 horas');
    expect(fixture.nativeElement.querySelector('.primary-action').textContent).toContain('Modificar configuración');expect(fixture.nativeElement.textContent).toContain('Ver historial de cambios');expect(fixture.nativeElement.querySelector('.audit-content')).toBeNull();fixture.destroy();
  });
  it('edits on request and Cancel restores the original values without saving',()=>{
    const fixture=TestBed.createComponent(SupportSlaConfigurationPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    fixture.nativeElement.querySelector('.primary-action').click();fixture.detectChanges();expect(fixture.nativeElement.querySelectorAll('input')).toHaveLength(6);
    page.form.update(value=>value?{...value,horasMaximasAsignacion:6,horasResolucionBaja:48}:value);
    fixture.nativeElement.querySelector('.form-actions .secondary-action').click();fixture.detectChanges();
    expect(api.update).not.toHaveBeenCalled();expect(page.form()?.horasMaximasAsignacion).toBe(2);expect(page.form()?.horasResolucionBaja).toBe(24);expect(fixture.nativeElement.querySelectorAll('input')).toHaveLength(0);fixture.destroy();
  });
  it('saves changes through the existing API, returns to read mode and refreshes the visible audit',()=>{
    const updated={...config,horasMaximasAsignacion:3,fechaActualizacion:'2026-12-11T11:00:00Z'};
    api.update.mockReturnValue(of(updated));api.history.mockReturnValue(of([{id:1,funcionarioId:4,funcionario:'Personal DTI',anterior:config,nueva:updated,fechaRegistro:'2026-12-11T11:00:00Z'}]));
    const fixture=TestBed.createComponent(SupportSlaConfigurationPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.toggleAudit();fixture.detectChanges();expect(api.history).toHaveBeenCalledOnce();
    fixture.nativeElement.querySelector('.primary-action').click();fixture.detectChanges();page.form.update(value=>value?{...value,horasMaximasAsignacion:3}:value);page.save();fixture.detectChanges();
    expect(api.update).toHaveBeenCalledWith({horasMaximasAsignacion:3,porcentajeAlertaPreventiva:80,horasResolucionBaja:24,horasResolucionMedia:12,horasResolucionAlta:8,horasResolucionCritica:4});
    expect(page.editing()).toBe(false);expect(fixture.nativeElement.querySelectorAll('input')).toHaveLength(0);expect(fixture.nativeElement.textContent).toContain('3 horas');expect(fixture.nativeElement.textContent).toContain('sin reiniciar los relojes');
    expect(api.history).toHaveBeenCalledTimes(2);expect(fixture.nativeElement.querySelector('.audit-table').textContent).toContain('Plazo máximo de asignación');expect(fixture.nativeElement.querySelector('.audit-table').textContent).toContain('2 h');expect(fixture.nativeElement.querySelector('.audit-table').textContent).toContain('3 h');fixture.destroy();
  });
  it('shows audit records only after opening and provides an explicit empty state',()=>{
    const fixture=TestBed.createComponent(SupportSlaConfigurationPageComponent);fixture.detectChanges();
    expect(api.history).not.toHaveBeenCalled();expect(fixture.nativeElement.querySelector('.audit-refresh')).toBeNull();
    const toggle=fixture.nativeElement.querySelector('.audit-card header button') as HTMLButtonElement;toggle.click();fixture.detectChanges();
    expect(api.history).toHaveBeenCalledOnce();expect(fixture.nativeElement.querySelector('.audit-refresh')).not.toBeNull();expect(fixture.nativeElement.textContent).toContain('Aún no se han realizado modificaciones en la configuración SLA');
    fixture.nativeElement.querySelector('.audit-refresh').click();fixture.detectChanges();expect(api.history).toHaveBeenCalledTimes(2);
    toggle.click();fixture.detectChanges();expect(fixture.nativeElement.querySelector('.audit-content')).toBeNull();fixture.destroy();
  });
});
