import { CommonModule } from '@angular/common';
import { Component, DestroyRef, Input, OnChanges, SimpleChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, FuenteAccesoDirecto, JsonValue, PreparacionAccesoDirecto, PreparacionCarpeta, PreparacionPerfilPlataforma, PreparacionRecurso, SolicitudPreparacion } from '../models/solicitud.model';
import { ordenarGruposAcceso, ordenarPorCatalogo } from '../../../shared/utils/acceso-order.util';
import { requisitoTargetId } from '../utils/requisito-target.util';
import { SolicitudCatalogoApiService } from '../services/solicitud-catalogo-api.service';

type ModoAccesos = 'original' | 'preparacion' | 'sin-codigo' | 'carpetas-original' | 'carpetas-preparacion';
type DecisionAcceso = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';
type FuenteSolicitud = 'accesos' | 'intranets' | 'plataformas' | 'carpetas';

interface EntradaSolicitada {
  key: string;
  fuente: FuenteSolicitud;
  ruta: string;
  codigo: string;
  grupo: string;
  subgrupo: string;
  recurso: string;
  perfil: string;
  permiso: string;
  valorOriginal: JsonValue;
}

interface RecursoOriginal {
  key: string;
  codigo: string;
  grupo: string;
  subgrupo: string;
  nombre: string;
  permiso: string;
  fuentes: string[];
  perfiles: string[];
}

interface SubgrupoVista<T> { nombre: string; recursos: T[]; }
interface GrupoVista<T> { nombre: string; recursos: T[]; subgrupos: SubgrupoVista<T>[]; }

interface PerfilPreparacion {
  key: string;
  perfil: string;
  perfilInformado: boolean;
  decision: DecisionAcceso;
  asignacionDirecta?: boolean;
}

interface RecursoPreparacion {
  key: string;
  codigo: string;
  nombre: string;
  grupo: string;
  subgrupo: string;
  sistema: SistemaCatalogo | null;
  fuente: FuenteSolicitud;
  perfiles: PerfilPreparacion[];
  decision: DecisionAcceso;
  permisoSolicitado: string;
  permisoPreparado: string;
  clavesOrigen: string[];
  asignacionDirecta?: boolean;
}

interface CampoSinCodigo { etiqueta: string; valor: string; }
interface ElementoSinCodigo { ruta: string; campos: CampoSinCodigo[]; }

@Component({
  selector: 'app-accesos-solicitud',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './accesos-solicitud.component.html',
  styleUrl: './accesos-solicitud.component.scss',
})
export class AccesosSolicitudComponent implements OnChanges {
  @Input() modo: ModoAccesos = 'original';
  @Input() payload: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;
  @Input() editarPermisoCarpeta = false;

  private readonly api = inject(FuncionarioApiService);
  private readonly catalogoApi = inject(SolicitudCatalogoApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly gruposOriginales = signal<GrupoVista<RecursoOriginal>[]>([]);
  readonly gruposPreparacion = signal<GrupoVista<RecursoPreparacion>[]>([]);
  readonly elementosSinCodigo = signal<ElementoSinCodigo[]>([]);
  readonly cargandoCatalogo = signal(false);
  readonly errorCatalogo = signal('');
  readonly perfilesCatalogo = signal<Record<string, string[]>>({});
  readonly cargandoPerfiles = signal(false);
  readonly errorPerfiles = signal('');
  readonly catalogoCompletoCargando = signal(false);
  readonly errorCatalogoCompleto = signal('');
  readonly gruposCatalogoAbiertos = signal<Set<string>>(new Set());
  readonly todasLasSeccionesAbiertas = signal(false);
  private catalogoCompleto: SistemaCatalogo[] | null = null;
  private catalogoSolicitado: SistemaCatalogo[] = [];
  private cargarCatalogoEnCurso = false;
  private catalogoPreparacionSolicitado = false;
  private perfilesSolicitados = false;
  private perfilesCargados = false;
  private readonly decisionesLocalesPendientes = new Set<string>();
  private readonly permisosLocalesPendientes = new Set<string>();
  private revisionProgresoAplicada: number | null = null;

  ngOnChanges(changes: SimpleChanges): void {
    const entradas = this.entradasSolicitadas();
    this.elementosSinCodigo.set(this.crearElementosSinCodigo());
    if (changes['payload'] || changes['modo']) {
      this.decisionesLocalesPendientes.clear();
      this.permisosLocalesPendientes.clear();
      this.revisionProgresoAplicada = null;
    }
    if (changes['progreso'] && this.gruposPreparacion().length
        && !changes['payload'] && !changes['modo']) {
      this.restaurarProgreso(this.progreso, true);
      if (this.hayAdicionalesHabilitadosGuardados()) this.cargarCatalogoCompleto();
    }
    if (this.modo === 'original' || this.modo === 'carpetas-original') {
      const originales = this.modo === 'carpetas-original' ? entradas : entradas.filter((item) => item.codigo);
      this.gruposOriginales.set(this.agruparOriginales(originales));
      const codigos = [...new Set(originales.map((item) => item.codigo).filter(Boolean))];
      if (codigos.length) {
        this.api.buscarCatalogoSistemas(codigos).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: (catalogo) => this.gruposOriginales.set(this.agruparOriginales(originales, this.ordenCatalogo(catalogo))),
          error: () => undefined,
        });
      }
    }
    if ((this.modo === 'preparacion' || this.modo === 'carpetas-preparacion')
        && (changes['payload'] || changes['modo'] || !this.catalogoPreparacionSolicitado)) {
      this.catalogoPreparacionSolicitado = true;
      this.cargarCatalogo(entradas.filter((item) => item.codigo));
    }
    if (this.modo === 'preparacion' && !this.perfilesSolicitados) this.cargarPerfilesPlataformas();
  }

  decisionActual(key: string): DecisionAcceso {
    for (const grupo of this.gruposPreparacion()) {
      const recursos = [...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos)];
      for (const recurso of recursos) {
        if (recurso.key === key) return recurso.decision;
        const perfil = recurso.perfiles.find((item) => item.key === key);
        if (perfil) return perfil.decision;
      }
    }
    return 'PENDIENTE';
  }

  cambiarDecision(key: string, decision: DecisionAcceso): void {
    const decisionFinal = this.decisionActual(key) === decision ? 'PENDIENTE' : decision;
    if (this.decisionActual(key) !== decisionFinal) this.decisionesLocalesPendientes.add(key);
    const actualizar = (recursos: RecursoPreparacion[]) => recursos.map((recurso) => {
      if (recurso.key === key) {
        const permisoInicial = Boolean(recurso.asignacionDirecta) ? 'LECTURA'
          : ['LECTURA', 'LECTURA Y ESCRITURA'].includes((recurso.permisoSolicitado ?? '').trim().toUpperCase())
            ? recurso.permisoSolicitado.trim().toUpperCase() : 'LECTURA';
        return { ...recurso, decision: decisionFinal,
          ...(recurso.fuente === 'carpetas' && decisionFinal === 'HABILITAR' ? { permisoPreparado: permisoInicial } : {}),
          ...(recurso.fuente === 'carpetas' && Boolean(recurso.asignacionDirecta) && decisionFinal === 'PENDIENTE'
            ? { permisoPreparado: '' } : {}) };
      }
      return { ...recurso, perfiles: recurso.perfiles.map((perfil) => perfil.key === key ? { ...perfil, decision: decisionFinal } : perfil) };
    });
    this.gruposPreparacion.set(this.gruposPreparacion().map((grupo) => ({
      ...grupo,
      recursos: actualizar(grupo.recursos),
      subgrupos: grupo.subgrupos.map((subgrupo) => ({ ...subgrupo, recursos: actualizar(subgrupo.recursos) })),
    })));
  }

  cambiarPermiso(key: string, permiso: string): void {
    const actualizar = (recursos: RecursoPreparacion[]) => recursos.map((recurso) => {
      if (recurso.key === key && recurso.fuente === 'carpetas') {
        if (recurso.permisoPreparado !== permiso) this.permisosLocalesPendientes.add(key);
        return { ...recurso, permisoPreparado: permiso };
      }
      return recurso;
    });
    this.gruposPreparacion.set(this.gruposPreparacion().map((grupo) => ({
      ...grupo,
      recursos: actualizar(grupo.recursos),
      subgrupos: grupo.subgrupos.map((subgrupo) => ({ ...subgrupo, recursos: actualizar(subgrupo.recursos) })),
    })));
  }

  catalogoVisible(nombreGrupo: string): boolean { return this.gruposCatalogoAbiertos().has(nombreGrupo); }

  gruposAntesMethasys(): GrupoVista<RecursoPreparacion>[] {
    return this.gruposPreparacion().filter((grupo) => ['Accesos generales', 'Intranet institucional'].includes(grupo.nombre));
  }

  gruposDespuesMethasys(): GrupoVista<RecursoPreparacion>[] {
    return this.gruposPreparacion().filter((grupo) => ['Plataformas institucionales', 'Otras plataformas institucionales'].includes(grupo.nombre));
  }

  gruposFueraDeOrden(): GrupoVista<RecursoPreparacion>[] {
    const oficiales = new Set(['Accesos generales', 'Intranet institucional', 'Methasys',
      'Plataformas institucionales', 'Otras plataformas institucionales', 'Carpetas compartidas en Drive']);
    return this.gruposPreparacion().filter((grupo) => !oficiales.has(grupo.nombre));
  }

  alternarCatalogoGrupo(nombreGrupo: string): void {
    this.todasLasSeccionesAbiertas.set(false);
    const abiertos = new Set(this.gruposCatalogoAbiertos());
    if (abiertos.has(nombreGrupo)) abiertos.delete(nombreGrupo);
    else abiertos.add(nombreGrupo);
    this.gruposCatalogoAbiertos.set(abiertos);
    if (abiertos.has(nombreGrupo)) this.cargarCatalogoCompleto();
    else this.reconstruirConAdicionales();
  }

  alternarCatalogoCompleto(): void {
    const abrir = !this.catalogoCompletoAbierto();
    this.todasLasSeccionesAbiertas.set(abrir);
    if (!abrir) this.gruposCatalogoAbiertos.set(new Set());
    else if (this.catalogoCompleto) this.reconstruirConAdicionales();
    else this.cargarCatalogoCompleto();
  }

  catalogoCompletoAbierto(): boolean {
    if (this.todasLasSeccionesAbiertas()) return true;
    const grupos = this.gruposPreparacion().map((grupo) => grupo.nombre);
    return grupos.length > 0 && grupos.every((nombre) => this.catalogoVisible(nombre));
  }

  recursosSolicitados(recursos: RecursoPreparacion[]): RecursoPreparacion[] {
    return recursos.filter((recurso) => !Boolean(recurso.asignacionDirecta)
      || (['Accesos generales', 'Intranet institucional', 'Carpetas compartidas en Drive', 'Plataformas institucionales'].includes(recurso.grupo)
        ? recurso.decision === 'HABILITAR'
        : !this.catalogoVisible(recurso.grupo)
          && (recurso.decision === 'HABILITAR' || recurso.perfiles.some((perfil) => perfil.decision === 'HABILITAR'))));
  }

  recursosArriba(grupo: string, recursos: RecursoPreparacion[]): RecursoPreparacion[] {
    if (grupo === 'Plataformas institucionales') {
      const solicitados = recursos.filter((recurso) => !Boolean(recurso.asignacionDirecta));
      const adicionalesHabilitados = recursos.flatMap((recurso) => {
        if (!Boolean(recurso.asignacionDirecta)) return [];
        if (!recurso.perfiles.length) return recurso.decision === 'HABILITAR' ? [recurso] : [];
        const perfilesHabilitados = recurso.perfiles.filter((perfil) => perfil.decision === 'HABILITAR');
        return perfilesHabilitados.length ? [{ ...recurso, perfiles: perfilesHabilitados }] : [];
      });
      return [...solicitados, ...adicionalesHabilitados];
    }
    if (grupo === 'Otras plataformas institucionales') {
      const solicitados = recursos.filter((recurso) => !Boolean(recurso.asignacionDirecta));
      const adicionalesHabilitados = recursos.flatMap((recurso) => {
        if (!Boolean(recurso.asignacionDirecta)) return [];
        if (!recurso.perfiles.length) return recurso.decision === 'HABILITAR' ? [recurso] : [];
        const perfilesHabilitados = recurso.perfiles.filter((perfil) => perfil.decision === 'HABILITAR');
        return perfilesHabilitados.length ? [{ ...recurso, perfiles: perfilesHabilitados }] : [];
      });
      return [...solicitados, ...adicionalesHabilitados];
    }
    if (!['Accesos generales', 'Intranet institucional', 'Carpetas compartidas en Drive'].includes(grupo)) {
      return this.recursosSolicitados(recursos);
    }
    const solicitados = recursos.filter((recurso) => !Boolean(recurso.asignacionDirecta));
    const habilitados = recursos.filter((recurso) => Boolean(recurso.asignacionDirecta) && recurso.decision === 'HABILITAR');
    const ordenOriginal = new Map(this.entradasSolicitadas().map((entrada, indice) => [entrada.key, indice] as const));
    const indiceOriginal = (recurso: RecursoPreparacion): number => Math.min(
      ...recurso.clavesOrigen.map((clave) => ordenOriginal.get(clave) ?? Number.MAX_SAFE_INTEGER),
      Number.MAX_SAFE_INTEGER,
    );
    solicitados.sort((a, b) => indiceOriginal(a) - indiceOriginal(b));
    return [...solicitados, ...habilitados];
  }

  recursosAdicionales(recursos: RecursoPreparacion[]): RecursoPreparacion[] {
    return recursos.flatMap((recurso) => {
      if (!Boolean(recurso.asignacionDirecta)) return [];
      if (['Accesos generales', 'Intranet institucional', 'Carpetas compartidas en Drive', 'Plataformas institucionales'].includes(recurso.grupo)) {
        if (recurso.grupo === 'Plataformas institucionales' && recurso.perfiles.length) {
          const perfilesPendientes = recurso.perfiles.filter((perfil) => perfil.decision !== 'HABILITAR');
          return perfilesPendientes.length ? [{ ...recurso, perfiles: perfilesPendientes }] : [];
        }
        return recurso.decision === 'HABILITAR' ? [] : [recurso];
      }
      if (recurso.grupo === 'Otras plataformas institucionales' && recurso.perfiles.length) {
        const perfilesPendientes = recurso.perfiles.filter((perfil) => perfil.decision !== 'HABILITAR');
        return perfilesPendientes.length ? [{ ...recurso, perfiles: perfilesPendientes }] : [];
      }
      return recurso.grupo === 'Otras plataformas institucionales' && recurso.decision === 'HABILITAR' ? [] : [recurso];
    });
  }

  mostrarIndicadorAdicional(recurso: RecursoPreparacion): boolean {
    if (!Boolean(recurso.asignacionDirecta)) return false;
    if (['Plataformas institucionales', 'Otras plataformas institucionales'].includes(recurso.grupo) && recurso.perfiles.length) {
      return recurso.perfiles.some((perfil) => perfil.decision === 'HABILITAR');
    }
    return ['Accesos generales', 'Intranet institucional', 'Carpetas compartidas en Drive', 'Plataformas institucionales', 'Otras plataformas institucionales'].includes(recurso.grupo)
      && recurso.decision === 'HABILITAR';
  }

  mostrarIndicadorPerfilAdicional(recurso: RecursoPreparacion, perfil: PerfilPreparacion): boolean {
    return Boolean(perfil.asignacionDirecta)
      && (!Boolean(recurso.asignacionDirecta)
        || (['Plataformas institucionales', 'Otras plataformas institucionales'].includes(recurso.grupo)
          && perfil.decision === 'HABILITAR'));
  }

  esAsignacionDirecta(recurso: RecursoPreparacion): boolean { return Boolean(recurso.asignacionDirecta); }
  esPerfilDirecto(perfil: PerfilPreparacion): boolean { return Boolean(perfil.asignacionDirecta); }

  perfilesVisibles(recurso: RecursoPreparacion): PerfilPreparacion[] {
    return recurso.perfiles.filter((perfil) => !Boolean(perfil.asignacionDirecta)
      || this.catalogoVisible(recurso.grupo) || perfil.decision === 'HABILITAR');
  }

  tieneRecursosAdicionales(grupo: GrupoVista<RecursoPreparacion>): boolean {
    return this.recursosAdicionales(grupo.recursos).length > 0
      || grupo.subgrupos.some((subgrupo) => this.recursosAdicionales(subgrupo.recursos).length > 0);
  }

  exportarAccesosDirectos(): PreparacionAccesoDirecto[] {
    const recursos = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    const directos: PreparacionAccesoDirecto[] = [];
    for (const recurso of recursos) {
      const perfilesDirectos = recurso.perfiles.filter((perfil) => Boolean(perfil.asignacionDirecta));
      if (recurso.fuente === 'plataformas' && perfilesDirectos.length) {
        for (const perfil of perfilesDirectos) if (perfil.decision !== 'PENDIENTE') directos.push({
          fuente: 'plataformas', codigo: recurso.codigo, idSistema: recurso.sistema!.idSistema,
          perfil: perfil.perfil, decision: perfil.decision as DecisionPreparacion,
        });
      } else if (Boolean(recurso.asignacionDirecta) && recurso.decision !== 'PENDIENTE') {
        directos.push({ fuente: recurso.fuente, codigo: recurso.codigo, idSistema: recurso.sistema!.idSistema,
          decision: recurso.decision as DecisionPreparacion,
          ...(recurso.fuente === 'carpetas' ? { permisoPreparado: recurso.permisoPreparado } : {}) });
      }
    }
    return directos;
  }

  private cargarCatalogoCompleto(): void {
    if (this.catalogoCompleto) { this.reconstruirConAdicionales(); return; }
    if (this.cargarCatalogoEnCurso) return;
    this.cargarCatalogoEnCurso = true;
    this.catalogoCompletoCargando.set(true);
    this.errorCatalogoCompleto.set('');
    this.catalogoApi.listarSistemas().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (sistemas) => {
        this.catalogoCompleto = sistemas;
        this.cargarCatalogoEnCurso = false;
        this.catalogoCompletoCargando.set(false);
        this.reconstruirConAdicionales();
      },
      error: () => {
        this.cargarCatalogoEnCurso = false;
        this.catalogoCompletoCargando.set(false);
        this.errorCatalogoCompleto.set('No se pudo cargar el catálogo completo.');
      },
    });
  }

  reintentarPerfiles(): void { this.cargarPerfilesPlataformas(true); }

  decisionPlataformaBloqueada(recurso: RecursoPreparacion): boolean {
    return recurso.fuente === 'plataformas' && (this.cargandoPerfiles() || Boolean(this.errorPerfiles()));
  }

  private cargarPerfilesPlataformas(reintento = false): void {
    if (this.perfilesSolicitados && !reintento) return;
    if (this.cargandoPerfiles()) return;
    this.perfilesSolicitados = true;
    this.cargandoPerfiles.set(true);
    this.errorPerfiles.set('');
    this.api.listarPerfilesPlataformas().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (perfiles) => {
        this.perfilesCatalogo.set(perfiles);
        this.perfilesCargados = true;
        this.cargandoPerfiles.set(false);
        this.reagruparConPerfiles();
      },
      error: () => {
        this.perfilesSolicitados = false;
        this.cargandoPerfiles.set(false);
        this.errorPerfiles.set('No se pudo cargar el catálogo de perfiles de plataformas. Los sistemas siguen disponibles; reintenta para revisar sus perfiles.');
      },
    });
  }

  private reagruparConPerfiles(): void {
    if (this.modo !== 'preparacion') return;
    const entradas = this.entradasSolicitadas().filter((item) => item.codigo);
    const grupos = this.agruparPreparacion(entradas, this.catalogoSolicitado, this.ordenCatalogo(this.catalogoSolicitado));
    this.gruposPreparacion.set(this.asegurarCategoriasAcceso(grupos));
    this.restaurarProgreso(this.progreso, true);
    if (this.catalogoCompleto || this.todasLasSeccionesAbiertas() || this.gruposCatalogoAbiertos().size) this.reconstruirConAdicionales();
  }

  private reconstruirConAdicionales(): void {
    const gruposActuales = this.gruposPreparacion();
    const recursosAdicionalesPersistentes = gruposActuales
      .filter((grupo) => ['Accesos generales', 'Intranet institucional', 'Carpetas compartidas en Drive', 'Plataformas institucionales', 'Otras plataformas institucionales'].includes(grupo.nombre))
      .flatMap((grupo) => [...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos)])
      .filter((recurso) => Boolean(recurso.asignacionDirecta)
        && (recurso.decision === 'HABILITAR'
          || (['Otras plataformas institucionales', 'Plataformas institucionales'].includes(recurso.grupo)
            && recurso.perfiles.some((perfil) => perfil.decision === 'HABILITAR'))));
    const solicitadosActuales = gruposActuales.flatMap((grupo) => [
      ...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]).filter((recurso) => !Boolean(recurso.asignacionDirecta));
    if (!this.catalogoCompleto) return;
    const solicitados = solicitadosActuales.map((recurso) => {
      const sistema = recurso.sistema ?? this.catalogoCompleto!.find((item) => item.codigoCatalogo === recurso.codigo) ?? null;
      if (!sistema) return recurso;
      const actualizado = { ...recurso, sistema, nombre: recurso.nombre || sistema.nombre,
        grupo: this.categoriaAcceso(sistema.grupo), subgrupo: recurso.subgrupo || sistema.subgrupo || '' };
      if (actualizado.grupo !== 'Otras plataformas institucionales' || actualizado.fuente !== 'plataformas'
          || sistema.codigoCatalogo === 'APP-007') return actualizado;
      return { ...actualizado, perfiles: this.agregarPerfilesDeCatalogo(actualizado, sistema) };
    });
    let abiertos = new Set(this.gruposCatalogoAbiertos());
    if (this.todasLasSeccionesAbiertas()) {
      abiertos = new Set(this.catalogoCompleto.filter((sistema) => this.catalogoAplicaAlModo(sistema)).map((sistema) => this.categoriaAcceso(sistema.grupo)));
      this.gruposCatalogoAbiertos.set(abiertos);
    }
    const idsSolicitados = new Set(solicitados.map((recurso) => recurso.sistema?.idSistema).filter((id): id is number => id !== undefined));
    const clavesSolicitadas = new Set(solicitados.map((recurso) => `${recurso.fuente}:${recurso.codigo}`));
    const recursosDirectos: RecursoPreparacion[] = [];
    const clavesDirectas = new Set<string>();
    const sistemasDirectosGuardados = this.catalogoCompleto.filter((sistema) => this.catalogoAplicaAlModo(sistema)
      && (this.progreso?.accesosDirectos ?? []).some((entrada) => entrada.decision === 'HABILITAR'
        && entrada.idSistema === sistema.idSistema && entrada.codigo === sistema.codigoCatalogo));
    for (const sistema of sistemasDirectosGuardados) {
      if (idsSolicitados.has(sistema.idSistema)
          || clavesSolicitadas.has(`${this.fuenteSistema(sistema)}:${sistema.codigoCatalogo}`)) continue;
      const recurso = this.crearRecursoDirecto(sistema);
      recursosDirectos.push(recurso);
      clavesDirectas.add(recurso.key);
    }
    for (const nombreGrupo of abiertos) {
      const sistemas = this.catalogoCompleto.filter((sistema) => this.categoriaAcceso(sistema.grupo) === nombreGrupo
        && this.catalogoAplicaAlModo(sistema) && !idsSolicitados.has(sistema.idSistema)
        && !clavesSolicitadas.has(`${this.fuenteSistema(sistema)}:${sistema.codigoCatalogo}`)
        && !clavesDirectas.has(`direct:${sistema.idSistema}`));
      for (const sistema of sistemas) {
        const recurso = this.crearRecursoDirecto(sistema);
        recursosDirectos.push(recurso);
        clavesDirectas.add(recurso.key);
      }
    }
    const indicesDirectos = new Map(recursosDirectos.map((recurso, indice) => [recurso.key, indice] as const));
    for (const recurso of recursosAdicionalesPersistentes) {
      const indice = indicesDirectos.get(recurso.key);
      if (indice === undefined) recursosDirectos.push(recurso);
      else recursosDirectos[indice] = recurso;
    }
    const reconstruidos = this.asegurarCategoriasAcceso(this.agruparPorGrupo([...solicitados, ...recursosDirectos],
      (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }),
      this.ordenCatalogo(this.catalogoCompleto), (recurso) => recurso.codigo));
    this.gruposPreparacion.set(reconstruidos);
  }

  private catalogoAplicaAlModo(sistema: SistemaCatalogo): boolean {
    const grupo = this.categoriaAcceso(sistema.grupo);
    if (sistema.estadoSistema !== 'Activo') return false;
    if (this.modo === 'carpetas-preparacion') return grupo === 'Carpetas compartidas en Drive';
    return grupo !== 'Carpetas compartidas en Drive' && grupo !== 'Methasys';
  }

  private hayAdicionalesHabilitadosGuardados(): boolean {
    return (this.progreso?.accesosDirectos ?? []).some((entrada) => entrada.decision === 'HABILITAR'
      && (this.modo !== 'carpetas-preparacion' || entrada.fuente === 'carpetas'));
  }

  private categoriaAcceso(grupo: string): string {
    const nombre = grupo.trim();
    const gruposOficiales = new Set(['Accesos generales', 'Intranet institucional', 'Methasys',
      'Plataformas institucionales', 'Otras plataformas institucionales', 'Carpetas compartidas en Drive']);
    return gruposOficiales.has(nombre) ? nombre : nombre || 'Grupo no informado';
  }

  private asegurarCategoriasAcceso(grupos: GrupoVista<RecursoPreparacion>[]): GrupoVista<RecursoPreparacion>[] {
    if (this.modo !== 'preparacion') return grupos;
    const nombres = ['Accesos generales', 'Intranet institucional', 'Plataformas institucionales', 'Otras plataformas institucionales'];
    const porNombre = new Map(grupos.map((grupo) => [grupo.nombre, grupo]));
    const oficiales = nombres.map((nombre) => porNombre.get(nombre) ?? { nombre, recursos: [], subgrupos: [] });
    const extras = grupos.filter((grupo) => !nombres.includes(grupo.nombre) && grupo.nombre !== 'Methasys');
    return [...oficiales, ...extras];
  }

  private fuenteSistema(sistema: SistemaCatalogo): FuenteAccesoDirecto {
    switch (this.categoriaAcceso(sistema.grupo)) {
      case 'Carpetas compartidas en Drive': return 'carpetas';
      case 'Intranet institucional': return 'intranets';
      case 'Plataformas institucionales':
      case 'Otras plataformas institucionales': return 'plataformas';
      default: return 'accesos';
    }
  }

  private crearRecursoDirecto(sistema: SistemaCatalogo): RecursoPreparacion {
    const fuente = this.fuenteSistema(sistema);
    const perfiles = fuente === 'plataformas' && this.categoriaAcceso(sistema.grupo) === 'Otras plataformas institucionales'
      && sistema.codigoCatalogo !== 'APP-007'
      ? (this.perfilesCatalogo()[sistema.codigoCatalogo] ?? []).map((perfil, index) => {
        const guardado = this.progreso?.accesosDirectos?.find((item) => item.idSistema === sistema.idSistema
          && item.codigo === sistema.codigoCatalogo && this.normalizarPerfil(item.perfil ?? '') === this.normalizarPerfil(perfil));
        return { key: `direct-profile:${sistema.idSistema}:${index}`, perfil, perfilInformado: true,
          decision: guardado?.decision ?? 'PENDIENTE' as const, asignacionDirecta: true };
      }) : [];
    const directo: RecursoPreparacion = {
      key: `direct:${sistema.idSistema}`, codigo: sistema.codigoCatalogo, nombre: sistema.nombre,
      grupo: this.categoriaAcceso(sistema.grupo),
      subgrupo: sistema.subgrupo ?? '', sistema, fuente, perfiles,
      decision: this.progreso?.accesosDirectos?.find((item) => item.idSistema === sistema.idSistema
        && item.codigo === sistema.codigoCatalogo && !item.perfil)?.decision ?? 'PENDIENTE',
      permisoSolicitado: '',
      permisoPreparado: fuente === 'carpetas'
        ? this.progreso?.accesosDirectos?.find((item) => item.idSistema === sistema.idSistema)?.permisoPreparado ?? '' : '',
      clavesOrigen: [], asignacionDirecta: true,
    };
    return directo;
  }

  exportarPreparacion(): Pick<SolicitudPreparacion, 'accesos' | 'intranets' | 'plataformas' | 'carpetas'> {
    const filas = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]).filter((recurso) => !Boolean(recurso.asignacionDirecta));
    const accesos: PreparacionRecurso[] = [];
    const intranets: PreparacionRecurso[] = [];
    const plataformas: PreparacionPerfilPlataforma[] = [];
    const carpetas: PreparacionCarpeta[] = [];
    for (const recurso of filas) {
      if (recurso.fuente === 'plataformas') {
        if (recurso.perfiles.length) {
          for (const perfil of recurso.perfiles.filter((item) => !Boolean(item.asignacionDirecta))) plataformas.push({
            claveOrigen: perfil.key,
            codigo: recurso.codigo,
            idSistema: recurso.sistema?.idSistema ?? null,
            perfil: perfil.perfilInformado ? perfil.perfil : '',
            decision: perfil.decision as DecisionPreparacion,
          });
        } else {
          for (const claveOrigen of recurso.clavesOrigen) plataformas.push({
            claveOrigen,
            codigo: recurso.codigo,
            idSistema: recurso.sistema?.idSistema ?? null,
            perfil: '',
            decision: recurso.decision as DecisionPreparacion,
          });
        }
        continue;
      }
      if (recurso.fuente === 'carpetas') {
        carpetas.push({ claveOrigen: recurso.key, codigo: recurso.codigo,
          idSistema: recurso.sistema?.idSistema ?? null, permisoSolicitado: recurso.permisoSolicitado,
          permisoPreparado: recurso.permisoPreparado,
          decision: recurso.decision as DecisionPreparacion });
      } else {
        const entrada: PreparacionRecurso = { claveOrigen: recurso.key, codigo: recurso.codigo,
          idSistema: recurso.sistema?.idSistema ?? null, decision: recurso.decision as DecisionPreparacion };
        (recurso.fuente === 'intranets' ? intranets : accesos).push(entrada);
      }
    }
    return { accesos, intranets, plataformas, carpetas };
  }

  detalleHabilitacion(): { categoria: string; nombre: string; codigo: string; detalle?: string }[] {
    const recursos = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    return recursos.flatMap((recurso) => {
      if (recurso.fuente === 'plataformas') {
        const perfiles = recurso.perfiles.filter((perfil) => perfil.decision === 'HABILITAR');
        if (perfiles.length) return perfiles.map((perfil) => ({
          categoria: recurso.grupo, nombre: recurso.nombre, codigo: recurso.codigo, detalle: perfil.perfil,
        }));
      }
      if (recurso.decision !== 'HABILITAR') return [];
      return [{ categoria: recurso.grupo, nombre: recurso.nombre, codigo: recurso.codigo,
        ...(recurso.fuente === 'carpetas' ? { detalle: recurso.permisoPreparado || recurso.permisoSolicitado } : {}) }];
    });
  }

  validarParaAprobacion(): boolean {
    return this.motivosValidacionAprobacion().length === 0;
  }

  motivosValidacionAprobacion(): string[] {
    const motivos: string[] = [];
    if (this.cargandoCatalogo()) motivos.push('Espera a que termine la consulta del catálogo de sistemas.');
    if (this.errorCatalogo()) motivos.push(this.errorCatalogo());
    if (this.cargandoPerfiles()) motivos.push('Espera a que termine la consulta del catálogo de perfiles de plataformas.');
    if (this.errorPerfiles()) motivos.push(this.errorPerfiles());
    const recursos = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    for (const recurso of recursos) {
      if (Boolean(recurso.asignacionDirecta) && recurso.decision === 'PENDIENTE'
          && recurso.perfiles.every((perfil) => perfil.decision === 'PENDIENTE')) continue;
      const referencia = `${recurso.nombre} (${recurso.codigo})`;
      if (!recurso.sistema || !recurso.codigo || recurso.sistema.codigoCatalogo !== recurso.codigo) {
        motivos.push(`No se encontró ${referencia} en el catálogo de sistemas.`);
        continue;
      }
      if (recurso.fuente === 'plataformas') {
        if (recurso.perfiles.length) {
          for (const perfil of recurso.perfiles) {
            if ((Boolean(recurso.asignacionDirecta) || Boolean(perfil.asignacionDirecta))
                && perfil.decision === 'PENDIENTE') continue;
            if (!perfil.perfilInformado) {
              motivos.push(`${referencia}: el perfil está vacío y debe corregirse antes de aprobar.`);
            } else if (!this.perfilReconocido(recurso.codigo, perfil.perfil)) {
              motivos.push(`${referencia}: el perfil «${perfil.perfil}» no pertenece al catálogo de perfiles de esta plataforma.`);
            }
            if (perfil.decision === 'PENDIENTE') motivos.push(`${referencia}: falta decidir el perfil «${perfil.perfil}».`);
            if (perfil.decision === 'HABILITAR' && recurso.sistema.estadoSistema !== 'Activo') {
              motivos.push(`${referencia}: el sistema está inactivo y no permite habilitar «${perfil.perfil}».`);
            }
          }
        } else {
          if (recurso.decision === 'PENDIENTE') motivos.push(`${referencia}: falta seleccionar una decisión para el recurso.`);
          if (recurso.decision === 'HABILITAR' && recurso.sistema.estadoSistema !== 'Activo') {
            motivos.push(`${referencia}: el recurso no se puede habilitar porque el sistema está inactivo.`);
          }
        }
        continue;
      }
      if (recurso.decision === 'PENDIENTE') motivos.push(`${referencia}: falta seleccionar una decisión.`);
      if (recurso.decision === 'HABILITAR' && recurso.sistema.estadoSistema !== 'Activo') {
        motivos.push(`${referencia}: el sistema está inactivo y no permite habilitarlo.`);
      }
      if (recurso.fuente === 'carpetas' && recurso.decision === 'HABILITAR'
          && !['LECTURA', 'LECTURA Y ESCRITURA'].includes(recurso.permisoPreparado ?? '')) {
        motivos.push(`${referencia}: selecciona un permiso válido para la carpeta.`);
      }
    }
    if (this.elementosSinCodigo().length) motivos.push('Hay recursos solicitados sin código de catálogo.');
    return motivos;
  }

  destinoMotivoAprobacion(motivo: string): string {
    const seccion = this.modo === 'carpetas-preparacion' ? 'carpetas-preparacion-seccion' : 'accesos-preparacion-seccion';
    if ((this.cargandoCatalogo() && motivo.startsWith('Espera a que termine'))
        || (this.errorCatalogo() && motivo === this.errorCatalogo())
        || motivo.includes('recursos solicitados sin código')) {
      return requisitoTargetId(seccion);
    }
    for (const grupo of this.gruposPreparacion()) {
      const recursos = [...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos)];
      for (const recurso of recursos) {
        const referencia = `${recurso.nombre} (${recurso.codigo})`;
        if (!motivo.includes(referencia)) continue;
        const perfil = recurso.perfiles.find((item) => item.perfil && motivo.includes(`perfil «${item.perfil}»`));
        if (perfil) {
          return motivo.includes('falta decidir')
            ? this.targetDecisionId(perfil.key)
            : this.targetProfileId(perfil.key);
        }
        if (motivo.includes('permiso válido')) return this.targetPermisoId(recurso.key);
        if (motivo.includes('falta seleccionar una decisión')) return this.targetDecisionId(recurso.key);
        return this.targetRecursoId(recurso.key);
      }
    }
    return requisitoTargetId(seccion);
  }

  targetRecursoId(key: string): string { return requisitoTargetId(`${this.modo}-recurso`, key); }
  targetProfileId(key: string): string { return requisitoTargetId(`${this.modo}-perfil`, key); }
  targetDecisionId(key: string): string { return requisitoTargetId(`${this.modo}-decision`, key); }
  targetPermisoId(key: string): string { return requisitoTargetId(`${this.modo}-permiso`, key); }

  etiquetaFuente(fuente: FuenteSolicitud): string {
    return fuente === 'accesos' ? 'Acceso' : fuente === 'intranets' ? 'Intranet'
      : fuente === 'plataformas' ? 'Plataforma' : 'Carpeta';
  }

  iconoGrupo(grupo: string): string {
    const nombre = grupo.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase();
    if (nombre.includes('intranet')) return 'language';
    if (nombre.includes('plataforma')) return 'apps';
    if (nombre.includes('carpeta') || nombre.includes('drive')) return 'folder_shared';
    return 'vpn_key';
  }

  textoCampo(value: JsonValue): string {
    if (value === null) return 'No informado';
    if (typeof value === 'object') return JSON.stringify(value);
    return String(value);
  }

  nombreCampo(key: string): string {
    const etiquetas: Record<string, string> = { codigo: 'Código', grupo: 'Grupo', subgrupo: 'Subgrupo', recurso: 'Recurso', perfil: 'Perfil' };
    return etiquetas[key] ?? key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/^./, (char) => char.toLocaleUpperCase());
  }

  private cargarCatalogo(entradas: EntradaSolicitada[]): void {
    const codigos = [...new Set(entradas.map((item) => item.codigo))];
    this.errorCatalogo.set('');
    this.gruposPreparacion.set(this.asegurarCategoriasAcceso([]));
    if (!codigos.length) {
      this.cargandoCatalogo.set(false);
      if (this.hayAdicionalesHabilitadosGuardados()) this.cargarCatalogoCompleto();
      return;
    }
    this.cargandoCatalogo.set(true);
    this.api.buscarCatalogoSistemas(codigos).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (sistemas) => {
        this.catalogoSolicitado = sistemas;
        this.gruposPreparacion.set(this.asegurarCategoriasAcceso(this.agruparPreparacion(entradas, sistemas, this.ordenCatalogo(sistemas))));
        this.cargandoCatalogo.set(false);
        if (this.todasLasSeccionesAbiertas() || this.gruposCatalogoAbiertos().size) this.reconstruirConAdicionales();
        else if (this.hayAdicionalesHabilitadosGuardados()) this.cargarCatalogoCompleto();
        if (this.perfilesCargados) this.reagruparConPerfiles();
      },
      error: (error: unknown) => {
        this.errorCatalogo.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de sistemas.');
        this.catalogoSolicitado = [];
        this.gruposPreparacion.set(this.asegurarCategoriasAcceso(this.agruparPreparacion(entradas, [], new Map())));
        this.cargandoCatalogo.set(false);
        if (this.todasLasSeccionesAbiertas() || this.gruposCatalogoAbiertos().size || this.hayAdicionalesHabilitadosGuardados()) this.cargarCatalogoCompleto();
      },
    });
  }

  private entradasSolicitadas(): EntradaSolicitada[] {
    const result: EntradaSolicitada[] = [];
    const payload = this.objeto(this.payload);
    const fuentes: FuenteSolicitud[] = this.modo === 'carpetas-original' || this.modo === 'carpetas-preparacion'
      ? ['carpetas'] : ['accesos', 'intranets', 'plataformas'];
    for (const fuente of fuentes) {
      const lista = payload[fuente];
      if (!Array.isArray(lista)) continue;
      lista.forEach((value, index) => {
        const objeto = this.objeto(value);
        const codigo = this.escalar(objeto['codigo']).trim();
        result.push({
          key: `${fuente}:${index}`,
          fuente,
          ruta: `${fuente}[${index}]`,
          codigo,
          grupo: this.escalar(objeto['grupo']).trim() || 'Grupo no informado',
          subgrupo: this.escalar(objeto['subgrupo']).trim(),
          recurso: this.escalar(objeto['recurso']).trim(),
          perfil: this.escalar(objeto['perfil']).trim(),
          permiso: this.escalar(objeto['permiso']),
          valorOriginal: value,
        });
      });
    }
    return result;
  }

  private crearElementosSinCodigo(): ElementoSinCodigo[] {
    return this.entradasSolicitadas().filter((item) => !item.codigo).map((item) => {
      const objeto = this.objeto(item.valorOriginal);
      const campos = Object.entries(objeto).map(([key, value]) => ({ etiqueta: this.nombreCampo(key), valor: this.textoCampo(value) }));
      if (!campos.length) campos.push({ etiqueta: 'Contenido recibido', valor: this.textoCampo(item.valorOriginal) });
      return { ruta: item.ruta, campos };
    });
  }

  private agruparOriginales(entradas: EntradaSolicitada[], ordenCatalogo = new Map<string, number>()): GrupoVista<RecursoOriginal>[] {
    const plataformas = new Map<string, RecursoOriginal>();
    const recursos: RecursoOriginal[] = [];
    for (const item of entradas) {
      if (item.fuente === 'plataformas') {
        let plataforma = plataformas.get(item.codigo);
        if (!plataforma) {
          plataforma = { key: item.codigo, codigo: item.codigo, grupo: item.grupo, subgrupo: item.subgrupo,
            nombre: item.recurso, permiso: '', fuentes: ['plataformas'], perfiles: [] };
          plataformas.set(item.codigo, plataforma);
          recursos.push(plataforma);
        }
        if (item.perfil && item.codigo !== 'APP-007') plataforma.perfiles.push(item.perfil);
      } else {
        recursos.push({ key: item.key, codigo: item.codigo, grupo: item.grupo, subgrupo: item.subgrupo,
          nombre: item.recurso, permiso: item.permiso, fuentes: [item.fuente], perfiles: [] });
      }
    }
    return this.agruparPorGrupo(recursos, (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }),
      ordenCatalogo, (recurso) => recurso.codigo);
  }

  private agruparPreparacion(entradas: EntradaSolicitada[], catalogo: SistemaCatalogo[],
    ordenCatalogo: ReadonlyMap<string, number>): GrupoVista<RecursoPreparacion>[] {
    const porCodigo = new Map(catalogo.map((sistema) => [sistema.codigoCatalogo, sistema]));
    const preparados: RecursoPreparacion[] = [];
    const plataformas = new Map<string, RecursoPreparacion>();

    for (const item of entradas) {
      const sistema = porCodigo.get(item.codigo) ?? null;
      const esCarpeta = item.fuente === 'carpetas';
      const grupo = sistema ? this.categoriaAcceso(sistema.grupo) : (esCarpeta ? 'Sin coincidencia en catálogo' : this.categoriaAcceso(item.grupo));
      const subgrupo = sistema?.subgrupo ?? (esCarpeta ? '' : item.subgrupo);
      if (item.fuente === 'plataformas') {
        let plataforma = plataformas.get(item.codigo);
        if (!plataforma) {
          plataforma = {
            key: `plataforma:${item.codigo}`,
            codigo: item.codigo,
            nombre: item.recurso || sistema?.nombre || '',
            grupo,
            subgrupo: subgrupo ?? '',
            sistema,
            fuente: item.fuente,
            perfiles: [],
            decision: 'PENDIENTE',
            permisoSolicitado: '',
            permisoPreparado: '',
            clavesOrigen: [],
          };
          plataformas.set(item.codigo, plataforma);
          preparados.push(plataforma);
        }
        if (this.esRecursoPlataformaSinPerfiles(item)) plataforma.clavesOrigen.push(item.key);
        else plataforma.perfiles.push({ key: item.key, perfil: item.perfil || 'Perfil no informado',
          perfilInformado: Boolean(item.perfil), decision: 'PENDIENTE' });
      } else {
        preparados.push({
          key: item.key,
          codigo: sistema?.codigoCatalogo ?? item.codigo,
          nombre: item.recurso || sistema?.nombre || '',
          grupo,
          subgrupo: subgrupo ?? '',
          sistema,
          fuente: item.fuente,
          perfiles: [],
          decision: 'PENDIENTE',
          permisoSolicitado: item.permiso,
          permisoPreparado: esCarpeta ? item.permiso : '',
          clavesOrigen: [item.key],
        });
      }
    }
    const restaurados = preparados.map((recurso) => this.restaurarRecurso(recurso, this.progreso, false));
    this.registrarRevisionAplicada(this.progreso);
    return this.asegurarCategoriasAcceso(this.agruparPorGrupo(restaurados, (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }),
      ordenCatalogo, (recurso) => recurso.codigo));
  }

  private restaurarProgreso(progreso: SolicitudPreparacion | null, conservarDecisionesLocales: boolean): void {
    if (!progreso || this.progresoEsAntiguo(progreso)) return;
    this.gruposPreparacion.set(this.gruposPreparacion().map((grupo) => ({
      ...grupo,
      recursos: grupo.recursos.map((recurso) => this.restaurarRecurso(recurso, progreso, conservarDecisionesLocales)),
      subgrupos: grupo.subgrupos.map((subgrupo) => ({
        ...subgrupo,
        recursos: subgrupo.recursos.map((recurso) => this.restaurarRecurso(recurso, progreso, conservarDecisionesLocales)),
      })),
    })));
    this.registrarRevisionAplicada(progreso);
  }

  private restaurarRecurso(recurso: RecursoPreparacion, progreso: SolicitudPreparacion | null,
    conservarDecisionesLocales: boolean): RecursoPreparacion {
    if (!progreso) return recurso;
    if (Boolean(recurso.asignacionDirecta)) {
      const entradas = progreso.accesosDirectos ?? [];
      if (recurso.fuente === 'plataformas' && recurso.perfiles.length) {
        return { ...recurso, perfiles: recurso.perfiles.map((perfil) => {
          const entrada = entradas.find((item) => item.fuente === 'plataformas' && item.idSistema === recurso.sistema?.idSistema
            && item.codigo === recurso.codigo && this.normalizarPerfil(item.perfil ?? '') === this.normalizarPerfil(perfil.perfil));
          return entrada ? { ...perfil, decision: this.decisionRestaurada(perfil.key, perfil.decision,
            entrada.decision, conservarDecisionesLocales) } : perfil;
        }) };
      }
      const entrada = entradas.find((item) => item.fuente === recurso.fuente
        && item.idSistema === recurso.sistema?.idSistema && item.codigo === recurso.codigo);
      return entrada ? { ...recurso,
        decision: this.decisionRestaurada(recurso.key, recurso.decision, entrada.decision, conservarDecisionesLocales),
        permisoPreparado: entrada.permisoPreparado ?? recurso.permisoPreparado,
      } : recurso;
    }
    if (recurso.fuente === 'plataformas') {
      if (!recurso.perfiles.length) {
        const entrada = recurso.clavesOrigen.map((claveOrigen) => progreso.plataformas
          .find((item) => item.claveOrigen === claveOrigen && item.codigo === recurso.codigo))
          .find((item) => item !== undefined);
        return entrada ? { ...recurso, decision: this.decisionRestaurada(
          entrada.claveOrigen, recurso.decision, entrada.decision, conservarDecisionesLocales) } : recurso;
      }
      return { ...recurso, perfiles: recurso.perfiles.map((perfil) => {
        const entrada = progreso.plataformas.find((item) => item.claveOrigen === perfil.key && item.codigo === recurso.codigo);
        return entrada ? { ...perfil, decision: this.decisionRestaurada(
          perfil.key, perfil.decision, entrada.decision, conservarDecisionesLocales) } : perfil;
      }) };
    }
    if (recurso.fuente === 'carpetas') {
      const entrada = progreso.carpetas.find((item) => item.claveOrigen === recurso.key && item.codigo === recurso.codigo);
      if (!entrada) return recurso;
      const permisoGuardado = entrada.permisoPreparado ?? entrada.permisoSolicitado ?? recurso.permisoSolicitado;
      return { ...recurso,
        decision: this.decisionRestaurada(recurso.key, recurso.decision, entrada.decision, conservarDecisionesLocales),
        permisoPreparado: this.permisoRestaurado(recurso.key, recurso.permisoPreparado, permisoGuardado, conservarDecisionesLocales),
      };
    }
    const entradas = recurso.fuente === 'accesos' ? progreso.accesos : progreso.intranets;
    const entrada = entradas.find((item) => item.claveOrigen === recurso.key && item.codigo === recurso.codigo);
    return entrada ? { ...recurso, decision: this.decisionRestaurada(
      recurso.key, recurso.decision, entrada.decision, conservarDecisionesLocales) } : recurso;
  }

  private permisoRestaurado(key: string, actual: string, guardado: string, conservarPermisosLocales: boolean): string {
    if (!conservarPermisosLocales || !this.permisosLocalesPendientes.has(key)) return guardado;
    if (guardado === actual) this.permisosLocalesPendientes.delete(key);
    return actual;
  }

  private decisionRestaurada(key: string, actual: DecisionAcceso, guardada: DecisionAcceso,
    conservarDecisionesLocales: boolean): DecisionAcceso {
    if (!conservarDecisionesLocales || !this.decisionesLocalesPendientes.has(key)) return guardada;
    if (guardada === actual) this.decisionesLocalesPendientes.delete(key);
    return actual;
  }

  private progresoEsAntiguo(progreso: SolicitudPreparacion): boolean {
    const revision = progreso.revision;
    if (this.revisionProgresoAplicada === null) return false;
    return revision === undefined || revision < this.revisionProgresoAplicada;
  }

  private registrarRevisionAplicada(progreso: SolicitudPreparacion | null): void {
    if (typeof progreso?.revision === 'number') {
      this.revisionProgresoAplicada = Math.max(this.revisionProgresoAplicada ?? progreso.revision, progreso.revision);
    }
  }

  private agruparPorGrupo<T>(items: T[], ubicacion: (item: T) => { grupo: string; subgrupo: string },
    ordenCatalogo: ReadonlyMap<string, number>, codigo: (item: T) => string): GrupoVista<T>[] {
    const grupos = new Map<string, { directos: T[]; subgrupos: Map<string, T[]> }>();
    for (const item of items) {
      const { grupo, subgrupo } = ubicacion(item);
      let destino = grupos.get(grupo);
      if (!destino) { destino = { directos: [], subgrupos: new Map() }; grupos.set(grupo, destino); }
      if (!subgrupo) destino.directos.push(item);
      else {
        const recursos = destino.subgrupos.get(subgrupo) ?? [];
        recursos.push(item);
        destino.subgrupos.set(subgrupo, recursos);
      }
    }
    const ordenados = [...grupos.entries()].map(([nombre, datos]) => ({
      nombre,
      recursos: ordenarPorCatalogo(datos.directos, codigo, ordenCatalogo),
      subgrupos: [...datos.subgrupos.entries()].map(([subgrupo, recursos], indice) => ({
        nombre: subgrupo,
        indice,
        recursos: ordenarPorCatalogo(recursos, codigo, ordenCatalogo),
        prioridad: Math.min(...recursos.map((recurso) => ordenCatalogo.get(codigo(recurso)) ?? Number.MAX_SAFE_INTEGER)),
      })).sort((a, b) => a.prioridad - b.prioridad || a.indice - b.indice)
        .map(({ nombre, recursos }) => ({ nombre, recursos })),
    }));
    return ordenarGruposAcceso(ordenados);
  }

  private ordenCatalogo(catalogo: SistemaCatalogo[]): Map<string, number> {
    return new Map(catalogo.map((sistema, indice) => [sistema.codigoCatalogo, indice] as const));
  }

  private esRecursoPlataformaSinPerfiles(item: EntradaSolicitada): boolean {
    return item.codigo === 'APP-007'
      || (!item.perfil && !(this.perfilesCatalogo()[item.codigo]?.length));
  }

  perfilReconocido(codigo: string, perfil: string): boolean {
    const clave = this.normalizarPerfil(perfil);
    if (!clave) return false;
    if (codigo === 'APP-005'
        && clave === this.normalizarPerfil('ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR')) return true;
    return (this.perfilesCatalogo()[codigo] ?? []).some((oficial) => this.normalizarPerfil(oficial) === clave);
  }

  private agregarPerfilesDeCatalogo(recurso: RecursoPreparacion, sistema: SistemaCatalogo): PerfilPreparacion[] {
    const perfilesSolicitados = recurso.perfiles.filter((perfil) => !Boolean(perfil.asignacionDirecta));
    const directosExistentes = new Map<string, PerfilPreparacion>();
    for (const perfil of recurso.perfiles.filter((item) => Boolean(item.asignacionDirecta))) {
      const normalizado = this.normalizarPerfil(perfil.perfil);
      if (normalizado && !directosExistentes.has(normalizado)) directosExistentes.set(normalizado, perfil);
    }
    const vistos = new Set(perfilesSolicitados
      .flatMap((perfil) => this.clavesPerfilesEquivalentes(recurso.codigo, perfil.perfil)));
    const perfilesAdicionales: PerfilPreparacion[] = [];
    for (const perfil of this.perfilesCatalogo()[sistema.codigoCatalogo] ?? []) {
      const normalizado = this.normalizarPerfil(perfil);
      if (!normalizado || vistos.has(normalizado)) continue;
      vistos.add(normalizado);
      const key = `direct-profile:${sistema.idSistema}:${normalizado}`;
      const actual = directosExistentes.get(normalizado);
      const guardado = this.progreso?.accesosDirectos?.find((item) => item.fuente === 'plataformas'
        && item.idSistema === sistema.idSistema && item.codigo === sistema.codigoCatalogo
        && this.normalizarPerfil(item.perfil ?? '') === normalizado);
      const decision = actual ? this.decisionRestaurada(actual.key, actual.decision,
        guardado?.decision ?? actual.decision, true) : guardado?.decision ?? 'PENDIENTE';
      perfilesAdicionales.push({ key, perfil, perfilInformado: true, decision, asignacionDirecta: true });
    }
    return [...perfilesSolicitados, ...perfilesAdicionales];
  }

  private clavesPerfilesEquivalentes(codigo: string, perfil: string): string[] {
    const normalizado = this.normalizarPerfil(perfil);
    if (codigo === 'APP-005'
        && normalizado === this.normalizarPerfil('ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR')) {
      return (this.perfilesCatalogo()[codigo] ?? []).map((item) => this.normalizarPerfil(item));
    }
    return normalizado ? [normalizado] : [];
  }

  private normalizarPerfil(valor: string): string {
    return valor.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().replace(/\s+/g, ' ').toLocaleLowerCase();
  }

  private objeto(value: JsonValue | undefined): Record<string, JsonValue> {
    return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, JsonValue> : {};
  }

  private escalar(value: JsonValue | undefined): string {
    return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
  }
}
