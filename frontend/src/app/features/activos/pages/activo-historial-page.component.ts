import { CommonModule, Location } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { ActivoApiService } from '../services/activo-api.service';
import { EventoHistorialActivo, Pagina } from '../../bodega/models/bodega.model';

@Component({
  selector: 'app-activo-historial-page',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './activo-historial-page.component.html',
  styleUrl: './activo-historial-page.component.scss',
})
export class ActivoHistorialPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly location = inject(Location);
  private readonly api = inject(ActivoApiService);
  readonly idActivo = signal(0);
  readonly pagina = signal<Pagina<EventoHistorialActivo> | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly paginaActual = signal(0);
  readonly clase = signal<'movimientos' | 'tecnicas'>('movimientos');

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.idActivo.set(id);
    this.cargar(0);
  }

  cargar(page: number, clase = this.clase()): void {
    if (page < 0 || this.idActivo() < 1) { this.error.set(true); this.cargando.set(false); return; }
    this.paginaActual.set(page); this.clase.set(clase); this.cargando.set(true); this.error.set(false); this.pagina.set(null);
    this.api.historial(this.idActivo(), page, 20, clase).subscribe({
      next: (value) => { this.pagina.set(value); this.cargando.set(false); },
      error: () => { this.error.set(true); this.cargando.set(false); },
    });
  }

  volver(): void { this.location.back(); }
  maxPaginas(total: number): number { return Math.max(1, total); }
  detalleTecnico(raw: string | null): { cambios: { campo: string; etiqueta: string; valorAnterior: unknown; valorNuevo: unknown }[]; comentario?: string } | null {
    if (!raw) return null;
    try { const value = JSON.parse(raw); return Array.isArray(value.cambios) ? value : null; } catch { return null; }
  }
  mostrarValor(value: unknown): string { return value === null || value === undefined || value === '' ? 'Sin valor' : typeof value === 'object' ? JSON.stringify(value) : String(value); }
}
