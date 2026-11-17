import { Component, DestroyRef, HostListener, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth/auth.service';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, interval } from 'rxjs';
import { Router } from '@angular/router';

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

  ngOnInit(): void {
    interval(60_000).pipe(
      filter(() => this.auth.usuario() !== null),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(() => this.actualizarUsuario());
  }

  @HostListener('window:focus')
  alRecuperarFoco(): void { if (this.auth.usuario()) this.actualizarUsuario(); }

  private actualizarUsuario(): void {
    this.auth.cargarUsuario().subscribe({ error: () => { this.auth.usuario.set(null); void this.router.navigate(['/login']); } });
  }

  cerrarSesion(): void { this.auth.logout().subscribe(); }
}
