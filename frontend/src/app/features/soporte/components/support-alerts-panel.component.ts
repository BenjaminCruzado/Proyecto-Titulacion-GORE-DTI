import { Component, DestroyRef, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { SupportAlertSummary, SupportAlertType } from '../models/support-sla.model';
import { SupportSlaApiService } from '../services/support-sla-api.service';

const ALERT_ORDER:SupportAlertType[]=['NUEVO_INGRESO','ASIGNACION_PREVENTIVA','ASIGNACION_VENCIDA','SLA_PREVENTIVO','SLA_INCUMPLIDO'];

@Component({selector:'app-support-alerts-panel',standalone:true,imports:[RouterLink],template:`
  <section class="alerts-panel" aria-label="Alertas de atención">
    @if(error()){<p class="alert-error" role="alert">{{error()}}</p>}
    @else if(!summary()){<p class="alerts-loading" role="status">Cargando alertas…</p>}
    @else if(groups().length||reviewVisible()){<div class="alerts-list">@for(group of groups();track group.type){
      <a class="alert-row" [attr.data-type]="group.type" [attr.data-active]="group.count>0" [routerLink]="['/mesa-soporte/tickets']" [queryParams]="{alerta:group.type}" [attr.aria-label]="group.title+': '+group.count+' tickets'" (click)="filterSelected.emit(group.type)">
        <span class="alert-icon material-symbols-outlined" aria-hidden="true">{{icon(group.type)}}</span><strong>{{group.title}}</strong><span class="alert-count">{{group.count}}</span>
      </a>
    }@if(reviewVisible()){<button class="alert-row review-alert-row" type="button" [disabled]="reviewCount()===0" [attr.data-active]="reviewCount()>0" [attr.aria-label]="reviewCount()>0?'Abrir correos por revisar':'No hay correos por revisar'" (click)="reviewSelected.emit()"><span class="alert-icon material-symbols-outlined" aria-hidden="true">mark_email_unread</span><strong>Correos por revisar</strong><span class="alert-count">{{reviewCount()}}</span></button>}</div>}
    @else{<p class="alerts-empty" role="status">No hay alertas activas.</p>}
  </section>`,styles:[`
    :host{display:block;margin:0 auto 1.1rem;max-width:1480px}.alerts-panel{color:var(--civic-ink)}
    .alerts-list{display:grid;grid-template-columns:repeat(6,minmax(0,1fr));gap:.5rem}.alert-row{display:flex;align-items:center;gap:.45rem;min-width:0;padding:.65rem .55rem;border:1px solid #dce4eb;border-left:4px solid #e0a33a;border-radius:.55rem;background:#fff;color:inherit;text-decoration:none}.alert-row[data-type*=VENCIDA],.alert-row[data-type*=INCUMPLIDO]{border-left-color:#bd4545}.alert-row[data-type=NUEVO_INGRESO]{border-left-color:#2c78a8}.alert-row:hover,.alert-row:focus-visible{background:#f5f8fb;outline:2px solid #8bb9d2}.alert-row[data-active=true][data-type=NUEVO_INGRESO]{background:#eef7fc}.alert-row[data-active=true][data-type=ASIGNACION_PREVENTIVA],.alert-row[data-active=true][data-type=SLA_PREVENTIVO]{background:#fff8e8}.alert-row[data-active=true][data-type=ASIGNACION_VENCIDA],.alert-row[data-active=true][data-type=SLA_INCUMPLIDO]{background:#fff1f1}.alert-icon{flex:none;color:#b67917}.alert-row[data-type*=VENCIDA] .alert-icon,.alert-row[data-type*=INCUMPLIDO] .alert-icon{color:#ad3636}.alert-row strong{flex:1;min-width:0;font-size:.82rem;line-height:1.25}.alert-count{flex:none;border-radius:99px;background:#edf3f8;color:#164d70;padding:.3rem .45rem;font-size:.74rem;font-weight:700;white-space:nowrap}.alerts-empty,.alerts-loading{margin:.25rem 0;color:#53677a}.alert-error{color:#9c2525}.review-alert-row{width:100%;background:#fff;text-align:left;font:inherit;cursor:pointer;border-left-color:#7755a6}.review-alert-row[data-active=true]{background:#f6f0fb}.review-alert-row .alert-icon{color:#7755a6}.review-alert-row:disabled{opacity:.7;cursor:not-allowed}@media(max-width:1200px){.alerts-list{grid-template-columns:repeat(3,minmax(0,1fr))}}@media(max-width:700px){.alerts-list{grid-template-columns:repeat(2,minmax(0,1fr))}}@media(max-width:520px){.alert-row{gap:.5rem;padding:.65rem}.alert-row strong{font-size:.84rem}}
  `]})
export class SupportAlertsPanelComponent implements OnInit {
  private readonly api=inject(SupportSlaApiService);private readonly destroyRef=inject(DestroyRef);
  readonly refreshed=output<void>();readonly filterSelected=output<SupportAlertType>();
  readonly reviewSelected=output<void>();readonly reviewCount=input(0);readonly reviewVisible=input(false);
  readonly summary=signal<SupportAlertSummary|null>(null);readonly error=signal('');
  readonly groups=computed(()=>{
    const alerts=this.summary()?.alertas??[];
    return ALERT_ORDER.map(type=>{
      const ticketIds=new Set(alerts.filter(alert=>alert.tipo===type).map(alert=>alert.ticketId));
      const titles:Record<SupportAlertType,string>={NUEVO_INGRESO:'Nuevos tickets',ASIGNACION_PREVENTIVA:'Asignación preventiva',ASIGNACION_VENCIDA:'Asignación incumplida',SLA_PREVENTIVO:'Resolución preventiva',SLA_INCUMPLIDO:'Resolución incumplida'};
      return {type,title:titles[type],count:ticketIds.size};
    });
  });
  ngOnInit():void{this.refresh();interval(60_000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(()=>this.refresh(true));}
  refresh(notifyParent=false):void{this.error.set('');this.api.alerts().subscribe({next:value=>{this.summary.set(value);if(notifyParent)this.refreshed.emit();},error:()=>this.error.set('No se pudieron actualizar las alertas.')});}
  icon(type:SupportAlertType):string{return type==='NUEVO_INGRESO'?'fiber_new':type.includes('VENCIDA')||type.includes('INCUMPLIDO')?'error':'schedule';}
}
