import { CommonModule } from '@angular/common';
import { Component, DestroyRef, Input, OnChanges, SimpleChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { forkJoin, of } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionCarpeta, PreparacionPerfilPlataforma, PreparacionRecurso, SolicitudPreparacion } from '../models/solicitud.model';
import { ordenarGruposAcceso, ordenarPorCatalogo } from '../../../shared/utils/acceso-order.util';
import { requisitoTargetId } from '../utils/requisito-target.util';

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
  private readonly destroyRef = inject(DestroyRef);

  readonly gruposOriginales = signal<GrupoVista<RecursoOriginal>[]>([]);
  readonly gruposPreparacion = signal<GrupoVista<RecursoPreparacion>[]>([]);
  readonly elementosSinCodigo = signal<ElementoSinCodigo[]>([]);
  readonly cargandoCatalogo = signal(false);
  readonly errorCatalogo = signal('');
  readonly perfilesCatalogo = signal<Record<string, string[]>>({});
  private catalogoPreparacionSolicitado = false;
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
    if (this.decisionActual(key) !== decision) this.decisionesLocalesPendientes.add(key);
    const actualizar = (recursos: RecursoPreparacion[]) => recursos.map((recurso) => {
      if (recurso.key === key) return { ...recurso, decision };
      return { ...recurso, perfiles: recurso.perfiles.map((perfil) => perfil.key === key ? { ...perfil, decision } : perfil) };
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

  exportarPreparacion(): Pick<SolicitudPreparacion, 'accesos' | 'intranets' | 'plataformas' | 'carpetas'> {
    const filas = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    const accesos: PreparacionRecurso[] = [];
    const intranets: PreparacionRecurso[] = [];
    const plataformas: PreparacionPerfilPlataforma[] = [];
    const carpetas: PreparacionCarpeta[] = [];
    for (const recurso of filas) {
      if (recurso.fuente === 'plataformas') {
        if (recurso.perfiles.length) {
          for (const perfil of recurso.perfiles) plataformas.push({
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

  validarParaAprobacion(): boolean {
    return this.motivosValidacionAprobacion().length === 0;
  }

  motivosValidacionAprobacion(): string[] {
    const motivos: string[] = [];
    if (this.cargandoCatalogo()) motivos.push('Espera a que termine la consulta del catálogo de sistemas.');
    if (this.errorCatalogo()) motivos.push(this.errorCatalogo());
    const recursos = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    for (const recurso of recursos) {
      const referencia = `${recurso.nombre} (${recurso.codigo})`;
      if (!recurso.sistema || !recurso.codigo || recurso.sistema.codigoCatalogo !== recurso.codigo) {
        motivos.push(`No se encontró ${referencia} en el catálogo de sistemas.`);
        continue;
      }
      if (recurso.fuente === 'plataformas') {
        if (recurso.perfiles.length) {
          for (const perfil of recurso.perfiles) {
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
    this.gruposPreparacion.set([]);
    if (!codigos.length) {
      this.cargandoCatalogo.set(false);
      return;
    }
    this.cargandoCatalogo.set(true);
    forkJoin({
      sistemas: this.api.buscarCatalogoSistemas(codigos),
      perfiles: this.modo === 'preparacion' ? this.api.listarPerfilesPlataformas() : of({}),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ sistemas, perfiles }) => {
        this.perfilesCatalogo.set(perfiles);
        this.gruposPreparacion.set(this.agruparPreparacion(entradas, sistemas, this.ordenCatalogo(sistemas)));
        this.cargandoCatalogo.set(false);
      },
      error: (error: unknown) => {
        this.errorCatalogo.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de sistemas.');
        this.perfilesCatalogo.set({});
        this.gruposPreparacion.set(this.agruparPreparacion(entradas, [], new Map()));
        this.cargandoCatalogo.set(false);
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
      const grupo = sistema?.grupo ?? (esCarpeta ? 'Sin coincidencia en catálogo' : item.grupo);
      const subgrupo = sistema?.subgrupo ?? (esCarpeta ? '' : item.subgrupo);
      if (item.fuente === 'plataformas') {
        let plataforma = plataformas.get(item.codigo);
        if (!plataforma) {
          plataforma = {
            key: `plataforma:${item.codigo}`,
            codigo: item.codigo,
            nombre: sistema?.nombre ?? item.recurso,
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
          nombre: sistema?.nombre ?? (esCarpeta ? '' : item.recurso),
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
    return this.agruparPorGrupo(restaurados, (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }),
      ordenCatalogo, (recurso) => recurso.codigo);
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
