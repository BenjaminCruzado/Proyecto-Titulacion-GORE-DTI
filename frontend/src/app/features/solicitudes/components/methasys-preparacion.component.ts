import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, HostListener, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { FuncionarioResumen, SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionMethasys, PreparacionMethasysSeleccion, SolicitudPreparacion } from '../models/solicitud.model';
import { MethasysSolicitudApiService, PerfilMethasysAsignado } from '../services/methasys-solicitud-api.service';
import { requisitoTargetId } from '../utils/requisito-target.util';
import { ordenarGruposAcceso } from '../../../shared/utils/acceso-order.util';

type DecisionMethasys = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';
interface PerfilMethasys { sistema: SistemaCatalogo; decision: DecisionMethasys; }
interface SubgrupoMethasys { nombre: string; perfiles: PerfilMethasys[]; }
interface GrupoMethasys { nombre: string; subgrupos: SubgrupoMethasys[]; }
interface PerfilSeleccion { idSistema: number; codigo: string; nombre: string; subgrupo: string; decision: DecisionMethasys; }

@Component({ selector: 'app-methasys-preparacion', standalone: true, imports: [CommonModule, FormsModule],
  templateUrl: './methasys-preparacion.component.html', styleUrl: './methasys-preparacion.component.scss' })
export class MethasysPreparacionComponent implements OnChanges {
  @Input() payload: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;
  @Input() modoHabilitacion = false;

  private readonly api = inject(FuncionarioApiService);
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly methasysApi = inject(MethasysSolicitudApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busqueda$ = new Subject<string>();
  readonly methasysSolicitado = signal(false);
  readonly habilitacionDirecta = signal(false);
  readonly deshabilitadoPorDti = signal(false);
  readonly grupos = signal<GrupoMethasys[]>([]);
  readonly perfilesSeleccionados = signal<PerfilSeleccion[]>([]);
  readonly estadoConsulta = signal<PreparacionMethasysSeleccion['estadoConsulta']>('SIN_SELECCION');
  readonly funcionarioSeleccionado = signal<FuncionarioResumen | null>(null);
  readonly sugeridoFormulario = signal<FuncionarioResumen | null>(null);
  readonly resultados = signal<FuncionarioResumen[]>([]);
  readonly textoBusqueda = signal('');
  readonly desplegarResultados = signal(false);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly errorBusqueda = signal('');
  readonly decisionGlobalForzada = signal<DecisionPreparacion | null>(null);
  readonly referenciaEditada = signal(false);
  readonly catalogoCompletoVisible = signal(false);
  readonly subgruposCatalogoAbiertos = signal<Set<string>>(new Set());
  private referenciaGuardada: PreparacionMethasysSeleccion | null = null;
  private consultaToken = 0;
  private catalogoToken = 0;
  private sugerenciaInicialPendiente = false;

  constructor() {
    this.busqueda$.pipe(debounceTime(300), distinctUntilChanged(), switchMap((q) => {
      if (!q.trim()) return of(null);
      this.errorBusqueda.set('');
      return this.api.buscarCoincidenciasJefatura(q.trim(), 0, 100).pipe(
        catchError(() => { this.errorBusqueda.set('No se pudo consultar el directorio de funcionarios.'); return of(null); }));
    }), takeUntilDestroyed(this.destroyRef)).subscribe((pagina) => {
      if (this.sugerenciaInicialPendiente) {
        const original = this.valorAppscriptReferencia();
        const candidatos = pagina?.contenido ?? [];
        const exactos = candidatos.filter((funcionario) => this.normalizar(funcionario.nombreCompleto) === this.normalizar(original)
          || this.normalizar(funcionario.rut) === this.normalizar(original));
        this.sugeridoFormulario.set(exactos.length === 1 ? exactos[0] : candidatos[0] ?? null);
        this.sugerenciaInicialPendiente = false;
      }
      this.resultados.set(this.usaReferencia() ? this.candidatosVisibles(pagina?.contenido ?? []) : []);
    });
  }

  ngOnChanges(): void {
    const solicitado = this.valorSolicitado();
    this.methasysSolicitado.set(solicitado);
    this.error.set('');
    this.referenciaGuardada = this.progreso?.schemaVersion === 2 ? this.progreso.methasysSeleccion ?? null : null;
    this.habilitacionDirecta.set(this.referenciaGuardada?.habilitacionDirecta ?? false);
    this.deshabilitadoPorDti.set(this.referenciaGuardada?.deshabilitadoPorDti ?? false);
    this.decisionGlobalForzada.set(this.referenciaGuardada?.decisionGlobal ?? null);
    this.referenciaEditada.set(this.referenciaGuardada?.referenciaEditada ?? false);
    this.sugeridoFormulario.set(null);
    this.sugerenciaInicialPendiente = false;
    if (this.usaReferencia()) {
      this.grupos.set([]);
      this.restaurarReferencia();
      const sugerencia = this.texto(this.objeto(this.payload)['perfilSimilarMethasys']).trim();
      if (!this.referenciaGuardada?.referencia && sugerencia.length >= 2
        && !['no informado', 'no aplica', 'n/a'].includes(this.normalizar(sugerencia))) {
        this.textoBusqueda.set(sugerencia);
        this.sugerenciaInicialPendiente = true;
        this.desplegarResultados.set(true);
        this.busqueda$.next(sugerencia);
      } else if (this.referenciaGuardada?.referencia && sugerencia.length >= 2
        && !['no informado', 'no aplica', 'n/a'].includes(this.normalizar(sugerencia))) {
        this.api.buscarCoincidenciasJefatura(sugerencia, 0, 100)
          .pipe(catchError(() => of(null)), takeUntilDestroyed(this.destroyRef)).subscribe((pagina) => {
            if (!pagina) return;
            const exactos = pagina.contenido.filter((funcionario) => this.normalizar(funcionario.nombreCompleto) === this.normalizar(sugerencia)
              || this.normalizar(funcionario.rut) === this.normalizar(sugerencia));
            this.sugeridoFormulario.set(exactos.length === 1 ? exactos[0] : pagina.contenido[0] ?? null);
          });
      }
      if (!this.cargando() && this.debeCargarCatalogoMethasys()) this.cargarCatalogoCompletoMethasys();
      return;
    }
    this.funcionarioSeleccionado.set(null);
    this.perfilesSeleccionados.set([]);
    this.estadoConsulta.set('SIN_SELECCION');
    this.grupos.set([]);
    if (this.modoHabilitacion && !this.methasysActivo()) {
      this.cargando.set(false);
      return;
    }
    if (!solicitado) {
      this.cargando.set(false);
      this.grupos.set([]);
      if (this.catalogoCompletoVisible()) this.cargarCatalogoCompletoMethasys();
      return;
    }
    this.cargando.set(true);
    this.api.listarPerfilesMethasys().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => { this.grupos.set(this.agruparPerfiles(catalogo)); this.cargando.set(false); },
      error: (error: unknown) => { this.error.set(error instanceof HttpErrorResponse && error.status
        ? `No se pudo consultar el catálogo de Methasys (HTTP ${error.status}).` : 'No se pudo conectar con el catálogo de Methasys.'); this.cargando.set(false); },
    });
  }

  methasysActivo(): boolean {
    return this.methasysSolicitado() ? !this.deshabilitadoPorDti() : this.habilitacionDirecta();
  }

  usaReferencia(): boolean { return this.modoHabilitacion && this.methasysActivo(); }

  alternarActivacionMethasys(): void {
    const activar = !this.methasysActivo();
    if (this.methasysSolicitado()) this.deshabilitadoPorDti.set(!activar);
    else this.habilitacionDirecta.set(activar);
    if (activar) return;

    ++this.consultaToken;
    ++this.catalogoToken;
    this.habilitacionDirecta.set(false);
    this.catalogoCompletoVisible.set(false);
    this.funcionarioSeleccionado.set(null);
    this.perfilesSeleccionados.set([]);
    this.grupos.set([]);
    this.estadoConsulta.set('SIN_SELECCION');
    this.textoBusqueda.set('');
    this.resultados.set([]);
    this.desplegarResultados.set(false);
    this.busqueda$.next('');
    this.cargando.set(false);
    this.error.set('');
    this.errorBusqueda.set('');
    this.decisionGlobalForzada.set(null);
    this.referenciaEditada.set(false);
    this.referenciaGuardada = null;
  }

  mostrarDecisionGlobal(): boolean {
    return this.usaReferencia() && (this.methasysSolicitado() || this.perfilesSeleccionados().length > 0
      || this.catalogoCompletoVisible());
  }

  perfilesCatalogoVisibles(subgrupo: SubgrupoMethasys): PerfilMethasys[] {
    const seleccionados = this.perfilesSeleccionados();
    const idsReferencia = new Set(seleccionados.map((perfil) => perfil.idSistema));
    const codigosReferencia = new Set(seleccionados.map((perfil) => this.normalizar(perfil.codigo)));
    return subgrupo.perfiles.filter((perfil) => !idsReferencia.has(perfil.sistema.idSistema)
      && !codigosReferencia.has(this.normalizar(perfil.sistema.codigoCatalogo))
      && perfil.decision !== 'HABILITAR');
  }

  perfilesCatalogoHabilitados(subgrupo: SubgrupoMethasys): PerfilMethasys[] {
    const seleccionados = this.perfilesSeleccionados();
    const idsReferencia = new Set(seleccionados.map((perfil) => perfil.idSistema));
    const codigosReferencia = new Set(seleccionados.map((perfil) => this.normalizar(perfil.codigo)));
    return subgrupo.perfiles.filter((perfil) => !idsReferencia.has(perfil.sistema.idSistema)
      && !codigosReferencia.has(this.normalizar(perfil.sistema.codigoCatalogo))
      && perfil.decision === 'HABILITAR');
  }

  subgruposCatalogoVisibles(grupo: GrupoMethasys): SubgrupoMethasys[] {
    return grupo.subgrupos
      .map((subgrupo) => ({ ...subgrupo, perfiles: this.perfilesCatalogoVisibles(subgrupo) }))
      .filter((subgrupo) => subgrupo.perfiles.length > 0);
  }

  subgruposCatalogoHabilitados(grupo: GrupoMethasys): SubgrupoMethasys[] {
    return grupo.subgrupos
      .map((subgrupo) => ({ ...subgrupo, perfiles: this.perfilesCatalogoHabilitados(subgrupo) }))
      .filter((subgrupo) => subgrupo.perfiles.length > 0);
  }

  alternarCatalogoCompleto(): void {
    const visible = !this.catalogoCompletoVisible();
    this.catalogoCompletoVisible.set(visible);
    if (visible) this.cargarCatalogoCompletoMethasys();
  }

  subgrupoCatalogoAbierto(grupo: string, subgrupo: string): boolean {
    return this.subgruposCatalogoAbiertos().has(this.claveSubgrupoCatalogo(grupo, subgrupo));
  }

  actualizarSubgrupoCatalogo(grupo: string, subgrupo: string, event: Event): void {
    const abierto = (event.currentTarget as HTMLDetailsElement).open;
    const clave = this.claveSubgrupoCatalogo(grupo, subgrupo);
    this.subgruposCatalogoAbiertos.update((actuales) => {
      const siguientes = new Set(actuales);
      if (abierto) siguientes.add(clave);
      else siguientes.delete(clave);
      return siguientes;
    });
  }

  private claveSubgrupoCatalogo(grupo: string, subgrupo: string): string {
    return `${grupo}::${subgrupo}`;
  }

  private debeCargarCatalogoMethasys(): boolean {
    return this.catalogoCompletoVisible()
      || (this.progreso?.methasysDirectos ?? []).some((perfil) => perfil.decision === 'HABILITAR');
  }

  private cargarCatalogoCompletoMethasys(): void {
    if (this.grupos().length || this.cargando()) return;
    this.cargando.set(true);
    this.error.set('');
    const token = ++this.catalogoToken;
    this.api.listarPerfilesMethasys().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        if (token !== this.catalogoToken) return;
        this.grupos.set(this.agruparPerfiles(catalogo)); this.cargando.set(false);
      },
      error: () => {
        if (token !== this.catalogoToken) return;
        this.error.set('No se pudo consultar el catálogo completo de perfiles Methasys.'); this.cargando.set(false);
      },
    });
  }
  escribirBusqueda(value: string): void {
    this.textoBusqueda.set(value);
    this.desplegarResultados.set(true);
    if (this.decisionGlobalForzada()) this.decisionGlobalForzada.set(null);
    if (this.funcionarioSeleccionado() || this.estadoConsulta() !== 'SIN_SELECCION') {
      if (this.funcionarioSeleccionado() || this.referenciaGuardada?.idFuncionarioReferencia) this.referenciaEditada.set(true);
      ++this.consultaToken;
      this.funcionarioSeleccionado.set(null);
      this.referenciaGuardada = null;
      this.perfilesSeleccionados.set([]);
      this.grupos.set([]);
      this.estadoConsulta.set('SIN_SELECCION');
      this.cargando.set(false);
      this.error.set('');
      this.decisionGlobalForzada.set(null);
    }
    if (!value.trim()) {
      this.resultados.set(this.sugeridoFormulario() ? [this.sugeridoFormulario()!] : []);
      return;
    }
    this.resultados.set([]);
    this.sugerenciaInicialPendiente = false;
    this.busqueda$.next(value);
  }
  @HostListener('document:pointerdown', ['$event'])
  cerrarBusquedaAlHacerClicFuera(event: PointerEvent): void {
    if (!this.desplegarResultados()) return;
    const contenedor = this.elementRef.nativeElement.querySelector('.reference-picker');
    if (event.target instanceof Node && contenedor && !contenedor.contains(event.target)) this.desplegarResultados.set(false);
  }
  enfocarBusqueda(): void {
    this.desplegarResultados.set(true);
    const query = this.textoBusqueda().trim();
    if (!query) { this.resultados.set(this.sugeridoFormulario() ? [this.sugeridoFormulario()!] : []); return; }
    if (this.resultados().length) this.resultados.set(this.candidatosVisibles(this.resultados()));
    else this.busqueda$.next(query);
  }

  private candidatosVisibles(candidatos: FuncionarioResumen[]): FuncionarioResumen[] {
    const terminos = this.normalizar(this.textoBusqueda()).split(/\s+/).filter(Boolean);
    if (!terminos.length) return this.sugeridoFormulario() ? [this.sugeridoFormulario()!] : [];
    const coincide = (funcionario: FuncionarioResumen) => {
      const datos = this.normalizar(`${funcionario.nombreCompleto} ${funcionario.rut}`);
      return terminos.every((termino) => datos.includes(termino));
    };
    const filtrados = candidatos.filter(coincide);
    const sugerido = this.sugeridoFormulario();
    const ordenados = sugerido && coincide(sugerido)
      ? [sugerido, ...filtrados.filter((funcionario) => funcionario.id !== sugerido.id)] : filtrados;
    return ordenados.slice(0, 6);
  }
  elegirFuncionario(funcionario: FuncionarioResumen): void {
    const anterior = this.funcionarioSeleccionado()?.id ?? this.referenciaGuardada?.idFuncionarioReferencia;
    this.textoBusqueda.set(this.etiquetaFuncionario(funcionario));
    this.funcionarioSeleccionado.set(funcionario);
    this.desplegarResultados.set(false);
    if (anterior === funcionario.id && this.estadoConsulta() !== 'ERROR') return;
    if (anterior !== null && anterior !== undefined && anterior !== funcionario.id) this.referenciaEditada.set(true);
    // Invalidate all old profiles/decisions synchronously before starting the new request.
    this.perfilesSeleccionados.set([]);
    this.grupos.set([]);
    this.error.set('');
    this.cargando.set(true);
    this.estadoConsulta.set('CARGANDO');
    this.decisionGlobalForzada.set(null);
    this.referenciaGuardada = null;
    const token = ++this.consultaToken;
    this.methasysApi.listarPerfilesHabilitados(funcionario.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (perfiles) => {
        if (token !== this.consultaToken || this.funcionarioSeleccionado()?.id !== funcionario.id) return;
        const restaurados = this.restaurarDecisiones(perfiles, funcionario.id);
        this.perfilesSeleccionados.set(this.decisionGlobalForzada() === 'NO_HABILITAR'
          ? restaurados.map(p => ({ ...p, decision: 'NO_HABILITAR' })) : restaurados);
        this.estadoConsulta.set(perfiles.length ? 'COMPLETA' : 'SIN_PERFILES');
        this.cargando.set(false);
        if (this.debeCargarCatalogoMethasys()) this.cargarCatalogoCompletoMethasys();
      },
      error: (e: unknown) => {
        if (token !== this.consultaToken || this.funcionarioSeleccionado()?.id !== funcionario.id) return;
        this.perfilesSeleccionados.set([]);
        this.estadoConsulta.set('ERROR');
        this.error.set(e instanceof HttpErrorResponse && e.status ? `No se pudo consultar Methasys (HTTP ${e.status}).` : 'No se pudo consultar Methasys.');
        this.cargando.set(false);
      },
    });
  }

  private restaurarReferencia(): void {
    const saved = this.referenciaGuardada;
    this.perfilesSeleccionados.set([]);
    this.estadoConsulta.set(saved?.estadoConsulta ?? 'SIN_SELECCION');
    if (!saved?.referencia || !saved.idFuncionarioReferencia) {
      this.funcionarioSeleccionado.set(null); this.textoBusqueda.set(''); this.cargando.set(false); return;
    }
    const ref = saved.referencia;
    this.textoBusqueda.set(`${ref.nombreCompleto} · ${ref.unidad}`);
    const resumen = { id: ref.idFuncionario, rut: ref.rut, nombreCompleto: ref.nombreCompleto, cargo: ref.cargo,
      unidad: { nombre: ref.unidad } } as FuncionarioResumen;
    this.funcionarioSeleccionado.set(resumen);
    const referenciaManual = !this.methasysSolicitado() && this.habilitacionDirecta();
    if (saved.estadoConsulta === 'CARGANDO' || saved.estadoConsulta === 'ERROR' || saved.estadoConsulta === 'SIN_SELECCION'
        || referenciaManual) {
      // Manual Methasys cannot persist the inherited profile snapshot in `perfiles`:
      // the backend reserves that list for profiles requested by AppScript. Re-fetch
      // the reference employee's current profiles and restore only DTI decisions from
      // `methasysDirectos`.
      this.perfilesSeleccionados.set([]); this.estadoConsulta.set('CARGANDO'); this.cargando.set(true);
      const token = ++this.consultaToken;
      this.methasysApi.listarPerfilesHabilitados(ref.idFuncionario).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (items) => { if (token !== this.consultaToken || this.funcionarioSeleccionado()?.id !== ref.idFuncionario) return;
          const restaurados = this.restaurarDecisiones(items, ref.idFuncionario);
          this.perfilesSeleccionados.set(this.decisionGlobalForzada() === 'NO_HABILITAR'
            ? restaurados.map(p => ({ ...p, decision: 'NO_HABILITAR' })) : restaurados);
          this.estadoConsulta.set(items.length ? 'COMPLETA' : 'SIN_PERFILES'); this.cargando.set(false);
          if (this.debeCargarCatalogoMethasys()) this.cargarCatalogoCompletoMethasys(); },
        error: () => { if (token !== this.consultaToken) return; this.estadoConsulta.set('ERROR'); this.error.set('No se pudo consultar Methasys.'); this.cargando.set(false); },
      });
      return;
    }
    // A saved complete result is a snapshot only. Approval still revalidates against PostgreSQL.
    this.perfilesSeleccionados.set(saved.perfiles.map((p) => ({ ...p })));
    this.cargando.set(false);
  }

  private restaurarDecisiones(items: PerfilMethasysAsignado[], idFuncionario: number): PerfilSeleccion[] {
    const saved = this.referenciaGuardada;
    const sameRef = saved?.idFuncionarioReferencia === idFuncionario;
    const perfilesGuardados = sameRef ? saved?.perfiles ?? [] : [];
    const directosGuardados = !this.methasysSolicitado() && this.habilitacionDirecta()
      ? this.progreso?.methasysDirectos ?? [] : [];
    const old = new Map([...perfilesGuardados, ...directosGuardados].map((p) => [p.idSistema, p]));
    return items.map((p) => {
      const prior = old.get(p.idSistema);
      return { idSistema: p.idSistema, codigo: p.codigoCatalogo, nombre: p.nombreSistema, subgrupo: p.subgrupo ?? 'Methasys',
        decision: prior?.codigo === p.codigoCatalogo ? prior.decision : 'PENDIENTE' };
    });
  }

  cambiarDecision(idSistema: number, decision: DecisionMethasys): void {
    this.decisionGlobalForzada.set(null);
    const current = this.perfilesSeleccionados().find((p) => p.idSistema === idSistema)?.decision;
    this.perfilesSeleccionados.update(items => items.map(p => p.idSistema === idSistema
      ? { ...p, decision: current === decision ? 'PENDIENTE' : decision } : p));
    const legacy = this.grupos().flatMap(g => g.subgrupos.flatMap(s => s.perfiles)).find(p => p.sistema.idSistema === idSistema)?.decision;
    const finalDecision = legacy === decision ? 'PENDIENTE' : decision;
    this.grupos.update(gs => gs.map(g => ({ ...g, subgrupos: g.subgrupos.map(s => ({ ...s,
      perfiles: s.perfiles.map(p => p.sistema.idSistema === idSistema ? { ...p, decision: finalDecision } : p) })) })));
  }
  exportarPreparacion(): PreparacionMethasys[] {
    return this.grupos().flatMap(g => g.subgrupos.flatMap(s => s.perfiles.map(p => ({ idSistema: p.sistema.idSistema,
      codigo: p.sistema.codigoCatalogo, decision: p.decision as DecisionPreparacion }))));
  }
  detalleHabilitacion(): { categoria: string; nombre: string; codigo: string; detalle: string }[] {
    const aprobados = new Map<number, { categoria: string; nombre: string; codigo: string; detalle: string }>();
    for (const perfil of this.perfilesSeleccionados()) {
      if (perfil.decision !== 'HABILITAR') continue;
      aprobados.set(perfil.idSistema, {
        categoria: 'Methasys', nombre: perfil.nombre, codigo: perfil.codigo, detalle: perfil.subgrupo,
      });
    }
    for (const grupo of this.grupos()) for (const subgrupo of grupo.subgrupos) for (const perfil of subgrupo.perfiles) {
      if (perfil.decision !== 'HABILITAR') continue;
      const id = perfil.sistema.idSistema;
      if (!aprobados.has(id)) aprobados.set(id, {
        categoria: 'Methasys', nombre: perfil.sistema.nombre, codigo: perfil.sistema.codigoCatalogo,
        detalle: subgrupo.nombre,
      });
    }
    return [...aprobados.values()];
  }
  exportarPerfilesDirectos(): PreparacionMethasys[] {
    const perfilesSolicitados = new Set(this.perfilesSeleccionados().map((perfil) => perfil.idSistema));
    const adicionales = this.exportarPreparacion().filter((perfil) => !perfilesSolicitados.has(perfil.idSistema)
      && perfil.decision !== 'PENDIENTE');
    if (!this.habilitacionDirecta() || this.methasysSolicitado()) return adicionales;
    const referencia = this.perfilesSeleccionados()
      .filter((perfil) => perfil.decision !== 'PENDIENTE')
      .map(({ idSistema, codigo, decision }) => ({ idSistema, codigo, decision }));
    const combinados = new Map<number, PreparacionMethasys>();
    for (const perfil of [...referencia, ...adicionales]) combinados.set(perfil.idSistema, perfil);
    return [...combinados.values()];
  }
  exportarSeleccion(): PreparacionMethasysSeleccion {
    const f = this.funcionarioSeleccionado();
    return { idFuncionarioReferencia: f?.id ?? null, referencia: f ? { idFuncionario: f.id, nombreCompleto: f.nombreCompleto,
      rut: f.rut, cargo: f.cargo, unidad: f.unidad?.nombre ?? '' } : null,
      habilitacionDirecta: this.habilitacionDirecta(), deshabilitadoPorDti: this.deshabilitadoPorDti(),
      estadoConsulta: this.estadoConsulta(), perfiles: this.methasysSolicitado() && this.methasysActivo()
        && (this.estadoConsulta() === 'COMPLETA' || this.estadoConsulta() === 'SIN_PERFILES')
        ? this.perfilesSeleccionados().map(({ idSistema, codigo, nombre, subgrupo, decision }) => ({ idSistema, codigo, nombre, subgrupo, decision })) : [],
      decisionGlobal: this.methasysSolicitado() && !this.methasysActivo() ? 'NO_HABILITAR'
        : this.perfilesSeleccionados().length || this.decisionGlobalMethasys() === 'PENDIENTE'
          ? null : this.decisionGlobalMethasys() as Exclude<DecisionPreparacion, 'PENDIENTE'>,
      referenciaEditada: this.referenciaEditada() };
  }
  decisionGlobalMethasys(): DecisionPreparacion {
    const catalogoVisible = this.grupos().flatMap(grupo => grupo.subgrupos.flatMap(subgrupo =>
      this.perfilesCatalogoVisibles(subgrupo).map(perfil => ({
        idSistema: perfil.sistema.idSistema,
        decision: perfil.decision,
      }))));
    const perfiles = [...this.perfilesSeleccionados(), ...catalogoVisible];
    if (perfiles.some(p => p.decision === 'HABILITAR')) return 'HABILITAR';
    if (perfiles.length && perfiles.every(p => p.decision === 'NO_HABILITAR')) return 'NO_HABILITAR';
    return this.decisionGlobalForzada() ?? 'PENDIENTE';
  }
  aplicarDecisionGlobal(decision: Exclude<DecisionPreparacion, 'PENDIENTE'>): void {
    if (decision === 'HABILITAR' && !(this.funcionarioSeleccionado()
        && ['COMPLETA', 'SIN_PERFILES'].includes(this.estadoConsulta()))
        && !(this.catalogoCompletoVisible() && this.grupos().length > 0 && !this.cargando())) return;
    this.decisionGlobalForzada.set(decision);
    this.perfilesSeleccionados.update(perfiles => perfiles.map(p => ({ ...p, decision })));
    if (this.catalogoCompletoVisible()) {
      this.grupos.update(grupos => grupos.map(grupo => ({ ...grupo, subgrupos: grupo.subgrupos.map(subgrupo => ({
        ...subgrupo, perfiles: subgrupo.perfiles.map(perfil => ({ ...perfil, decision })),
      })) })));
    }
  }
  puedeAprobarGlobal(): boolean {
    return Boolean((this.funcionarioSeleccionado() && ['COMPLETA', 'SIN_PERFILES'].includes(this.estadoConsulta()))
      || (this.catalogoCompletoVisible() && this.grupos().length > 0 && !this.cargando()));
  }
  estadoReferenciaAppscript(): 'Concordancia BD' | 'Editado' | 'Revisar' {
    const seleccionado = this.funcionarioSeleccionado();
    const original = this.texto(this.objeto(this.payload)['perfilSimilarMethasys']).trim();
    if (!seleccionado) return 'Revisar';
    if (this.referenciaEditada()) return 'Editado';
    if (!original) return 'Editado';
    const normalizado = (v: string) => v.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase();
    const nombre = seleccionado.nombreCompleto;
    const etiqueta = this.etiquetaFuncionario(seleccionado);
    return [nombre, etiqueta]
      .some(v => normalizado(v) === normalizado(original)) ? 'Concordancia BD' : 'Editado';
  }
  valorAppscriptReferencia(): string {
    const original = this.texto(this.objeto(this.payload)['perfilSimilarMethasys']).trim();
    return original || 'No informado';
  }
  validarParaAprobacion(): boolean { return this.motivosValidacionAprobacion().length === 0; }
  motivosValidacionAprobacion(): string[] {
    if (!this.methasysActivo()) return [];
    if (!this.methasysSolicitado()) {
      if (!this.modoHabilitacion || !this.habilitacionDirecta()) return [];
      const perfilesHabilitados = this.perfilesSeleccionados().some((perfil) => perfil.decision === 'HABILITAR')
        || this.grupos().some((grupo) => grupo.subgrupos.some((subgrupo) =>
          subgrupo.perfiles.some((perfil) => perfil.decision === 'HABILITAR')));
      const issues: string[] = [];
      if (this.funcionarioSeleccionado()) {
        if (this.estadoConsulta() === 'CARGANDO') issues.push('Espera a que termine la consulta de perfiles Methasys.');
        else if (this.estadoConsulta() === 'ERROR') issues.push(this.error() || 'No se pudo consultar Methasys.');
        else if (this.estadoConsulta() === 'SIN_SELECCION') issues.push('Consulta los perfiles Methasys del funcionario de referencia.');
        for (const perfil of this.perfilesSeleccionados()) {
          if (perfil.decision === 'PENDIENTE') issues.push(`Falta decidir el perfil Methasys ${perfil.codigo}.`);
        }
      }
      const referenciaListaConPerfiles = Boolean(this.funcionarioSeleccionado()
        && this.estadoConsulta() === 'COMPLETA' && this.perfilesSeleccionados().length > 0);
      if (!perfilesHabilitados && !referenciaListaConPerfiles) {
        issues.push('Methasys fue habilitado, pero aún no hay ningún perfil seleccionado para aprobar.');
      }
      return issues;
    }
    if (this.usaReferencia()) {
      const issues: string[] = [];
      if (!this.funcionarioSeleccionado()) {
        if (this.decisionGlobalMethasys() === 'NO_HABILITAR') return [];
        issues.push('Selecciona un funcionario de referencia para consultar sus perfiles Methasys.');
      }
      else if (this.estadoConsulta() === 'CARGANDO') issues.push('Espera a que termine la consulta de perfiles Methasys.');
      else if (this.estadoConsulta() === 'ERROR') issues.push(this.error() || 'No se pudo consultar Methasys.');
      else if (this.estadoConsulta() === 'SIN_SELECCION') issues.push('Consulta los perfiles Methasys del funcionario de referencia.');
      for (const p of this.perfilesSeleccionados()) if (p.decision === 'PENDIENTE') issues.push(`Falta decidir el perfil Methasys ${p.codigo}.`);
      if (this.funcionarioSeleccionado() && this.estadoConsulta() === 'SIN_PERFILES') {
        issues.push('Methasys fue solicitado, pero el funcionario de referencia no tiene perfiles habilitados. Selecciona otro funcionario o deshabilita Methasys para continuar.');
      }
      return issues;
    }
    const issues: string[] = [];
    if (this.cargando()) issues.push('Espera a que termine la consulta de perfiles Methasys.');
    if (this.error()) issues.push(this.error());
    if (!this.grupos().length) issues.push('No se encontraron perfiles Methasys en el catálogo.');
    for (const g of this.grupos()) for (const s of g.subgrupos) for (const p of s.perfiles) if (p.decision === 'PENDIENTE') issues.push(`Falta decidir el perfil Methasys ${p.sistema.codigoCatalogo} (${s.nombre}).`);
    return issues;
  }
  destinoMotivoAprobacion(motivo: string): string {
    if (motivo.includes('Methasys fue habilitado')) {
      const perfilReferencia = this.perfilesSeleccionados().find((perfil) => perfil.decision !== 'HABILITAR');
      if (perfilReferencia) return this.targetDecisionId(perfilReferencia.idSistema);
      const perfilCatalogo = this.grupos().flatMap((grupo) => grupo.subgrupos.flatMap((subgrupo) => subgrupo.perfiles))
        .find((perfil) => perfil.decision !== 'HABILITAR');
      if (perfilCatalogo) return this.targetDecisionId(perfilCatalogo.sistema.idSistema);
      return this.funcionarioSeleccionado() ? 'requisito-methasys-catalogo' : 'methasys-reference';
    }
    if (this.usaReferencia()) {
      const perfil = this.perfilesSeleccionados().find(p => motivo.includes(p.codigo));
      if (perfil && motivo.includes('Falta decidir')) return this.targetDecisionId(perfil.idSistema);
      if (motivo.includes('no tiene perfiles habilitados')) return 'requisito-methasys-activation';
      if (motivo.includes('funcionario de referencia')) return 'methasys-reference';
      return requisitoTargetId('methasys-seccion');
    }
    for (const grupo of this.grupos()) for (const subgrupo of grupo.subgrupos) for (const perfil of subgrupo.perfiles) {
      const clave = `${perfil.sistema.codigoCatalogo} (${subgrupo.nombre})`;
      if (motivo.includes(clave) && motivo.includes('Falta decidir')) return this.targetDecisionId(perfil.sistema.idSistema);
    }
    return requisitoTargetId('methasys-seccion');
  }
  targetPerfilId(id: number): string { return requisitoTargetId('methasys-perfil', String(id)); }
  targetDecisionId(id: number): string { return requisitoTargetId('methasys-decision', String(id)); }
  etiquetaFuncionario(f: FuncionarioResumen): string {
    const unidad = f.unidad?.nombre?.trim();
    return unidad ? `${f.nombreCompleto} · ${unidad}` : f.nombreCompleto;
  }
  private valorSolicitado(): boolean {
    const value = this.objeto(this.payload)['methasysSolicitado'];
    if (value === true || value === 1) return true;
    return typeof value === 'string' && ['si','true','yes','1'].includes(value.normalize('NFD').replace(/[\u0300-\u036f]/g,'').trim().toLowerCase());
  }
  private agruparPerfiles(catalogo: SistemaCatalogo[]): GrupoMethasys[] {
    const grupos = new Map<string, Map<string, SistemaCatalogo[]>>();
    for (const sistema of catalogo.filter(s => this.normalizar(s.grupo) === 'methasys')) {
      const sub = sistema.subgrupo?.trim(); if (!sub) continue;
      const sg = grupos.get(sistema.grupo) ?? new Map<string, SistemaCatalogo[]>(); const arr = sg.get(sub) ?? [];
      arr.push(sistema); sg.set(sub, arr); grupos.set(sistema.grupo, sg);
    }
    return ordenarGruposAcceso([...grupos.entries()].map(([nombre, subs]) => ({ nombre, subgrupos: [...subs.entries()].map(([subgrupo, sistemas]) => ({
      nombre: subgrupo, perfiles: sistemas.map(sistema => ({ sistema, decision: (this.progreso?.methasysDirectos ?? this.progreso?.methasys)?.find(p => p.idSistema === sistema.idSistema && p.codigo === sistema.codigoCatalogo)?.decision ?? 'PENDIENTE' as const })) })) })));
  }
  private objeto(value: JsonValue | undefined): Record<string, JsonValue> { return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, JsonValue> : {}; }
  private texto(value: JsonValue | undefined): string { return typeof value === 'string' ? value : typeof value === 'number' ? String(value) : ''; }
  private normalizar(value: string): string { return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLowerCase(); }
}
