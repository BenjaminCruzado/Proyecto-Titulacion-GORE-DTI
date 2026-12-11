import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { SupportSlaApiService } from '../services/support-sla-api.service';
import { SupportAlertsPanelComponent } from './support-alerts-panel.component';

describe('SupportAlertsPanelComponent',()=>{
  const api={alerts:vi.fn()};
  const alert=(ticketId:number,tipo:string,titulo:string)=>({ticketId,codigoTicket:`TK-${ticketId}`,asunto:`Asunto privado ${ticketId}`,estado:'En Progreso',prioridad:'Alta',tipo,titulo,inicioReloj:'2026-12-10T10:00:00Z',horasTranscurridas:9,horasObjetivo:8,porcentajeUmbral:100});
  beforeEach(()=>{api.alerts.mockReset().mockReturnValue(of({ticketsConAlertas:4,alertas:[
    alert(1,'NUEVO_INGRESO','Pendiente'),alert(2,'NUEVO_INGRESO','Pendiente duplicado'),alert(2,'NUEVO_INGRESO','Pendiente repetido'),
    alert(3,'ASIGNACION_VENCIDA','Asignación vencida'),alert(4,'ASIGNACION_PREVENTIVA','Asignación preventiva'),
    alert(5,'SLA_PREVENTIVO','Resolución preventiva'),alert(6,'SLA_INCUMPLIDO','Resolución incumplida'),
  ]}));TestBed.configureTestingModule({imports:[SupportAlertsPanelComponent],providers:[provideRouter([]),{provide:SupportSlaApiService,useValue:api}]});});
  it('groups alert types, counts unique tickets and links each group to the matching table filter',()=>{
    const fixture=TestBed.createComponent(SupportAlertsPanelComponent);fixture.detectChanges();
    const rows=Array.from(fixture.nativeElement.querySelectorAll('a.alert-row')) as HTMLAnchorElement[];
    expect(rows).toHaveLength(5);
    expect(rows.map(row=>row.querySelector('strong')?.textContent)).toEqual([
      'Ticket nuevo pendiente de asignación','Plazo de asignación incumplido','SLA de asignación preventivo','SLA de resolución preventivo','SLA de resolución incumplido',
    ]);
    expect(rows.map(row=>row.querySelector('.alert-count')?.textContent?.replace(/\s+/g,' ').trim())).toEqual(['2 tickets','1 ticket','1 ticket','1 ticket','1 ticket']);
    expect(rows.map(row=>row.getAttribute('href'))).toEqual([
      '/mesa-soporte/tickets?alerta=NUEVO_INGRESO','/mesa-soporte/tickets?alerta=ASIGNACION_VENCIDA',
      '/mesa-soporte/tickets?alerta=ASIGNACION_PREVENTIVA','/mesa-soporte/tickets?alerta=SLA_PREVENTIVO',
      '/mesa-soporte/tickets?alerta=SLA_INCUMPLIDO',
    ]);
    const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('4 tickets con alertas');expect(text).toContain('independiente del período consultado');
    expect(text).not.toContain('TK-');expect(text).not.toContain('Asunto privado');expect(text).not.toContain('En Progreso');expect(text).not.toContain('horas');
    let selected='';fixture.componentInstance.filterSelected.subscribe(type=>selected=type);fixture.componentInstance.filterSelected.emit('SLA_INCUMPLIDO');expect(selected).toBe('SLA_INCUMPLIDO');
    fixture.destroy();
  });
  it('keeps all five alert types visible with a zero count when none are active',()=>{
    api.alerts.mockReturnValue(of({ticketsConAlertas:0,alertas:[]}));
    const fixture=TestBed.createComponent(SupportAlertsPanelComponent);fixture.detectChanges();
    const rows=Array.from(fixture.nativeElement.querySelectorAll('a.alert-row')) as HTMLAnchorElement[];
    expect(rows).toHaveLength(5);
    expect(rows.map(row=>row.querySelector('strong')?.textContent)).toEqual([
      'Ticket nuevo pendiente de asignación','Plazo de asignación incumplido','SLA de asignación preventivo','SLA de resolución preventivo','SLA de resolución incumplido',
    ]);
    expect(rows.every(row=>row.querySelector('.alert-count')?.textContent?.trim()==='0 tickets')).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('0 tickets con alertas');fixture.destroy();
  });
  it('announces each automatic 60-second refresh so the filtered table can refresh with the counts',()=>{
    vi.useFakeTimers();const fixture=TestBed.createComponent(SupportAlertsPanelComponent);fixture.detectChanges();let refreshes=0;
    fixture.componentInstance.refreshed.subscribe(()=>refreshes++);vi.advanceTimersByTime(60_000);
    expect(api.alerts).toHaveBeenCalledTimes(2);expect(refreshes).toBe(1);fixture.destroy();vi.useRealTimers();
  });
});
