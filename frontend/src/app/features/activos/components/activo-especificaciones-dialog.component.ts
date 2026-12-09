import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ActivoAsignado, DetalleComputador } from '../../funcionarios/models/funcionario.model';

@Component({
  selector: 'app-activo-especificaciones-dialog',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <div class="spec-overlay" role="presentation" (click)="cerrar.emit()">
      <section class="spec-dialog" role="dialog" aria-modal="true" aria-labelledby="asset-spec-title" (click)="$event.stopPropagation()">
        <header class="spec-dialog-header">
          <div class="asset-heading-copy">
            <h2 id="asset-spec-title">{{ activo.tipoEquipo }}</h2>
            <p class="asset-model">{{ activo.marca }} {{ activo.modelo }}</p>
            <div class="asset-identifiers">
              @if (activo.identificadorVisual) { <span>{{ activo.identificadorVisual }}</span> }
            </div>
            @if (activo.numeroSerie) { <p class="asset-serial">S/N: {{ activo.numeroSerie }}</p> }
          </div>
          <div class="asset-heading-actions">
            <div class="asset-location-row">
              <span class="asset-location"><span class="material-symbols-outlined" aria-hidden="true">location_on</span>{{ ubicacion || 'Stock operativo' }}</span>
              <button type="button" class="modal-close-icon" aria-label="Cerrar especificaciones" (click)="cerrar.emit()">×</button>
            </div>
            <div class="asset-admin-summary">
              @if (activo.fechaIngreso) { <span>Ingreso: {{ activo.fechaIngreso | date:'yyyy-MM-dd' }}</span> }
              @if (activo.fechaEntrega) { <span>Entrega: {{ activo.fechaEntrega | date:'yyyy-MM-dd HH:mm' }}</span> }
            </div>
          </div>
          @if (ultimaObservacion) { <p class="asset-observation" [title]="ultimaObservacion"><strong>Última observación:</strong> {{ ultimaObservacion }}</p> }
        </header>
        <div class="spec-dialog-body">
          @if (activo.detalleComputador; as detalle) {
            <div class="spec-panel">
              <h3>Especificaciones técnicas</h3>
              <div class="spec-grid technical-specs">
                @if (sistemaOperativoTexto(detalle); as so) { <div class="spec-item technical-os"><dt>Sistema operativo</dt><dd>{{ so }}</dd></div> }
                @if (detalle.antivirus) { <div class="spec-item technical-antivirus"><dt>Antivirus</dt><dd>{{ detalle.antivirus }}</dd></div> }
                @if (procesadorTexto(detalle); as procesador) { <div class="spec-item technical-processor"><dt>Procesador</dt><dd>{{ procesador }}</dd></div> }
                @if (detalle.memoriaRamGb !== null) { <div class="spec-item technical-ram"><dt>Memoria RAM</dt><dd>{{ detalle.memoriaRamGb }} GB</dd></div> }
                @if (detalle.almacenamientoDisco !== null) { <div class="spec-item technical-storage"><dt>Almacenamiento</dt><dd>{{ detalle.almacenamientoDisco }} GB</dd></div> }
              </div>
            </div>
          } @else if (activo.requiereDetalleComputador) {
            <p class="missing-detail">No hay detalle de computador registrado para este activo.</p>
          }
          @if (activo.interfacesRed.length) {
            <div class="spec-panel network-panel">
              <h3>Interfaces de red</h3>
              <div class="interface-list">
                @for (interfaz of interfacesOrdenadas(activo.interfacesRed); track $index) {
                  <div class="interface-row">
                    <strong>{{ interfaz.tipoInterfaz }}</strong>
                    <div class="interface-addresses">
                      @if (interfaz.direccionMac) { <span><b>MAC:</b> <code>{{ interfaz.direccionMac }}</code></span> }
                      @if (interfaz.direccionIp) { <span><b>IP:</b> <code>{{ interfaz.direccionIp }}</code></span> }
                    </div>
                  </div>
                }
              </div>
            </div>
          }
        </div>
        @if (puedeEditar) {
          <footer class="spec-dialog-footer">
            <a class="spec-primary" [routerLink]="['/activos']" [queryParams]="{editar: activo.idActivo}">Editar información técnica</a>
          </footer>
        }
      </section>
    </div>
  `,
  styles: [`
    .spec-overlay{position:fixed;inset:0;z-index:1200;display:grid;place-items:center;padding:1rem;background:rgb(11 28 48 / 58%)}
    .spec-dialog{display:flex;flex-direction:column;width:100%;max-width:620px;max-height:90vh;overflow:hidden;border:1px solid var(--civic-border);border-radius:.9rem;background:#fff;box-shadow:0 20px 40px rgb(15 23 42 / 20%)}
    .spec-dialog-header{display:grid;grid-template-columns:minmax(0,1fr) auto;align-items:start;gap:.12rem 1rem;padding:.85rem 1rem;border-bottom:1px solid #e2e8f0}
    .spec-dialog-header h2{margin:0;color:var(--civic-navy);font-size:1.4rem;line-height:1.2}.asset-heading-copy{grid-column:1;grid-row:1;display:flex;min-width:0;flex-direction:column;gap:0}.asset-model{margin:0 0 .35rem!important;color:#475569!important;font-size:1rem;font-weight:600;line-height:1.25}.asset-identifiers{align-self:flex-start;color:#64748b;font-size:.72rem;line-height:1.25}.asset-serial{margin:.08rem 0 0!important;color:#64748b!important;font-size:.72rem;font-weight:400!important;line-height:1.25}.asset-heading-actions{grid-column:2;grid-row:1;display:flex;min-width:max-content;flex-direction:column;align-items:stretch;gap:0}.asset-location-row{display:flex;align-items:flex-start;justify-content:flex-end;gap:.3rem}.asset-heading-actions .modal-close-icon{flex:0 0 32px;margin:0}.asset-admin-summary{display:flex;flex-direction:column;align-items:flex-start;gap:.15rem;margin:1.35rem 2.3rem 0 0;padding:0;color:#64748b;font-size:.76rem;line-height:1.25}.asset-observation{grid-column:1/-1;grid-row:2;margin:.45rem 0 0!important;color:#334155!important;font-size:.82rem;font-weight:400!important;line-height:1.25;overflow-wrap:anywhere}.asset-observation strong{color:#0f172a}.asset-location{display:inline-flex;flex:0 0 auto;align-items:center;gap:.2rem;margin:.15rem 0 0;padding:.25rem .4rem;border:1px solid #bfdbfe;border-radius:999px;background:#eff6ff;color:#1d4ed8;font-size:.68rem;font-weight:650;line-height:1.2;white-space:nowrap}.asset-location .material-symbols-outlined{flex:0 0 auto;font-size:.9rem}
    .asset-identifiers{display:flex;flex-wrap:wrap;gap:.35rem 1rem;color:#64748b;font-size:.82rem}.spec-dialog-body{overflow-y:auto;padding:.75rem 1rem}
    .spec-panel{margin-top:.65rem;padding:14px 16px;border:1px solid #e2e8f0;border-radius:10px;background:#f8fafc}.spec-dialog-body h3{margin:0 0 .55rem;color:var(--civic-navy);font-size:.9rem}
    .spec-grid{display:grid;gap:12px 16px;margin:0}.technical-specs{grid-template-columns:repeat(3,minmax(0,1fr))}.technical-os{grid-column:1;grid-row:1}.technical-antivirus{grid-column:2;grid-row:1}.technical-processor{grid-column:1;grid-row:2}.technical-ram{grid-column:2;grid-row:2}.technical-storage{grid-column:3;grid-row:2}
    .spec-item{min-width:0}.spec-item dt{margin-bottom:2px;color:#64748b;font-size:11.5px}.spec-item dd{margin:0;color:#0f172a;font-size:13.5px;font-weight:600;overflow-wrap:anywhere}
    .spec-dialog-footer{display:flex;justify-content:flex-end;gap:.6rem;padding:.75rem 1rem;border-top:1px solid #e2e8f0}.interface-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.4rem 1rem}
    .interface-row{display:flex;align-items:flex-start;flex-direction:column;gap:.25rem;padding:.45rem 0;border-top:1px solid #e2e8f0}.interface-row>strong{color:#1e293b;font-size:.82rem}
    .interface-addresses{display:flex;flex-wrap:wrap;gap:.25rem 1rem;min-width:0;margin-left:0;color:#64748b;font-size:.76rem}.interface-addresses>span{display:inline-flex;align-items:center;gap:8px}
    .interface-addresses code{color:#334155;font-family:ui-monospace,SFMono-Regular,Consolas,monospace;font-size:.75rem}.spec-secondary,.spec-primary{box-sizing:border-box;display:inline-flex;min-height:40px;align-items:center;justify-content:center;padding:0 .85rem;border:1px solid #ccd6e4;border-radius:.5rem;background:#fff;color:#34445c;font:inherit;font-weight:650;text-decoration:none;cursor:pointer}
    .spec-primary{border-color:var(--civic-cobalt);background:var(--civic-cobalt);color:#fff}.spec-primary:hover{border-color:var(--civic-cobalt-hover);background:var(--civic-cobalt-hover)}.missing-detail{margin:.5rem 0;color:#64748b;font-size:.85rem}
    @media(max-width:650px){.spec-dialog-header{grid-template-columns:minmax(0,1fr) auto;padding:1rem}.asset-heading-copy{grid-column:1;grid-row:1}.asset-heading-actions{grid-column:2;grid-row:1}.asset-admin-summary{margin:1.35rem 2.3rem 0 0;gap:.2rem}.asset-location{font-size:.64rem}.asset-observation{grid-row:2}.spec-dialog-body{padding:.25rem 1rem 1rem}.spec-dialog-footer{flex-wrap:wrap;padding:.8rem 1rem}.spec-grid,.interface-list{grid-template-columns:1fr}.technical-os,.technical-antivirus,.technical-processor,.technical-ram,.technical-storage{grid-column:1;grid-row:auto}.interface-row{align-items:flex-start;flex-direction:column}.interface-addresses{margin-left:0}}
  `],
})
export class ActivoEspecificacionesDialogComponent {
  @Input({ required: true }) activo!: ActivoAsignado;
  @Input() puedeEditar = false;
  @Input() ubicacion = '';
  @Input() ultimaObservacion: string | null = null;
  @Output() cerrar = new EventEmitter<void>();

  interfacesOrdenadas(interfaces: ActivoAsignado['interfacesRed']): ActivoAsignado['interfacesRed'] {
    const prioridad = (tipo: string): number => /wi[\s-]?fi/i.test(tipo) ? 0 : /ethernet/i.test(tipo) ? 1 : 2;
    return [...interfaces].sort((a, b) => prioridad(a.tipoInterfaz) - prioridad(b.tipoInterfaz));
  }

  procesadorTexto(detalle: DetalleComputador): string {
    return [detalle.marcaProcesador, detalle.modeloFamiliaProcesador, detalle.modeloEspecificoProcesador]
      .map(parte => parte?.trim()).filter((parte): parte is string => Boolean(parte)).join(' ');
  }
  sistemaOperativoTexto(detalle: DetalleComputador): string {
    return [detalle.sistemaOperativo, detalle.versionSo]
      .map(parte => parte?.trim()).filter((parte): parte is string => Boolean(parte)).join(' ');
  }

}
