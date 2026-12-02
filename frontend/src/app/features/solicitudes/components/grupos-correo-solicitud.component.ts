import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { GrupoCorreoCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionGrupoCorreo, SolicitudPreparacion } from '../models/solicitud.model';
import { requisitoTargetId } from '../utils/requisito-target.util';

type ModoGruposCorreo = 'original' | 'preparacion';
type DecisionGrupoCorreo = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';

interface GrupoCorreoOriginal {
  key: string;
  ruta: string;
  nombre: string;
  correo: string;
}

interface GrupoCorreoPreparacion {
  key: string;
  correoSolicitado: string;
  catalogo: GrupoCorreoCatalogo | null;
  referencias: GrupoCorreoOriginal[];
  decision: DecisionGrupoCorreo;
}

@Component({
  selector: 'app-grupos-correo-solicitud',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './grupos-correo-solicitud.component.html',
  styleUrl: './grupos-correo-solicitud.component.scss',
})
export class GruposCorreoSolicitudComponent implements OnChanges {
  @Input() modo: ModoGruposCorreo = 'original';
  @Input() payload: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;

  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly originales = signal<GrupoCorreoOriginal[]>([]);
  readonly preparacion = signal<GrupoCorreoPreparacion[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');

  ngOnChanges(): void {
    const grupos = this.leerGruposOriginales();
    this.originales.set(grupos);
    if (this.modo === 'preparacion') this.consultarCatalogo(grupos);
  }

  cambiarDecision(correo: string, decision: DecisionGrupoCorreo): void {
    this.preparacion.set(this.preparacion().map((grupo) => grupo.key === correo ? { ...grupo, decision } : grupo));
  }

  exportarPreparacion(): PreparacionGrupoCorreo[] {
    return this.preparacion().map((grupo) => ({
      clavesOrigen: grupo.referencias.map((referencia) => referencia.key),
      nombre: grupo.catalogo?.nombre ?? grupo.referencias[0]?.nombre ?? '',
      correo: grupo.catalogo?.correo ?? grupo.correoSolicitado,
      idGrupoCorreo: grupo.catalogo?.idGrupoCorreo ?? null,
      decision: grupo.decision as DecisionPreparacion,
    }));
  }

  validarParaAprobacion(): boolean {
    return this.motivosValidacionAprobacion().length === 0;
  }

  motivosValidacionAprobacion(): string[] {
    const motivos: string[] = [];
    if (this.cargando()) motivos.push('Espera a que termine la consulta del catálogo de grupos de correo.');
    if (this.error()) motivos.push(this.error());
    for (const grupo of this.preparacion()) {
      if (!grupo.correoSolicitado.trim()) motivos.push(`El grupo «${grupo.key}» no tiene un correo informado.`);
      if (!grupo.catalogo) motivos.push(`El correo ${grupo.correoSolicitado || '(vacío)'} no está en el catálogo de grupos de correo.`);
      if (grupo.decision === 'PENDIENTE') motivos.push(`Falta decidir el grupo de correo ${grupo.correoSolicitado || '(sin correo)'}.`);
    }
    return motivos;
  }

  destinoMotivoAprobacion(motivo: string): string {
    if ((this.cargando() && motivo.startsWith('Espera a que termine')) || (this.error() && motivo === this.error())) {
      return requisitoTargetId('grupos-correo-seccion');
    }
    const grupo = this.preparacion().find((item) =>
      (item.correoSolicitado && motivo.includes(item.correoSolicitado)) || motivo.includes(item.key));
    if (!grupo) return requisitoTargetId('grupos-correo-seccion');
    return motivo.includes('Falta decidir')
      ? this.targetDecisionId(grupo.key)
      : this.targetGrupoId(grupo.key);
  }

  targetGrupoId(key: string): string { return requisitoTargetId('grupo-correo', key); }
  targetDecisionId(key: string): string { return requisitoTargetId('grupo-correo-decision', key); }

  private consultarCatalogo(grupos: GrupoCorreoOriginal[]): void {
    const porClave = new Map<string, string>();
    for (const grupo of grupos) if (grupo.correo.trim()) porClave.set(this.normalizarCorreo(grupo.correo), grupo.correo.trim());
    const unicos = [...porClave.values()];
    this.preparacion.set([]);
    this.error.set('');
    if (!unicos.length) {
      this.cargando.set(false);
      this.preparacion.set(this.armarPreparacion(grupos, []));
      return;
    }

    this.cargando.set(true);
    this.api.buscarGruposCorreo(unicos).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        this.preparacion.set(this.armarPreparacion(grupos, catalogo));
        this.cargando.set(false);
      },
      error: (error: unknown) => {
        this.error.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo de grupos de correo (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de grupos de correo.');
        this.preparacion.set(this.armarPreparacion(grupos, []));
        this.cargando.set(false);
      },
    });
  }

  private armarPreparacion(grupos: GrupoCorreoOriginal[], catalogo: GrupoCorreoCatalogo[]): GrupoCorreoPreparacion[] {
    const porCorreo = new Map(catalogo.map((grupo) => [this.normalizarCorreo(grupo.correo), grupo]));
    const correosConValor = new Map<string, string>();
    for (const grupo of grupos) if (grupo.correo.trim() && !correosConValor.has(this.normalizarCorreo(grupo.correo))) {
      correosConValor.set(this.normalizarCorreo(grupo.correo), grupo.correo.trim());
    }
    const resultado = [...correosConValor.entries()].map(([claveCorreo, correo]) => {
      const guardado = this.progreso?.gruposCorreo.find((item) => this.normalizarCorreo(item.correo) === claveCorreo
        || item.clavesOrigen.some((clave) => grupos.some((grupo) => grupo.key === clave
          && this.normalizarCorreo(grupo.correo) === claveCorreo)));
      return ({
      key: claveCorreo,
      correoSolicitado: correo,
      catalogo: porCorreo.get(claveCorreo) ?? null,
      referencias: grupos.filter((grupo) => this.normalizarCorreo(grupo.correo) === claveCorreo),
      decision: guardado?.decision ?? 'PENDIENTE' as const,
    });
    });

    // Cada entrada sin correo se conserva individualmente y queda sin decisión válida.
    for (const grupo of grupos.filter((item) => !item.correo.trim())) {
      resultado.push({ key: grupo.ruta, correoSolicitado: '', catalogo: null, referencias: [grupo], decision: 'PENDIENTE' });
    }
    return resultado;
  }

  private leerGruposOriginales(): GrupoCorreoOriginal[] {
    const payload = this.objeto(this.payload);
    const items = payload['gruposCorreo'];
    if (!Array.isArray(items)) return [];
    return items.map((value, index) => {
      const item = this.objeto(value);
      return {
        key: `gruposCorreo:${index}`,
        ruta: `gruposCorreo[${index}]`,
        nombre: this.escalar(item['nombre']),
        correo: this.escalar(item['correo']),
      };
    });
  }

  private objeto(value: JsonValue | undefined): Record<string, JsonValue> {
    return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, JsonValue> : {};
  }

  private escalar(value: JsonValue | undefined): string {
    return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
  }

  private normalizarCorreo(correo: string): string { return correo.trim().toLocaleLowerCase(); }
}
