import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, WritableSignal, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import {
  AccesosFuncionario,
  CambioAcceso,
  CambioPermisoCarpeta,
  FuncionarioDetalle,
  GrupoSistema,
  GrupoCorreoFuncionario,
  SubgrupoSistema,
  SistemaAcceso,
  TicketSolicitanteHistorial,
  Pagina,
} from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { EquipamientoAsignadoComponent } from './equipamiento-asignado.component';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { ordenarGruposAcceso } from '../../../shared/utils/acceso-order.util';
import { AuthService } from '../../../core/auth/auth.service';

type EstadoAcceso = SistemaAcceso['estadoAcceso'];
type PermisoCarpeta = Exclude<SistemaAcceso['permisoCarpeta'], null>;
interface CambioPermisoCarpetaVista extends CambioPermisoCarpeta {
  idSistema: number;
  nombreSistema: string;
}
interface ResumenCambioAcceso {
  idSistema: number;
  nombreSistema: string;
  estado?: { anterior: string; nuevo: string };
  permiso?: { anterior: string; nuevo: string };
  perfilesAgregados: string[];
  perfilesQuitados: string[];
}
type PestanaFicha = 'generales' | 'accesos' | 'equipamiento' | 'tickets';

@Component({
  selector: 'app-funcionario-detail-page',
  standalone: true,
  imports: [CommonModule, RouterLink, EquipamientoAsignadoComponent, RutFormatPipe],
  template: `
    <main class="detail-page">
      <a routerLink="/funcionarios">← Volver al directorio</a>
      @if (cargando()) {
        <p role="status">Cargando ficha…</p>
      } @else if (error()) {
        <p role="alert">No se pudo cargar la ficha. Verifica el identificador e intenta nuevamente.</p>
      } @else if (funcionario(); as item) {
        <header class="employee-hero">
          <span class="employee-avatar material-symbols-outlined" aria-hidden="true">person</span>
          <div class="employee-identity"><p>Ficha de funcionario</p>
            <h1>{{ nombreCompleto(item) }}</h1>
            <p>{{ item.rut | rutFormat }} · {{ item.cargo }}</p>
          </div>
        </header>

        <nav class="tabs" aria-label="Secciones de la ficha">
          <button type="button" [class.selected]="pestana() === 'generales'"
                  [attr.aria-selected]="pestana() === 'generales'" (click)="seleccionarPestana('generales')">
            <span class="material-symbols-outlined" aria-hidden="true">person</span>
            Datos generales
          </button>
          <button type="button" [class.selected]="pestana() === 'accesos'"
                  [attr.aria-selected]="pestana() === 'accesos'" (click)="seleccionarPestana('accesos')">
            <span class="material-symbols-outlined" aria-hidden="true">vpn_key</span>
            Accesos institucionales
          </button>
          <button type="button" [class.selected]="pestana() === 'equipamiento'"
                  [attr.aria-selected]="pestana() === 'equipamiento'" (click)="seleccionarPestana('equipamiento')">
            <span class="material-symbols-outlined" aria-hidden="true">devices</span>
            Equipamiento asignado
          </button>
          @if (puedeConsultarTickets()) {
            <button type="button" [class.selected]="pestana() === 'tickets'"
                    [attr.aria-selected]="pestana() === 'tickets'" (click)="seleccionarPestana('tickets')">
              <span class="material-symbols-outlined" aria-hidden="true">confirmation_number</span>
              Historial de tickets
            </button>
          }
        </nav>

        @if (pestana() === 'generales') {
          <div class="general-cards">
            <section class="general-card">
              <h2><span class="material-symbols-outlined" aria-hidden="true">contact_page</span>Información personal y contacto</h2>
              <dl>
                <dt>Nombre completo</dt><dd>{{ textoVisible(nombreCompleto(item)) }}</dd>
                <dt>Teléfono personal</dt><dd>{{ textoVisible(item.telefonoPersonal) }}</dd>
                <dt>Correo personal</dt><dd>{{ textoVisible(item.correoPersonal) }}</dd>
                <dt>Correo institucional</dt><dd>{{ textoVisible(item.correoInstitucional) }}</dd>
              </dl>
            </section>
            <section class="general-card">
              <h2><span class="material-symbols-outlined" aria-hidden="true">account_tree</span>Estructura y dependencia</h2>
              <dl>
                <dt>Cargo funcional</dt><dd>{{ textoVisible(item.cargo) }}</dd>
                <dt>Código Methasys</dt><dd>{{ codigoVisible(item.codigoMethasys) }}</dd>
                <dt>Unidad organizacional</dt><dd>{{ textoVisible(item.unidad?.nombre) }}</dd>
                <dt>Sigla</dt><dd>{{ textoVisible(item.unidad?.sigla) }}</dd>
                <dt>Dependencia jerárquica</dt><dd>{{ textoVisible(item.dependenciaJerarquica) }}</dd>
                <dt>Sigla de dependencia jerárquica</dt><dd>{{ textoVisible(item.siglaDependenciaJerarquica) }}</dd>
                <dt>Jefatura directa</dt><dd>{{ textoVisible(item.jefeDirecto?.nombreCompleto) }}</dd>
              </dl>
            </section>
            <section class="general-card">
              <h2><span class="material-symbols-outlined" aria-hidden="true">verified_user</span>Estado y contrato</h2>
              <dl>
                <dt>Vínculo institucional</dt><dd>{{ textoVisible(item.vinculoInstitucional) }}</dd>
                <dt>Estado operativo</dt><dd>{{ textoVisible(item.estadoOperativo) }}</dd>
                <dt>Rol en sistema DTI</dt><dd>{{ textoVisible(item.rolSistema) }}</dd>
                <dt>Fecha de ingreso de solicitud</dt><dd>{{ textoVisible(item.fechaIngreso) }}</dd>
                <dt>Ubicación física</dt><dd>{{ ubicacionVisible(item.pisoUbicacion) }}</dd>
              </dl>
            </section>
          </div>
        } @else if (pestana() === 'accesos') {
          <section class="access-section" aria-labelledby="access-title">
            <div class="section-heading" [class.editing-heading]="editando()">
              <div><h2 id="access-title"><span class="material-symbols-outlined" aria-hidden="true">vpn_key</span>Accesos institucionales</h2><p>{{ editando() ? 'Expande grupos y subgrupos para revisar los recursos. Los sistemas inactivos no se pueden modificar.' : 'Se muestran los accesos, perfiles y permisos registrados para este funcionario.' }}</p></div>
              <div class="actions">
                @if (puedeGestionar() && !editando()) {
                  <a class="button secondary" [routerLink]="['/funcionarios', item.id, 'accesos', 'historial']"
                     [queryParams]="{ tab: 'accesos' }">Ver historial</a>
                }
                @if (puedeGestionar() && !editando()) {
                  <button class="button primary" type="button" (click)="iniciarEdicion(item.id)" [disabled]="cargandoAccesos()">
                    Editar accesos
                  </button>
                }
                @if (puedeGestionar() && editando()) {
                  <button class="button secondary" type="button" (click)="cancelarEdicion()" [disabled]="guardando()">Cancelar</button>
                  <button class="button primary" type="button" (click)="abrirConfirmacion(item)" [disabled]="guardando() || !hayCambiosPendientes() || validacionesEstadoPerfiles().length > 0">Guardar cambios</button>
                }
              </div>
            </div>

            @if (mensaje()) { <p class="notice" role="status">{{ mensaje() }}</p> }
            @if (errorAccesos()) { <p class="error" role="alert">{{ errorAccesos() }}</p> }
            @if (cargandoAccesos()) { <p role="status">Cargando accesos…</p> }

            @if (!editando() && accesos(); as consulta) {
              @if (!tieneSistemas(consulta) && !carpetasCompartidasHabilitadas(consulta).length && !gruposCorreoHabilitados(consulta).length) {
                <p class="empty">Este funcionario aún no tiene accesos, perfiles ni grupos de correo asignados.</p>
              } @else {
                <div class="groups-read">
                  @if (tieneSistemas(consulta)) {
                    @for (grupo of consulta.grupos; track grupo.nombre) {
                      @if (grupoTieneRecursosVisibles(grupo)) {
                        <section class="group-card read-group-card" [class.other-platforms-card]="grupo.nombre === 'Otras plataformas institucionales'"
                          [class.module-group-card]="grupo.nombre === 'Methasys' || grupo.nombre === 'Plataformas institucionales'">
                          <h3><span class="material-symbols-outlined read-category-icon" aria-hidden="true">apps</span>{{ grupo.nombre }}</h3>
                          @for (sistema of grupo.sistemas; track sistema.idSistema) {
                            @if (!esCarpeta(sistema)) { <ng-container *ngTemplateOutlet="accesoLectura; context: { $implicit: sistema }"></ng-container> }
                          }
                          @for (subgrupo of grupo.subgrupos; track subgrupo.nombre) {
                            @if (subgrupoTieneRecursosVisibles(subgrupo)) {
                              <div class="subgroup-read"><h4 class="read-subgroup-title">{{ subgrupo.nombre }}</h4>
                                <div class="read-subgroup-resources">
                                  @for (sistema of subgrupo.sistemas; track sistema.idSistema) {
                                    @if (!esCarpeta(sistema)) { <ng-container *ngTemplateOutlet="accesoLectura; context: { $implicit: sistema }"></ng-container> }
                                  }
                                </div>
                              </div>
                            }
                          }
                        </section>
                      }
                    }
                  }
                  @if (carpetasCompartidasHabilitadas(consulta).length) {
                  <section class="group-card read-group-card" aria-labelledby="drive-folders-title">
                    <h3 id="drive-folders-title"><span class="material-symbols-outlined read-category-icon" aria-hidden="true">folder_shared</span>Carpetas compartidas en Drive</h3>
                    @for (carpeta of carpetasCompartidasHabilitadas(consulta); track carpeta.idAcceso ?? carpeta.idSistema) {
                      <div class="read-resource-row">
                        <span class="read-resource-name">{{ carpeta.nombre }}</span>
                        @if (carpeta.permisoCarpeta) {
                          <div class="read-resource-details"><span class="access-chip permission-chip">{{ carpeta.permisoCarpeta }}</span></div>
                        }
                      </div>
                    }
                  </section>
                  }
                  @if (gruposCorreoHabilitados(consulta).length) {
                  <section class="group-card read-group-card mail-groups-card" aria-labelledby="mail-groups-title">
                    <h3 id="mail-groups-title"><span class="material-symbols-outlined read-category-icon" aria-hidden="true">mail</span>Grupos de correo</h3>
                    @for (grupo of consulta.gruposCorreo ?? []; track grupo.idGrupoCorreo) {
                      @if (grupo.estadoAcceso === 'Habilitado') {
                        <div class="read-resource-row mail-read-row">
                          <span class="read-resource-name" [attr.title]="grupo.nombre">{{ grupo.nombre }}</span>
                          <div class="read-resource-details"><span class="access-chip">{{ grupo.correo }}</span></div>
                        </div>
                      }
                    }
                  </section>
                  }
                </div>
              }
            }

            @if (editando() && catalogo(); as editor) {
              @for (validacion of validacionesEstadoPerfiles(); track validacion) {
                <p class="profile-warning" role="alert">{{ validacion }}</p>
              }
              <div class="groups-edit">
                @for (grupo of editor.grupos; track grupo.nombre) {
                  <section class="edit-group" [class.collapsed]="!grupoExpandido(grupo.nombre)" [class.other-platforms-group]="grupo.nombre === 'Otras plataformas institucionales'">
                    <button type="button" class="tree-toggle group-toggle" [attr.aria-expanded]="grupoExpandido(grupo.nombre)"
                            (click)="alternarGrupo(grupo.nombre)">
                      <span>{{ grupoExpandido(grupo.nombre) ? '▾' : '▸' }}</span>{{ grupo.nombre }}
                    </button>
                    @if (grupoExpandido(grupo.nombre)) {
                      @if (grupo.sistemas.length) {
                        <div class="resource-grid">
                          @for (sistema of grupo.sistemas; track sistema.idSistema) { <ng-container *ngTemplateOutlet="recurso; context: { $implicit: sistema }"></ng-container> }
                        </div>
                      }
                      @for (subgrupo of grupo.subgrupos; track subgrupo.nombre) {
                        <div class="edit-subgroup">
                          <button type="button" class="tree-toggle subgroup-toggle"
                                  [attr.aria-expanded]="subgrupoExpandido(grupo.nombre, subgrupo.nombre)"
                                  (click)="alternarSubgrupo(grupo.nombre, subgrupo.nombre)">
                            <span>{{ subgrupoExpandido(grupo.nombre, subgrupo.nombre) ? '▾' : '▸' }}</span>{{ subgrupo.nombre }}
                          </button>
                          @if (subgrupoExpandido(grupo.nombre, subgrupo.nombre)) {
                            <div class="resource-grid">
                              @for (sistema of subgrupo.sistemas; track sistema.idSistema) { <ng-container *ngTemplateOutlet="recurso; context: { $implicit: sistema }"></ng-container> }
                            </div>
                          }
                        </div>
                      }
                    }
                  </section>
                }
                <section class="edit-group" [class.collapsed]="!grupoExpandido('Grupos de correo')">
                  <button type="button" class="tree-toggle group-toggle" [attr.aria-expanded]="grupoExpandido('Grupos de correo')"
                          (click)="alternarGrupo('Grupos de correo')">
                    <span>{{ grupoExpandido('Grupos de correo') ? '▾' : '▸' }}</span>Grupos de correo
                  </button>
                  @if (grupoExpandido('Grupos de correo')) {
                    @if ((editor.gruposCorreo ?? []).length) {
                      <div class="resource-grid">
                        @for (grupoCorreo of editor.gruposCorreo ?? []; track grupoCorreo.idGrupoCorreo) {
                          <div class="system-container mail-group-system">
                            <div class="system-row">
                              <span class="resource-name"><strong>{{ grupoCorreo.nombre }}</strong><small>{{ grupoCorreo.correo }}</small></span>
                              <span class="toggle-wrap mail-toggle-wrap">
                                <label class="switch">
                                  <input type="checkbox" [checked]="estadoGrupoCorreoBorrador(grupoCorreo.idGrupoCorreo) === 'Habilitado'"
                                    [disabled]="guardando()" [attr.aria-label]="estadoGrupoCorreoBorrador(grupoCorreo.idGrupoCorreo) === 'Habilitado' ? 'Deshabilitar grupo de correo ' + grupoCorreo.nombre : 'Habilitar grupo de correo ' + grupoCorreo.nombre"
                                    [attr.title]="estadoGrupoCorreoBorrador(grupoCorreo.idGrupoCorreo)"
                                    (change)="cambiarEstadoGrupoCorreo(grupoCorreo, $event)">
                                  <span class="slider" aria-hidden="true"></span>
                                </label>
                              </span>
                            </div>
                          </div>
                        }
                      </div>
                    } @else {
                      <p class="empty">No hay grupos de correo disponibles en el catálogo.</p>
                    }
                  }
                </section>
              </div>
            }
          </section>
        } @else if (pestana() === 'equipamiento') {
          <app-equipamiento-asignado [funcionarioId]="item.id" [funcionarioEstado]="item.estadoOperativo" />
        } @else if (pestana() === 'tickets') {
          <section class="ticket-history-section" aria-labelledby="ticket-history-title">
            <header class="section-heading"><div><h2 id="ticket-history-title"><span class="material-symbols-outlined" aria-hidden="true">confirmation_number</span>Historial de tickets</h2><p>Solicitudes de soporte asociadas a {{ nombreCompleto(item) }} como solicitante.</p></div><span>{{ ticketHistory()?.totalElementos ?? 0 }} tickets</span></header>
            @if (cargandoTickets()) { <p class="ticket-history-status" role="status">Cargando historial…</p> }
            @else if (errorTickets()) { <div class="ticket-history-status" role="alert"><p>No fue posible cargar el historial de tickets.</p><button class="button secondary" type="button" (click)="cargarHistorialTickets(item.id)">Intentar nuevamente</button></div> }
            @else if (ticketHistory()?.contenido?.length) {
              <div class="ticket-history-table-wrap"><table class="ticket-history-table"><thead><tr><th>Código</th><th>Asunto</th><th>Estado</th><th>Categoría</th><th>Prioridad</th><th>Creación</th><th>Técnico</th></tr></thead><tbody>
                @for (ticket of ticketHistory()!.contenido; track ticket.idTicket) { <tr><td><a [routerLink]="['/mesa-soporte/tickets',ticket.idTicket]">{{ ticket.codigoTicket }}</a></td><td>{{ ticket.asunto || '(Sin asunto)' }}</td><td><span class="ticket-state" [attr.data-state]="ticket.estadoTicket">{{ ticket.estadoTicket }}</span></td><td>{{ ticket.categoria || 'Sin categoría' }}</td><td>{{ ticket.prioridad || 'Sin prioridad' }}</td><td>{{ ticket.fechaCreacion | date:'dd-MM-yyyy HH:mm' }}</td><td>{{ ticket.tecnicoResponsable || 'Sin asignar' }}</td></tr> }
              </tbody></table></div>
              <nav class="ticket-history-pagination" aria-label="Paginación del historial de tickets"><button class="button secondary" type="button" (click)="cambiarPaginaTickets(-1)" [disabled]="paginaTickets()===0">Anterior</button><span>Página {{ paginaTickets()+1 }} de {{ ticketHistory()?.totalPaginas || 1 }}</span><button class="button secondary" type="button" (click)="cambiarPaginaTickets(1)" [disabled]="paginaTickets()+1>=(ticketHistory()?.totalPaginas || 0)">Siguiente</button></nav>
            } @else { <div class="empty"><span class="material-symbols-outlined" aria-hidden="true">inbox</span><p>Este funcionario aún no tiene tickets asociados como solicitante.</p></div> }
          </section>
        }
      }

      <ng-template #recurso let-sistema>
        <div class="system-container" [class.folder-system-container]="esCarpeta(sistema)">
          <div class="system-row" [class.inactive]="sistema.estadoSistema !== 'Activo'">
            @if (esCarpeta(sistema)) {
              <span class="resource-name folder-title"><strong>{{ sistema.nombre }}</strong></span>
            } @else {
              <span class="resource-name"><strong>{{ sistema.nombre }}</strong><small>{{ sistema.codigoCatalogo }}@if (sistema.estadoSistema !== 'Activo') { · Inactivo (solo consulta) }</small></span>
            }
            <span class="toggle-wrap">
              <label class="switch">
                <input type="checkbox" [checked]="estadoBorrador(sistema.idSistema) === 'Habilitado'"
                       [disabled]="sistema.estadoSistema !== 'Activo' || guardando() || (perfilesDisponibles(sistema).length > 0 && perfilesDesconocidos(sistema).length > 0)"
                       [attr.aria-label]="estadoBorrador(sistema.idSistema) === 'Habilitado' ? 'Deshabilitar ' + sistema.nombre : 'Habilitar ' + sistema.nombre"
                       [attr.title]="estadoBorrador(sistema.idSistema)"
                       (change)="cambiarEstado(sistema, $event)">
                <span class="slider" aria-hidden="true"></span>
              </label>
            </span>
          </div>
          @if (esCarpeta(sistema)) {
            <div class="folder-meta-row">
              <small>{{ sistema.codigoCatalogo }}</small>
              @if (mostrarSelectorPermiso(sistema)) {
                <span class="folder-permission-actions" role="group" [attr.aria-label]="'Permiso de carpeta para ' + sistema.nombre">
                  <button type="button" class="folder-permission-button" [class.selected]="permisoCarpetaBorrador(sistema) === 'LECTURA'"
                    [attr.aria-pressed]="permisoCarpetaBorrador(sistema) === 'LECTURA'" [disabled]="guardando()"
                    (click)="cambiarPermisoCarpeta(sistema, 'LECTURA')">Lectura</button>
                  <button type="button" class="folder-permission-button" [class.selected]="permisoCarpetaBorrador(sistema) === 'LECTURA Y ESCRITURA'"
                    [attr.aria-pressed]="permisoCarpetaBorrador(sistema) === 'LECTURA Y ESCRITURA'" title="Lectura y escritura"
                    aria-label="Lectura y escritura" [disabled]="guardando()"
                    (click)="cambiarPermisoCarpeta(sistema, 'LECTURA Y ESCRITURA')">L+E</button>
                </span>
              }
            </div>
          }
          @if (perfilesDisponibles(sistema).length) {
            <div class="profile-editor" [attr.aria-disabled]="sistema.estadoSistema !== 'Activo' || guardando() || perfilesDesconocidos(sistema).length > 0">
              <div class="profile-editor-title">Perfiles habilitados</div>
              <div class="profile-options">
                @for (perfil of perfilesDisponibles(sistema); track perfil) {
                  <label><input type="checkbox" [checked]="perfilSeleccionado(sistema.idSistema, perfil)"
                    [disabled]="sistema.estadoSistema !== 'Activo' || guardando() || perfilesDesconocidos(sistema).length > 0"
                    (change)="cambiarPerfil(sistema, perfil, $event)"> {{ perfil }}</label>
                }
              </div>
              @if (perfilesDesconocidos(sistema).length) {
                <p class="profile-warning" role="status">Hay perfiles almacenados fuera del catálogo vigente: {{ perfilesDesconocidos(sistema).join(', ') }}. No se modificaron para proteger esos datos.</p>
              }
            </div>
          }
        </div>
      </ng-template>

      <ng-template #accesoLectura let-sistema>
        <div class="read-resource-row">
          <span class="read-resource-name" [attr.title]="sistema.nombre">{{ sistema.nombre }}</span>
          <div class="read-resource-details">
            @if (sistema.estadoAcceso === 'Deshabilitado') { <span class="access-chip disabled-chip">Deshabilitado</span> }
            @if (sistema.permisoCarpeta) { <span class="access-chip permission-chip">{{ sistema.permisoCarpeta }}</span> }
            @for (perfil of sistema.perfilesHabilitados; track perfil) { <span class="access-chip profile-chip">{{ perfil }}</span> }
          </div>
        </div>
      </ng-template>

      @if (confirmacion(); as confirm) {
        <div class="overlay" role="presentation">
          <section class="confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
            <h2 id="confirm-title">Confirmar cambios de acceso</h2>
            <div class="confirm-summary">
              <div class="confirm-identity">
                <span class="confirm-employee"><strong>{{ nombreCompleto(confirm) }}</strong><span>· {{ confirm.rut | rutFormat }}</span></span>
                <span class="modified-by">Modificado por: {{ nombreUsuarioActivo() }}</span>
              </div>
              <span class="change-count">{{ totalCambiosPendientes() }} cambios</span>
            </div>
            <p class="changes-intro">Se aplicarán estos cambios:</p>
            <div class="change-list" role="list" aria-label="Resumen de cambios">
              @for (cambio of resumenCambiosPendientes(); track cambio.idSistema) {
                <div class="change-row" role="listitem">
                  <strong class="change-resource">{{ cambio.nombreSistema }}</strong>
                  <div class="change-values">
                    @if (cambio.estado; as estado) {
                      <div class="change-value-line">
                        <span class="change-badge" [class.change-positive]="estado.nuevo === 'Habilitado'" [class.change-negative]="estado.nuevo === 'Deshabilitado'">{{ estado.nuevo }}</span>
                      </div>
                    }
                    @if (cambio.permiso; as permiso) {
                      <div class="change-value-line">
                        <span class="change-badge" [class.change-positive]="permiso.nuevo === 'LECTURA Y ESCRITURA' || (permiso.nuevo === 'LECTURA' && permiso.anterior === 'sin permiso')" [class.change-negative]="permiso.nuevo === 'sin permiso' || (permiso.anterior === 'LECTURA Y ESCRITURA' && permiso.nuevo === 'LECTURA')">{{ permiso.nuevo }}</span>
                      </div>
                    }
                    @for (perfil of cambio.perfilesAgregados; track perfil) { <span class="change-badge change-positive">+ {{ perfil }}</span> }
                    @for (perfil of cambio.perfilesQuitados; track perfil) { <span class="change-badge change-negative">− {{ perfil }}</span> }
                  </div>
                </div>
              }
              @for (cambio of cambiosGruposCorreoPendientes(); track cambio.idGrupoCorreo) {
                <div class="change-row" role="listitem">
                  <strong class="change-resource">{{ cambio.nombre }} · Grupo de correo</strong>
                  <div class="change-values"><span class="change-badge" [class.change-positive]="cambio.estadoNuevo === 'Habilitado'" [class.change-negative]="cambio.estadoNuevo === 'Deshabilitado'">{{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }}</span></div>
                </div>
              }
            </div>
            @if (errorAccesos()) { <p class="error" role="alert">{{ errorAccesos() }}</p> }
            <div class="actions end">
              <button class="button secondary" type="button" (click)="cerrarConfirmacion()" [disabled]="guardando()">Volver a editar</button>
              <button class="button primary" type="button" (click)="confirmarYGuardar(confirm.id)" [disabled]="guardando()">
                {{ guardando() ? 'Guardando…' : 'Confirmar y guardar' }}
              </button>
            </div>
          </section>
        </div>
      }
    </main>
  `,
  styles: [`
    .detail-page { width: 100%; max-width: 1100px; margin: 0 auto; padding: 2rem; color: #1d2939; }
    a { color: #175cd3; text-decoration: none; }
    header { margin: 1.5rem 0; } header p { color: #667085; } h1 { margin: .25rem 0; }
    .tabs { display: flex; gap: .35rem; border-bottom: 1px solid #d0d5dd; margin: 1.5rem 0; }
    .tabs button { background: none; border: 0; border-bottom: 3px solid transparent; color: #475467; cursor: pointer; font: inherit; padding: .8rem 1rem; }
    .tabs button.selected { border-bottom-color: #175cd3; color: #1849a9; font-weight: 650; }
    .section-heading { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }
    h2 { margin: 0; font-size: 1.2rem; } .section-heading p { color: #667085; margin: .35rem 0; }
    .actions { display: flex; flex-wrap: wrap; gap: .6rem; align-items: center; }
    .button { border-radius: .45rem; padding: .6rem .85rem; font: inherit; cursor: pointer; }
    .button:disabled { opacity: .55; cursor: default; }
    .primary { color: white; border: 1px solid #175cd3; background: #175cd3; }
    .secondary { color: #344054; border: 1px solid #d0d5dd; background: white; }
    .groups-read, .groups-edit { display: grid; gap: .75rem; margin-top: 1rem; }
    .resource-grid { display: grid; grid-template-columns: minmax(0, 1fr); column-gap: .875rem; row-gap: .625rem; align-items: stretch; }
    .group-card, .edit-group { border: 1px solid #eaecf0; border-radius: .65rem; padding: .9rem 1rem; }
    .read-category-icon { margin-right: .45rem; color: #2563eb; vertical-align: middle; }
    .read-resource-row { display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .55rem 0; border-top: 1px solid #f2f4f7; }
    .read-resource-name { color: #1d2939; font-weight: 600; }
    .read-resource-details { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: .35rem; }
    .access-chip { display: inline-flex; align-items: center; padding: .22rem .55rem; border: 1px solid #dbeafe; border-radius: 9999px; background: #eff6ff; color: #1d4ed8; font-size: .78rem; font-weight: 600; }
    .mail-read-row { min-width: 0; }
    .mail-read-row .read-resource-name { overflow-wrap: anywhere; }
    h3 { margin: 0 0 .5rem; } h4 { margin: .6rem 0 .35rem; color: #475467; }
    .enabled { display: flex; justify-content: space-between; padding: .45rem 0; margin: 0; }
    .enabled span { color: #067647; font-size: .9rem; }
    .subgroup-read { margin-left: 1rem; padding-left: .8rem; border-left: 2px solid #eaecf0; }
    .empty { padding: 1.2rem; color: #667085; background: #f8fafc; border-radius: .5rem; }
    .tree-toggle { display: flex; align-items: center; gap: .55rem; width: 100%; border: 0; background: transparent; color: #1d2939; cursor: pointer; font: inherit; text-align: left; padding: .4rem 0; }
    .group-toggle { font-weight: 650; }
    .system-row { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .65rem .6rem; border-top: 1px solid #f2f4f7; }
    .groups-edit .system-container { display: flex; width: 100%; height: auto; box-sizing: border-box; flex-direction: column; justify-content: flex-start; align-self: stretch; padding: .625rem .875rem; }
    .groups-edit .folder-system-container { justify-content: space-between; }
    .groups-edit .system-row { align-items: flex-start; gap: .75rem; padding: 0; border-top: 0; }
    .groups-edit .other-platforms-group .system-row { box-sizing: border-box; min-height: 44px; }
    .groups-edit .resource-name { flex: 1 1 auto; min-width: 0; overflow-wrap: break-word; word-break: normal; }
    .groups-edit .toggle-wrap { flex: 0 0 auto; padding-top: .125rem; }
    .groups-edit .switch { flex: 0 0 2.5rem; }
    .system-container { margin-left: 1.25rem; }
    .mail-group-system { margin-left: .35rem; padding: .1rem .35rem; border: 1px solid #eaecf0; border-radius: .5rem; background: #fff; }
    .mail-group-system .system-row { border-top: 0; }
    .groups-edit .folder-title { padding-right: .75rem; }
    .groups-edit .folder-meta-row { display: flex; min-height: 22px; align-items: center; justify-content: space-between; gap: .75rem; margin-top: .5rem; }
    .groups-edit .folder-meta-row > small { min-width: 0; color: #667085; font-size: .78rem; }
    .groups-edit .folder-permission-actions { display: flex; flex: 0 0 auto; align-items: center; gap: .25rem; }
    .groups-edit .folder-permission-button { padding: .125rem .5rem; border: 1px solid #cbd5e1; border-radius: .375rem; background: #f1f5f9; color: #475569; cursor: pointer; font: inherit; font-size: 11px; font-weight: 500; line-height: 1.35; white-space: nowrap; }
    .groups-edit .folder-permission-button:hover:not(:disabled) { background: #e2e8f0; }
    .groups-edit .folder-permission-button.selected { border-color: #bfdbfe; background: #eff6ff; color: #1d4ed8; }
    .groups-edit .folder-permission-button:disabled { cursor: not-allowed; opacity: .6; }
    .profile-editor { display: flex; flex-wrap: wrap; gap: .5rem; margin: .3rem .6rem; padding: .5rem; border: 1px solid #eaecf0; }
    .profile-warning { flex-basis: 100%; color: #b54708; }
    .system-row strong, .system-row small { display: block; } .system-row small { margin-top: .2rem; color: #667085; }
    .system-row.inactive { color: #667085; background: #f9fafb; }
    .toggle-wrap { display: flex; align-items: center; gap: .6rem; white-space: nowrap; }
    .switch { position: relative; display: inline-block; width: 2.5rem; height: 1.4rem; }
    .switch input { position: absolute; width: 1px; height: 1px; opacity: 0; }
    .slider { position: absolute; inset: 0; border-radius: 999px; background: #d0d5dd; cursor: pointer; transition: background .15s; }
    .slider::before { position: absolute; content: ''; width: 1rem; height: 1rem; left: .2rem; top: .2rem; border-radius: 50%; background: white; transition: transform .15s; box-shadow: 0 1px 2px #10182833; }
    .switch input:checked + .slider { background: #175cd3; }
    .switch input:checked + .slider::before { transform: translateX(1.1rem); }
    .switch input:focus-visible + .slider { outline: 3px solid #84caff; outline-offset: 2px; }
    .switch input:disabled + .slider { cursor: not-allowed; opacity: .6; }
    @media (min-width: 768px) { .resource-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    @media (min-width: 1024px) { .resource-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
    .notice { padding: .75rem; background: #ecfdf3; color: #067647; border-radius: .4rem; }
    .error { color: #b42318; } .overlay { position: fixed; inset: 0; z-index: 10; display: grid; place-items: center; padding: 1rem; background: #10182899; }
    .confirm-dialog { max-width: 620px; width: 100%; max-height: 85vh; overflow: auto; background: white; border-radius: .8rem; padding: 1.4rem; box-shadow: 0 20px 40px #10182833; }
    .confirm-dialog h2 { margin-bottom: .8rem; } .confirm-dialog li { margin: .45rem 0; } .end { justify-content: flex-end; margin-top: 1.2rem; }
    .ticket-history-section { padding: 1.25rem; border: 1px solid #e4e7ec; border-radius: .75rem; background: #fff; }
    .ticket-history-section .section-heading { display:flex;justify-content:space-between;align-items:center;gap:1rem;margin-bottom:1rem; }
    .ticket-history-section h2 { display:flex;align-items:center;gap:.5rem;margin:0;color:#101828;font-size:1.15rem; }
    .ticket-history-section h2 .material-symbols-outlined { color:#175cd3; }
    .ticket-history-section .section-heading p { margin:.35rem 0 0;color:#667085;font-size:.88rem; }
    .ticket-history-table-wrap { overflow-x:auto;border:1px solid #eaecf0;border-radius:.55rem; }
    .ticket-history-table { width:100%;min-width:760px;border-collapse:collapse;text-align:left; }
    .ticket-history-table th,.ticket-history-table td { padding:.7rem;border-bottom:1px solid #eaecf0;font-size:.83rem; }
    .ticket-history-table th { background:#f9fafb;color:#667085;font-size:.72rem;text-transform:uppercase; }
    .ticket-history-table a { color:#175cd3;font-weight:650; }
    .ticket-history-pagination { display:flex;justify-content:center;align-items:center;gap:1rem;margin-top:1rem;color:#667085;font-size:.84rem; }
    .ticket-history-status { padding:.8rem 0;color:#667085; }
    .ticket-state { display:inline-block;padding:.2rem .55rem;border-radius:999px;background:#f2f4f7;color:#344054;font-size:.75rem;font-weight:650;white-space:nowrap; }
    @media (max-width: 650px) { .detail-page { padding: 1rem; } .section-heading { align-items: flex-start; flex-direction: column; } .system-row { margin-left: .35rem; } }
  `],
})
export class FuncionarioDetailPageComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly funcionario = signal<FuncionarioDetalle | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly pestana = signal<PestanaFicha>('generales');
  readonly ticketHistory=signal<Pagina<TicketSolicitanteHistorial>|null>(null);
  readonly paginaTickets=signal(0);readonly cargandoTickets=signal(false);readonly errorTickets=signal(false);private ticketHistoryLoadedFor:number|null=null;

  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI' || this.auth.usuario()?.rol === 'JefeDTI'; }
  puedeConsultarTickets():boolean {const role=this.auth.usuario()?.rol;return role==='PersonalDTI'||role==='JefeDTI';}
  readonly accesos = signal<AccesosFuncionario | null>(null);
  readonly catalogo = signal<AccesosFuncionario | null>(null);
  readonly cargandoAccesos = signal(false);
  readonly editando = signal(false);
  readonly guardando = signal(false);
  readonly errorAccesos = signal('');
  readonly mensaje = signal('');
  readonly confirmacion = signal<FuncionarioDetalle | null>(null);
  readonly original = signal(new Map<number, EstadoAcceso>());
  readonly borrador = signal(new Map<number, EstadoAcceso>());
  readonly perfilesOriginales = signal(new Map<number, string[]>());
  readonly perfilesBorrador = signal(new Map<number, string[]>());
  readonly permisosCarpetaOriginales = signal(new Map<number, PermisoCarpeta>());
  readonly permisosCarpetaBorrador = signal(new Map<number, PermisoCarpeta>());
  readonly gruposCorreoOriginales = signal(new Map<number, EstadoAcceso>());
  readonly gruposCorreoBorrador = signal(new Map<number, EstadoAcceso>());
  readonly catalogoPerfiles: Readonly<Record<string, readonly string[]>> = {
    'APP-002': ['Administrador', 'Oficina de Partes', 'Ver reservados'],
    'APP-001': ['Sujeto pasivo', 'Sujeto activo', 'Administrador', 'Asistente técnico'],
    'APP-004': ['Administrador', 'Usuario'],
    'APP-005': ['Encargado Transparencia', 'Generador', 'Revisor'],
    'APP-006': ['Administrador', 'Analista ejecutor', 'Encargado otorgante', 'Ministro de fe', 'Analista otorgante', 'Encargado ejecutor', 'Perfil Lectura'],
  };
  readonly gruposAbiertos = signal(new Set<string>());
  readonly subgruposAbiertos = signal(new Set<string>());

  ngOnInit(): void {
    this.route.paramMap.pipe(
      map((params) => Number(params.get('id'))),
      switchMap((id) => {
        this.cargando.set(true);
        this.error.set(false);
        if (!Number.isInteger(id) || id < 1) return of(null);
        return this.api.obtenerFuncionario(id).pipe(catchError(() => of(null)));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((item) => {
      this.funcionario.set(item);
      this.error.set(item === null);
      this.cargando.set(false);
      if (item && this.route.snapshot.queryParamMap.get('tab') === 'accesos') this.seleccionarPestana('accesos');
    });
  }

  seleccionarPestana(tab: PestanaFicha): void {
    this.pestana.set(tab);
    this.mensaje.set('');
    if (tab === 'accesos' && !this.accesos() && !this.cargandoAccesos()) this.cargarConsulta();
    if (tab === 'tickets' && this.funcionario() && this.ticketHistoryLoadedFor!==this.funcionario()!.id) this.cargarHistorialTickets(this.funcionario()!.id);
  }

  cargarHistorialTickets(id:number):void {
    this.cargandoTickets.set(true);this.errorTickets.set(false);
    this.api.historialTicketsSolicitante(id,this.paginaTickets()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next:value=>{this.ticketHistory.set(value);this.ticketHistoryLoadedFor=id;this.cargandoTickets.set(false);},
      error:()=>{this.cargandoTickets.set(false);this.errorTickets.set(true);},
    });
  }
  cambiarPaginaTickets(delta:number):void {
    const next=this.paginaTickets()+delta;if(next<0||next>=(this.ticketHistory()?.totalPaginas??0))return;
    this.paginaTickets.set(next);const id=this.funcionario()?.id;if(id)this.cargarHistorialTickets(id);
  }

  iniciarEdicion(id: number): void {
    this.errorAccesos.set('');
    this.mensaje.set('');
    this.cargandoAccesos.set(true);
    this.api.obtenerAccesos(id, 'edicion').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        const ordenado = this.ordenarAccesos(catalogo);
        const estados = this.estados(ordenado);
        const perfiles = this.perfilesDe(ordenado);
        const permisos = this.permisosCarpetaDe(ordenado);
        const gruposCorreo = new Map((ordenado.gruposCorreo ?? []).map((grupo) => [grupo.idGrupoCorreo, grupo.estadoAcceso]));
        for (const sistema of this.sistemasDe(ordenado)) {
          if (this.esCarpeta(sistema) && sistema.estadoAcceso === 'Deshabilitado') {
            permisos.set(sistema.idSistema, 'LECTURA');
          }
        }
        this.catalogo.set(ordenado);
        this.original.set(new Map(estados));
        this.borrador.set(new Map(estados));
        this.perfilesOriginales.set(new Map([...perfiles].map(([id, valores]) => [id, [...valores]])));
        this.perfilesBorrador.set(new Map([...perfiles].map(([id, valores]) => [id, [...valores]])));
        this.permisosCarpetaOriginales.set(new Map(permisos));
        this.permisosCarpetaBorrador.set(new Map(permisos));
        this.gruposCorreoOriginales.set(new Map(gruposCorreo));
        this.gruposCorreoBorrador.set(new Map(gruposCorreo));
        this.gruposAbiertos.set(new Set());
        this.subgruposAbiertos.set(new Set());
        this.editando.set(true);
        this.cargandoAccesos.set(false);
      },
      error: () => { this.cargandoAccesos.set(false); this.errorAccesos.set('No se pudo cargar el catálogo de accesos para editar.'); },
    });
  }

  cancelarEdicion(): void {
    this.editando.set(false);
    this.confirmacion.set(null);
    this.catalogo.set(null);
    this.original.set(new Map());
    this.borrador.set(new Map());
    this.perfilesOriginales.set(new Map());
    this.perfilesBorrador.set(new Map());
    this.permisosCarpetaOriginales.set(new Map());
    this.permisosCarpetaBorrador.set(new Map());
    this.gruposCorreoOriginales.set(new Map());
    this.gruposCorreoBorrador.set(new Map());
    this.errorAccesos.set('');
  }

  abrirConfirmacion(item: FuncionarioDetalle): void {
    const validaciones = this.validacionesEstadoPerfiles();
    if (validaciones.length) {
      this.errorAccesos.set(validaciones[0]);
      return;
    }
    if (this.hayCambiosPendientes()) {
      this.errorAccesos.set('');
      this.confirmacion.set(item);
    }
  }

  cerrarConfirmacion(): void { if (!this.guardando()) this.confirmacion.set(null); }

  confirmarYGuardar(id: number): void {
    const validaciones = this.validacionesEstadoPerfiles();
    if (validaciones.length) {
      this.errorAccesos.set(validaciones[0]);
      return;
    }
    const cambios = this.cambiosPendientes();
    const cambiosPerfiles = this.perfilesPendientes();
    const cambiosPermisos = this.cambiosPermisosCarpetaPendientes();
    const cambiosGruposCorreo = this.cambiosGruposCorreoPendientes();
    if (!cambios.length && !cambiosPerfiles.length && !cambiosPermisos.length && !cambiosGruposCorreo.length) { this.cancelarEdicion(); return; }
    const cambiosEstado = cambios.map((cambio) => {
      const sistema = this.sistemaPorId(cambio.idSistema);
      const permiso = sistema && this.esCarpeta(sistema) && cambio.estadoNuevo === 'Habilitado'
        ? this.permisoCarpetaBorrador(sistema) : '';
      return {
        idSistema: cambio.idSistema,
        estadoAnterior: cambio.estadoAnterior,
        estadoNuevo: cambio.estadoNuevo,
        permisoCarpetaNuevo: permiso || null,
      };
    });
    this.guardando.set(true);
    this.errorAccesos.set('');
    this.api.actualizarAccesos(id, cambiosEstado, cambiosPerfiles,
      cambiosPermisos.map(({ idAcceso, permisoAnterior, permisoNuevo }) => ({ idAcceso, permisoAnterior, permisoNuevo })),
      cambiosGruposCorreo.map(({ idGrupoCorreo, estadoAnterior, estadoNuevo }) => ({ idGrupoCorreo, estadoAnterior, estadoNuevo })))
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (respuesta) => {
        this.guardando.set(false);
        this.confirmacion.set(null);
        this.editando.set(false);
        this.catalogo.set(null);
        this.accesos.set(null);
        const partes: string[] = [];
        if (respuesta.cambios.length) partes.push(`${respuesta.cambios.length} cambio(s) de estado`);
        if (cambiosPerfiles.length) partes.push(`${cambiosPerfiles.length} cambio(s) de perfiles`);
        const permisosGuardados = respuesta.permisosCarpeta?.length ?? cambiosPermisos.length;
        if (permisosGuardados) partes.push(`${permisosGuardados} permiso(s) de carpeta`);
        if (cambiosGruposCorreo.length) partes.push(`${cambiosGruposCorreo.length} cambio(s) de grupos de correo`);
        this.mensaje.set(partes.length ? `Se guardaron ${partes.join(' y ')}.` : 'No había cambios que guardar.');
        this.cargarConsulta();
      },
      error: (error: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorAccesos.set(error.error?.detail ?? error.error?.message ?? (error.status === 409
          ? 'Los datos cambiaron o el sistema no admite modificaciones. Recarga los accesos e inténtalo nuevamente.'
          : 'No se pudieron guardar los accesos. Los cambios pendientes se conservaron para que puedas corregirlos o cancelar.'));
      },
    });
  }

  cargarConsulta(): void {
    const item = this.funcionario();
    if (!item) return;
    this.cargandoAccesos.set(true);
    this.errorAccesos.set('');
    this.api.obtenerAccesos(item.id, 'consulta').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (accesos) => { this.accesos.set(this.ordenarAccesos(accesos)); this.cargandoAccesos.set(false); },
      error: () => { this.cargandoAccesos.set(false); this.errorAccesos.set('No se pudieron cargar los accesos institucionales.'); },
    });
  }

  cambiarEstado(sistema: SistemaAcceso, event: Event): void {
    if (sistema.estadoSistema !== 'Activo' || this.perfilesDesconocidos(sistema).length) return;
    const habilitado = (event.target as HTMLInputElement).checked;
    const estabaHabilitada = this.estadoBorrador(sistema.idSistema) === 'Habilitado';
    const nuevo = habilitado ? 'Habilitado' : 'Deshabilitado';
    const estados = new Map(this.borrador());
    estados.set(sistema.idSistema, nuevo);
    this.borrador.set(estados);
    if (habilitado && this.esCarpeta(sistema)) {
      const permisos = new Map(this.permisosCarpetaBorrador());
      const vigente = permisos.get(sistema.idSistema) ?? sistema.permisoCarpeta;
      permisos.set(sistema.idSistema, !estabaHabilitada || !this.esPermisoCarpetaValido(vigente)
        ? 'LECTURA' : vigente);
      this.permisosCarpetaBorrador.set(permisos);
    }
    if (!habilitado && this.esCarpeta(sistema)) {
      const permisos = new Map(this.permisosCarpetaBorrador());
      permisos.delete(sistema.idSistema);
      this.permisosCarpetaBorrador.set(permisos);
    }
    if (!habilitado && this.perfilesDisponibles(sistema).length) {
      const perfiles = new Map(this.perfilesBorrador());
      perfiles.set(sistema.idSistema, []);
      this.perfilesBorrador.set(perfiles);
    }
    this.errorAccesos.set('');
  }

  estadoBorrador(idSistema: number): EstadoAcceso { return this.borrador().get(idSistema) ?? 'Deshabilitado'; }

  cambiosPendientes(): CambioAcceso[] {
    const original = this.original();
    const borrador = this.borrador();
    const todos = this.catalogo()?.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]) ?? [];
    return todos.flatMap((sistema) => {
      const antes = original.get(sistema.idSistema) ?? 'Deshabilitado';
      const despues = borrador.get(sistema.idSistema) ?? antes;
      return antes === despues ? [] : [{
        idSistema: sistema.idSistema,
        nombreSistema: sistema.nombre,
        estadoAnterior: antes,
        estadoNuevo: despues,
      }];
    });
  }

  totalCambiosPendientes(): number {
    return this.cambiosPendientes().length + this.perfilesPendientes().length
      + this.cambiosPermisosCarpetaPendientes().length + this.cambiosGruposCorreoPendientes().length;
  }

  estadoGrupoCorreoBorrador(idGrupoCorreo: number): EstadoAcceso {
    return this.gruposCorreoBorrador().get(idGrupoCorreo) ?? 'Deshabilitado';
  }

  cambiarEstadoGrupoCorreo(grupo: GrupoCorreoFuncionario, event: Event): void {
    const nuevo: EstadoAcceso = (event.target as HTMLInputElement).checked ? 'Habilitado' : 'Deshabilitado';
    const borrador = new Map(this.gruposCorreoBorrador());
    borrador.set(grupo.idGrupoCorreo, nuevo);
    this.gruposCorreoBorrador.set(borrador);
    this.errorAccesos.set('');
  }

  cambiosGruposCorreoPendientes(): (GrupoCorreoFuncionario & { estadoAnterior: EstadoAcceso; estadoNuevo: EstadoAcceso })[] {
    const catalogo = this.catalogo()?.gruposCorreo ?? [];
    return catalogo.flatMap((grupo) => {
      const estadoAnterior = this.gruposCorreoOriginales().get(grupo.idGrupoCorreo) ?? 'Deshabilitado';
      const estadoNuevo = this.estadoGrupoCorreoBorrador(grupo.idGrupoCorreo);
      return estadoAnterior === estadoNuevo ? [] : [{ ...grupo, estadoAnterior, estadoNuevo }];
    });
  }

  resumenCambiosPendientes(): ResumenCambioAcceso[] {
    const cambios = new Map<number, ResumenCambioAcceso>();
    const obtener = (idSistema: number, nombreSistema: string): ResumenCambioAcceso => {
      let resumen = cambios.get(idSistema);
      if (!resumen) {
        resumen = { idSistema, nombreSistema, perfilesAgregados: [], perfilesQuitados: [] };
        cambios.set(idSistema, resumen);
      }
      return resumen;
    };

    for (const cambio of this.cambiosPendientes()) {
      const resumen = obtener(cambio.idSistema, cambio.nombreSistema);
      resumen.estado = { anterior: cambio.estadoAnterior, nuevo: cambio.estadoNuevo };
      const transicionPermiso = this.permisoCarpetaCambioEstado(cambio);
      if (transicionPermiso) {
        const [anterior, nuevo] = transicionPermiso.split(' → ');
        if (anterior !== nuevo) resumen.permiso = { anterior, nuevo };
      }
    }

    for (const cambio of this.cambiosPermisosCarpetaPendientes()) {
      obtener(cambio.idSistema, cambio.nombreSistema).permiso = {
        anterior: cambio.permisoAnterior, nuevo: cambio.permisoNuevo,
      };
    }

    for (const cambio of this.perfilesPendientes()) {
      const resumen = obtener(cambio.idSistema, this.nombreSistema(cambio.idSistema));
      resumen.perfilesAgregados = cambio.perfilesNuevos.filter((perfil) => !cambio.perfilesAnteriores.includes(perfil));
      resumen.perfilesQuitados = cambio.perfilesAnteriores.filter((perfil) => !cambio.perfilesNuevos.includes(perfil));
    }

    return [...cambios.values()];
  }

  esCarpeta(sistema: SistemaAcceso): boolean {
    return sistema.esCarpetaCompartida === true
      || sistema.permisoCarpeta === 'LECTURA' || sistema.permisoCarpeta === 'LECTURA Y ESCRITURA';
  }

  esCarpetaEditable(sistema: SistemaAcceso): boolean {
    return this.esCarpeta(sistema) && Number.isInteger(sistema.idSistema) && sistema.idSistema > 0;
  }

  mostrarSelectorPermiso(sistema: SistemaAcceso): boolean {
    return this.esCarpetaEditable(sistema) && this.estadoBorrador(sistema.idSistema) === 'Habilitado';
  }

  permisoCarpetaBorrador(sistema: SistemaAcceso): PermisoCarpeta | '' {
    if (this.estadoBorrador(sistema.idSistema) !== 'Habilitado') return '';
    return this.permisosCarpetaBorrador().get(sistema.idSistema)
      ?? sistema.permisoCarpeta ?? '';
  }

  cambiarPermisoCarpeta(sistema: SistemaAcceso, permiso: PermisoCarpeta): void {
    if (!this.esCarpetaEditable(sistema) || this.estadoBorrador(sistema.idSistema) !== 'Habilitado') return;
    if (permiso !== 'LECTURA' && permiso !== 'LECTURA Y ESCRITURA') return;
    const borrador = new Map(this.permisosCarpetaBorrador());
    borrador.set(sistema.idSistema, permiso);
    this.permisosCarpetaBorrador.set(borrador);
    this.errorAccesos.set('');
  }

  cambiosPermisosCarpetaPendientes(): CambioPermisoCarpetaVista[] {
    return this.sistemasDeCatalogo().flatMap((sistema) => {
      const idAcceso = sistema.idAcceso;
      if (idAcceso == null) return [];
      if (this.estadoBorrador(sistema.idSistema) !== 'Habilitado') return [];
      const anterior = this.permisosCarpetaOriginales().get(sistema.idSistema);
      const nuevo = this.permisosCarpetaBorrador().get(sistema.idSistema);
      return anterior && nuevo && anterior !== nuevo
        ? [{ idAcceso, idSistema: sistema.idSistema, nombreSistema: sistema.nombre,
            permisoAnterior: anterior, permisoNuevo: nuevo }]
        : [];
    });
  }

  perfilesDisponibles(sistema: SistemaAcceso): readonly string[] {
    return this.catalogoPerfiles[sistema.codigoCatalogo] ?? [];
  }

  perfilesDesconocidos(sistema: SistemaAcceso): string[] {
    const permitidos = this.perfilesDisponibles(sistema);
    return (this.perfilesOriginales().get(sistema.idSistema) ?? [])
      .filter((perfil) => !permitidos.includes(perfil));
  }

  perfilSeleccionado(idSistema: number, perfil: string): boolean {
    return this.perfilesBorrador().get(idSistema)?.includes(perfil) ?? false;
  }

  cambiarPerfil(sistema: SistemaAcceso, perfil: string, event: Event): void {
    if (sistema.estadoSistema !== 'Activo' || this.perfilesDesconocidos(sistema).length) return;
    const seleccion = new Set(this.perfilesBorrador().get(sistema.idSistema) ?? []);
    if ((event.target as HTMLInputElement).checked) seleccion.add(perfil); else seleccion.delete(perfil);
    const copia = new Map(this.perfilesBorrador());
    const perfilesFinales = this.perfilesDisponibles(sistema).filter((nombre) => seleccion.has(nombre));
    copia.set(sistema.idSistema, perfilesFinales);
    this.perfilesBorrador.set(copia);
    const estados = new Map(this.borrador());
    estados.set(sistema.idSistema, perfilesFinales.length ? 'Habilitado' : 'Deshabilitado');
    this.borrador.set(estados);
    this.errorAccesos.set('');
  }

  perfilesPendientes(): { idSistema: number; perfilesAnteriores: string[]; perfilesNuevos: string[] }[] {
    return [...this.perfilesOriginales()].flatMap(([idSistema, anteriores]) => {
      const sistema = this.sistemaPorId(idSistema);
      const nuevos = this.perfilesBorrador().get(idSistema) ?? [];
      return sistema && JSON.stringify(anteriores) !== JSON.stringify(nuevos)
        ? [{ idSistema, perfilesAnteriores: [...anteriores], perfilesNuevos: [...nuevos] }] : [];
    });
  }

  hayCambiosPendientes(): boolean {
    return this.cambiosPendientes().length > 0 || this.perfilesPendientes().length > 0
      || this.cambiosPermisosCarpetaPendientes().length > 0 || this.cambiosGruposCorreoPendientes().length > 0;
  }

  validacionesEstadoPerfiles(): string[] {
    const originales = this.perfilesOriginales();
    const estadosOriginales = this.original();
    const mensajes: string[] = [];
    for (const sistema of this.sistemasDeCatalogo()) {
      if (this.esCarpeta(sistema) && this.estadoBorrador(sistema.idSistema) === 'Habilitado'
          && !this.esPermisoCarpetaValido(this.permisoCarpetaBorrador(sistema))) {
        mensajes.push(`Para habilitar ${sistema.nombre}, selecciona LECTURA o LECTURA Y ESCRITURA.`);
      }
      if (!this.perfilesDisponibles(sistema).length) continue;
      const perfiles = this.perfilesBorrador().get(sistema.idSistema) ?? [];
      const estado = this.estadoBorrador(sistema.idSistema);
      const perfilesIniciales = originales.get(sistema.idSistema) ?? [];
      const estadoInicial = estadosOriginales.get(sistema.idSistema) ?? 'Deshabilitado';
      const modificado = estado !== estadoInicial || JSON.stringify(perfiles) !== JSON.stringify(perfilesIniciales);
      if (!modificado) continue;
      if (estado === 'Habilitado' && perfiles.length === 0) {
        mensajes.push(`Para habilitar ${sistema.nombre}, selecciona al menos un perfil.`);
      } else if (estado === 'Deshabilitado' && perfiles.length > 0) {
        mensajes.push(`Para deshabilitar ${sistema.nombre}, quita todos sus perfiles.`);
      }
    }
    return mensajes;
  }

  nombreSistema(idSistema: number): string {
    return this.sistemaPorId(idSistema)?.nombre ?? `Sistema ${idSistema}`;
  }

  grupoExpandido(nombre: string): boolean { return this.gruposAbiertos().has(nombre); }
  subgrupoExpandido(grupo: string, subgrupo: string): boolean { return this.subgruposAbiertos().has(`${grupo}::${subgrupo}`); }
  alternarGrupo(nombre: string): void { this.alternarSet(this.gruposAbiertos, nombre); }
  alternarSubgrupo(grupo: string, subgrupo: string): void { this.alternarSet(this.subgruposAbiertos, `${grupo}::${subgrupo}`); }

  tieneSistemas(accesos: AccesosFuncionario): boolean {
    return accesos.grupos.some((grupo) => [...grupo.sistemas, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas)]
      .some((sistema) => !this.esCarpeta(sistema)
        && (sistema.estadoAcceso === 'Habilitado' || sistema.perfilesHabilitados.length > 0)));
  }

  grupoTieneRecursosVisibles(grupo: GrupoSistema): boolean {
    return grupo.sistemas.some((sistema) => !this.esCarpeta(sistema) && this.sistemaTieneAccesoActivo(sistema))
      || grupo.subgrupos.some((subgrupo) => this.subgrupoTieneRecursosVisibles(subgrupo));
  }

  subgrupoTieneRecursosVisibles(subgrupo: SubgrupoSistema): boolean {
    return subgrupo.sistemas.some((sistema) => !this.esCarpeta(sistema) && this.sistemaTieneAccesoActivo(sistema));
  }

  private sistemaTieneAccesoActivo(sistema: SistemaAcceso): boolean {
    return sistema.estadoAcceso === 'Habilitado' || sistema.perfilesHabilitados.length > 0;
  }

  carpetasCompartidasHabilitadas(accesos: AccesosFuncionario): SistemaAcceso[] {
    return this.sistemasDe(accesos).filter((sistema) => this.esCarpeta(sistema)
      && sistema.estadoAcceso === 'Habilitado');
  }

  gruposCorreoHabilitados(accesos: AccesosFuncionario): GrupoCorreoFuncionario[] {
    return (accesos.gruposCorreo ?? []).filter((grupo) => grupo.estadoAcceso === 'Habilitado');
  }

  permisoCarpetaCambioEstado(cambio: CambioAcceso): string | null {
    const sistema = this.sistemaPorId(cambio.idSistema);
    if (!sistema || !this.esCarpeta(sistema)) return null;
    const anterior = sistema.permisoCarpeta ?? 'sin permiso';
    const nuevo = cambio.estadoNuevo === 'Habilitado' ? this.permisoCarpetaBorrador(sistema) : 'sin permiso';
    return `${anterior} → ${nuevo}`;
  }

  nombreCompleto(item: FuncionarioDetalle): string {
    return [item.primerNombre, item.segundoNombre, item.primerApellido, item.segundoApellido].filter(Boolean).join(' ');
  }

  nombreUsuarioActivo(): string { return this.auth.usuario()?.nombre ?? ''; }

  textoVisible(value: string | null | undefined): string {
    return value?.trim() || '—';
  }

  codigoVisible(value: number | null | undefined): string {
    const codigo = value == null ? '' : String(value).trim();
    return codigo || '—';
  }

  ubicacionVisible(value: string | number | null | undefined): string {
    if (value === 0) return 'OP';
    const piso = value == null ? '' : String(value).trim();
    if (!piso) return '—';
    const ubicacion = piso.replace(/^piso\s*/i, '').trim();
    if (/oficina de partes/i.test(ubicacion)) return 'OP';
    const numero = ubicacion.match(/^\d+$/)?.[0];
    if (numero === '0') return 'OP';
    return numero ?? piso;
  }

  private estados(accesos: AccesosFuncionario): Map<number, EstadoAcceso> {
    const sistemas = accesos.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]);
    return new Map(sistemas.map((sistema) => [sistema.idSistema, sistema.estadoAcceso]));
  }

  private perfilesDe(accesos: AccesosFuncionario): Map<number, string[]> {
    const sistemas = accesos.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]);
    return new Map(sistemas.filter((sistema) => this.catalogoPerfiles[sistema.codigoCatalogo])
      .map((sistema) => [sistema.idSistema, [...(sistema.perfilesHabilitados ?? [])]]));
  }

  private permisosCarpetaDe(accesos: AccesosFuncionario): Map<number, PermisoCarpeta> {
    const sistemas = this.sistemasDe(accesos);
    return new Map(sistemas.filter((sistema): sistema is SistemaAcceso & { idAcceso: number; permisoCarpeta: PermisoCarpeta } =>
      Number.isInteger(sistema.idSistema) && sistema.idSistema > 0
        && (sistema.permisoCarpeta === 'LECTURA' || sistema.permisoCarpeta === 'LECTURA Y ESCRITURA'))
      .map((sistema) => [sistema.idSistema, sistema.permisoCarpeta]));
  }

  private sistemaPorId(idSistema: number): SistemaAcceso | undefined {
    return this.sistemasDeCatalogo().find((sistema) => sistema.idSistema === idSistema);
  }

  private sistemasDeCatalogo(): SistemaAcceso[] {
    return this.catalogo() ? this.sistemasDe(this.catalogo()!) : [];
  }

  private sistemasDe(accesos: AccesosFuncionario): SistemaAcceso[] {
    return accesos.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]);
  }

  private esPermisoCarpetaValido(permiso: string | null | undefined): permiso is PermisoCarpeta {
    return permiso === 'LECTURA' || permiso === 'LECTURA Y ESCRITURA';
  }

  private ordenarAccesos(accesos: AccesosFuncionario): AccesosFuncionario {
    return { ...accesos, grupos: ordenarGruposAcceso(accesos.grupos) };
  }

  private alternarSet(signalSet: WritableSignal<Set<string>>, valor: string): void {
    const copia = new Set(signalSet());
    if (copia.has(valor)) copia.delete(valor); else copia.add(valor);
    signalSet.set(copia);
  }
}
