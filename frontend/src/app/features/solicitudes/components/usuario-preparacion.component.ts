import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, Input, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, forkJoin, map, of, switchMap } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { FuncionarioDetalle, FuncionarioResumen, Pagina, UnidadOrganizacional } from '../../funcionarios/models/funcionario.model';
import { JsonValue } from '../models/solicitud.model';
import { SolicitudPreparacion } from '../models/solicitud.model';

@Component({
  selector: 'app-usuario-preparacion',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './usuario-preparacion.component.html',
  styleUrl: './usuario-preparacion.component.scss',
})
export class UsuarioPreparacionComponent implements OnInit {
  @Input() usuario: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;

  private readonly funcionariosApi = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaJefe = new Subject<string>();
  private readonly cambiosIdentificadores = new Subject<void>();

  readonly unidades = signal<UnidadOrganizacional[]>([]);
  readonly cargandoUnidades = signal(true);
  readonly errorUnidades = signal(false);
  readonly idUnidadPreparada = signal<number | null>(null);
  readonly unidadBusqueda = signal('');
  readonly unidadCoincidencias = signal<UnidadOrganizacional[]>([]);
  readonly estadoResolucionUnidad = signal('');
  readonly advertenciaUnidad = signal('');

  readonly textoJefe = signal('');
  readonly jefes = signal<FuncionarioResumen[]>([]);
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

  rutRecibido = '';
  telefonoPersonal = '';
  correoPersonal = '';
  correoInstitucional = '';
  fechaIngreso = '';
  cargo = '';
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
    this.rutRecibido = this.normalizarRut(this.texto(datos['rut'])) || this.texto(datos['rut']);
    this.primerNombre = preparado?.primerNombre ?? '';
    this.segundoNombre = preparado?.segundoNombre ?? '';
    this.primerApellido = preparado?.primerApellido ?? '';
    this.segundoApellido = preparado?.segundoApellido ?? '';
    this.telefonoPersonal = preparado?.telefonoPersonal ?? this.texto(datos['telefonoPersonal']);
    this.correoPersonal = preparado?.correoPersonal ?? this.texto(datos['correoPersonal']);
    this.correoInstitucional = preparado?.correoInstitucional ?? '';
    this.fechaIngreso = preparado?.fechaIngreso ?? this.fechaActual();
    this.cargo = preparado?.cargo ?? this.texto(datos['cargo']);
    this.calidadJuridicaRecibida = this.texto(datos['calidadJuridica']);
    this.calidadJuridicaPreparada = preparado?.calidadJuridica ?? (this.calidadesJuridicas.includes(this.calidadJuridicaRecibida)
      ? this.calidadJuridicaRecibida : '');

    const jefe = preparado?.busquedaJefe ?? this.texto(datos['jefeDirecto']);
    this.textoJefe.set(jefe);
    this.busquedaJefe.pipe(
      debounceTime(250),
      distinctUntilChanged(),
      switchMap((texto) => {
        const q = texto.trim();
        this.errorJefes.set(null);
        if (q.length < 2) {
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
      this.jefes.set(page?.contenido ?? []);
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
    if (jefe.length >= 2) this.busquedaJefe.next(jefe);
  }

  exportarPreparacion(): SolicitudPreparacion['usuario'] {
    return {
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
      busquedaUnidad: this.unidadBusqueda(),
      busquedaJefe: this.textoJefe(),
      idUnidadOrg: this.idUnidadPreparada(),
      idJefeDirecto: this.idJefePreparado(),
    };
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
      && this.fechaIngreso && !Number.isNaN(Date.parse(`${this.fechaIngreso}T00:00:00`))
      && this.primerNombre.trim().length <= 50 && this.primerNombre.trim()
      && this.segundoNombre.trim().length <= 50 && this.primerApellido.trim().length <= 50 && this.primerApellido.trim()
      && this.segundoApellido.trim().length <= 50 && this.telefonoPersonal.trim().length <= 20
      && this.correoPersonal.trim().length <= 100 && this.cargo.trim().length <= 100 && this.cargo.trim()
      && this.calidadesJuridicas.includes(this.calidadJuridicaPreparada)
      && this.unidadSeleccionada()
      && (this.idJefePreparado() === null || Boolean(this.jefePreparado())));
  }

  usuarioObjeto(): Record<string, JsonValue> {
    return this.usuario !== null && typeof this.usuario === 'object' && !Array.isArray(this.usuario)
      ? this.usuario as Record<string, JsonValue> : {};
  }

  texto(value: JsonValue | undefined): string {
    return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
  }

  buscarUnidad(value: string): void { this.unidadBusqueda.set(value); }

  unidadesVisibles(): UnidadOrganizacional[] {
    const query = this.normalizar(this.unidadBusqueda());
    if (!query) return this.unidadCoincidencias().slice(0, 20);
    return this.unidades().filter((unidad) =>
      this.normalizar(unidad.nombre).includes(query)
      || this.normalizar(this.rutaUnidad(unidad)).includes(query))
      .slice(0, 20);
  }

  seleccionarUnidad(unidad: UnidadOrganizacional): void {
    this.idUnidadPreparada.set(unidad.idUnidad);
    this.estadoResolucionUnidad.set(`Registro de unidad seleccionado: ${unidad.nombre}.`);
    this.advertenciaUnidad.set('');
  }

  unidadSeleccionada(): UnidadOrganizacional | null {
    return this.unidades().find((unidad) => unidad.idUnidad === this.idUnidadPreparada()) ?? null;
  }

  cambiarBusquedaJefe(value: string): void {
    this.textoJefe.set(value);
    this.idJefePreparado.set(null);
    this.jefePreparado.set(null);
    this.busquedaJefe.next(value);
  }

  seleccionarJefe(jefe: FuncionarioResumen): void {
    this.idJefePreparado.set(jefe.id);
    this.jefePreparado.set(jefe);
    this.textoJefe.set(jefe.nombreCompleto);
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
        if (this.progreso?.usuario.busquedaUnidad) this.unidadBusqueda.set(this.progreso.usuario.busquedaUnidad);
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
    const unidad = this.texto(datos['unidad']).trim();
    const division = this.texto(datos['division']).trim();
    this.unidadBusqueda.set(unidad || division);

    if (unidad) {
      const encontradas = this.coincidenciasExactas(unidad);
      if (encontradas.length) {
        const contextualizadas = encontradas.length > 1 && division
          ? encontradas.filter((item) => this.rutaContiene(item, division)) : encontradas;
        this.unidadCoincidencias.set(contextualizadas.length ? contextualizadas : encontradas);
        if (contextualizadas.length === 1) {
          this.idUnidadPreparada.set(contextualizadas[0].idUnidad);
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
        this.idUnidadPreparada.set(encontradas[0].idUnidad);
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
