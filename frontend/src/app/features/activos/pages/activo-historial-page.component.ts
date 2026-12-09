import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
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
  private readonly router = inject(Router);
  private readonly api = inject(ActivoApiService);
  readonly idActivo = signal(0);
  readonly pagina = signal<Pagina<EventoHistorialActivo> | null>(null);
  readonly identidadActivo = signal<EventoHistorialActivo | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly paginaActual = signal(0);
  readonly clase = signal<'funcionarios' | 'todos'>('funcionarios');
  readonly origen = signal<'stock' | 'parque' | 'bodega'>('stock');

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.idActivo.set(id);
    const origen = this.route.snapshot.queryParamMap.get('desde');
    if (origen === 'parque' || origen === 'bodega') this.origen.set(origen);
    this.cargar(0, 'funcionarios');
  }

  cargar(page: number, clase = this.clase()): void {
    if (page < 0 || this.idActivo() < 1) { this.error.set(true); this.cargando.set(false); return; }
    this.paginaActual.set(page); this.clase.set(clase); this.cargando.set(true); this.error.set(false); this.pagina.set(null);
    this.api.historial(this.idActivo(), page, 20, clase).subscribe({
      next: (value) => {
        if (clase === 'funcionarios') {
          value.contenido = [...value.contenido].sort((a, b) => Date.parse(b.fechaMovimiento) - Date.parse(a.fechaMovimiento)
            || b.idHistorialActivo - a.idHistorialActivo);
        }
        this.pagina.set(value);
        if (value.contenido[0]) this.identidadActivo.set(value.contenido[0]);
        this.cargando.set(false);
      },
      error: () => { this.error.set(true); this.cargando.set(false); },
    });
  }

  nombreOrigen(): string {
    return this.origen() === 'parque' ? 'Parque computacional' : this.origen() === 'bodega' ? 'Bodega' : 'Stock operativo';
  }
  activoBase(): EventoHistorialActivo | null { return this.identidadActivo() ?? this.pagina()?.contenido[0] ?? null; }
  tituloEvento(evento: EventoHistorialActivo): string {
    if (evento.tipoMovimiento === 'Asignación' && evento.funcionario) return `${evento.tipoMovimiento} · ${evento.funcionario}`;
    if (evento.tipoMovimiento === 'Ingreso a bodega' && evento.observacion?.startsWith('Devolución a Bodega')) {
      return `Devolución · ${this.nombreBodega(evento.ubicacionBodega)}`;
    }
    if (evento.tipoMovimiento === 'Ingreso a bodega' && evento.ubicacionBodega) return `${evento.tipoMovimiento} · ${this.ubicacionCorta(evento.ubicacionBodega)}`;
    if (evento.tipoMovimiento === 'Traslado de bodega' && evento.ubicacionBodega) return `${evento.tipoMovimiento} · ${this.ubicacionCorta(evento.ubicacionBodega)}`;
    if (evento.tipoMovimiento === 'Devolución') {
      const destino = evento.observacion?.match(/(?:^|\n)\s*Destino\s*:\s*([^\r\n]+)/i)?.[1]?.trim();
      if (destino) return `${evento.tipoMovimiento} · ${this.destinoDevolucion(destino)}`;
      if (evento.ubicacionBodega) return `${evento.tipoMovimiento} · ${this.nombreBodega(evento.ubicacionBodega)}`;
      return `${evento.tipoMovimiento} · Stock operativo`;
    }
    if (evento.tipoMovimiento === 'Modificación técnica') {
      const destino = evento.idBodega !== null && evento.ubicacionBodega ? this.ubicacionCorta(evento.ubicacionBodega)
        : evento.funcionario || 'Stock operativo';
      return `${evento.tipoMovimiento} · ${destino}`;
    }
    return evento.tipoMovimiento;
  }
  private ubicacionCorta(value: string | null | undefined): string {
    return (value ?? '').replace(/^Bodega\s+/i, '').trim() || 'Bodega';
  }
  private nombreBodega(value: string | null | undefined): string {
    const ubicacion = (value ?? '').trim();
    if (/maque/i.test(ubicacion)) return 'Bodega Maquehue';
    if (/dti/i.test(ubicacion)) return 'Bodega DTI';
    return /^bodega\b/i.test(ubicacion) ? ubicacion : `Bodega ${ubicacion || 'registrada'}`;
  }
  private destinoDevolucion(value: string): string {
    if (/stock\s*operativo/i.test(value)) return 'Stock operativo';
    return this.nombreBodega(value);
  }
  detallesEvento(evento: EventoHistorialActivo): { etiqueta: string; valor: string }[] {
    const detalles: { etiqueta: string; valor: string }[] = [];
    if (evento.tipoMovimiento === 'Salida a stock') return detalles;
    const observacion = evento.observacion?.trim();
    if (observacion) {
      const campos = new Map<string, string>();
      const lineas = observacion.split(/\r?\n/);
      for (const linea of lineas) {
        const campo = linea.match(/^\s*(Origen|Destino|Motivo|Observaci[oó]n)\s*:\s*(.*)$/i);
        if (campo) campos.set(campo[1].toLowerCase(), campo[2].trim());
      }
      for (const [clave, etiqueta] of [['origen', 'Origen'], ['destino', 'Destino']] as const) {
        if (clave === 'destino' && evento.tipoMovimiento === 'Devolución') continue;
        const valor = campos.get(clave);
        if (valor) detalles.push({ etiqueta, valor });
      }
    }
    return detalles;
  }
  volver(): void {
    const ruta = this.origen() === 'parque' ? '/parque-computacional' : this.origen() === 'bodega' ? '/bodega' : '/activos';
    void this.router.navigateByUrl(ruta);
  }
  maxPaginas(total: number): number { return Math.max(1, total); }
  detalleTecnico(raw: string | null): { cambios: { campo: string; etiqueta: string; valorAnterior: unknown; valorNuevo: unknown }[]; comentario?: string } | null {
    if (!raw) return null;
    try { const value = JSON.parse(raw); return Array.isArray(value.cambios) ? value : null; } catch { return null; }
  }
  mostrarValor(value: unknown): string {
    if (value === null || value === undefined || value === '') return 'Sin valor';
    if (typeof value === 'string') {
      const text = value.trim();
      if (text.startsWith('{') || text.startsWith('[')) {
        try { return this.formatearValorEstructurado(JSON.parse(text)); } catch { return value; }
      }
      return value;
    }
    return typeof value === 'object' ? this.formatearValorEstructurado(value) : String(value);
  }

  private formatearValorEstructurado(value: unknown): string {
    if (Array.isArray(value)) return value.map(item => this.mostrarValor(item)).filter(Boolean).join(' · ') || 'Sin valor';
    if (!value || typeof value !== 'object') return this.mostrarValor(value);

    const item = value as Record<string, unknown>;
    const familiaProcesador = item['familia'] ?? item['modeloFamilia'] ?? item['modeloFamiliaProcesador'];
    const modeloProcesador = item['modeloEspecifico'] ?? item['modeloEspecificoProcesador'];
    const partesProcesador = [item['marca'] ?? item['marcaProcesador'], familiaProcesador, modeloProcesador]
      .filter((parte): parte is string | number => typeof parte === 'string' || typeof parte === 'number')
      .map(parte => String(parte).trim()).filter(Boolean);
    if ((familiaProcesador !== undefined || modeloProcesador !== undefined) && partesProcesador.length) return partesProcesador.join(' · ');

    const etiquetas: Record<string, string> = {
      memoriaRamGb: 'Memoria RAM', almacenamientoDisco: 'Almacenamiento',
      sistemaOperativo: 'Sistema operativo', versionSo: 'Versión SO', antivirus: 'Antivirus',
      tipoInterfaz: 'Interfaz', direccionMac: 'MAC', direccionIp: 'IP', marca: 'Marca', modelo: 'Modelo',
    };
    const entradas = Object.entries(item)
      .filter(([clave, dato]) => !/^id/i.test(clave) && dato !== null && dato !== undefined && dato !== '')
      .map(([clave, dato]) => `${etiquetas[clave] ?? this.etiquetaCampo(clave)}: ${this.mostrarValor(dato)}`);
    return entradas.join(' · ') || 'Sin valor';
  }

  private etiquetaCampo(campo: string): string {
    return campo.replace(/([a-z\d])([A-Z])/g, '$1 $2').replace(/^./, letra => letra.toLocaleUpperCase('es'));
  }
}
