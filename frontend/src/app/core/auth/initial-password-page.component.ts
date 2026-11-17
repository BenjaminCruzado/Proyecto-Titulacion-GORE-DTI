import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({ standalone: true, imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `<main class="auth-page">
    <header class="auth-masthead"><div class="auth-brand"><span class="material-symbols-outlined" aria-hidden="true">shield</span><span><strong>Gobierno Regional de La Araucanía</strong><small>Departamento de Tecnologías de la Información (DTI)</small></span></div></header>
    <section class="auth-content"><form class="auth-card initial-password-card" [formGroup]="form" (ngSubmit)="enviar()">
    <div class="auth-card-heading"><span class="auth-emblem material-symbols-outlined" aria-hidden="true">lock_person</span><h1>Crear contraseña</h1><p>Modo de prototipo local, sin verificación por correo. Disponible para funcionarios activos que pertenecen directamente al DTI y todavía no tienen contraseña.</p></div>
    <label>Correo institucional<span class="auth-input"><span class="material-symbols-outlined" aria-hidden="true">badge</span><input type="email" formControlName="correo" autocomplete="email"></span></label>
    <label>Nueva contraseña<span class="auth-input"><span class="material-symbols-outlined" aria-hidden="true">key</span><input type="password" formControlName="password" autocomplete="new-password"></span></label>
    <label>Confirmar contraseña<span class="auth-input"><span class="material-symbols-outlined" aria-hidden="true">lock</span><input type="password" formControlName="confirmacion" autocomplete="new-password"></span></label>
    @if (form.touched && !passwordsCoinciden()) { <p class="error" role="alert">Las contraseñas no coinciden.</p> }
    @if (mensaje()) { <p role="status">{{ mensaje() }}</p> }
    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    <button type="submit" [disabled]="form.invalid || !passwordsCoinciden() || cargando()">
      {{ cargando() ? 'Guardando…' : 'Crear contraseña' }}<span class="material-symbols-outlined" aria-hidden="true">verified</span>
    </button>
    <a class="auth-back-link" routerLink="/login"><span class="material-symbols-outlined" aria-hidden="true">arrow_back</span>Volver al inicio de sesión</a>
  </form></section></main>` })
export class InitialPasswordPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  readonly form = this.fb.nonNullable.group({
    correo: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72)]],
    confirmacion: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72)]],
  });
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly error = signal('');

  passwordsCoinciden(): boolean {
    const { password, confirmacion } = this.form.getRawValue();
    return !!password && password === confirmacion;
  }

  enviar(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || !this.passwordsCoinciden()) return;
    const { correo, password, confirmacion } = this.form.getRawValue();
    this.cargando.set(true);
    this.error.set('');
    this.auth.establecerPassword(correo, password, confirmacion).subscribe({
      next: () => {
        this.cargando.set(false);
        this.mensaje.set('Contraseña creada. Ya puedes iniciar sesión.');
        void this.router.navigate(['/login']);
      },
      error: () => {
        this.cargando.set(false);
        this.error.set('No se pudo crear la contraseña. Verifica el correo y que el funcionario esté activo, pertenezca al DTI y aún no tenga contraseña.');
      },
    });
  }
}
