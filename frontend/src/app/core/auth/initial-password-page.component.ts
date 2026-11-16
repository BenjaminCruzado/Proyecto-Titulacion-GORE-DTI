import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({ standalone: true, imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `<main class="auth-page"><form class="auth-card" [formGroup]="form" (ngSubmit)="enviar()">
    <h1>Crear contraseña</h1>
    <p>Modo de prototipo local, sin verificación por correo. Disponible para funcionarios activos que pertenecen directamente al DTI y todavía no tienen contraseña.</p>
    <label>Correo institucional<input type="email" formControlName="correo" autocomplete="email"></label>
    <label>Nueva contraseña<input type="password" formControlName="password" autocomplete="new-password"></label>
    <label>Confirmar contraseña<input type="password" formControlName="confirmacion" autocomplete="new-password"></label>
    @if (form.touched && !passwordsCoinciden()) { <p class="error" role="alert">Las contraseñas no coinciden.</p> }
    @if (mensaje()) { <p role="status">{{ mensaje() }}</p> }
    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    <button type="submit" [disabled]="form.invalid || !passwordsCoinciden() || cargando()">
      {{ cargando() ? 'Guardando…' : 'Crear contraseña' }}
    </button>
    <a routerLink="/login">Volver al inicio de sesión</a>
  </form></main>`,
  styles: [`.auth-page{min-height:80vh;display:grid;place-items:center;padding:1rem}.auth-card{width:min(100%,28rem);display:grid;gap:1rem;padding:2rem;border:1px solid #eaecf0;border-radius:.75rem;background:white}.auth-card h1,.auth-card p{margin:0}.auth-card label{display:grid;gap:.4rem;font-weight:600}.auth-card input{padding:.7rem;border:1px solid #d0d5dd;border-radius:.4rem;font:inherit}.auth-card button{padding:.75rem;border:0;border-radius:.4rem;background:#175cd3;color:white;font:inherit;cursor:pointer}.auth-card button:disabled{opacity:.55;cursor:default}.auth-card a{color:#175cd3}.error{color:#b42318}`] })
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
