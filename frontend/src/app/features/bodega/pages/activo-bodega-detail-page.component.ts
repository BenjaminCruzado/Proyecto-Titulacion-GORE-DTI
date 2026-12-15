import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { OperacionBodegaDialogComponent } from '../components/operacion-bodega-dialog.component';
import { ActivoBodegaDetalle, CatalogosBodega, OperacionBodega } from '../models/bodega.model';
import { BodegaApiService } from '../services/bodega-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { AsignacionApiService } from '../../activos/services/asignacion-api.service';
import { AsignacionVigente } from '../../activos/models/asignacion.model';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';

@Component({
  selector: 'app-activo-bodega-detail-page',
  standalone: true,
  imports: [CommonModule, RouterLink, OperacionBodegaDialogComponent],
  templateUrl: './activo-bodega-detail-page.component.html',
  styleUrl: './activo-bodega-detail-page.component.scss',
})
export class ActivoBodegaDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(BodegaApiService);
  private readonly auth = inject(AuthService);
  private readonly asignacionApi = inject(AsignacionApiService);
  private readonly funcionarioApi = inject(FuncionarioApiService);
  readonly id = Number(this.route.snapshot.paramMap.get('id'));
  readonly detalle = signal<ActivoBodegaDetalle | null>(null);
  readonly asignacionActual = signal<AsignacionVigente | null>(null);
  readonly unidadFuncionario = signal('');
  readonly catalogos = signal<CatalogosBodega | null>(null);
  readonly error = signal('');
  readonly cargando = signal(true);
  readonly operacion = signal<OperacionBodega | null>(null);
  readonly desdeStockOperativo = this.route.snapshot.routeConfig?.path === 'activos/:id';

  ngOnInit(): void { this.cargar(); this.api.catalogos().subscribe({ next: (value) => this.catalogos.set(value) }); }
  cargar(): void {
    this.cargando.set(true); this.error.set('');
    this.api.detalle(this.id).subscribe({
      next: (value) => { this.detalle.set(value); this.cargando.set(false); this.cargarAsignacionActual(value.activo.idActivo); },
      error: (err) => { this.error.set(err.status === 404 ? 'No se encontró el activo.' : 'No se pudo cargar el detalle del activo.'); this.cargando.set(false); },
    });
  }
  private cargarAsignacionActual(idActivo: number): void {
    this.asignacionActual.set(null);
    this.unidadFuncionario.set('');
    this.asignacionApi.listarVigentes(String(idActivo), 0, 100).subscribe({
      next: (pagina) => {
        const asignacion = pagina.contenido.find(item => item.idActivo === idActivo);
        if (!asignacion) return;
        this.asignacionActual.set(asignacion);
        this.funcionarioApi.obtenerFuncionario(asignacion.idFuncionario).subscribe({
          next: funcionario => this.unidadFuncionario.set(funcionario.unidad?.nombre ?? ''),
        });
      },
    });
  }
  abrir(tipo: OperacionBodega): void { if (this.puedeGestionar()) this.operacion.set(tipo); }
  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI' || this.auth.usuario()?.rol === 'JefeDTI'; }
  resumenProcesador(detalle: NonNullable<ActivoBodegaDetalle['detalleComputador']>): string {
    return [detalle.marcaProcesador, detalle.modeloFamiliaProcesador, detalle.modeloEspecificoProcesador]
      .map(valor => valor?.trim())
      .filter((valor): valor is string => Boolean(valor))
      .join(' · ') || '—';
  }
  ultimaObservacionUsuario(valor: string | null): string {
    const texto = valor?.trim() ?? '';
    if (!texto) return '';
    const motivo = texto.match(/(?:^|\n)\s*Motivo:\s*([^\r\n]*)/i)?.[1]?.trim();
    if (motivo) return motivo;
    const observacion = texto.match(/(?:^|\n)\s*Observación(?: técnica)?:\s*([^\r\n]*)/i)?.[1]?.trim();
    if (observacion) return observacion;
    return texto;
  }
  nombreInterfaz(tipo: string): string {
    const normalizado = tipo.trim().toLocaleLowerCase().replace(/[\s-]/g, '');
    if (normalizado.includes('wifi') || normalizado.includes('wireless')) return 'Wi-Fi';
    if (normalizado.includes('ethernet')) return 'Ethernet';
    return tipo.trim() || 'Interfaz de red';
  }
  iconoInterfaz(tipo: string): string {
    return this.nombreInterfaz(tipo) === 'Wi-Fi' ? 'wifi' : 'lan';
  }
  ubicacionResumen(ubicacion: string | null): string {
    const asignacion = this.asignacionActual();
    if (asignacion) {
      const unidad = this.unidadFuncionario().trim();
      return unidad ? `Asignado · ${unidad}` : 'Asignado';
    }
    if (ubicacion?.trim()) return ubicacion.trim();
    return this.detalle()?.activo.estadoOperativo === 'Disponible'
      ? 'Stock operativo'
      : this.detalle()?.activo.etiquetaEstado || 'Ubicación no registrada';
  }
  ubicacionCodigo(ubicacion: string | null): string {
    if (this.asignacionActual()) return 'asignado';
    const texto = ubicacion?.trim().toLocaleLowerCase() ?? '';
    if (texto.includes('maquehue')) return 'maquehue';
    if (texto.includes('dti')) return 'dti';
    if (texto) return 'bodega';
    return this.detalle()?.activo.estadoOperativo === 'Disponible' ? 'stock' : 'otro';
  }
  operacionGuardada(): void { this.operacion.set(null); this.cargar(); }
}
