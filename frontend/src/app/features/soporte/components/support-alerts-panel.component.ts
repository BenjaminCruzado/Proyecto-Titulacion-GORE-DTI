import { Component, DestroyRef, OnInit, computed, inject, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { SupportAlertSummary, SupportAlertType, supportAlertLabel } from '../models/support-sla.model';
import { SupportSlaApiService } from '../services/support-sla-api.service';

const ALERT_ORDER:SupportAlertType[]=['NUEVO_INGRESO','ASIGNACION_VENCIDA','ASIGNACION_PREVENTIVA','SLA_PREVENTIVO','SLA_INCUMPLIDO'];

@Component({selector:'app-support-alerts-panel',standalone:true,imports:[RouterLink],template:`
  <section class="alerts-panel" aria-labelledby="support-alerts-heading">
    <header><div><p class="eyebrow">Estado actual · independiente del período consultado</p><h2 id="support-alerts-heading">Alertas de atención</h2></div><span class="alerts-total">{{summary()?.ticketsConAlertas ?? 0}} {{summary()?.ticketsConAlertas===1?'ticket':'tickets'}} con alertas</span></header>
    @if(error()){<p class="alert-error" role="alert">{{error()}}</p>}
    @else if(!summary()){<p class="alerts-loading" role="status">Cargando alertas…</p>}
    @else if(groups().length){<div class="alerts-list">@for(group of groups();track group.type){
      <a class="alert-row" [attr.data-type]="group.type" [routerLink]="['/mesa-soporte/tickets']" [queryParams]="{alerta:group.type}" [attr.aria-label]="group.title+': '+group.count+' tickets'" (click)="filterSelected.emit(group.type)">
        <span class="alert-icon material-symbols-outlined" aria-hidden="true">{{icon(group.type)}}</span><strong>{{group.title}}</strong><span class="alert-count">{{group.count}} {{group.count===1?'ticket':'tickets'}}</span><span class="material-symbols-outlined alert-open" aria-hidden="true">arrow_forward</span>
      </a>
    }</div>}
    @else{<p class="alerts-empty" role="status">No hay alertas activas.</p>}
  </section>`,styles:[`
    :host{display:block;margin:0 auto 1.1rem;max-width:1480px}.alerts-panel{border:1px solid var(--civic-border);border-radius:.8rem;background:#fff;padding:1rem 1.25rem;box-shadow:0 2px 8px rgb(16 24 40 / 4%);color:var(--civic-ink)}
    header{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin-bottom:.8rem}h2{margin:.15rem 0;font-size:1.2rem}.eyebrow{margin:0;color:#5a6b7b;font-size:.74rem;text-transform:uppercase;letter-spacing:.06em}.alerts-total{border-radius:99px;background:#edf3f8;color:#164d70;padding:.35rem .7rem;font-size:.82rem;font-weight:700}.alerts-list{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,320px),1fr));gap:.5rem}.alert-row{display:flex;align-items:center;gap:.7rem;min-width:0;padding:.75rem .85rem;border:1px solid #dce4eb;border-left:4px solid #e0a33a;border-radius:.55rem;color:inherit;text-decoration:none}.alert-row[data-type*=VENCIDA],.alert-row[data-type*=INCUMPLIDO]{border-left-color:#bd4545}.alert-row[data-type=NUEVO_INGRESO]{border-left-color:#2c78a8}.alert-row:hover,.alert-row:focus-visible{background:#f5f8fb;outline:2px solid #8bb9d2}.alert-icon{color:#b67917}.alert-row[data-type*=VENCIDA] .alert-icon,.alert-row[data-type*=INCUMPLIDO] .alert-icon{color:#ad3636}.alert-row strong{flex:1;min-width:0;font-size:.91rem}.alert-count{flex:none;border-radius:99px;background:#edf3f8;color:#164d70;padding:.3rem .6rem;font-size:.8rem;font-weight:700;white-space:nowrap}.alert-open{color:#5f7890;font-size:1.15rem}.alerts-empty,.alerts-loading{margin:.25rem 0;color:#53677a}.alert-error{color:#9c2525}@media(max-width:520px){.alerts-panel{padding:.8rem}.alerts-total{font-size:.72rem}.alert-row{gap:.5rem;padding:.65rem}.alert-row strong{font-size:.84rem}}
  `]})
export class SupportAlertsPanelComponent implements OnInit {
  private readonly api=inject(SupportSlaApiService);private readonly destroyRef=inject(DestroyRef);
  readonly refreshed=output<void>();readonly filterSelected=output<SupportAlertType>();
  readonly summary=signal<SupportAlertSummary|null>(null);readonly error=signal('');
  readonly groups=computed(()=>{
    const alerts=this.summary()?.alertas??[];
    return ALERT_ORDER.map(type=>{
      const ticketIds=new Set(alerts.filter(alert=>alert.tipo===type).map(alert=>alert.ticketId));
      return {type,title:supportAlertLabel(type),count:ticketIds.size};
    });
  });
  ngOnInit():void{this.refresh();interval(60_000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(()=>this.refresh(true));}
  refresh(notifyParent=false):void{this.error.set('');this.api.alerts().subscribe({next:value=>{this.summary.set(value);if(notifyParent)this.refreshed.emit();},error:()=>this.error.set('No se pudieron actualizar las alertas.')});}
  icon(type:SupportAlertType):string{return type==='NUEVO_INGRESO'?'fiber_new':type.includes('VENCIDA')||type.includes('INCUMPLIDO')?'error':'schedule';}
}
