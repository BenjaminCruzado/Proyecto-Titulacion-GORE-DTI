import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { SupportSlaApiService } from '../services/support-sla-api.service';
import { SupportSlaAudit, SupportSlaConfiguration, SupportSlaConfigurationUpdate } from '../models/support-sla.model';

type SlaAuditChange={key:string;label:string;anterior:string;nueva:string};
type ResolutionPriority=
  |{key:'Baja';formKey:'horasResolucionBaja';label:'Baja'}
  |{key:'Media';formKey:'horasResolucionMedia';label:'Media'}
  |{key:'Alta';formKey:'horasResolucionAlta';label:'Alta'}
  |{key:'Critica';formKey:'horasResolucionCritica';label:'Crítica'};

@Component({selector:'app-support-sla-configuration-page',standalone:true,imports:[CommonModule,DatePipe,FormsModule,RouterLink],template:`
<main class="sla-page">
  <a class="back-link" routerLink="/mesa-soporte/tickets"><span class="material-symbols-outlined" aria-hidden="true">arrow_back</span>Volver a tickets de soporte</a>
  <header class="page-header">
    <div><p class="eyebrow">Mesa de Soporte · Administración</p><h1>Configuración SLA</h1><p>Plazos medidos en horas corridas, 24/7. Los cambios se aplican inmediatamente a tickets abiertos sin reiniciar sus relojes.</p></div>
  </header>
  @if(error()){<p class="feedback error" role="alert">{{error()}}</p>}
  @if(notice()){<p class="feedback success" role="status">{{notice()}}</p>}
  @if(loading()){<p role="status">Cargando configuración…</p>}
  @else if(configuration();as config){
    <section class="configuration-card" aria-labelledby="sla-config-title">
      <form (ngSubmit)="save()">
        <header class="configuration-heading"><div><h2 id="sla-config-title">Parámetros de atención</h2><p>Valores vigentes para el cálculo de alertas.</p></div>
          @if(editing()){<div class="config-actions"><button class="secondary-action" type="button" (click)="cancelEdit()" [disabled]="saving()">Cancelar</button><button class="primary-action" type="submit" [disabled]="saving()||!form()||!valid(form()!)||!hasChanges(form()!)">{{saving()?'Guardando…':'Guardar cambios'}}</button></div>}
          @else{<button class="primary-action" type="button" (click)="beginEdit()">Modificar configuración</button>}
        </header>
        <div class="read-grid">
          <section class="read-section"><h3>Tiempo para asignación</h3><dl>
            <div><dt>Plazo máximo inicial</dt><dd>@if(editing()&&form();as value){<span class="inline-value"><input class="inline-edit-input" type="number" min="1" max="720" required [(ngModel)]="value.horasMaximasAsignacion" name="assignment"> horas</span>}@else{ {{config.horasMaximasAsignacion}} horas }</dd></div>
            <div><dt>Alerta preventiva</dt><dd>@if(editing()&&form();as value){<span class="inline-value"><input class="inline-edit-input" type="number" min="1" max="99" required [(ngModel)]="value.porcentajeAlertaPreventiva" name="warning">% del plazo</span>}@else{ {{config.porcentajeAlertaPreventiva}}% del plazo }</dd></div>
            <div><dt>Incumplimiento</dt><dd>100% del plazo</dd></div>
          </dl></section>
          <section class="read-section resolution-section"><h3>Tiempo de resolución por prioridad</h3><div class="table-wrap"><table><thead><tr><th>Prioridad</th><th>Plazo máximo</th><th>Alerta preventiva</th><th>Incumplimiento</th></tr></thead><tbody>
            @for(priority of priorities;track priority.key){<tr><th scope="row">{{priority.label}}</th><td>@if(editing()&&form();as value){<span class="inline-value"><input class="inline-edit-input" type="number" min="1" max="720" required [(ngModel)]="value[priority.formKey]" [name]="'resolution-'+priority.key"> horas</span>}@else{ {{config.horasMaximasResolucion[priority.key]}} horas }</td><td>@if(editing()&&form();as value){ {{value.porcentajeAlertaPreventiva}}% del plazo }@else{ {{config.porcentajeAlertaPreventiva}}% del plazo }</td><td>100% del plazo</td></tr>}
          </tbody></table></div><p>Los plazos se miden en horas corridas, 24/7.<br>Cambiar la prioridad no reinicia el reloj.</p></section>
        </div>
      </form>
    </section>
  }
  <section class="audit-card" aria-labelledby="audit-title">
    <header><div><h2 id="audit-title">Auditoría de cambios</h2><p>Historial de modificaciones de la configuración SLA.</p></div>
      <button class="secondary-action" type="button" (click)="toggleAudit()">{{auditOpen()?'Ocultar historial':'Ver historial de cambios'}}</button>
    </header>
    @if(auditOpen()){
      <div class="audit-content">
        @if(auditLoading()){<p role="status">Cargando auditoría…</p>}
        @else if(audit().length){<div class="table-wrap"><table class="audit-table"><thead><tr><th>Responsable</th><th>Fecha y hora</th><th>Configuración modificada</th><th>Valor anterior</th><th>Valor nuevo</th></tr></thead><tbody>
          @for(entry of audit();track entry.id){@for(change of changes(entry);track change.key){<tr><td>{{entry.funcionario}}</td><td><time>{{entry.fechaRegistro|date:'dd-MM-yyyy HH:mm'}}</time></td><td>{{change.label}}</td><td>{{change.anterior}}</td><td>{{change.nueva}}</td></tr>}}
        </tbody></table></div>}
        @else{<p class="audit-empty" role="status">Aún no se han realizado modificaciones en la configuración SLA</p>}
      </div>
    }
  </section>
</main>`,styles:[`
  :host{display:block}.sla-page{max-width:1100px;margin:0 auto;padding:2.4rem 2rem 3rem;color:var(--civic-ink)}.back-link{display:inline-flex;align-items:center;gap:.4rem;margin-bottom:1.4rem;color:var(--civic-cobalt);font-weight:600;text-decoration:none}.back-link:hover{text-decoration:underline}.page-header,.configuration-card,.audit-card{border:1px solid var(--civic-border);border-top:5px solid var(--civic-cobalt);border-radius:.8rem;background:#fff;box-shadow:0 2px 8px rgb(16 24 40 / 5%);padding:1.25rem 1.5rem;margin-bottom:1rem}.page-header{display:flex;justify-content:space-between;align-items:flex-start;gap:1rem}.page-header h1{margin:.15rem 0}.page-header p,.configuration-heading p,.audit-card header p{color:#566b7e}.eyebrow{text-transform:uppercase;letter-spacing:.06em;font-size:.75rem}.configuration-heading,.audit-card>header{display:flex;justify-content:space-between;align-items:center;gap:1rem}.configuration-heading{padding-bottom:1rem;border-bottom:1px solid #e0e7ed}.configuration-heading h2,.audit-card h2{font-size:1.1rem;margin:0}.configuration-heading p,.audit-card header p{font-size:.88rem;margin:.3rem 0 0}.config-actions{display:flex;justify-content:flex-end;gap:.55rem;flex-wrap:wrap}.read-grid,.edit-form{display:grid;grid-template-columns:1fr 1.5fr;gap:1.2rem;padding-top:1rem}.read-section,.config-section{display:grid;align-content:start;gap:.7rem}.read-section h3,.config-section h3{font-size:1rem;margin:0;color:#164d70}.read-section dl{margin:0;display:grid;gap:.55rem}.read-section dl div{display:flex;justify-content:space-between;gap:1rem;padding:.65rem .75rem;background:#f5f8fb;border-radius:.45rem}.read-section dt{color:#53677a}.read-section dd{margin:0;font-weight:700;text-align:right}.inline-value{display:inline-flex;align-items:center;justify-content:flex-end;gap:.25rem;white-space:nowrap}.inline-edit-input{box-sizing:border-box;width:76px;padding:.35rem .45rem;border:1px solid #b8c7d3;border-radius:.35rem;background:#fff;color:var(--civic-ink);font:inherit;font-weight:600;text-align:right}.inline-edit-input:focus{outline:2px solid rgb(37 99 235 / 22%);border-color:var(--civic-cobalt)}.inline-edit-input[type=number]{appearance:textfield;-moz-appearance:textfield}.inline-edit-input[type=number]::-webkit-inner-spin-button,.inline-edit-input[type=number]::-webkit-outer-spin-button{-webkit-appearance:none;margin:0}.table-wrap{overflow-x:auto}.read-section table,.audit-table{width:100%;border-collapse:collapse;font-size:.88rem}.read-section th,.read-section td,.audit-table th,.audit-table td{padding:.65rem .55rem;border-bottom:1px solid #e0e7ed;text-align:left;vertical-align:top}.read-section thead th,.audit-table thead th{background:#f2f6f9;color:#40586c;font-weight:700}.read-section tbody th{font-weight:600}.read-section p,.config-section p{font-size:.87rem;color:#586b7c;margin:.2rem 0}.updated-at{font-size:.82rem;color:#586b7c;margin:1rem 0 0}.config-section label{display:flex;align-items:center;justify-content:space-between;gap:1rem}.config-section input{width:110px;padding:.55rem;border:1px solid #b8c7d3;border-radius:.4rem}.form-actions{grid-column:1/-1;display:flex;align-items:center;gap:.75rem;border-top:1px solid #e0e7ed;padding-top:1rem}.audit-card>header{margin-bottom:.25rem}.audit-content{display:grid;justify-items:start;gap:.75rem;padding-top:.75rem}.audit-table{min-width:720px}.audit-table td:first-child{font-weight:600}.audit-refresh{justify-self:end}.audit-empty{width:100%;margin:.25rem 0;padding:.85rem 1rem;border-radius:.5rem;background:#f5f8fb;color:#53677a}.feedback{padding:.75rem 1rem;border-radius:.5rem}.error{background:#fff0f0;color:#922}.success{background:#edf8f1;color:#17643b}.primary-action,.secondary-action{padding:.55rem .9rem;border-radius:.45rem;border:1px solid var(--civic-cobalt);font:inherit;font-weight:600;cursor:pointer}.primary-action{background:var(--civic-cobalt);color:#fff}.secondary-action{background:#fff;color:var(--civic-cobalt)}button:disabled{opacity:.55;cursor:not-allowed}@media(max-width:700px){.sla-page{padding:2rem .7rem 3rem}.page-header,.configuration-heading,.audit-card>header{align-items:flex-start;flex-direction:column}.read-grid,.edit-form{grid-template-columns:1fr}.form-actions{grid-column:auto;align-items:flex-start;flex-direction:column}.read-section dl div{align-items:flex-start;flex-direction:column}.read-section dd{text-align:left}}
` ]})
export class SupportSlaConfigurationPageComponent implements OnInit {
  private readonly api=inject(SupportSlaApiService);
  readonly priorities:ResolutionPriority[]=[
    {key:'Baja',formKey:'horasResolucionBaja',label:'Baja'},{key:'Media',formKey:'horasResolucionMedia',label:'Media'},{key:'Alta',formKey:'horasResolucionAlta',label:'Alta'},{key:'Critica',formKey:'horasResolucionCritica',label:'Crítica'},
  ];
  readonly configuration=signal<SupportSlaConfiguration|null>(null);readonly form=signal<SupportSlaConfigurationUpdate|null>(null);
  readonly audit=signal<SupportSlaAudit[]>([]);readonly auditOpen=signal(false);readonly editing=signal(false);
  readonly loading=signal(true);readonly saving=signal(false);readonly auditLoading=signal(false);readonly error=signal('');readonly notice=signal('');
  ngOnInit():void{this.load();}
  load():void{this.loading.set(true);this.api.configuration().subscribe({next:value=>{this.configuration.set(value);this.setForm(value);this.loading.set(false);},error:()=>{this.error.set('No se pudo cargar la configuración SLA.');this.loading.set(false);}});}
  private setForm(value:SupportSlaConfiguration):void{this.form.set({horasMaximasAsignacion:value.horasMaximasAsignacion,porcentajeAlertaPreventiva:value.porcentajeAlertaPreventiva,horasResolucionBaja:value.horasMaximasResolucion.Baja,horasResolucionMedia:value.horasMaximasResolucion.Media,horasResolucionAlta:value.horasMaximasResolucion.Alta,horasResolucionCritica:value.horasMaximasResolucion.Critica});}
  beginEdit():void{const value=this.configuration();if(!value||this.saving())return;this.setForm(value);this.editing.set(true);this.error.set('');this.notice.set('');}
  cancelEdit():void{const value=this.configuration();if(value)this.setForm(value);this.editing.set(false);this.error.set('');this.notice.set('');}
  toggleAudit():void{const open=!this.auditOpen();this.auditOpen.set(open);if(open)this.loadAudit();}
  loadAudit():void{if(!this.auditOpen()||this.auditLoading())return;this.auditLoading.set(true);this.api.history().subscribe({next:items=>{this.audit.set(items);this.auditLoading.set(false);},error:()=>this.auditLoading.set(false)});}
  changes(entry:SupportSlaAudit):SlaAuditChange[]{
    const changes:SlaAuditChange[]=[];
    const add=(key:string,label:string,before:number,after:number,suffix:string)=>{if(before!==after)changes.push({key,label,anterior:`${before}${suffix}`,nueva:`${after}${suffix}`});};
    add('assignment','Plazo máximo de asignación',entry.anterior.horasMaximasAsignacion,entry.nueva.horasMaximasAsignacion,' h');
    add('warning','Umbral preventivo global',entry.anterior.porcentajeAlertaPreventiva,entry.nueva.porcentajeAlertaPreventiva,'%');
    for(const [key,label] of [['Baja','Baja'],['Media','Media'],['Alta','Alta'],['Critica','Crítica']] as const)add(`resolution-${key}`,`Plazo de resolución · ${label}`,entry.anterior.horasMaximasResolucion[key],entry.nueva.horasMaximasResolucion[key],' h');
    return changes;
  }
  valid(v:SupportSlaConfigurationUpdate):boolean{return Number.isInteger(v.horasMaximasAsignacion)&&v.horasMaximasAsignacion>=1&&v.horasMaximasAsignacion<=720&&Number.isInteger(v.porcentajeAlertaPreventiva)&&v.porcentajeAlertaPreventiva>=1&&v.porcentajeAlertaPreventiva<=99&&[v.horasResolucionBaja,v.horasResolucionMedia,v.horasResolucionAlta,v.horasResolucionCritica].every(n=>Number.isInteger(n)&&n>=1&&n<=720);}
  hasChanges(value:SupportSlaConfigurationUpdate):boolean{const current=this.configuration();return !!current&&(value.horasMaximasAsignacion!==current.horasMaximasAsignacion||value.porcentajeAlertaPreventiva!==current.porcentajeAlertaPreventiva||value.horasResolucionBaja!==current.horasMaximasResolucion.Baja||value.horasResolucionMedia!==current.horasMaximasResolucion.Media||value.horasResolucionAlta!==current.horasMaximasResolucion.Alta||value.horasResolucionCritica!==current.horasMaximasResolucion.Critica);}
  save():void{const value=this.form();if(!value||!this.valid(value)||this.saving())return;this.saving.set(true);this.error.set('');this.notice.set('');this.api.update(value).subscribe({next:config=>{this.configuration.set(config);this.setForm(config);this.editing.set(false);this.notice.set('Configuración actualizada. Los SLA de tickets abiertos se recalcularon sin reiniciar los relojes.');this.saving.set(false);if(this.auditOpen())this.loadAudit();},error:(e:unknown)=>{const detail=e instanceof HttpErrorResponse?(e.error?.detail??e.error?.message):null;this.error.set(typeof detail==='string'?detail:'No fue posible guardar la configuración SLA.');this.saving.set(false);}});}
}
