import { CommonModule } from '@angular/common';
import { Component, DestroyRef, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionCarpeta, PreparacionPerfilPlataforma, PreparacionRecurso, SolicitudPreparacion } from '../models/solicitud.model';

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

  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly gruposOriginales = signal<GrupoVista<RecursoOriginal>[]>([]);
  readonly gruposPreparacion = signal<GrupoVista<RecursoPreparacion>[]>([]);
  readonly elementosSinCodigo = signal<ElementoSinCodigo[]>([]);
  readonly cargandoCatalogo = signal(false);
  readonly errorCatalogo = signal('');

  ngOnChanges(): void {
    const entradas = this.entradasSolicitadas();
    this.elementosSinCodigo.set(this.crearElementosSinCodigo());
    if (this.modo === 'original' || this.modo === 'carpetas-original') {
      const originales = this.modo === 'carpetas-original' ? entradas : entradas.filter((item) => item.codigo);
      this.gruposOriginales.set(this.agruparOriginales(originales));
    }
    if (this.modo === 'preparacion' || this.modo === 'carpetas-preparacion') {
      this.cargarCatalogo(entradas.filter((item) => item.codigo));
    }
  }

  decisionActual(key: string): DecisionAcceso {
    for (const grupo of this.gruposPreparacion()) {
      for (const recurso of grupo.recursos) if (recurso.key === key) return recurso.decision;
      for (const subgrupo of grupo.subgrupos) {
        for (const recurso of subgrupo.recursos) {
          if (recurso.key === key) return recurso.perfiles.find((perfil) => perfil.key === key)?.decision ?? recurso.decision;
          const perfil = recurso.perfiles.find((item) => item.key === key);
          if (perfil) return perfil.decision;
        }
      }
    }
    return 'PENDIENTE';
  }

  cambiarDecision(key: string, decision: DecisionAcceso): void {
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
        for (const perfil of recurso.perfiles) plataformas.push({
          claveOrigen: perfil.key,
          codigo: recurso.codigo,
          idSistema: recurso.sistema?.idSistema ?? null,
          perfil: perfil.perfilInformado ? perfil.perfil : '',
          decision: perfil.decision as DecisionPreparacion,
        });
        continue;
      }
      if (recurso.fuente === 'carpetas') {
        carpetas.push({ claveOrigen: recurso.key, codigo: recurso.codigo,
          idSistema: recurso.sistema?.idSistema ?? null, permisoSolicitado: recurso.permisoSolicitado,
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
    if (this.elementosSinCodigo().length) return false;
    const recursos = this.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    return recursos.every((recurso) => {
      if (!recurso.sistema || !recurso.codigo || recurso.sistema.codigoCatalogo !== recurso.codigo) return false;
      if (recurso.fuente === 'plataformas') {
        if (!recurso.perfiles.length || recurso.perfiles.some((perfil) => perfil.decision === 'PENDIENTE')) return false;
        if (recurso.decision === 'HABILITAR' && recurso.sistema.estadoSistema !== 'Activo') return false;
        return recurso.perfiles.every((perfil) => perfil.decision !== 'HABILITAR' || recurso.sistema!.estadoSistema === 'Activo');
      }
      if (recurso.decision === 'PENDIENTE') return false;
      if (recurso.decision === 'HABILITAR' && recurso.sistema.estadoSistema !== 'Activo') return false;
      if (recurso.fuente === 'carpetas' && recurso.decision === 'HABILITAR'
          && !['LECTURA', 'LECTURA Y ESCRITURA'].includes(recurso.permisoSolicitado)) return false;
      return true;
    });
  }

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
    this.api.buscarCatalogoSistemas(codigos).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        this.gruposPreparacion.set(this.agruparPreparacion(entradas, catalogo));
        this.cargandoCatalogo.set(false);
      },
      error: (error: unknown) => {
        this.errorCatalogo.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de sistemas.');
        this.gruposPreparacion.set(this.agruparPreparacion(entradas, []));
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

  private agruparOriginales(entradas: EntradaSolicitada[]): GrupoVista<RecursoOriginal>[] {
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
        if (item.perfil) plataforma.perfiles.push(item.perfil);
      } else {
        recursos.push({ key: item.key, codigo: item.codigo, grupo: item.grupo, subgrupo: item.subgrupo,
          nombre: item.recurso, permiso: item.permiso, fuentes: [item.fuente], perfiles: [] });
      }
    }
    return this.agruparPorGrupo(recursos, (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }));
  }

  private agruparPreparacion(entradas: EntradaSolicitada[], catalogo: SistemaCatalogo[]): GrupoVista<RecursoPreparacion>[] {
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
          };
          plataformas.set(item.codigo, plataforma);
          preparados.push(plataforma);
        }
        plataforma.perfiles.push({ key: item.key, perfil: item.perfil || 'Perfil no informado',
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
        });
      }
    }
    const restaurados = preparados.map((recurso) => {
      const decisiones = recurso.fuente === 'carpetas' ? this.progreso?.carpetas
        : recurso.fuente === 'accesos' ? this.progreso?.accesos
          : recurso.fuente === 'intranets' ? this.progreso?.intranets : undefined;
      if (recurso.fuente === 'plataformas') {
        return { ...recurso, perfiles: recurso.perfiles.map((perfil) => ({
          ...perfil,
          decision: this.progreso?.plataformas.find((item) => item.claveOrigen === perfil.key && item.codigo === recurso.codigo)?.decision
            ?? perfil.decision,
        })) };
      }
      const decision = decisiones?.find((item) => item.claveOrigen === recurso.key && item.codigo === recurso.codigo)?.decision;
      return { ...recurso, decision: decision ?? recurso.decision };
    });
    return this.agruparPorGrupo(restaurados, (recurso) => ({ grupo: recurso.grupo, subgrupo: recurso.subgrupo }));
  }

  private agruparPorGrupo<T>(items: T[], ubicacion: (item: T) => { grupo: string; subgrupo: string }): GrupoVista<T>[] {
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
    return [...grupos.entries()].sort(([a], [b]) => a.localeCompare(b, 'es')).map(([nombre, datos]) => ({
      nombre,
      recursos: datos.directos,
      subgrupos: [...datos.subgrupos.entries()].sort(([a], [b]) => a.localeCompare(b, 'es'))
        .map(([subgrupo, recursos]) => ({ nombre: subgrupo, recursos })),
    }));
  }

  private objeto(value: JsonValue | undefined): Record<string, JsonValue> {
    return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, JsonValue> : {};
  }

  private escalar(value: JsonValue | undefined): string {
    return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
  }
}
