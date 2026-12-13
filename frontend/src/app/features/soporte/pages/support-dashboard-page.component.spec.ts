import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { SupportDashboardApiService } from '../services/support-dashboard-api.service';
import { SupportSlaApiService } from '../services/support-sla-api.service';
import { SupportDashboardPageComponent } from './support-dashboard-page.component';

describe('SupportDashboardPageComponent',()=>{
  const api={dashboard:vi.fn()};
  const empty={fechaDesde:'2026-12-01',fechaHasta:'2026-12-11',kpis:{totalTicketsCreados:0,correosDescartados:0,ticketsDescartados:0,nuevosCreadosAbiertos:0,creadosEnProceso:0,resueltosEnElPeriodo:0,tiempoPromedioResolucionHoras:null,ticketsIncluidosEnPromedio:0},comparacion:{fechaDesde:'2026-11-20',fechaHasta:'2026-11-30',hayDatos:false,kpis:{totalTicketsCreados:0,correosDescartados:0,ticketsDescartados:0,nuevosCreadosAbiertos:0,creadosEnProceso:0,resueltosEnElPeriodo:0,tiempoPromedioResolucionHoras:null,ticketsIncluidosEnPromedio:0}},porCategoria:[],porPrioridad:[],evolucion:[],cargaActualPorTecnico:[],tiempoPorCategoria:[],tiempoPorPrioridad:[],tiempoPorResponsable:[]};
  beforeEach(()=>{api.dashboard.mockReset().mockReturnValue(of(empty));TestBed.configureTestingModule({imports:[SupportDashboardPageComponent],providers:[provideRouter([]),{provide:SupportDashboardApiService,useValue:api},{provide:SupportSlaApiService,useValue:{alerts:vi.fn(()=>of({ticketsConAlertas:0,alertas:[]}))}}]});});
  it('loads the current month by default and renders an explicit empty state',()=>{
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();
    expect(api.dashboard).toHaveBeenCalledTimes(1);expect(api.dashboard.mock.calls[0][0]).toMatch(/^\d{4}-\d{2}-01$/);
    expect(fixture.nativeElement.textContent).toContain('Dashboard técnico');expect(fixture.nativeElement.textContent).toContain('Carga actual por técnico');
    expect(fixture.nativeElement.textContent).toContain('Total de tickets creados');expect(fixture.nativeElement.textContent).toContain('Correos descartados');
    expect(fixture.nativeElement.textContent).toContain('Sin tickets para este período.');fixture.destroy();
  });
  it('uses the selected historic month start and end including leap days',()=>{
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.selectMode('POR_MES');page.monthChanged('2024-02');
    expect(api.dashboard).toHaveBeenLastCalledWith('2024-02-01','2024-02-29');fixture.destroy();
  });
  it('uses the last complete calendar quarter',()=>{
    vi.useFakeTimers();vi.setSystemTime(new Date('2026-12-11T12:00:00-03:00'));
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();fixture.componentInstance.selectMode('TRIMESTRE');
    expect(api.dashboard).toHaveBeenLastCalledWith('2026-07-01','2026-09-30');fixture.destroy();vi.useRealTimers();
  });
  it('uses year-to-date dates and allows inclusive valid custom ranges',()=>{
    vi.useFakeTimers();vi.setSystemTime(new Date('2026-12-11T12:00:00-03:00'));
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.selectMode('ANIO');expect(api.dashboard).toHaveBeenLastCalledWith('2026-01-01','2026-12-11');
    page.selectMode('PERSONALIZADO');page.customDateChanged('from','2026-12-01');page.customDateChanged('to','2026-12-10');
    expect(api.dashboard).toHaveBeenLastCalledWith('2026-12-01','2026-12-10');expect(page.rangeError()).toBe('');fixture.destroy();vi.useRealTimers();
  });
  it('rejects a custom range whose start is after its end without requesting it',()=>{
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page.selectMode('PERSONALIZADO');page.customDateChanged('from','2026-12-20');page.customDateChanged('to','2026-12-10');
    expect(page.rangeError()).toContain('no puede ser posterior');expect(api.dashboard).toHaveBeenCalledTimes(1);fixture.destroy();
  });
  it('builds interactive chart datasets from aggregate values and renders priority labels',()=>{
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page['updateCharts']({...empty,porCategoria:[{nombre:'Hardware',cantidad:3,porcentaje:75},{nombre:'Sin categoría',cantidad:1,porcentaje:25}],
      porPrioridad:[{nombre:'Critica',cantidad:1,porcentaje:100}],evolucion:[{periodo:'2026-12-01',solicitudesCreadas:3,solicitudesResueltas:2,correosDescartados:1}],
      cargaActualPorTecnico:[{idFuncionario:null,nombre:'Sin técnico asignado',ticketsActivos:1,tipo:'SIN_TECNICO'}],
      tiempoPorCategoria:[{nombre:'Hardware',tickets:2,horasPromedio:4.5,ticketsSinFechaAsignacion:0}],
      tiempoPorPrioridad:[{nombre:'Critica',tickets:1,horasPromedio:5,ticketsSinFechaAsignacion:0}],
      tiempoPorResponsable:[{nombre:'Responsable no disponible',tickets:1,horasPromedio:7,ticketsSinFechaAsignacion:0}]});
    expect(page.categoryData().labels).toEqual(['Hardware','Sin categoría']);expect(page.priorityData().labels).toEqual(['Crítica']);
    expect(page.trendData().datasets).toHaveLength(3);expect(page.trendData().datasets[2].label).toBe('Correos descartados');
    expect(page.workloadData().datasets[0].data).toEqual([1]);expect(page.workloadData().datasets[0].backgroundColor).toEqual(['#c34444']);
    expect(page.resolutionOwnerData().labels).toEqual(['Responsable no disponible']);fixture.destroy();
  });
  it('excludes owner groups without a trustworthy assignment date and exposes their count',()=>{
    const fixture=TestBed.createComponent(SupportDashboardPageComponent);fixture.detectChanges();const page=fixture.componentInstance;
    page['updateCharts']({...empty,tiempoPorResponsable:[
      {nombre:'Vanesa Prueba',tickets:2,horasPromedio:3.5,ticketsSinFechaAsignacion:0},
      {nombre:'Responsable no disponible',tickets:1,horasPromedio:null,ticketsSinFechaAsignacion:1}]});
    page.data.set({...empty,tiempoPorResponsable:[
      {nombre:'Vanesa Prueba',tickets:2,horasPromedio:3.5,ticketsSinFechaAsignacion:0},
      {nombre:'Responsable no disponible',tickets:1,horasPromedio:null,ticketsSinFechaAsignacion:1}]});
    expect(page.resolutionOwnerData().labels).toEqual(['Vanesa Prueba']);
    expect(page.missingOwnerAssignmentDates()).toBe(1);
    fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('Sin fecha fiable');
    expect(fixture.nativeElement.textContent).toContain('Responsable no disponible');
    fixture.destroy();
  });
});
