import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { OperacionBodegaDialogComponent } from '../components/operacion-bodega-dialog.component';
import { ActivoBodegaDetalle, CatalogosBodega, OperacionBodega } from '../models/bodega.model';
import { BodegaApiService } from '../services/bodega-api.service';
import { AuthService } from '../../../core/auth/auth.service';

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
  readonly id = Number(this.route.snapshot.paramMap.get('id'));
  readonly detalle = signal<ActivoBodegaDetalle | null>(null);
  readonly catalogos = signal<CatalogosBodega | null>(null);
  readonly error = signal('');
  readonly cargando = signal(true);
  readonly operacion = signal<OperacionBodega | null>(null);

  ngOnInit(): void { this.cargar(); this.api.catalogos().subscribe({ next: (value) => this.catalogos.set(value) }); }
  cargar(): void {
    this.cargando.set(true); this.error.set('');
    this.api.detalle(this.id).subscribe({
      next: (value) => { this.detalle.set(value); this.cargando.set(false); },
      error: (err) => { this.error.set(err.status === 404 ? 'No se encontró el activo.' : 'No se pudo cargar el detalle del activo.'); this.cargando.set(false); },
    });
  }
  abrir(tipo: OperacionBodega): void { if (this.puedeGestionar()) this.operacion.set(tipo); }
  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI'; }
  operacionGuardada(): void { this.operacion.set(null); this.cargar(); }
}
