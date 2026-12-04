import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, Input, OnChanges, SimpleChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { GrupoCorreoCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionGrupoCorreo, PreparacionGrupoCorreoDirecto, SolicitudPreparacion } from '../models/solicitud.model';
import { requisitoTargetId } from '../utils/requisito-target.util';
import { SolicitudCatalogoApiService } from '../services/solicitud-catalogo-api.service';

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
  asignacionDirecta?: boolean;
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
  private readonly catalogoApi = inject(SolicitudCatalogoApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly originales = signal<GrupoCorreoOriginal[]>([]);
  readonly preparacion = signal<GrupoCorreoPreparacion[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly catalogoCompletoVisible = signal(false);
  readonly catalogoCompletoCargando = signal(false);
  readonly errorCatalogoCompleto = signal('');
  private catalogoCompleto: GrupoCorreoCatalogo[] | null = null;
  private catalogoSolicitado: GrupoCorreoCatalogo[] | null = null;
  private consultaCatalogoEnCurso = false;
  private readonly decisionesDirectasLocales = new Map<string, DecisionGrupoCorreo>();

  ngOnChanges(changes: SimpleChanges): void {
    const grupos = this.leerGruposOriginales();
    this.originales.set(grupos);
    if (this.modo !== 'preparacion') return;
    if (changes['payload'] || changes['modo'] || (this.catalogoSolicitado === null && !this.consultaCatalogoEnCurso)) {
      this.consultarCatalogo(grupos);
      return;
    }
    if (changes['progreso'] && this.catalogoSolicitado !== null) {
      this.preparacion.set(this.armarPreparacion(grupos, this.catalogoSolicitado));
      if (this.catalogoCompleto) this.aplicarCatalogoCompleto();
      else if (this.hayGruposDirectosHabilitadosGuardados()) this.cargarCatalogoCompleto();
    }
  }

  alternarCatalogoCompleto(): void {
    const mostrar = !this.catalogoCompletoVisible();
    this.catalogoCompletoVisible.set(mostrar);
    if (!mostrar) return;
    if (this.catalogoCompleto) this.aplicarCatalogoCompleto();
    else this.cargarCatalogoCompleto();
  }

  catalogoCompletoAbierto(): boolean { return this.catalogoCompletoVisible(); }
  gruposSolicitados(): GrupoCorreoPreparacion[] { return this.preparacion().filter((grupo) => !Boolean(grupo.asignacionDirecta)); }
  gruposVisibles(): GrupoCorreoPreparacion[] {
    return [...this.gruposSolicitados(), ...this.gruposAdicionalesHabilitados()];
  }
  gruposAdicionales(): GrupoCorreoPreparacion[] { return this.preparacion().filter((grupo) => Boolean(grupo.asignacionDirecta)); }
  gruposAdicionalesHabilitados(): GrupoCorreoPreparacion[] {
    return this.gruposAdicionales().filter((grupo) => grupo.decision === 'HABILITAR');
  }
  gruposCatalogoDisponibles(): GrupoCorreoPreparacion[] {
    return this.gruposAdicionales().filter((grupo) => grupo.decision !== 'HABILITAR');
  }

  cambiarDecision(correo: string, decision: DecisionGrupoCorreo): void {
    this.preparacion.update((grupos) => grupos.map((grupo) => {
      if (grupo.key !== correo) return grupo;
      const decisionActual = grupo.decision === decision ? 'PENDIENTE' : decision;
      if (Boolean(grupo.asignacionDirecta)) this.decisionesDirectasLocales.set(grupo.key, decisionActual);
      return { ...grupo, decision: decisionActual };
    }));
  }

  exportarPreparacion(): PreparacionGrupoCorreo[] {
    return this.gruposSolicitados().map((grupo) => ({
      clavesOrigen: grupo.referencias.map((referencia) => referencia.key),
      nombre: grupo.catalogo?.nombre ?? grupo.referencias[0]?.nombre ?? '',
      correo: grupo.catalogo?.correo ?? grupo.correoSolicitado,
      idGrupoCorreo: grupo.catalogo?.idGrupoCorreo ?? null,
      decision: grupo.decision as DecisionPreparacion,
    }));
  }

  detalleHabilitacion(): { categoria: string; nombre: string; correo: string }[] {
    return this.preparacion().filter((grupo) => grupo.decision === 'HABILITAR').map((grupo) => ({
      categoria: 'Grupos de correo',
      nombre: grupo.catalogo?.nombre ?? grupo.referencias[0]?.nombre ?? grupo.correoSolicitado,
      correo: grupo.catalogo?.correo ?? grupo.correoSolicitado,
    }));
  }

  exportarGruposDirectos(): PreparacionGrupoCorreoDirecto[] {
    return this.gruposAdicionales().filter((grupo) => grupo.decision !== 'PENDIENTE' && grupo.catalogo !== null)
      .map((grupo) => ({ nombre: grupo.catalogo!.nombre, correo: grupo.catalogo!.correo,
        idGrupoCorreo: grupo.catalogo!.idGrupoCorreo, decision: grupo.decision as DecisionPreparacion }));
  }

  validarParaAprobacion(): boolean {
    return this.motivosValidacionAprobacion().length === 0;
  }

  motivosValidacionAprobacion(): string[] {
    const motivos: string[] = [];
    if (this.cargando()) motivos.push('Espera a que termine la consulta del catálogo de grupos de correo.');
    if (this.error()) motivos.push(this.error());
    for (const grupo of this.preparacion()) {
      if (Boolean(grupo.asignacionDirecta) && grupo.decision === 'PENDIENTE') continue;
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
      this.catalogoSolicitado = [];
      this.consultaCatalogoEnCurso = false;
      this.cargando.set(false);
      this.preparacion.set(this.armarPreparacion(grupos, []));
      if (this.catalogoCompleto) this.aplicarCatalogoCompleto();
      else if (this.hayGruposDirectosHabilitadosGuardados()) this.cargarCatalogoCompleto();
      return;
    }

    this.cargando.set(true);
    this.consultaCatalogoEnCurso = true;
    this.api.buscarGruposCorreo(unicos).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        this.catalogoSolicitado = catalogo;
        this.consultaCatalogoEnCurso = false;
        this.preparacion.set(this.armarPreparacion(grupos, catalogo));
        if (this.catalogoCompleto) this.aplicarCatalogoCompleto();
        else if (this.hayGruposDirectosHabilitadosGuardados()) this.cargarCatalogoCompleto();
        this.cargando.set(false);
      },
      error: (error: unknown) => {
        this.catalogoSolicitado = [];
        this.consultaCatalogoEnCurso = false;
        this.error.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo de grupos de correo (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de grupos de correo.');
        this.preparacion.set(this.armarPreparacion(grupos, []));
        if (this.catalogoCompleto) this.aplicarCatalogoCompleto();
        else if (this.hayGruposDirectosHabilitadosGuardados()) this.cargarCatalogoCompleto();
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
      asignacionDirecta: false,
    });
    });

    // Cada entrada sin correo se conserva individualmente y queda sin decisión válida.
    for (const grupo of grupos.filter((item) => !item.correo.trim())) {
      resultado.push({ key: grupo.ruta, correoSolicitado: '', catalogo: null, referencias: [grupo],
        decision: 'PENDIENTE', asignacionDirecta: false });
    }
    return resultado;
  }

  private aplicarCatalogoCompleto(): void {
    if (!this.catalogoCompleto) return;
    const solicitados = this.preparacion().filter((grupo) => !Boolean(grupo.asignacionDirecta));
    const decisionesLocales = new Map(this.gruposAdicionales().map((grupo) => [grupo.key, grupo.decision] as const));
    const correosSolicitados = new Set(solicitados.map((grupo) => this.normalizarCorreo(grupo.catalogo?.correo ?? grupo.correoSolicitado)));
    const adicionales = this.catalogoCompleto.filter((grupo) => !correosSolicitados.has(this.normalizarCorreo(grupo.correo)))
      .map((catalogo) => {
        const guardado = this.progreso?.gruposCorreoDirectos?.find((item) => item.idGrupoCorreo === catalogo.idGrupoCorreo
          || this.normalizarCorreo(item.correo) === this.normalizarCorreo(catalogo.correo));
        return { key: `direct-grupo:${catalogo.idGrupoCorreo}`, correoSolicitado: catalogo.correo,
          catalogo, referencias: [], decision: this.decisionesDirectasLocales.get(`direct-grupo:${catalogo.idGrupoCorreo}`)
            ?? decisionesLocales.get(`direct-grupo:${catalogo.idGrupoCorreo}`)
            ?? guardado?.decision ?? 'PENDIENTE' as const, asignacionDirecta: true };
      });
    this.preparacion.set([...solicitados, ...adicionales]);
  }

  private hayGruposDirectosHabilitadosGuardados(): boolean {
    return (this.progreso?.gruposCorreoDirectos ?? []).some((grupo) => grupo.decision === 'HABILITAR');
  }

  private cargarCatalogoCompleto(): void {
    if (this.catalogoCompleto || this.catalogoCompletoCargando()) return;
    this.catalogoCompletoCargando.set(true);
    this.errorCatalogoCompleto.set('');
    this.catalogoApi.listarGruposCorreo().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (items) => {
        this.catalogoCompleto = items;
        this.aplicarCatalogoCompleto();
        this.catalogoCompletoCargando.set(false);
      },
      error: () => {
        this.errorCatalogoCompleto.set('No se pudo cargar el catálogo completo de grupos de correo.');
        this.catalogoCompletoCargando.set(false);
      },
    });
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
