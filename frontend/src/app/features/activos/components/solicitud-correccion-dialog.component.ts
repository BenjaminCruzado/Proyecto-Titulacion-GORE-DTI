import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { AsignacionVigente } from '../models/asignacion.model';
import { CorreccionApiService } from '../services/correccion-api.service';

@Component({selector:'app-solicitud-correccion-dialog',standalone:true,imports:[CommonModule,FormsModule],
  template:`<div class="veil" role="presentation" (click)="cancelar()"><section class="panel" role="dialog" aria-modal="true" aria-labelledby="correction-title" (click)="$event.stopPropagation()">
    <header><div><p class="eyebrow">Corrección administrativa</p><h2 id="correction-title">Solicitar corrección de asignación</h2></div><button type="button" class="close" (click)="cancelar()" aria-label="Cerrar">×</button></header>
    <dl><dt>Activo</dt><dd>{{asignacion?.tipoEquipo}} · {{asignacion?.marca}} {{asignacion?.modelo}} · {{asignacion?.numeroSerie || asignacion?.identificadorVisual || ('ID '+asignacion?.idActivo)}}</dd><dt>Funcionario</dt><dd>{{asignacion?.funcionario}} · {{asignacion?.rut}}</dd></dl>
    <label>Motivo obligatorio<textarea rows="4" maxlength="2000" required [(ngModel)]="motivo" name="motivo" placeholder="Explica por qué la asignación fue registrada por error"></textarea></label>
    @if(error()){<p class="error" role="alert">{{error()}}</p>}<footer><button type="button" class="secondary" (click)="cancelar()" [disabled]="guardando()">Cancelar</button><button type="button" class="primary" (click)="guardar()" [disabled]="guardando()||!motivo.trim()">{{guardando()?'Enviando…':'Enviar solicitud'}}</button></footer>
  </section></div>`,
  styles:[`.veil{position:fixed;z-index:1200;inset:0;display:grid;place-items:center;padding:1rem;background:#0f172a88}.panel{width:min(620px,100%);padding:1.2rem;border:1px solid var(--civic-border);border-radius:.85rem;background:#fff;box-shadow:0 20px 60px #0f172a44;color:var(--civic-ink)}header,footer{display:flex;align-items:center;justify-content:space-between;gap:.75rem}h2{margin:.1rem 0;color:var(--civic-navy)}.eyebrow{margin:0;color:var(--civic-cobalt);font-size:.72rem;font-weight:700;text-transform:uppercase;letter-spacing:.08em}.close{border:0;background:#f2f5fa;font-size:1.4rem;cursor:pointer}dl{display:grid;grid-template-columns:8rem 1fr;gap:.4rem;padding:.8rem;background:#f8faff;border:1px solid var(--civic-border);border-radius:.55rem}dt{color:#667085}dd{margin:0;font-weight:600}label{display:grid;gap:.4rem;font-weight:650}textarea{padding:.6rem;border:1px solid #cbd5e1;border-radius:.45rem;font:inherit;resize:vertical}footer{justify-content:flex-end;margin-top:1rem}.primary,.secondary{padding:.55rem .8rem;border:1px solid var(--civic-cobalt);border-radius:.45rem;font:inherit;font-weight:650;cursor:pointer}.primary{background:var(--civic-cobalt);color:#fff}.secondary{background:#fff;color:var(--civic-cobalt)}button:disabled{opacity:.6}.error{color:#b42318}`]})
export class SolicitudCorreccionDialogComponent {
  @Input({required:true}) asignacion!:AsignacionVigente;
  @Output() cancelado=new EventEmitter<void>(); @Output() creada=new EventEmitter<void>();
  private readonly api=inject(CorreccionApiService); readonly guardando=signal(false); readonly error=signal(''); motivo='';
  cancelar():void{if(!this.guardando())this.cancelado.emit();}
  guardar():void{const value=this.motivo.trim();if(!value){this.error.set('Escribe el motivo de la corrección.');return;}this.guardando.set(true);this.error.set('');this.api.solicitar(this.asignacion.idAsignacion,value).subscribe({next:()=>{this.guardando.set(false);this.creada.emit();},error:(e:unknown)=>{this.guardando.set(false);const response=e instanceof HttpErrorResponse;this.error.set(response?(e.error?.detail||e.error?.message||'No se pudo crear la solicitud.'): 'No se pudo crear la solicitud.');}});}
}
