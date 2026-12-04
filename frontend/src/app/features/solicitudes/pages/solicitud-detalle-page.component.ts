import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, ViewChild, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { UsuarioPreparacionComponent } from '../components/usuario-preparacion.component';
import { AccesosSolicitudComponent } from '../components/accesos-solicitud.component';
import { GruposCorreoSolicitudComponent } from '../components/grupos-correo-solicitud.component';
import { MethasysPreparacionComponent } from '../components/methasys-preparacion.component';
import { SolicitudDeshabilitacionComponent } from '../components/solicitud-deshabilitacion.component';
import { EstadoSolicitud, SolicitudDetalle, JsonValue, SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudesApiService } from '../services/solicitudes-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { AuthService } from '../../../core/auth/auth.service';

interface CampoJson { key: string; value: JsonValue | undefined; }
interface SeccionJson { titulo: string; campos: { key: string; etiqueta: string }[]; }
interface RequisitoPendiente { mensaje: string; destino: string | null; }
interface RecursoDetalleHabilitacion { categoria: string; nombre: string; codigo: string; detalle?: string; }
interface CorreoDetalleHabilitacion { categoria: string; nombre: string; correo: string; }
interface ElementoDetalleHabilitacion { nombre: string; codigo?: string; detalle?: string; correo?: string; }
interface CarpetaEvaluadaSnapshot {
  claveOrigen: string;
  codigoCatalogo: string;
  nombreSistema: string;
  permisoOriginal: string | null;
  permisoSeleccionado: string | null;
  decision: 'HABILITAR' | 'NO_HABILITAR';
  permisoAplicado: string | null;
}

@Component({
  selector: 'app-solicitud-detalle-page',
  standalone: true,
  imports: [CommonModule, DatePipe, RouterLink, UsuarioPreparacionComponent, AccesosSolicitudComponent,
    GruposCorreoSolicitudComponent, MethasysPreparacionComponent, RutFormatPipe, SolicitudDeshabilitacionComponent],
  templateUrl: './solicitud-detalle-page.component.html',
  styleUrl: './solicitud-detalle-page.component.scss',
})
export class SolicitudDetallePageComponent implements OnInit, OnDestroy {
  readonly auth = inject(AuthService);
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
  readonly confirmacionHabilitacionVisible = signal(false);
  readonly detalleHabilitacionVisible = signal(false);
  readonly deshabilitacionListaParaAprobar = signal(false);
  readonly progreso = signal<SolicitudPreparacion | null>(null);
  readonly jsonOriginalVisible = signal(false);
  readonly mensajeCopiaJsonOriginal = signal('');
  readonly idInvalido = signal(false);
  readonly queryBandeja = signal<{ page: number; q: string | null; tipo: string | null }>({ page: 0, q: null, tipo: null });
  private firmaProgresoGuardado: string | null = null;

  @ViewChild(UsuarioPreparacionComponent) usuarioPreparacion?: UsuarioPreparacionComponent;
  @ViewChild('accesosPreparacion') accesosPreparacion?: AccesosSolicitudComponent;
  @ViewChild('carpetasPreparacion') carpetasPreparacion?: AccesosSolicitudComponent;
  @ViewChild('gruposCorreoPreparacion') gruposCorreoPreparacion?: GruposCorreoSolicitudComponent;
  @ViewChild(MethasysPreparacionComponent) methasysPreparacion?: MethasysPreparacionComponent;
  @ViewChild(SolicitudDeshabilitacionComponent) solicitudDeshabilitacion?: SolicitudDeshabilitacionComponent;

  private autoguardadoTimer: ReturnType<typeof setTimeout> | null = null;
  private autoguardadoPendiente = false;
  private aprobacionPendiente = false;

  abrirJsonDeshabilitacion(): void { this.solicitudDeshabilitacion?.openJson(); }
  puedeAprobarDeshabilitacion(): boolean { return this.deshabilitacionListaParaAprobar(); }
  abrirConfirmacionDeshabilitacion(): void { this.solicitudDeshabilitacion?.abrirConfirmacion(); }
  actualizarPuedeAprobarDeshabilitacion(puedeAprobar: boolean): void {
    this.deshabilitacionListaParaAprobar.set(puedeAprobar);
  }
  actualizarEstadoSolicitud(estadoSolicitud: EstadoSolicitud): void {
    this.detalle.update((actual) => actual ? { ...actual, estadoSolicitud } : actual);
  }

  ngOnDestroy(): void {
    if (this.autoguardadoTimer) clearTimeout(this.autoguardadoTimer);
  }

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
    'tipoSolicitud', 'fechaRequerida', 'horaRequerida', 'solicitante', 'usuario',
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
        if (item.tipoSolicitud === 'Deshabilitacion') {
          this.cargando.set(false);
          return;
        }
        this.api.obtenerProgreso(id).subscribe({
          next: (respuesta) => {
            this.progreso.set(respuesta.datosJsonPreparacion);
            this.firmaProgresoGuardado = this.firmaPreparacion(respuesta.datosJsonPreparacion);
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
      && !accesos.catalogoCompletoCargando() && !accesos.errorCatalogoCompleto()
      && !accesos.cargandoPerfiles() && !accesos.errorPerfiles()
      && !carpetas.cargandoCatalogo() && !carpetas.errorCatalogo()
      && !carpetas.catalogoCompletoCargando() && !carpetas.errorCatalogoCompleto()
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
    if (!id || !usuario || !accesos || !carpetas || !correo || !methasys
        || !['Recibida', 'Pendiente', 'En Proceso'].includes(this.detalle()?.estadoSolicitud ?? '')) return;

    if (this.guardandoProgreso()) {
      this.autoguardadoPendiente = true;
      return;
    }

    const progreso = this.construirPreparacion();
    if (!progreso) return;
    const firmaActual = this.firmaPreparacion(progreso);
    if (this.firmaProgresoGuardado === firmaActual) return;

    this.guardandoProgreso.set(true);
    this.mensajeProgreso.set('');
    this.errorGuardarProgreso.set('');
    this.api.guardarProgreso(id, progreso).subscribe({
      next: (respuesta) => {
        const preparacionActual = this.construirPreparacion();
        this.progreso.set(preparacionActual
          ? { ...preparacionActual, revision: respuesta.datosJsonPreparacion.revision }
          : respuesta.datosJsonPreparacion);
        const actual = this.detalle();
        if (actual && respuesta.estadoSolicitud) {
          this.detalle.set({ ...actual, estadoSolicitud: respuesta.estadoSolicitud });
        }
        this.firmaProgresoGuardado = this.firmaPreparacion(respuesta.datosJsonPreparacion);
        this.mensajeProgreso.set('Cambios guardados automáticamente.');
        this.guardandoProgreso.set(false);
        if (this.aprobacionPendiente && !this.cambiosSinGuardar()) {
          this.aprobacionPendiente = false;
          this.aprobar();
          return;
        }
        if (this.autoguardadoPendiente || this.cambiosSinGuardar()) {
          this.autoguardadoPendiente = false;
          if (this.autoguardadoTimer) clearTimeout(this.autoguardadoTimer);
          this.autoguardadoTimer = setTimeout(() => {
            this.autoguardadoTimer = null;
            this.guardarProgreso();
          }, 0);
        }
      },
      error: (error: unknown) => {
        this.errorGuardarProgreso.set(this.mensajeErrorGuardar(error));
        this.guardandoProgreso.set(false);
        this.autoguardadoPendiente = false;
        this.aprobacionPendiente = false;
      },
    });
  }

  programarAutoguardadoDesdeEntrada(event: Event): void {
    const target = event.target;
    if (target instanceof HTMLInputElement && target.type === 'search') return;
    if (!(target instanceof HTMLInputElement) && !(target instanceof HTMLTextAreaElement)) return;
    this.programarAutoguardado(550);
  }

  guardarTrasCambio(event: Event): void {
    const target = event.target;
    if (target instanceof HTMLSelectElement
        || (target instanceof HTMLInputElement && target.type !== 'search')
        || target instanceof HTMLTextAreaElement) {
      this.programarAutoguardado(0);
    }
  }

  guardarTrasSeleccion(event: Event): void {
    const target = event.target;
    if (!(target instanceof HTMLElement)) return;
    const button = target.closest('button');
    if (!button) return;
    if (button.matches('.candidate, .activation-switch')
        || button.closest('.decision-control, .permission-options, [role="listbox"], [role="option"]')) {
      this.programarAutoguardado(0);
    }
  }

  private programarAutoguardado(delay: number): void {
    const solicitud = this.detalle();
    if (solicitud?.tipoSolicitud !== 'Habilitacion'
        || !['Recibida', 'Pendiente', 'En Proceso'].includes(solicitud.estadoSolicitud)
        || this.aprobando()) return;
    if (this.autoguardadoTimer) clearTimeout(this.autoguardadoTimer);
    this.mensajeProgreso.set('');
    this.errorGuardarProgreso.set('');
    this.autoguardadoTimer = setTimeout(() => {
      this.autoguardadoTimer = null;
      this.guardarProgreso();
    }, delay);
  }

  cambiosSinGuardar(): boolean {
    if (!this.usuarioPreparacion || !this.accesosPreparacion || !this.carpetasPreparacion
        || !this.gruposCorreoPreparacion || !this.methasysPreparacion) return true;
    const actual = this.construirPreparacion();
    return !actual || this.firmaProgresoGuardado === null
      || this.firmaPreparacion(actual) !== this.firmaProgresoGuardado;
  }

  puedeAprobar(): boolean {
    return this.motivosAprobacion().every((motivo) => motivo !== 'Guarda la preparación completa antes de aprobar.');
  }

  puedeAprobarHabilitacion(): boolean {
    const solicitud = this.detalle();
    return Boolean(solicitud?.tipoSolicitud === 'Habilitacion'
      && ['Pendiente', 'En Proceso'].includes(solicitud.estadoSolicitud)
      && solicitud.estadoSolicitud !== 'Procesada'
      && !this.aprobando() && !this.guardandoProgreso() && !this.autoguardadoPendiente
      && this.autoguardadoTimer === null && !this.cambiosSinGuardar()
      && this.requisitosPendientes().length === 0 && this.puedeAprobar());
  }

  requisitosVisibles(): RequisitoPendiente[] {
    const requisitos = this.requisitosPendientes();
    const methasys = requisitos.find((requisito) => requisito.mensaje.includes('Methasys fue solicitado')
      || requisito.mensaje.includes('Methasys fue habilitado'));
    if (!methasys) return requisitos.slice(0, 2);
    return [methasys, ...requisitos.filter((requisito) => requisito !== methasys)].slice(0, 2);
  }

  requisitosPendientes(): RequisitoPendiente[] {
    return [...new Set(this.motivosFormulario())]
      .filter((mensaje) => this.esValidacionDeCampo(mensaje))
      .map((mensaje) => {
        const destino = this.destinoMotivo(mensaje);
        return { mensaje, destino: this.destinoFormularioValido(destino) ? destino : null };
      });
  }

  navegarARequisito(requisito: RequisitoPendiente): void {
    if (!requisito.destino || !this.destinoFormularioValido(requisito.destino)) return;
    const destino = document.getElementById(requisito.destino);
    if (!(destino instanceof HTMLElement)) return;
    const acordeon = destino.closest('details');
    if (acordeon) acordeon.open = true;
    destino.scrollIntoView({ behavior: 'smooth', block: 'center' });
    const control = destino.matches('input, select, textarea, button')
      ? destino
      : destino.querySelector<HTMLElement>('input:not(:disabled), select:not(:disabled), textarea:not(:disabled), button:not(:disabled)');
    (control ?? destino).focus({ preventScroll: true });
  }

  private motivosFormulario(): string[] {
    return [
      ...(this.usuarioPreparacion?.motivosValidacionAprobacion() ?? []),
      ...(this.accesosPreparacion?.motivosValidacionAprobacion() ?? []),
      ...(this.carpetasPreparacion?.motivosValidacionAprobacion() ?? []),
      ...(this.gruposCorreoPreparacion?.motivosValidacionAprobacion() ?? []),
      ...(this.methasysPreparacion?.motivosValidacionAprobacion() ?? []),
    ];
  }

  private esValidacionDeCampo(mensaje: string): boolean {
    const texto = this.normalizarTexto(mensaje);
    const mensajesDeFlujo = [
      'guarda la preparacion', 'la solicitud esta en estado', 'la aprobacion esta disponible solo',
      'no se pudo cargar la solicitud', 'no se inicializo la seccion', 'espera a que termine',
      'no se pudo cargar el catalogo', 'no se pudo consultar', 'no se pudo conectar',
      'hay consultas de catalogos', 'decide si rechazar o aprobar la seccion',
      'no se encontraron perfiles methasys en el catalogo', 'decisiones contradictorias',
    ];
    return !mensajesDeFlujo.some((frase) => texto.includes(frase));
  }

  private destinoFormularioValido(id: string | null): boolean {
    if (!id || /seccion|general/i.test(id)) return false;
    const destino = document.getElementById(id);
    if (!(destino instanceof HTMLElement)) return false;
    if (destino.matches('input, select, textarea, button')) {
      return !('disabled' in destino) || !(destino as HTMLInputElement).disabled;
    }
    return Boolean(destino.querySelector('input:not(:disabled), select:not(:disabled), textarea:not(:disabled), button:not(:disabled)'));
  }

  private normalizarTexto(texto: string): string {
    return texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase();
  }

  private destinoMotivo(mensaje: string): string | null {
    if (this.usuarioPreparacion?.motivosValidacionAprobacion().includes(mensaje)) {
      return this.usuarioPreparacion.destinoMotivoAprobacion(mensaje);
    }
    if (this.accesosPreparacion?.motivosValidacionAprobacion().includes(mensaje)) {
      return this.accesosPreparacion.destinoMotivoAprobacion(mensaje);
    }
    if (this.carpetasPreparacion?.motivosValidacionAprobacion().includes(mensaje)) {
      return this.carpetasPreparacion.destinoMotivoAprobacion(mensaje);
    }
    if (this.gruposCorreoPreparacion?.motivosValidacionAprobacion().includes(mensaje)) {
      return this.gruposCorreoPreparacion.destinoMotivoAprobacion(mensaje);
    }
    if (this.methasysPreparacion?.motivosValidacionAprobacion().includes(mensaje)) {
      return this.methasysPreparacion.destinoMotivoAprobacion(mensaje);
    }
    return null;
  }

  motivosAprobacion(): string[] {
    const solicitud = this.detalle();
    if (!solicitud) return ['No se pudo cargar la solicitud.'];
    if (solicitud.tipoSolicitud !== 'Habilitacion') return ['La aprobación está disponible solo para solicitudes de Habilitación.'];
    if (!['Pendiente', 'En Proceso'].includes(solicitud.estadoSolicitud)) {
      return [`La solicitud está en estado «${solicitud.estadoSolicitud}» y no admite aprobación.`];
    }

    const motivos: string[] = [];
    if (this.cambiosSinGuardar()) motivos.push('Guarda la preparación completa antes de aprobar.');
    if (!this.usuarioPreparacion) motivos.push('No se inicializó la sección de información del funcionario.');
    else motivos.push(...this.usuarioPreparacion.motivosValidacionAprobacion());
    if (!this.accesosPreparacion) motivos.push('No se inicializó la sección de accesos.');
    else motivos.push(...this.accesosPreparacion.motivosValidacionAprobacion());
    if (!this.carpetasPreparacion) motivos.push('No se inicializó la sección de carpetas.');
    else motivos.push(...this.carpetasPreparacion.motivosValidacionAprobacion());
    if (!this.gruposCorreoPreparacion) motivos.push('No se inicializó la sección de grupos de correo.');
    else motivos.push(...this.gruposCorreoPreparacion.motivosValidacionAprobacion());
    if (!this.methasysPreparacion) motivos.push('No se inicializó la sección Methasys.');
    else motivos.push(...this.methasysPreparacion.motivosValidacionAprobacion());
    if (this.usuarioPreparacion && this.accesosPreparacion && this.carpetasPreparacion
        && this.gruposCorreoPreparacion && this.methasysPreparacion && !this.preparacionLista()) {
      motivos.push('Hay consultas de catálogos o validaciones todavía en curso o con error. Revisa los avisos de cada sección.');
    }
    if (this.hayDecisionesContradictorias()) motivos.push('Hay decisiones contradictorias para un mismo sistema o permisos de carpeta.');
    return [...new Set(motivos)];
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
      set.add(item.permisoPreparado ?? item.permisoSolicitado);
      permisos.set(item.idSistema, set);
    }
    return [...permisos.values()].some((items) => items.size > 1);
  }

  aprobar(): void {
    const id = this.detalle()?.idSolicitud;
    if (!id || !this.puedeAprobarHabilitacion()) return;
    if (this.cambiosSinGuardar()) {
      this.aprobacionPendiente = true;
      if (this.autoguardadoTimer) clearTimeout(this.autoguardadoTimer);
      this.autoguardadoTimer = null;
      this.guardarProgreso();
      return;
    }
    this.aprobando.set(true);
    this.errorAprobacion.set('');
    this.mensajeAprobacion.set('');
    this.api.aprobar(id).subscribe({
      next: (resultado) => {
        const actual = this.detalle();
        if (actual) this.detalle.set({ ...actual, estadoSolicitud: resultado.estadoSolicitud });
        this.mensajeAprobacion.set('Solicitud aprobada. Se creó el funcionario correctamente.');
        this.confirmacionHabilitacionVisible.set(false);
        this.aprobando.set(false);
        this.api.obtener(id).subscribe({ next: (detalle) => this.detalle.set(detalle), error: () => undefined });
      },
      error: (error: unknown) => {
        this.errorAprobacion.set(this.mensajeError(error));
        this.aprobando.set(false);
      },
    });
  }

  abrirConfirmacionHabilitacion(): void {
    if (!this.puedeAprobarHabilitacion()) return;
    this.errorAprobacion.set('');
    this.detalleHabilitacionVisible.set(false);
    this.confirmacionHabilitacionVisible.set(true);
  }

  cerrarConfirmacionHabilitacion(): void {
    if (!this.aprobando() && !this.guardandoProgreso()) this.confirmacionHabilitacionVisible.set(false);
  }

  private recursosHabilitacionParaConfirmar(): RecursoDetalleHabilitacion[] {
    return [
      ...(this.accesosPreparacion?.detalleHabilitacion() ?? []),
      ...(this.carpetasPreparacion?.detalleHabilitacion() ?? []),
      ...(this.methasysPreparacion?.detalleHabilitacion() ?? []),
    ];
  }

  private correosHabilitacionParaConfirmar(): CorreoDetalleHabilitacion[] {
    return this.gruposCorreoPreparacion?.detalleHabilitacion() ?? [];
  }

  totalAccesosYCorreosHabilitacion(): number {
    return this.recursosHabilitacionParaConfirmar().length + this.correosHabilitacionParaConfirmar().length;
  }

  detalleHabilitacionPorCategoria(): { categoria: string; elementos: ElementoDetalleHabilitacion[] }[] {
    const grupos = new Map<string, ElementoDetalleHabilitacion[]>();
    for (const recurso of this.recursosHabilitacionParaConfirmar()) {
      const elementos = grupos.get(recurso.categoria) ?? [];
      elementos.push({ nombre: recurso.nombre, codigo: recurso.codigo, detalle: recurso.detalle });
      grupos.set(recurso.categoria, elementos);
    }
    for (const correo of this.correosHabilitacionParaConfirmar()) {
      const elementos = grupos.get(correo.categoria) ?? [];
      elementos.push({ nombre: correo.nombre, correo: correo.correo });
      grupos.set(correo.categoria, elementos);
    }
    return [...grupos].map(([categoria, elementos]) => ({ categoria, elementos }));
  }

  nombreFuncionarioConfirmacionHabilitacion(): string {
    const usuario = this.usuarioPreparacion?.exportarPreparacion();
    return usuario ? [usuario.primerNombre, usuario.segundoNombre, usuario.primerApellido, usuario.segundoApellido]
      .map((parte) => parte.trim()).filter(Boolean).join(' ') : '';
  }

  rutFuncionarioConfirmacionHabilitacion(): string {
    return this.usuarioPreparacion?.exportarPreparacion().rut ?? '';
  }

  unidadFuncionarioConfirmacionHabilitacion(): string {
    const unidad = this.usuarioPreparacion?.unidadSeleccionada()?.nombre
      ?? this.usuarioPreparacion?.exportarPreparacion().busquedaUnidad;
    return unidad?.trim() || 'No informada';
  }

  alternarCatalogoCarpetas(): void { this.carpetasPreparacion?.alternarCatalogoCompleto(); }
  catalogoCarpetasCompleto(): boolean { return this.carpetasPreparacion?.catalogoCompletoAbierto() ?? false; }
  alternarCatalogoGruposCorreo(): void { this.gruposCorreoPreparacion?.alternarCatalogoCompleto(); }
  catalogoGruposCorreoCompleto(): boolean { return this.gruposCorreoPreparacion?.catalogoCompletoAbierto() ?? false; }

  private construirPreparacion(): SolicitudPreparacion | null {
    const usuario = this.usuarioPreparacion;
    const accesos = this.accesosPreparacion;
    const carpetas = this.carpetasPreparacion;
    const correo = this.gruposCorreoPreparacion;
    const methasys = this.methasysPreparacion;
    if (!usuario || !accesos || !carpetas || !correo || !methasys) return null;
    const estadoAccesos = accesos.exportarPreparacion();
    const estadoCarpetas = carpetas.exportarPreparacion();
    const accesosDirectos = [...(accesos.exportarAccesosDirectos?.() ?? []), ...(carpetas.exportarAccesosDirectos?.() ?? [])];
    const gruposCorreoDirectos = correo.exportarGruposDirectos?.() ?? [];
    const methasysDirectos = methasys.exportarPerfilesDirectos?.() ?? [];
    const versionAnterior = this.progreso()?.schemaVersion;
    const seleccionMethasys = methasys.exportarSeleccion();
    const seleccionMethasysEditada = Boolean(
      seleccionMethasys.idFuncionarioReferencia !== null
      || seleccionMethasys.habilitacionDirecta
      || seleccionMethasys.deshabilitadoPorDti
      || seleccionMethasys.referenciaEditada
      || methasysDirectos.length
    );
    // Los borradores históricos permanecen en v1 hasta que se use el flujo nuevo
    // de Methasys; desde ahí se migra para persistir referencia y decisiones por perfil.
    const version = versionAnterior !== 1 || seleccionMethasysEditada ? 2 : 1;
    const base: SolicitudPreparacion = {
      schemaVersion: version,
      revision: this.progreso()?.revision ?? 0,
      usuario: usuario.exportarPreparacion(),
      accesos: estadoAccesos.accesos,
      intranets: estadoAccesos.intranets,
      plataformas: estadoAccesos.plataformas,
      gruposCorreo: correo.exportarPreparacion(),
      carpetas: estadoCarpetas.carpetas,
      ...(accesosDirectos.length ? { accesosDirectos } : {}),
      ...(gruposCorreoDirectos.length ? { gruposCorreoDirectos } : {}),
      ...(methasysDirectos.length ? { methasysDirectos } : {}),
      ...(version === 1 ? { methasys: methasys.exportarPreparacion() } : { methasysSeleccion: seleccionMethasys }),
    };
    return base;
  }

  private firmaPreparacion(valor: unknown): string {
    const ordenar = (item: unknown): unknown => {
      if (Array.isArray(item)) return item.map(ordenar);
      if (item !== null && typeof item === 'object') {
        return Object.fromEntries(Object.entries(item as Record<string, unknown>)
          .sort(([claveA], [claveB]) => claveA.localeCompare(claveB))
          .map(([clave, contenido]) => [clave, ordenar(contenido)]));
      }
      return item;
    };
    return JSON.stringify(ordenar(valor));
  }

  private mensajeError(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const detalle = error.error?.detail ?? error.error?.message;
      return typeof detalle === 'string' ? detalle
        : `No se pudo aprobar la solicitud (HTTP ${error.status || 'sin conexión'}).`;
    }
    return 'No se pudo aprobar la solicitud por un error inesperado.';
  }

  private mensajeErrorGuardar(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const detalle = error.error?.detail ?? error.error?.message;
      if (error.status === 409) return typeof detalle === 'string'
        ? `${detalle} Los cambios locales se mantienen; recarga antes de volver a guardar.`
        : 'El progreso cambió desde otra operación. Recarga la solicitud antes de guardar.';
      return typeof detalle === 'string' ? detalle : `No se pudo guardar la información (HTTP ${error.status || 'sin conexión'}).`;
    }
    return 'No se pudo guardar la información del funcionario.';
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
    return Object.entries(value).filter(([key]) => !conocidos.has(key) && !this.esIdSistemaInterno(key))
      .map(([key, item]) => ({ key: this.etiquetaCampo(key), value: item }));
  }

  camposAdicionales(): CampoJson[] {
    return Object.entries(this.payload).filter(([key]) => !this.raicesConocidas.has(key) && !this.esIdSistemaInterno(key))
      .map(([key, value]) => ({ key: this.etiquetaCampo(key), value }));
  }

  datosAdicionalesNoMapeados(): CampoJson[] {
    const campos: CampoJson[] = Object.entries(this.payload)
      .filter(([key]) => !this.raicesConocidas.has(key))
      .map(([key, value]) => ({ key: this.etiquetaCampo(key), value }));
    const conocidosSolicitante = new Set(['division', 'unidad', 'nombre', 'cargo', 'correo']);
    const conocidosUsuario = new Set(['rut', 'nombre', 'primerNombre', 'segundoNombre', 'primerApellido', 'segundoApellido',
      'telefonoPersonal', 'correoPersonal', 'correoInstitucional', 'fechaIngreso', 'unidad', 'division', 'jefeDirecto',
      'calidadJuridica', 'cargo', 'pisoUbicacion', 'codigoMethasys', 'funcionarioReferenciaPracticante']);
    for (const [raiz, conocidos, etiqueta] of [
      ['solicitante', conocidosSolicitante, 'Solicitante'], ['usuario', conocidosUsuario, 'Funcionario'],
    ] as const) {
      const objeto = this.payload[raiz];
      if (!this.esObjeto(objeto)) continue;
      for (const [key, value] of Object.entries(objeto)) {
        if (!conocidos.has(key)) {
          campos.push({ key: `${etiqueta} · ${this.etiquetaCampo(key)}`, value });
        }
      }
    }
    return campos;
  }

  observacionDisponible(key: 'motivo' | 'observaciones'): boolean {
    const value = this.payload[key];
    return value !== null && value !== undefined && (typeof value !== 'string' || Boolean(value.trim()));
  }

  valorObservacion(key: 'motivo' | 'observaciones'): JsonValue | undefined { return this.payload[key]; }

  valorLista(key: string): JsonValue | undefined { return this.payload[key]; }
  tieneElementosSolicitados(key: string): boolean {
    const value = this.payload[key];
    return Array.isArray(value) && value.length > 0;
  }
  listaVacia(value: JsonValue | undefined): boolean { return Array.isArray(value) && value.length === 0; }
  entradas(value: JsonValue | undefined): CampoJson[] {
    return this.esObjeto(value) ? Object.entries(value)
      .filter(([key]) => !this.esIdSistemaInterno(key))
      .map(([key, item]) => ({ key: this.etiquetaCampo(key), value: item })) : [];
  }
  private entradasSnapshotAccesos(value: JsonValue | undefined): CampoJson[] {
    return this.esObjeto(value) ? Object.entries(value)
      .filter(([key]) => !this.esIdSistemaInterno(key))
      .map(([key, item]) => ({ key, value: item })) : [];
  }
  entradasJson(value: JsonValue | undefined, snapshotAccesos = false): CampoJson[] {
    return snapshotAccesos ? this.entradasSnapshotAccesos(value) : this.entradas(value);
  }
  esObjeto(value: JsonValue | undefined): value is { [key: string]: JsonValue } {
    return value !== null && typeof value === 'object' && !Array.isArray(value);
  }
  resultadoAprobacion(): Record<string, JsonValue> | null {
    const value = this.detalle()?.resultadoProcesado;
    return this.esObjeto(value) ? value : null;
  }
  esHabilitacionProcesada(): boolean {
    const item = this.detalle();
    return item?.tipoSolicitud === 'Habilitacion' && item.estadoSolicitud === 'Procesada';
  }
  snapshotFuncionario(): Record<string, JsonValue> | null {
    const value = this.resultadoAprobacion()?.['funcionario'];
    return this.esObjeto(value) ? value : null;
  }
  snapshotCompleto(): boolean {
    const version = this.resultadoAprobacion()?.['snapshotVersion'];
    return (version === 1 || version === 2) && this.snapshotFuncionario() !== null;
  }
  camposSnapshotFuncionario(): CampoJson[] {
    const value = this.snapshotFuncionario();
    if (!value) return [];
    const etiquetas: Record<string, string> = {
      rut: 'RUT', nombreCompleto: 'Nombre completo',
      codigoMethasys: 'Código Methasys', pisoUbicacion: 'Piso/ubicación',
      telefonoPersonal: 'Teléfono personal', correoPersonal: 'Correo personal',
      correoInstitucional: 'Correo institucional', fechaIngreso: 'Fecha de ingreso',
      calidadJuridica: 'Vínculo institucional', cargo: 'Cargo', unidad: 'Unidad',
    };
    return Object.entries(etiquetas).map(([key, etiqueta]) => ({
      key: etiqueta,
      value: key === 'nombreCompleto' ? this.nombreCompletoSnapshot(value)
        : key === 'unidad' ? this.nombreUnidadSnapshot(value[key])
          : key === 'pisoUbicacion' ? this.ubicacionSnapshot(value[key]) : value[key],
    }));
  }
  nombreUnidadSnapshot(unidad: JsonValue | undefined): JsonValue {
    if (this.esObjeto(unidad)) return unidad['nombre'] ?? 'No informado';
    return unidad ?? 'No informado';
  }

  ubicacionSnapshot(value: JsonValue | undefined): JsonValue {
    if (typeof value === 'number' && Number.isInteger(value) && value >= 0) {
      return value === 0 ? 'Oficina de Partes' : `Piso ${value}`;
    }
    if (typeof value !== 'string' || !value.trim()) return value ?? 'No informado';
    const piso = value.trim();
    const coincidencia = piso.match(/^(?:piso\s*)?(\d+)$/i);
    if (!coincidencia) return piso;
    const normalizado = coincidencia[1].replace(/^0+(?=\d)/, '');
    return normalizado === '0' ? 'Oficina de Partes' : `Piso ${normalizado}`;
  }
  nombreCompletoSnapshot(funcionario = this.snapshotFuncionario()): string {
    if (!funcionario) return 'No informado';
    const partes = ['primerNombre', 'segundoNombre', 'primerApellido', 'segundoApellido']
      .map((key) => funcionario[key])
      .filter((parte): parte is string => typeof parte === 'string')
      .map((parte) => parte.trim())
      .filter(Boolean);
    return partes.join(' ') || 'No informado';
  }
  solicitudOriginalDisponible(): boolean {
    const original = this.detalle()?.datosJsonRecibidos;
    return original !== null && original !== undefined;
  }
  solicitudOriginalFormateada(): string {
    if (!this.solicitudOriginalDisponible()) return '';
    return JSON.stringify(this.detalle()!.datosJsonRecibidos, null, 2) ?? '';
  }
  abrirSolicitudOriginal(): void {
    this.mensajeCopiaJsonOriginal.set('');
    this.jsonOriginalVisible.set(true);
  }
  cerrarSolicitudOriginal(): void { this.jsonOriginalVisible.set(false); }
  async copiarSolicitudOriginal(): Promise<void> {
    if (!this.solicitudOriginalDisponible()) return;
    try {
      await navigator.clipboard.writeText(this.solicitudOriginalFormateada());
      this.mensajeCopiaJsonOriginal.set('JSON original copiado.');
    } catch {
      this.mensajeCopiaJsonOriginal.set('No se pudo copiar el JSON original desde este navegador.');
    }
  }
  ocultarCampoSnapshotSinInformacion(key: string, value: JsonValue | undefined): boolean {
    if (!['observaciones', 'permisoCarpeta'].includes(key)) return false;
    if (value === null || value === undefined || value === '') return true;
    return typeof value === 'string' && value.trim().toLocaleLowerCase() === 'no informado';
  }
  jefeSnapshot(): JsonValue | undefined { return this.snapshotFuncionario()?.['jefeDirecto']; }
  accesosSnapshot(): JsonValue | undefined { return this.resultadoAprobacion()?.['accesos']; }
  gruposSnapshot(): JsonValue | undefined { return this.resultadoAprobacion()?.['gruposCorreo']; }
  carpetasEvaluadasSnapshot(): CarpetaEvaluadaSnapshot[] {
    const value = this.resultadoAprobacion()?.['carpetasEvaluadas'];
    if (!Array.isArray(value)) return [];
    return value.filter((item): item is { [key: string]: JsonValue } => this.esObjeto(item))
      .map((item) => ({
        claveOrigen: typeof item['claveOrigen'] === 'string' ? item['claveOrigen'] : '',
        codigoCatalogo: typeof item['codigoCatalogo'] === 'string' ? item['codigoCatalogo'] : '',
        nombreSistema: typeof item['nombreSistema'] === 'string' ? item['nombreSistema'] : '',
        permisoOriginal: typeof item['permisoOriginal'] === 'string' ? item['permisoOriginal'] : null,
        permisoSeleccionado: typeof item['permisoSeleccionado'] === 'string' ? item['permisoSeleccionado'] : null,
        decision: item['decision'] === 'NO_HABILITAR' ? 'NO_HABILITAR' : 'HABILITAR',
        permisoAplicado: typeof item['permisoAplicado'] === 'string' ? item['permisoAplicado'] : null,
      }));
  }
  permisoCarpetaModificado(carpeta: CarpetaEvaluadaSnapshot): boolean {
    return carpeta.permisoOriginal !== null && carpeta.permisoSeleccionado !== null
      && carpeta.permisoOriginal !== carpeta.permisoSeleccionado;
  }
  esTexto(value: JsonValue | undefined): value is string { return typeof value === 'string'; }
  esArreglo(value: JsonValue | undefined): value is JsonValue[] { return Array.isArray(value); }
  esBooleano(value: JsonValue | undefined): value is boolean { return typeof value === 'boolean'; }
  esEscalar(value: JsonValue | undefined): value is string | number | boolean { return value !== null && ['string', 'number', 'boolean'].includes(typeof value); }
  noInformado(value: JsonValue | undefined): boolean { return value === undefined || value === null || value === ''; }
  esCampoRut(key: string | undefined): boolean { return Boolean(key && key.toLocaleLowerCase().includes('rut')); }
  private esIdSistemaInterno(key: string): boolean {
    const clave = key.replace(/[_\-\s]/g, '').toLocaleLowerCase();
    return clave === 'idsistema' || clave === 'idsistemainstitucional';
  }
  etiquetaCampo(key: string, contextoSnapshotProcesado = false): string {
    if (contextoSnapshotProcesado && key === 'permisoCarpeta') return 'Permisos carpeta';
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
