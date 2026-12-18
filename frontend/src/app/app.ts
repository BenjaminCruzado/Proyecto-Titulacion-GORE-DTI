import { Component, DestroyRef, HostListener, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth/auth.service';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, interval } from 'rxjs';
import { NavigationEnd, Router } from '@angular/router';
import { CorreccionApiService } from './features/activos/services/correccion-api.service';
import { LicenciaApiService } from './features/licencias/services/licencia-api.service';
import { SolicitudesApiService } from './features/solicitudes/services/solicitudes-api.service';
import { SupportSlaApiService } from './features/soporte/services/support-sla-api.service';
import { Modulo3ApiService } from './features/contratos/services/modulo3-api.service';

@Component({
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App implements OnInit {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly correccionApi = inject(CorreccionApiService);
  private readonly licenciaApi = inject(LicenciaApiService);
  private readonly solicitudesApi = inject(SolicitudesApiService);
  private readonly supportSlaApi = inject(SupportSlaApiService);
  private readonly modulo3Api = inject(Modulo3ApiService);
  readonly correccionesPendientes = signal(0);
  readonly alertasLicencias = signal(0);
  readonly solicitudesRecibidas = signal(0);
  readonly solicitudesPendientes = signal(0);
  readonly alertasSoporte = signal(0);
  readonly alertasModulo3 = signal({ total: 0, vencidas: 0 });

  ngOnInit(): void {
    this.correccionApi.pendientesActualizados.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.actualizarCorrecciones());
    this.licenciaApi.alertasActualizadas.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.actualizarAlertasLicencias());
    this.solicitudesApi.estadoSolicitudesActualizado.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.actualizarResumenSolicitudes());
    this.router.events.pipe(filter(event => event instanceof NavigationEnd), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); this.actualizarResumenSolicitudes(); this.actualizarAlertasSoporte(); this.actualizarAlertasModulo3(); });
    interval(60_000).pipe(
      filter(() => this.auth.usuario() !== null),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(() => this.actualizarUsuario());
    if (this.auth.usuario()) { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); this.actualizarResumenSolicitudes(); this.actualizarAlertasSoporte(); this.actualizarAlertasModulo3(); }
  }

  @HostListener('window:focus')
  alRecuperarFoco(): void { if (this.auth.usuario()) { this.actualizarUsuario(); this.actualizarAlertasSoporte(); this.actualizarAlertasModulo3(); } }

  private actualizarUsuario(): void {
    this.auth.cargarUsuario().subscribe({ next: user => { if (user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' || user.rol === 'Practicante') { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); } else { this.correccionesPendientes.set(0); this.alertasLicencias.set(0); } this.actualizarResumenSolicitudes(); this.actualizarAlertasSoporte(); this.actualizarAlertasModulo3(); }, error: () => { this.auth.usuario.set(null); this.correccionesPendientes.set(0); this.alertasLicencias.set(0); this.solicitudesRecibidas.set(0); this.solicitudesPendientes.set(0); this.alertasSoporte.set(0); this.alertasModulo3.set({total:0,vencidas:0}); void this.router.navigate(['/login']); } });
  }

  private actualizarCorrecciones(): void {
    if (!['PersonalDTI','JefeDTI','Practicante'].includes(this.auth.usuario()?.rol ?? '')) { this.correccionesPendientes.set(0); return; }
    this.correccionApi.pendientes(0,1).subscribe({ next: page => this.correccionesPendientes.set(page.totalElementos), error: () => this.correccionesPendientes.set(0) });
  }

  private actualizarAlertasLicencias(): void {
    if (!['PersonalDTI','JefeDTI','Practicante'].includes(this.auth.usuario()?.rol ?? '')) { this.alertasLicencias.set(0); return; }
    this.licenciaApi.alertas(0,1).subscribe({ next: page => this.alertasLicencias.set(page.totalElementos), error: () => this.alertasLicencias.set(0) });
  }

  private actualizarResumenSolicitudes(): void {
    if (!['PersonalDTI','JefeDTI'].includes(this.auth.usuario()?.rol ?? '')) { this.solicitudesRecibidas.set(0); this.solicitudesPendientes.set(0); return; }
    this.solicitudesApi.resumenEstados().subscribe({
      next: resumen => { this.solicitudesRecibidas.set(resumen.recibidas); this.solicitudesPendientes.set(resumen.pendientes); },
      error: () => { this.solicitudesRecibidas.set(0); this.solicitudesPendientes.set(0); },
    });
  }

  private actualizarAlertasSoporte(): void {
    if (!['PersonalDTI','JefeDTI','Practicante'].includes(this.auth.usuario()?.rol ?? '')) { this.alertasSoporte.set(0); return; }
    this.supportSlaApi.alerts().subscribe({next: summary => this.alertasSoporte.set(summary.ticketsConAlertas),error: () => this.alertasSoporte.set(0)});
  }

  private actualizarAlertasModulo3(): void {
    if (this.auth.usuario()?.rol !== 'JefeDTI') { this.alertasModulo3.set({total:0,vencidas:0}); return; }
    this.modulo3Api.resumenAlertas().subscribe({next: summary => this.alertasModulo3.set(summary),error: () => this.alertasModulo3.set({total:0,vencidas:0})});
  }

  cerrarSesion(): void { this.auth.logout().subscribe(); }
}
