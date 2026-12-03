import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, HostListener, Input, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, forkJoin, map, of, switchMap } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { FuncionarioDetalle, FuncionarioResumen, Pagina, UnidadOrganizacional } from '../../funcionarios/models/funcionario.model';
import { JsonValue } from '../models/solicitud.model';
import { SolicitudPreparacion } from '../models/solicitud.model';
import { requisitoTargetId } from '../utils/requisito-target.util';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';

@Component({
  selector: 'app-usuario-preparacion',
  standalone: true,
  imports: [CommonModule, FormsModule, RutFormatPipe],
  templateUrl: './usuario-preparacion.component.html',
  styleUrl: './usuario-preparacion.component.scss',
})
export class UsuarioPreparacionComponent implements OnInit {
  @Input() usuario: JsonValue | undefined;
  @Input() fechaRequerida: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;
  @Input() modoHabilitacion = false;

  private readonly funcionariosApi = inject(FuncionarioApiService);
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaJefe = new Subject<string>();
  private readonly cambiosIdentificadores = new Subject<void>();

  readonly unidades = signal<UnidadOrganizacional[]>([]);
  readonly cargandoUnidades = signal(true);
  readonly errorUnidades = signal(false);
  readonly idUnidadPreparada = signal<number | null>(null);
  readonly unidadBusqueda = signal('');
  readonly unidadCoincidencias = signal<UnidadOrganizacional[]>([]);
  readonly unidadDropdownAbierto = signal(false);
  readonly estadoResolucionUnidad = signal('');
  readonly advertenciaUnidad = signal('');

  readonly textoJefe = signal('');
  readonly jefes = signal<FuncionarioResumen[]>([]);
  readonly jefeSugerido = signal<FuncionarioResumen | null>(null);
  readonly jefeDropdownAbierto = signal(false);
  readonly cargandoJefes = signal(false);
  readonly errorJefes = signal<string | null>(null);
  readonly idJefePreparado = signal<number | null>(null);
  readonly jefePreparado = signal<FuncionarioResumen | null>(null);
  readonly restaurandoJefe = signal(false);
  readonly validandoIdentificadores = signal(false);
  readonly errorValidacionIdentificadores = signal('');
  readonly rutValido = signal(false);
  readonly rutExistente = signal(false);
  readonly correoInstitucionalExistente = signal(false);
  readonly identificadoresValidados = signal(false);
  private coincidenciasIniciales: Record<string, string | null> = {};
  private jefeOriginalRecibido = '';
  private resolviendoJefeRecibido = false;
  private seleccionarJefeSugeridoInicialmente = false;

  rutRecibido = '';
  telefonoPersonal = '';
  correoPersonal = '';
  correoInstitucional = '';
  fechaIngreso: string | null = null;
  cargo = '';
  pisoUbicacion: number | null = null;
  private pisoUbicacionLegadoInvalido: string | null = null;
  private pisoUbicacionEditado = false;
  codigoMethasys: number | null = null;
  calidadJuridicaRecibida = '';
  calidadJuridicaPreparada = '';
  primerNombre = '';
  segundoNombre = '';
  primerApellido = '';
  segundoApellido = '';

  readonly calidadesJuridicas = ['PLANTA', 'CONTRATA', 'HONORARIOS', 'PRACTICANTE', 'OTRO'];

  ngOnInit(): void {
    const datos = this.usuarioObjeto();
    const preparado = this.progreso?.usuario;
    this.rutRecibido = preparado?.rut || this.normalizarRut(this.texto(datos['rut'])) || this.texto(datos['rut']);
    this.primerNombre = preparado?.primerNombre ?? '';
    this.segundoNombre = preparado?.segundoNombre ?? '';
    this.primerApellido = preparado?.primerApellido ?? '';
    this.segundoApellido = preparado?.segundoApellido ?? '';
    this.telefonoPersonal = preparado?.telefonoPersonal ?? this.texto(datos['telefonoPersonal']);
    this.correoPersonal = preparado?.correoPersonal ?? this.texto(datos['correoPersonal']);
    this.correoInstitucional = preparado?.correoInstitucional ?? '';
    this.fechaIngreso = preparado?.fechaIngreso !== undefined
      ? preparado.fechaIngreso : this.fechaSolicitudDesdeAppScript();
    this.cargo = preparado?.cargo ?? this.texto(datos['cargo']);
    this.inicializarPiso(preparado?.pisoUbicacion);
    this.codigoMethasys = preparado?.codigoMethasys ?? null;
    this.calidadJuridicaRecibida = this.texto(datos['calidadJuridica']);
    this.calidadJuridicaPreparada = preparado?.calidadJuridica ?? (this.calidadesJuridicas.includes(this.calidadJuridicaRecibida)
      ? this.calidadJuridicaRecibida : '');
    this.coincidenciasIniciales = { ...(preparado?.trazabilidad ? Object.fromEntries(Object.entries(preparado.trazabilidad).map(([key, value]) => [key, value.coincidenciaAutomatica])) : {}) };
    const fechaSolicitudInicial = this.fechaSolicitudDesdeAppScript();
    if (fechaSolicitudInicial) this.coincidenciasIniciales['fechaIngreso'] ??= fechaSolicitudInicial;
    if (!this.calidadJuridicaPreparada && this.calidadJuridicaRecibida) {
      this.calidadJuridicaPreparada = this.calidadesJuridicas.find((valor) => this.normalizar(valor) === this.normalizar(this.calidadJuridicaRecibida)) ?? '';
    }

    this.jefeOriginalRecibido = this.texto(datos['jefeDirecto']).trim();
    const jefeYaSeleccionado = preparado?.idJefeDirecto != null;
    this.textoJefe.set(jefeYaSeleccionado ? (preparado?.busquedaJefe ?? '') : '');
    this.busquedaJefe.pipe(
      debounceTime(250),
      distinctUntilChanged(),
      switchMap((texto) => {
        const q = texto.trim();
        this.errorJefes.set(null);
        if (!q) {
          this.cargandoJefes.set(false);
          return of(null);
        }
        this.cargandoJefes.set(true);
        // Reutiliza la misma consulta GET del directorio. Cada término se
        // consulta por separado para que un nombre completo coincida aunque
        // existan nombres intermedios o apellidos compuestos.
        const terminos = [...new Set(q.split(/\s+/).filter(Boolean))];
        return forkJoin(terminos.map((termino) => this.funcionariosApi.buscarFuncionarios({
          q: termino,
          unidadId: null,
          page: 0,
          size: 100,
        }))).pipe(
          map((paginas) => {
            if (paginas.length === 1) return paginas[0];
            const idsComunes = new Set(paginas[0].contenido.map((funcionario) => funcionario.id));
            for (const pagina of paginas.slice(1)) {
              const ids = new Set(pagina.contenido.map((funcionario) => funcionario.id));
              for (const id of idsComunes) if (!ids.has(id)) idsComunes.delete(id);
            }
            return { ...paginas[0], contenido: paginas[0].contenido.filter((funcionario) => idsComunes.has(funcionario.id)) };
          }),
          catchError((error: unknown) => {
            this.errorJefes.set(this.mensajeErrorConsulta(error));
            return of(null);
          }),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((page: Pagina<FuncionarioResumen> | null) => {
      const consultaInicial = this.resolviendoJefeRecibido;
      if (this.resolviendoJefeRecibido && page) {
        this.resolviendoJefeRecibido = false;
        const coincidencias = page.contenido.filter((jefe) =>
          this.normalizar(jefe.nombreCompleto) === this.normalizar(this.jefeOriginalRecibido)
          || this.normalizar(jefe.rut) === this.normalizar(this.jefeOriginalRecibido));
        const sugerido = coincidencias.length === 1 ? coincidencias[0] : page.contenido[0] ?? null;
        this.jefeSugerido.set(sugerido);
        if (coincidencias.length === 1) {
          this.coincidenciasIniciales['jefeDirecto'] = coincidencias[0].nombreCompleto;
          if (this.seleccionarJefeSugeridoInicialmente) this.seleccionarJefe(coincidencias[0]);
        } else if (this.seleccionarJefeSugeridoInicialmente) {
          this.textoJefe.set('');
        }
        this.seleccionarJefeSugeridoInicialmente = false;
      } else if (this.resolviendoJefeRecibido && !page) {
        this.resolviendoJefeRecibido = false;
        this.seleccionarJefeSugeridoInicialmente = false;
      }
      if (!consultaInicial) this.jefes.set(this.candidatosJefeVisibles(page?.contenido ?? []));
      else if (!this.idJefePreparado()) this.jefes.set([]);
      this.cargandoJefes.set(false);
    });

    this.cargarUnidades();
    this.cambiosIdentificadores.pipe(
      debounceTime(350),
      switchMap(() => {
        this.validandoIdentificadores.set(true);
        this.identificadoresValidados.set(false);
        this.errorValidacionIdentificadores.set('');
        return this.funcionariosApi.validarIdentificadores(this.rutRecibido, this.correoInstitucional).pipe(
          catchError((error: unknown) => {
            this.errorValidacionIdentificadores.set(error instanceof HttpErrorResponse
              ? `No se pudieron validar RUT y correo institucional (HTTP ${error.status || 'sin conexión'}).`
              : 'No se pudieron validar RUT y correo institucional.');
            return of(null);
          }),
        );
      }), takeUntilDestroyed(this.destroyRef),
    ).subscribe((resultado) => {
      if (resultado) {
        this.rutValido.set(resultado.rutValido);
        this.rutExistente.set(resultado.rutExistente);
        this.correoInstitucionalExistente.set(resultado.correoInstitucionalExistente);
        if (resultado.rutNormalizado) this.rutRecibido = resultado.rutNormalizado;
        this.identificadoresValidados.set(true);
      }
      this.validandoIdentificadores.set(false);
    });
    this.validarIdentificadores();
    if (preparado?.idJefeDirecto) this.restaurarJefe(preparado.idJefeDirecto);
    if (this.jefeOriginalRecibido.length >= 2 && !['no informado', 'no aplica', 'n/a'].includes(this.normalizar(this.jefeOriginalRecibido))) {
      this.resolviendoJefeRecibido = true;
      this.seleccionarJefeSugeridoInicialmente = !jefeYaSeleccionado;
      this.busquedaJefe.next(this.jefeOriginalRecibido);
    }
  }

  exportarPreparacion(): SolicitudPreparacion['usuario'] {
    const usuario = {
      rut: this.rutRecibido,
      primerNombre: this.primerNombre,
      segundoNombre: this.segundoNombre,
      primerApellido: this.primerApellido,
      segundoApellido: this.segundoApellido,
      telefonoPersonal: this.telefonoPersonal,
      correoPersonal: this.correoPersonal,
      correoInstitucional: this.correoInstitucional.trim(),
      fechaIngreso: this.fechaIngreso,
      calidadJuridica: this.calidadJuridicaPreparada,
      cargo: this.cargo,
      pisoUbicacion: this.pisoPreparadoParaGuardar(),
      codigoMethasys: this.codigoMethasys,
      busquedaUnidad: this.unidadBusqueda(),
      busquedaJefe: this.textoJefe(),
      idUnidadOrg: this.idUnidadPreparada(),
      idJefeDirecto: this.idJefePreparado(),
    };
    return { ...usuario, trazabilidad: this.construirTrazabilidad(usuario) };
  }

  actualizarPiso(value: number | null): void {
    this.pisoUbicacion = value;
    this.pisoUbicacionEditado = true;
    this.pisoUbicacionLegadoInvalido = null;
  }

  ubicacionPreparacion(): string {
    if (this.pisoUbicacion === null) return '';
    return this.pisoUbicacion === 0 ? 'Oficina de Partes' : `Piso ${this.pisoUbicacion}`;
  }

  pisoInvalidoLegado(): string | null {
    return this.pisoUbicacionEditado ? null : this.pisoUbicacionLegadoInvalido;
  }

  private inicializarPiso(value: string | null | undefined): void {
    this.pisoUbicacionEditado = false;
    this.pisoUbicacionLegadoInvalido = null;
    const original = value?.trim() ?? '';
    if (!original) {
      this.pisoUbicacion = null;
      return;
    }
    const coincidencia = original.match(/^(?:piso\s*)?(\d+)$/i);
    if (!coincidencia) {
      this.pisoUbicacion = null;
      this.pisoUbicacionLegadoInvalido = original;
      return;
    }
    const normalizado = Number(coincidencia[1]);
    if (!Number.isSafeInteger(normalizado) || normalizado < 0) {
      this.pisoUbicacion = null;
      this.pisoUbicacionLegadoInvalido = original;
      return;
    }
    this.pisoUbicacion = normalizado;
  }

  private pisoValido(): boolean {
    return this.pisoUbicacion === null
      ? !(this.pisoUbicacionLegadoInvalido && !this.pisoUbicacionEditado)
      : Number.isSafeInteger(this.pisoUbicacion) && this.pisoUbicacion >= 0
        && String(this.pisoUbicacion).length <= 30;
  }

  private pisoPreparadoParaGuardar(): string | null {
    if (this.pisoUbicacionLegadoInvalido && !this.pisoUbicacionEditado) return this.pisoUbicacionLegadoInvalido;
    return this.pisoUbicacion === null ? null : String(this.pisoUbicacion);
  }

  valorOriginal(key: string): string {
    const datos = this.usuarioObjeto();
    const alias: Record<string, string[]> = {
      primerNombre: ['primerNombre', 'nombre1'], segundoNombre: ['segundoNombre', 'nombre2'],
      primerApellido: ['primerApellido', 'apellido1'], segundoApellido: ['segundoApellido', 'apellido2'],
    };
    const value = alias[key]?.map((name) => datos[name]).find((item) => item !== undefined) ?? datos[key];
    if (value !== undefined) return this.texto(value) || 'No informado';
    if (['primerNombre', 'segundoNombre', 'primerApellido', 'segundoApellido'].includes(key)) {
      return 'No informado por separado';
    }
    return 'No informado';
  }

  etiquetaReferencia(key: string): string {
    return 'AppScript';
  }

  estadoCampo(key: string): 'Concordancia BD' | 'Revisar' | 'Editado' | 'Dato interno' {
    const actual = this.valorPreparado(key).trim();
    if (key === 'fechaIngreso') {
      const fechaFuente = this.fechaSolicitudDesdeAppScript();
      if (!this.fechaRequeridaOriginal()) return actual ? 'Editado' : 'Dato interno';
      if (!fechaFuente) return 'Revisar';
      return actual === fechaFuente ? 'Concordancia BD' : 'Editado';
    }
    const recibido = key === 'unidad' ? this.unidadOriginal() : this.valorOriginal(key);
    const fuente = recibido === 'No informado' || recibido === 'No informado por separado' ? '' : recibido.trim();

    if (['primerNombre', 'primerApellido'].includes(key)) {
      return actual && actual.length <= 50 ? 'Dato interno' : 'Revisar';
    }
    if (['segundoNombre', 'segundoApellido'].includes(key)) return 'Dato interno';

    if (key === 'unidad') {
      const unidad = this.unidadSeleccionada();
      const inicial = this.coincidenciasIniciales['unidad'];
      if (!unidad) {
        const busquedaActual = this.unidadBusqueda().trim();
        if (busquedaActual && (!fuente || this.normalizar(busquedaActual) !== this.normalizar(fuente))) return 'Editado';
        if (inicial && busquedaActual && this.normalizar(busquedaActual) !== this.normalizar(inicial)) return 'Editado';
        return fuente || this.unidadBusqueda().trim() ? 'Revisar' : 'Dato interno';
      }
      if ((inicial && this.normalizar(actual) !== this.normalizar(inicial))
        || (fuente && this.normalizar(actual) !== this.normalizar(fuente)) || !fuente) return 'Editado';
      return 'Concordancia BD';
    }
    if (key === 'jefeDirecto') {
      const jefe = this.jefeSeleccionado();
      if (!jefe) {
        const textoActual = this.textoJefe().trim();
        if (textoActual && this.jefeOriginalRecibido
          && this.normalizar(textoActual) !== this.normalizar(this.jefeOriginalRecibido)) return 'Editado';
        if (this.coincidenciasIniciales['jefeDirecto'] && this.textoJefe().trim()
          && this.normalizar(this.textoJefe()) !== this.normalizar(this.coincidenciasIniciales['jefeDirecto']!)) return 'Editado';
        return this.jefeOriginalRecibido || this.textoJefe().trim() ? 'Revisar' : 'Dato interno';
      }
      if (!this.jefeOriginalRecibido
        || this.normalizar(jefe.nombreCompleto) !== this.normalizar(this.jefeOriginalRecibido)) return 'Editado';
      return 'Concordancia BD';
    }
    if (key === 'rut' && ((this.identificadoresValidados() && (!this.rutValido() || this.rutExistente())) || this.errorValidacionIdentificadores())) return 'Revisar';
    if (key === 'correoInstitucional' && ((actual && !this.correoInstitucionalValido()) || this.correoInstitucionalExistente())) return 'Revisar';
    if (['correoInstitucional', 'pisoUbicacion', 'codigoMethasys'].includes(key) && !fuente) {
      return actual ? 'Editado' : 'Dato interno';
    }
    if (['codigoMethasys', 'pisoUbicacion'].includes(key)) return actual ? 'Editado' : 'Dato interno';
    if (!fuente) return ['rut', 'primerNombre', 'primerApellido', 'cargo', 'calidadJuridica'].includes(key)
      ? 'Revisar' : actual ? 'Editado' : 'Dato interno';

    const coincide = key === 'rut'
      ? this.normalizarRut(actual) === this.normalizarRut(fuente)
      : this.normalizar(actual) === this.normalizar(fuente);
    if (coincide && actual) return 'Concordancia BD';
    return actual ? 'Editado' : 'Revisar';
  }

  campoInternoEditado(key: string): boolean {
    return this.valorPreparado(key).trim().length > 0;
  }

  unidadOriginal(): string {
    const datos = this.usuarioObjeto();
    const candidatos = ['unidad', 'division', 'unidadOrganizacional', 'nombreUnidad', 'unidadOrg']
      .map((key) => this.texto(datos[key]).trim())
      .filter((valor) => valor && !['no aplica', 'no informado', 'n/a'].includes(this.normalizar(valor)));
    if (candidatos.length) return candidatos[0];
    return this.progreso?.usuario?.trazabilidad?.['unidad']?.originalJanis ?? 'No informado';
  }

  private fechaRequeridaOriginal(): string {
    return this.texto(this.fechaRequerida).trim();
  }

  private fechaSolicitudDesdeAppScript(): string | null {
    const match = this.fechaRequeridaOriginal().match(/^(\d{4}-\d{2}-\d{2})/);
    return match?.[1] ?? null;
  }

  valorInicialCoincide(key: string, valor: string): boolean {
    const inicial = this.coincidenciasIniciales[key];
    return Boolean(inicial && this.normalizar(inicial) === this.normalizar(valor));
  }

  private valorPreparado(key: string): string {
    const valores: Record<string, string> = {
      rut: this.rutRecibido, primerNombre: this.primerNombre, segundoNombre: this.segundoNombre,
      primerApellido: this.primerApellido, segundoApellido: this.segundoApellido,
      correoPersonal: this.correoPersonal, correoInstitucional: this.correoInstitucional,
      telefonoPersonal: this.telefonoPersonal, calidadJuridica: this.calidadJuridicaPreparada,
      cargo: this.cargo, fechaIngreso: this.fechaIngreso ?? '', unidad: this.unidadSeleccionada()?.nombre ?? '',
      pisoUbicacion: this.pisoUbicacion === null ? '' : String(this.pisoUbicacion),
      codigoMethasys: this.codigoMethasys === null ? '' : String(this.codigoMethasys),
      jefeDirecto: this.jefeSeleccionado()?.nombreCompleto ?? '',
    };
    return valores[key] ?? '';
  }

  valorReferencia(key: string): string {
    if (key === 'unidad') return this.unidadOriginal();
    if (key === 'fechaIngreso') return this.fechaRequeridaOriginal() || 'No informado';
    if (['primerNombre', 'segundoNombre', 'primerApellido', 'segundoApellido'].includes(key)) {
      return this.nombreCompletoOriginal();
    }
    const trazabilidad = this.progreso?.usuario?.trazabilidad?.[key];
    const recibido = this.valorOriginal(key);
    const valor = recibido !== 'No informado' && recibido !== 'No informado por separado'
      ? recibido : trazabilidad?.originalJanis ?? recibido;
    return valor === 'No informado por separado' ? 'No informado' : valor;
  }

  nombreCompletoOriginal(): string {
    const datos = this.usuarioObjeto();
    const nombreCompleto = ['nombreCompleto', 'nombre completo', 'nombre', 'funcionario']
      .map((key) => this.texto(datos[key]).trim()).find(Boolean);
    if (nombreCompleto) return nombreCompleto;
    const nombres = this.texto(datos['nombres']).trim()
      || ['primerNombre', 'nombre1', 'segundoNombre', 'nombre2'].map((key) => this.texto(datos[key]).trim()).filter(Boolean).join(' ');
    const apellidos = this.texto(datos['apellidos']).trim()
      || ['primerApellido', 'apellido1', 'segundoApellido', 'apellido2'].map((key) => this.texto(datos[key]).trim()).filter(Boolean).join(' ');
    return [nombres, apellidos].filter(Boolean).join(' ') || 'No informado';
  }

  private construirTrazabilidad(actual: Omit<SolicitudPreparacion['usuario'], 'trazabilidad'>): NonNullable<SolicitudPreparacion['usuario']['trazabilidad']> {
    const preparados = this.progreso?.usuario?.trazabilidad ?? {};
    const valoresOriginales: Record<string, string | null> = {
      rut: this.texto(this.usuarioObjeto()['rut']) || null,
      primerNombre: this.nombreCompletoOriginal(),
      segundoNombre: this.nombreCompletoOriginal(),
      primerApellido: this.nombreCompletoOriginal(),
      segundoApellido: this.nombreCompletoOriginal(),
      telefonoPersonal: this.texto(this.usuarioObjeto()['telefonoPersonal']) || null,
      correoPersonal: this.texto(this.usuarioObjeto()['correoPersonal']) || null,
      calidadJuridica: this.calidadJuridicaRecibida || null,
      fechaIngreso: this.fechaRequeridaOriginal() || null,
      cargo: this.texto(this.usuarioObjeto()['cargo']) || null,
      pisoUbicacion: null,
      codigoMethasys: null,
      unidad: this.texto(this.usuarioObjeto()['unidad']) || null,
      jefeDirecto: this.texto(this.usuarioObjeto()['jefeDirecto']) || null,
    };
    const finales: Record<string, string | null> = {
      rut: actual.rut, primerNombre: actual.primerNombre, segundoNombre: actual.segundoNombre,
      primerApellido: actual.primerApellido, segundoApellido: actual.segundoApellido,
      telefonoPersonal: actual.telefonoPersonal, correoPersonal: actual.correoPersonal,
      correoInstitucional: actual.correoInstitucional, fechaIngreso: actual.fechaIngreso,
      calidadJuridica: actual.calidadJuridica, cargo: actual.cargo,
      pisoUbicacion: this.pisoPreparadoParaGuardar(),
      codigoMethasys: actual.codigoMethasys == null ? null : String(actual.codigoMethasys),
      unidad: this.unidadSeleccionada()?.nombre ?? null,
      jefeDirecto: this.jefeSeleccionado()?.nombreCompleto ?? null,
    };
    const keys = Object.keys(valoresOriginales);
    return Object.fromEntries(keys.map((key) => {
      const originalJanis = valoresOriginales[key] ?? preparados[key]?.originalJanis ?? null;
      const valorFinal = finales[key] ?? null;
      const valorInicial = preparados[key]?.valorInicial ?? originalJanis;
      const coincidenciaAutomatica = this.coincidenciasIniciales[key] ?? preparados[key]?.coincidenciaAutomatica ?? null;
      const corregidoManualmente = Boolean(coincidenciaAutomatica
        && this.normalizar(coincidenciaAutomatica) !== this.normalizar(valorFinal ?? ''));
      return [key, { originalJanis, valorInicial, coincidenciaAutomatica, valorFinal, corregidoManualmente }];
    }));
  }

  validarIdentificadores(): void { this.cambiosIdentificadores.next(); }

  correoInstitucionalValido(): boolean {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(this.correoInstitucional.trim());
  }

  funcionarioValidoParaAprobar(): boolean {
    const correo = this.correoInstitucional.trim();
    return Boolean(this.rutValido() && !this.rutExistente() && correo
      && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo) && !this.correoInstitucionalExistente()
      && this.identificadoresValidados() && !this.validandoIdentificadores() && !this.errorValidacionIdentificadores()
      && (!this.fechaIngreso || !Number.isNaN(Date.parse(`${this.fechaIngreso}T00:00:00`)))
      && this.primerNombre.trim().length <= 50 && this.primerNombre.trim()
      && this.segundoNombre.trim().length <= 50 && this.primerApellido.trim().length <= 50 && this.primerApellido.trim()
      && this.segundoApellido.trim().length <= 50 && this.telefonoPersonal.trim().length <= 20
      && this.correoPersonal.trim().length <= 100 && this.cargo.trim().length <= 100 && this.cargo.trim()
      && this.calidadesJuridicas.includes(this.calidadJuridicaPreparada)
      && this.pisoValido()
      && (this.codigoMethasys === null || (Number.isInteger(this.codigoMethasys)
        && this.codigoMethasys >= -2147483648 && this.codigoMethasys <= 2147483647))
      && this.unidadSeleccionada()
      && (this.idJefePreparado() === null || Boolean(this.jefePreparado())));
  }

  motivosValidacionAprobacion(): string[] {
    const motivos: string[] = [];
    if (!this.rutValido()) motivos.push('El RUT debe tener formato y dígito verificador válidos.');
    if (this.rutExistente()) motivos.push('El RUT ya está asociado a otro funcionario.');
    if (!this.correoInstitucional.trim() || !this.correoInstitucionalValido()) {
      motivos.push('Completa un correo institucional válido.');
    }
    if (this.correoInstitucionalExistente()) motivos.push('El correo institucional ya está asociado a otro funcionario.');
    if (this.validandoIdentificadores()) motivos.push('Espera a que termine la validación del RUT y el correo institucional.');
    else if (!this.identificadoresValidados()) motivos.push(this.errorValidacionIdentificadores() || 'No se pudo validar el RUT y el correo institucional.');
    if (this.fechaIngreso && Number.isNaN(Date.parse(`${this.fechaIngreso}T00:00:00`))) motivos.push('La fecha de ingreso de solicitud no es válida.');
    if (!this.primerNombre.trim() || this.primerNombre.trim().length > 50) motivos.push('Completa el primer nombre (máximo 50 caracteres).');
    if (this.segundoNombre.trim().length > 50) motivos.push('El segundo nombre supera el máximo de 50 caracteres.');
    if (!this.primerApellido.trim() || this.primerApellido.trim().length > 50) motivos.push('Completa el primer apellido (máximo 50 caracteres).');
    if (this.segundoApellido.trim().length > 50) motivos.push('El segundo apellido supera el máximo de 50 caracteres.');
    if (this.telefonoPersonal.trim().length > 20) motivos.push('El teléfono personal supera el máximo de 20 caracteres.');
    if (this.correoPersonal.trim().length > 100) motivos.push('El correo personal supera el máximo de 100 caracteres.');
    if (!this.cargo.trim() || this.cargo.trim().length > 100) motivos.push('Completa el cargo (máximo 100 caracteres).');
    if (!this.pisoValido()) motivos.push(this.pisoUbicacionLegadoInvalido && !this.pisoUbicacionEditado
      ? 'El valor guardado de Piso/ubicación no es un entero. Ingresa un entero desde 0 o deja el campo vacío.'
      : 'Piso/ubicación debe ser un entero desde 0.');
    if (this.codigoMethasys !== null && (!Number.isInteger(this.codigoMethasys)
        || this.codigoMethasys < -2147483648 || this.codigoMethasys > 2147483647)) {
      motivos.push('Código Methasys debe ser un entero dentro del rango permitido.');
    }
    if (!this.calidadesJuridicas.includes(this.calidadJuridicaPreparada)) motivos.push('Selecciona un vínculo institucional válido.');
    if (!this.unidadSeleccionada()) motivos.push('Selecciona una unidad organizacional del catálogo.');
    if (this.idJefePreparado() !== null && !this.jefeSeleccionado()) motivos.push('Confirma la selección del jefe directo.');
    if (this.cargandoUnidades()) motivos.push('Espera a que termine la carga de unidades.');
    if (this.errorUnidades()) motivos.push('No se pudo cargar el catálogo de unidades.');
    if (this.restaurandoJefe()) motivos.push('Espera a que termine la consulta del jefe directo.');
    return motivos;
  }

  destinoMotivoAprobacion(motivo: string): string {
    const texto = motivo.toLocaleLowerCase();
    if (texto.includes('rut')) return requisitoTargetId('funcionario-rut');
    if (texto.includes('correo institucional')) return requisitoTargetId('funcionario-correo-institucional');
    if (texto.includes('fecha de ingreso')) return requisitoTargetId('funcionario-fecha-ingreso');
    if (texto.includes('primer nombre')) return requisitoTargetId('funcionario-primer-nombre');
    if (texto.includes('segundo nombre')) return requisitoTargetId('funcionario-segundo-nombre');
    if (texto.includes('primer apellido')) return requisitoTargetId('funcionario-primer-apellido');
    if (texto.includes('segundo apellido')) return requisitoTargetId('funcionario-segundo-apellido');
    if (texto.includes('teléfono personal')) return requisitoTargetId('funcionario-telefono-personal');
    if (texto.includes('correo personal')) return requisitoTargetId('funcionario-correo-personal');
    if (texto.includes('cargo')) return requisitoTargetId('funcionario-cargo');
    if (texto.includes('piso/ubicación')) return requisitoTargetId('funcionario-piso');
    if (texto.includes('código methasys')) return requisitoTargetId('funcionario-codigo-methasys');
    if (texto.includes('vínculo institucional')) return requisitoTargetId('funcionario-vinculo');
    if (texto.includes('carga de unidades') || texto.includes('catálogo de unidades')) {
      return requisitoTargetId('funcionario-unidad-seccion');
    }
    if (texto.includes('consulta del jefe')) return requisitoTargetId('funcionario-jefe-seccion');
    if (texto.includes('unidad')) return requisitoTargetId('funcionario-unidad');
    if (texto.includes('jefe')) return requisitoTargetId('funcionario-jefe');
    return requisitoTargetId('funcionario-seccion');
  }

  usuarioObjeto(): Record<string, JsonValue> {
    return this.usuario !== null && typeof this.usuario === 'object' && !Array.isArray(this.usuario)
      ? this.usuario as Record<string, JsonValue> : {};
  }

  texto(value: JsonValue | undefined): string {
    return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
  }

  buscarUnidad(value: string): void {
    this.unidadBusqueda.set(value);
    this.unidadDropdownAbierto.set(true);
    const seleccionada = this.unidadSeleccionada();
    if (seleccionada && this.normalizar(value) !== this.normalizar(seleccionada.nombre)) this.idUnidadPreparada.set(null);
  }

  abrirUnidadDropdown(): void { this.unidadDropdownAbierto.set(true); }
  cerrarUnidadDropdown(): void { this.unidadDropdownAbierto.set(false); }

  unidadesVisibles(): UnidadOrganizacional[] {
    const query = this.normalizar(this.unidadBusqueda());
    if (!query) return (this.unidadCoincidencias().length ? this.unidadCoincidencias() : this.unidades()).slice(0, 20);
    return this.unidades().filter((unidad) =>
      this.normalizar(unidad.nombre).includes(query)
      || this.normalizar(this.rutaUnidad(unidad)).includes(query))
      .slice(0, 20);
  }

  seleccionarUnidad(unidad: UnidadOrganizacional): void {
    this.idUnidadPreparada.set(unidad.idUnidad);
    this.unidadBusqueda.set(unidad.nombre);
    this.unidadDropdownAbierto.set(false);
    this.estadoResolucionUnidad.set(`Registro de unidad seleccionado: ${unidad.nombre}.`);
    this.advertenciaUnidad.set('');
  }

  unidadSeleccionada(): UnidadOrganizacional | null {
    return this.unidades().find((unidad) => unidad.idUnidad === this.idUnidadPreparada()) ?? null;
  }

  cambiarBusquedaJefe(value: string): void {
    this.textoJefe.set(value);
    this.jefeDropdownAbierto.set(true);
    this.idJefePreparado.set(null);
    this.jefePreparado.set(null);
    this.resolviendoJefeRecibido = false;
    this.seleccionarJefeSugeridoInicialmente = false;
    if (!value.trim()) {
      this.jefes.set(this.jefeSugerido() ? [this.jefeSugerido()!] : []);
      this.cargandoJefes.set(false);
      return;
    }
    this.jefes.set(this.candidatosJefeVisibles(this.jefes()));
    this.busquedaJefe.next(value);
  }

  abrirJefeDropdown(): void {
    this.jefeDropdownAbierto.set(true);
    const query = this.textoJefe().trim();
    if (!query) {
      this.jefes.set(this.jefeSugerido() ? [this.jefeSugerido()!] : []);
      return;
    }
    if (this.jefes().length) this.jefes.set(this.candidatosJefeVisibles(this.jefes()));
    else this.busquedaJefe.next(query);
  }

  private candidatosJefeVisibles(candidatos: FuncionarioResumen[]): FuncionarioResumen[] {
    const query = this.normalizar(this.textoJefe());
    if (!query) return this.jefeSugerido() ? [this.jefeSugerido()!] : [];
    const coincide = (jefe: FuncionarioResumen) => this.normalizar(`${jefe.nombreCompleto} ${jefe.rut}`).includes(query);
    const sugerido = this.jefeSugerido();
    const filtrados = candidatos.filter(coincide);
    const ordenados = sugerido && coincide(sugerido)
      ? [sugerido, ...filtrados.filter((jefe) => jefe.id !== sugerido.id)] : filtrados;
    return ordenados.slice(0, 6);
  }

  cerrarJefeDropdown(): void { this.jefeDropdownAbierto.set(false); }

  @HostListener('document:pointerdown', ['$event'])
  cerrarJefeAlHacerClicFuera(event: PointerEvent): void {
    if (!this.jefeDropdownAbierto()) return;
    const contenedor = this.elementRef.nativeElement.querySelector('#requisito-funcionario-jefe')?.closest('.autocomplete');
    if (event.target instanceof Node && contenedor && !contenedor.contains(event.target)) this.cerrarJefeDropdown();
  }

  seleccionarJefe(jefe: FuncionarioResumen): void {
    this.idJefePreparado.set(jefe.id);
    this.jefePreparado.set(jefe);
    this.textoJefe.set(jefe.nombreCompleto);
    this.jefeDropdownAbierto.set(false);
    this.jefes.set([]);
  }

  jefeSeleccionado(): FuncionarioResumen | null { return this.jefePreparado(); }

  private cargarUnidades(): void {
    this.cargandoUnidades.set(true);
    this.funcionariosApi.listarUnidades().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (unidades) => {
        this.unidades.set(unidades);
        this.cargandoUnidades.set(false);
        this.resolverUnidadRecibida();
        const idGuardado = this.progreso?.usuario.idUnidadOrg;
        if (idGuardado !== null && idGuardado !== undefined) {
          if (unidades.some((unidad) => unidad.idUnidad === idGuardado)) this.seleccionarUnidad(unidades.find((unidad) => unidad.idUnidad === idGuardado)!);
          else {
            this.idUnidadPreparada.set(idGuardado);
            this.advertenciaUnidad.set('La unidad guardada ya no aparece en el catálogo actual.');
          }
        }
      },
      error: () => {
        this.errorUnidades.set(true);
        this.cargandoUnidades.set(false);
        this.advertenciaUnidad.set('No se pudo consultar el catálogo organizacional. La unidad queda sin resolver.');
      },
    });
  }

  private resolverUnidadRecibida(): void {
    const datos = this.usuarioObjeto();
    const textoUnidad = this.texto(datos['unidad']).trim();
    const unidad = ['no aplica', 'no informado', 'n/a'].includes(this.normalizar(textoUnidad)) ? '' : textoUnidad;
    const division = this.texto(datos['division']).trim();
    this.unidadBusqueda.set('');

    if (unidad) {
      const encontradas = this.coincidenciasExactas(unidad);
      if (encontradas.length) {
        const contextualizadas = encontradas.length > 1 && division
          ? encontradas.filter((item) => this.rutaContiene(item, division)) : encontradas;
        this.unidadCoincidencias.set(contextualizadas.length ? contextualizadas : encontradas);
        if (contextualizadas.length === 1) {
          this.seleccionarUnidad(contextualizadas[0]);
          this.coincidenciasIniciales['unidad'] ??= contextualizadas[0].nombre;
          this.estadoResolucionUnidad.set('Coincidencia única para usuario.unidad.');
          if (!this.rutaContiene(contextualizadas[0], division) && division) {
            this.advertenciaUnidad.set('La unidad coincide, pero la división recibida no aparece en su jerarquía.');
          }
          return;
        }
        this.advertenciaUnidad.set('Hay varias unidades con ese nombre. Selecciona la correcta según su jerarquía.');
        return;
      }
    }

    if (division) {
      this.unidadBusqueda.set(division);
      const encontradas = this.coincidenciasExactas(division);
      this.unidadCoincidencias.set(encontradas);
      if (encontradas.length === 1) {
        this.seleccionarUnidad(encontradas[0]);
        this.coincidenciasIniciales['unidad'] ??= encontradas[0].nombre;
        this.estadoResolucionUnidad.set('Sin coincidencia para usuario.unidad; coincidencia única para usuario.division.');
        return;
      }
      if (encontradas.length > 1) {
        this.advertenciaUnidad.set('Hay varias unidades con el nombre de la división. Selecciona la correcta.');
        return;
      }
    }

    this.unidadCoincidencias.set([]);
    this.advertenciaUnidad.set('No se encontró una coincidencia exacta para unidad ni división. Busca y selecciona en el catálogo.');
  }

  private coincidenciasExactas(nombre: string): UnidadOrganizacional[] {
    const objetivo = this.normalizar(nombre);
    return this.unidades().filter((unidad) => this.normalizar(unidad.nombre) === objetivo);
  }

  private rutaContiene(unidad: UnidadOrganizacional, nombre: string): boolean {
    if (!nombre) return false;
    let actual: UnidadOrganizacional | undefined = unidad;
    while (actual) {
      if (this.normalizar(actual.nombre) === this.normalizar(nombre)) return true;
      actual = actual.idUnidadPadre === null
        ? undefined : this.unidades().find((item) => item.idUnidad === actual!.idUnidadPadre);
    }
    return false;
  }

  rutaUnidad(unidad: UnidadOrganizacional): string {
    const nombres = [unidad.nombre];
    let idPadre = unidad.idUnidadPadre;
    let pasos = 0;
    while (idPadre !== null && pasos < this.unidades().length) {
      const padre = this.unidades().find((item) => item.idUnidad === idPadre);
      if (!padre) break;
      nombres.unshift(padre.nombre);
      idPadre = padre.idUnidadPadre;
      pasos++;
    }
    return nombres.join(' › ');
  }

  private normalizar(value: string): string {
    return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().replace(/\s+/g, ' ').toLocaleLowerCase();
  }

  private normalizarRut(value: string): string {
    const limpio = value.replace(/[.\s-]/g, '').toUpperCase();
    return /^[0-9]{7,8}[0-9K]$/.test(limpio)
      ? `${limpio.slice(0, -1)}-${limpio.slice(-1)}` : '';
  }

  private fechaActual(): string {
    const ahora = new Date();
    return `${ahora.getFullYear()}-${String(ahora.getMonth() + 1).padStart(2, '0')}-${String(ahora.getDate()).padStart(2, '0')}`;
  }

  private restaurarJefe(id: number): void {
    this.restaurandoJefe.set(true);
    this.funcionariosApi.obtenerFuncionario(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (funcionario: FuncionarioDetalle) => {
        const resumen: FuncionarioResumen = {
          id: funcionario.id,
          rut: funcionario.rut,
          nombreCompleto: [funcionario.primerNombre, funcionario.segundoNombre, funcionario.primerApellido, funcionario.segundoApellido]
            .filter(Boolean).join(' '),
          cargo: funcionario.cargo,
          correoInstitucional: funcionario.correoInstitucional,
          unidad: funcionario.unidad,
          codigoMethasys: funcionario.codigoMethasys,
          pisoUbicacion: funcionario.pisoUbicacion,
          estadoOperativo: funcionario.estadoOperativo,
        };
        this.seleccionarJefe(resumen);
        this.restaurandoJefe.set(false);
      },
      error: () => {
        this.idJefePreparado.set(id);
        this.advertenciaUnidad.set('El jefe directo guardado ya no se pudo consultar.');
        this.restaurandoJefe.set(false);
      },
    });
  }

  private mensajeErrorConsulta(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      return error.status === 0
        ? 'No fue posible conectar con el servicio de funcionarios.'
        : `El servicio de funcionarios respondió con un error HTTP ${error.status}.`;
    }
    return 'Ocurrió un error al consultar el servicio de funcionarios.';
  }
}
