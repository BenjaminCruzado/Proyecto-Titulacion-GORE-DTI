import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({ standalone: true, imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `<main class="auth-page">
    <header class="auth-masthead"><div class="auth-brand"><span class="material-symbols-outlined" aria-hidden="true">shield</span><span><strong>Gobierno Regional de La Araucanía</strong><small>Departamento de Tecnologías de la Información (DTI)</small></span></div></header>
    <section class="auth-content"><form class="auth-card login-card" [formGroup]="form" (ngSubmit)="ingresar()">
    <div class="auth-card-heading"><span class="auth-emblem material-symbols-outlined" aria-hidden="true">shield</span><h1>Iniciar sesión</h1><p>Accede con tu correo institucional.</p></div>
    <label>Correo institucional<span class="auth-input"><span class="material-symbols-outlined" aria-hidden="true">badge</span><input type="email" formControlName="correo" autocomplete="username"></span></label>
    <label>Contraseña<span class="auth-input"><span class="material-symbols-outlined" aria-hidden="true">lock</span><input type="password" formControlName="password" autocomplete="current-password"></span></label>
    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    <button type="submit" [disabled]="form.invalid || cargando()">{{ cargando() ? 'Ingresando…' : 'Ingresar' }}<span class="material-symbols-outlined" aria-hidden="true">arrow_forward</span></button>
    <a class="initial-password-link" routerLink="/crear-password"><span class="material-symbols-outlined" aria-hidden="true">key</span><span><strong>¿Primer acceso institucional?</strong><small>Crear contraseña por primera vez</small></span><span class="material-symbols-outlined" aria-hidden="true">chevron_right</span></a>
  </form></section></main>` })
export class LoginPageComponent {
  private readonly fb = inject(FormBuilder); private readonly auth = inject(AuthService); private readonly router = inject(Router);
  readonly form = this.fb.nonNullable.group({ correo: ['', [Validators.required, Validators.email]], password: ['', Validators.required] });
  readonly error = signal(''); readonly cargando = signal(false);
  ingresar(): void { if (this.form.invalid) return; this.cargando.set(true); this.error.set('');
    this.auth.login(this.form.controls.correo.value, this.form.controls.password.value).subscribe({
      next: () => { this.cargando.set(false); void this.router.navigate(['/funcionarios']); },
      error: () => { this.cargando.set(false); this.error.set('No se pudo iniciar sesión. Revisa tus credenciales o tu habilitación.'); },
    });
  }
}
