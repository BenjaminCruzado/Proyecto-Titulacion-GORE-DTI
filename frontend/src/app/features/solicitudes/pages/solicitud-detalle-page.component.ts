import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, ViewChild, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { UsuarioPreparacionComponent } from '../components/usuario-preparacion.component';
import { AccesosSolicitudComponent } from '../components/accesos-solicitud.component';
import { GruposCorreoSolicitudComponent } from '../components/grupos-correo-solicitud.component';
import { MethasysPreparacionComponent } from '../components/methasys-preparacion.component';
import { SolicitudDetalle, JsonValue, SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudesApiService } from '../services/solicitudes-api.service';

interface CampoJson { key: string; value: JsonValue | undefined; }
interface SeccionJson { titulo: string; campos: { key: string; etiqueta: string }[]; }

@Component({
  selector: 'app-solicitud-detalle-page',
  standalone: true,
  imports: [CommonModule, DatePipe, RouterLink, UsuarioPreparacionComponent, AccesosSolicitudComponent,
    GruposCorreoSolicitudComponent, MethasysPreparacionComponent],
  templateUrl: './solicitud-detalle-page.component.html',
  styleUrl: './solicitud-detalle-page.component.scss',
})
export class SolicitudDetallePageComponent implements OnInit {
  private readonly api = inject(SolicitudesApiService);
  private readonly route = inject(ActivatedRoute);

  readonly detalle = signal<SolicitudDetalle | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly errorProgresoCarga = signal(false);
  readonly guardandoProgreso = signal(false);
  readonly mensajeProgreso = signal('');
  readonly errorGuardarProgreso = signal('');
  readonly aprobando = signal(false);
  readonly mensajeAprobacion = signal('');
  readonly errorAprobacion = signal('');
  readonly progreso = signal<SolicitudPreparacion | null>(null);
  readonly idInvalido = signal(false);
  readonly queryBandeja = signal<{ page: number; q: string | null; tipo: string | null }>({ page: 0, q: null, tipo: null });
  private firmaProgresoGuardado: string | null = null;

  @ViewChild(UsuarioPreparacionComponent) usuarioPreparacion?: UsuarioPreparacionComponent;
  @ViewChild('accesosPreparacion') accesosPreparacion?: AccesosSolicitudComponent;
  @ViewChild('carpetasPreparacion') carpetasPreparacion?: AccesosSolicitudComponent;
  @ViewChild('gruposCorreoPreparacion') gruposCorreoPreparacion?: GruposCorreoSolicitudComponent;
  @ViewChild(MethasysPreparacionComponent) methasysPreparacion?: MethasysPreparacionComponent;

  readonly secciones: SeccionJson[] = [
    { titulo: 'Datos del solicitante', campos: [
      { key: 'division', etiqueta: 'División' }, { key: 'unidad', etiqueta: 'Unidad' },
      { key: 'nombre', etiqueta: 'Nombre' }, { key: 'cargo', etiqueta: 'Cargo' }, { key: 'correo', etiqueta: 'Correo' },
    ] },
    { titulo: 'Datos del funcionario', campos: [
      { key: 'rut', etiqueta: 'RUT' }, { key: 'nombre', etiqueta: 'Nombre' },
      { key: 'telefonoPersonal', etiqueta: 'Teléfono personal' }, { key: 'correoPersonal', etiqueta: 'Correo personal' },
      { key: 'division', etiqueta: 'División' }, { key: 'unidad', etiqueta: 'Unidad' },
      { key: 'jefeDirecto', etiqueta: 'Jefe directo' }, { key: 'calidadJuridica', etiqueta: 'Calidad jurídica' },
      { key: 'cargo', etiqueta: 'Cargo' },
      { key: 'funcionarioReferenciaPracticante', etiqueta: 'Funcionario de referencia para practicantes' },
    ] },
    { titulo: 'Información de Methasys', campos: [
      { key: 'methasysSolicitado', etiqueta: 'Methasys solicitado' },
      { key: 'perfilSimilarMethasys', etiqueta: 'Perfil similar de Methasys' },
    ] },
    { titulo: 'Motivo y observaciones', campos: [
      { key: 'motivo', etiqueta: 'Motivo' }, { key: 'observaciones', etiqueta: 'Observaciones' },
      { key: 'correoAutenticado', etiqueta: 'Correo autenticado' },
    ] },
  ];

  readonly listas: { titulo: string; key: string }[] = [];

  private readonly raicesConocidas = new Set([
    'tipoSolicitud', 'fechaRequerida', 'horaRequerida', 'solicitante', 'usuario', 'funcionario',
    'accesos', 'intranets', 'plataformas', 'gruposCorreo', 'carpetas', 'methasysSolicitado',
    'perfilSimilarMethasys', 'motivo', 'observaciones', 'correoAutenticado',
  ]);

  ngOnInit(): void {
    const query = this.route.snapshot.queryParamMap;
    const page = Number(query.get('page') ?? 0);
    this.queryBandeja.set({ page: Number.isInteger(page) && page >= 0 ? page : 0, q: query.get('q'), tipo: query.get('tipo') });
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.idInvalido.set(true);
      this.cargando.set(false);
      return;
    }
    this.api.obtener(id).subscribe({
      next: (item) => {
        this.detalle.set(item);
        this.api.obtenerProgreso(id).subscribe({
          next: (respuesta) => {
            this.progreso.set(respuesta.datosJsonPreparacion);
            this.firmaProgresoGuardado = JSON.stringify(respuesta.datosJsonPreparacion);
            this.cargando.set(false);
          },
          error: (error: unknown) => {
            if (error instanceof HttpErrorResponse && error.status === 404) {
              this.progreso.set(null);
            } else {
              this.errorProgresoCarga.set(true);
            }
            this.cargando.set(false);
          },
        });
      },
      error: () => { this.error.set(true); this.cargando.set(false); },
    });
  }

  preparacionLista(): boolean {
    const usuario = this.usuarioPreparacion;
    const accesos = this.accesosPreparacion;
    const carpetas = this.carpetasPreparacion;
    const correo = this.gruposCorreoPreparacion;
    const methasys = this.methasysPreparacion;
    return Boolean(usuario && accesos && carpetas && correo && methasys
      && !usuario.cargandoUnidades() && !usuario.errorUnidades() && !usuario.restaurandoJefe()
      && !accesos.cargandoCatalogo() && !accesos.errorCatalogo()
      && !carpetas.cargandoCatalogo() && !carpetas.errorCatalogo()
      && !correo.cargando() && !correo.error()
      && !methasys.cargando() && !methasys.error());
  }

  guardarProgreso(): void {
    const id = this.detalle()?.idSolicitud;
    const usuario = this.usuarioPreparacion;
    const accesos = this.accesosPreparacion;
    const carpetas = this.carpetasPreparacion;
    const correo = this.gruposCorreoPreparacion;
    const methasys = this.methasysPreparacion;
    if (!id || !usuario || !accesos || !carpetas || !correo || !methasys || !this.preparacionLista()) return;

    const progreso = this.construirPreparacion();
    if (!progreso) return;

    this.guardandoProgreso.set(true);
    this.mensajeProgreso.set('');
    this.errorGuardarProgreso.set('');
    this.api.guardarProgreso(id, progreso).subscribe({
      next: (respuesta) => {
        this.progreso.set(respuesta.datosJsonPreparacion);
        this.firmaProgresoGuardado = JSON.stringify(progreso);
        this.mensajeProgreso.set('Progreso guardado correctamente.');
        this.guardandoProgreso.set(false);
      },
      error: () => {
        this.errorGuardarProgreso.set('No se pudo guardar el progreso. Tus cambios actuales siguen en pantalla.');
        this.guardandoProgreso.set(false);
      },
    });
  }

  cambiosSinGuardar(): boolean {
    if (!this.usuarioPreparacion || !this.accesosPreparacion || !this.carpetasPreparacion
        || !this.gruposCorreoPreparacion || !this.methasysPreparacion) return true;
    const actual = this.construirPreparacion();
    return !actual || this.firmaProgresoGuardado === null
      || JSON.stringify(actual) !== this.firmaProgresoGuardado;
  }

  puedeAprobar(): boolean {
    const solicitud = this.detalle();
    if (!solicitud || solicitud.tipoSolicitud !== 'Habilitacion'
        || !['Pendiente', 'En Proceso'].includes(solicitud.estadoSolicitud)
        || this.cambiosSinGuardar() || !this.preparacionLista()) return false;
    return Boolean(this.usuarioPreparacion?.funcionarioValidoParaAprobar()
      && this.accesosPreparacion?.validarParaAprobacion()
      && this.carpetasPreparacion?.validarParaAprobacion()
      && this.gruposCorreoPreparacion?.validarParaAprobacion()
      && this.methasysPreparacion?.validarParaAprobacion()
      && !this.hayDecisionesContradictorias());
  }

  private hayDecisionesContradictorias(): boolean {
    const accesos = this.accesosPreparacion?.exportarPreparacion();
    const carpetas = this.carpetasPreparacion?.exportarPreparacion();
    const methasys = this.methasysPreparacion?.exportarPreparacion();
    if (!accesos || !carpetas || !methasys) return true;
    const decisiones = new Map<number, Set<string>>();
    for (const item of [...accesos.accesos, ...accesos.intranets, ...carpetas.carpetas, ...methasys]) {
      if (item.idSistema === null) continue;
      const set = decisiones.get(item.idSistema) ?? new Set<string>();
      set.add(item.decision);
      decisiones.set(item.idSistema, set);
    }
    if ([...decisiones.values()].some((items) => items.has('HABILITAR') && items.has('NO_HABILITAR'))) return true;
    const permisos = new Map<number, Set<string>>();
    for (const item of carpetas.carpetas) {
      if (item.idSistema === null || item.decision !== 'HABILITAR') continue;
      const set = permisos.get(item.idSistema) ?? new Set<string>();
      set.add(item.permisoSolicitado);
      permisos.set(item.idSistema, set);
    }
    return [...permisos.values()].some((items) => items.size > 1);
  }

  aprobar(): void {
    const id = this.detalle()?.idSolicitud;
    if (!id || !this.puedeAprobar()) return;
    this.aprobando.set(true);
    this.errorAprobacion.set('');
    this.mensajeAprobacion.set('');
    this.api.aprobar(id).subscribe({
      next: (resultado) => {
        const actual = this.detalle();
        if (actual) this.detalle.set({ ...actual, estadoSolicitud: resultado.estadoSolicitud });
        this.mensajeAprobacion.set(`Solicitud aprobada. Se creó el funcionario ID ${resultado.idFuncionario}.`);
        this.aprobando.set(false);
      },
      error: (error: unknown) => {
        this.errorAprobacion.set(this.mensajeError(error));
        this.aprobando.set(false);
      },
    });
  }

  private construirPreparacion(): SolicitudPreparacion | null {
    const usuario = this.usuarioPreparacion;
    const accesos = this.accesosPreparacion;
    const carpetas = this.carpetasPreparacion;
    const correo = this.gruposCorreoPreparacion;
    const methasys = this.methasysPreparacion;
    if (!usuario || !accesos || !carpetas || !correo || !methasys) return null;
    const estadoAccesos = accesos.exportarPreparacion();
    const estadoCarpetas = carpetas.exportarPreparacion();
    return {
      schemaVersion: 1,
      usuario: usuario.exportarPreparacion(),
      accesos: estadoAccesos.accesos,
      intranets: estadoAccesos.intranets,
      plataformas: estadoAccesos.plataformas,
      gruposCorreo: correo.exportarPreparacion(),
      carpetas: estadoCarpetas.carpetas,
      methasys: methasys.exportarPreparacion(),
    };
  }

  private mensajeError(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const detalle = error.error?.detail ?? error.error?.message;
      return typeof detalle === 'string' ? detalle
        : `No se pudo aprobar la solicitud (HTTP ${error.status || 'sin conexión'}).`;
    }
    return 'No se pudo aprobar la solicitud por un error inesperado.';
  }

  get payload(): Record<string, JsonValue> {
    const value = this.detalle()?.datosJsonRecibidos;
    return this.esObjeto(value) ? value : {};
  }

  solicitante(): JsonValue | undefined { return this.payload['solicitante']; }
  funcionario(): JsonValue | undefined { return this.payload['usuario']; }

  camposDe(seccion: SeccionJson): CampoJson[] {
    const value = seccion.titulo === 'Datos del solicitante' ? this.solicitante()
      : seccion.titulo === 'Datos del funcionario' ? this.funcionario() : this.payload;
    const objeto = this.esObjeto(value) ? value : {};
    return seccion.campos.map((campo) => ({ key: campo.etiqueta, value: objeto[campo.key] }));
  }

  camposAnidadosAdicionales(seccion: SeccionJson): CampoJson[] {
    const value = seccion.titulo === 'Datos del solicitante' ? this.solicitante() : this.funcionario();
    if (!this.esObjeto(value)) return [];
    const conocidos = new Set(seccion.campos.map((campo) => campo.key));
    return Object.entries(value).filter(([key]) => !conocidos.has(key))
      .map(([key, item]) => ({ key: this.etiquetaCampo(key), value: item }));
  }

  camposAdicionales(): CampoJson[] {
    return Object.entries(this.payload).filter(([key]) => !this.raicesConocidas.has(key))
      .map(([key, value]) => ({ key: this.etiquetaCampo(key), value }));
  }

  valorLista(key: string): JsonValue | undefined { return this.payload[key]; }
  listaVacia(value: JsonValue | undefined): boolean { return Array.isArray(value) && value.length === 0; }
  entradas(value: JsonValue | undefined): CampoJson[] {
    return this.esObjeto(value) ? Object.entries(value).map(([key, item]) => ({ key: this.etiquetaCampo(key), value: item })) : [];
  }
  esObjeto(value: JsonValue | undefined): value is { [key: string]: JsonValue } {
    return value !== null && typeof value === 'object' && !Array.isArray(value);
  }
  esArreglo(value: JsonValue | undefined): value is JsonValue[] { return Array.isArray(value); }
  esBooleano(value: JsonValue | undefined): value is boolean { return typeof value === 'boolean'; }
  esEscalar(value: JsonValue | undefined): value is string | number | boolean { return value !== null && ['string', 'number', 'boolean'].includes(typeof value); }
  noInformado(value: JsonValue | undefined): boolean { return value === undefined || value === null || value === ''; }
  etiquetaCampo(key: string): string {
    const conocidas: Record<string, string> = {
      tipoSolicitud: 'Tipo de solicitud', fechaRequerida: 'Fecha requerida', horaRequerida: 'Hora requerida',
      solicitante: 'Solicitante', usuario: 'Funcionario', funcionario: 'Funcionario', rut: 'RUT',
      nombre: 'Nombre', nombreCompleto: 'Nombre completo', division: 'División', unidad: 'Unidad',
      cargo: 'Cargo', correo: 'Correo', telefonoPersonal: 'Teléfono personal', correoPersonal: 'Correo personal',
      jefeDirecto: 'Jefe directo', calidadJuridica: 'Calidad jurídica',
      funcionarioReferenciaPracticante: 'Funcionario de referencia para practicantes',
      accesos: 'Accesos', intranets: 'Intranets', plataformas: 'Plataformas', gruposCorreo: 'Grupos de correo',
      carpetas: 'Carpetas', codigo: 'Código', grupo: 'Grupo', subgrupo: 'Subgrupo', recurso: 'Recurso',
      perfil: 'Perfil', permiso: 'Permiso', correoAutenticado: 'Correo autenticado',
      methasysSolicitado: 'Methasys solicitado', perfilSimilarMethasys: 'Perfil similar de Methasys',
      motivo: 'Motivo', observaciones: 'Observaciones',
    };
    if (conocidas[key]) return conocidas[key];
    return key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/^./, (char) => char.toLocaleUpperCase());
  }
}
