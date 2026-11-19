import { Component, DestroyRef, HostListener, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth/auth.service';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, interval } from 'rxjs';
import { NavigationEnd, Router } from '@angular/router';
import { CorreccionApiService } from './features/activos/services/correccion-api.service';
import { LicenciaApiService } from './features/licencias/services/licencia-api.service';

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
  readonly correccionesPendientes = signal(0);
  readonly alertasLicencias = signal(0);

  ngOnInit(): void {
    this.correccionApi.pendientesActualizados.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.actualizarCorrecciones());
    this.licenciaApi.alertasActualizadas.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.actualizarAlertasLicencias());
    this.router.events.pipe(filter(event => event instanceof NavigationEnd), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); });
    interval(60_000).pipe(
      filter(() => this.auth.usuario() !== null),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(() => this.actualizarUsuario());
    if (this.auth.usuario()) { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); }
  }

  @HostListener('window:focus')
  alRecuperarFoco(): void { if (this.auth.usuario()) this.actualizarUsuario(); }

  private actualizarUsuario(): void {
    this.auth.cargarUsuario().subscribe({ next: user => { if (user.rol === 'PersonalDTI' || user.rol === 'Practicante') { this.actualizarCorrecciones(); this.actualizarAlertasLicencias(); } else { this.correccionesPendientes.set(0); this.alertasLicencias.set(0); } }, error: () => { this.auth.usuario.set(null); this.correccionesPendientes.set(0); this.alertasLicencias.set(0); void this.router.navigate(['/login']); } });
  }

  private actualizarCorrecciones(): void {
    if (!['PersonalDTI','Practicante'].includes(this.auth.usuario()?.rol ?? '')) { this.correccionesPendientes.set(0); return; }
    this.correccionApi.pendientes(0,1).subscribe({ next: page => this.correccionesPendientes.set(page.totalElementos), error: () => this.correccionesPendientes.set(0) });
  }

  private actualizarAlertasLicencias(): void {
    if (!['PersonalDTI','Practicante'].includes(this.auth.usuario()?.rol ?? '')) { this.alertasLicencias.set(0); return; }
    this.licenciaApi.alertas(0,1).subscribe({ next: page => this.alertasLicencias.set(page.totalElementos), error: () => this.alertasLicencias.set(0) });
  }

  cerrarSesion(): void { this.auth.logout().subscribe(); }
}
