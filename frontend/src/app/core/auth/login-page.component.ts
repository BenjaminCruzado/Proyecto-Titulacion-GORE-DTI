import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({ standalone: true, imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `<main class="auth-page"><form class="auth-card" [formGroup]="form" (ngSubmit)="ingresar()">
    <h1>Iniciar sesión</h1><p>Accede con tu correo institucional.</p>
    <label>Correo institucional<input type="email" formControlName="correo" autocomplete="username"></label>
    <label>Contraseña<input type="password" formControlName="password" autocomplete="current-password"></label>
    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    <button type="submit" [disabled]="form.invalid || cargando()">{{ cargando() ? 'Ingresando…' : 'Ingresar' }}</button>
    <a routerLink="/crear-password">Crear contraseña por primera vez</a>
  </form></main>`,
  styles: [`.auth-page{min-height:80vh;display:grid;place-items:center;padding:1rem}.auth-card{width:min(100%,26rem);display:grid;gap:1rem;padding:2rem;border:1px solid #eaecf0;border-radius:.75rem;background:white}.auth-card h1,.auth-card p{margin:0}.auth-card label{display:grid;gap:.4rem;font-weight:600}.auth-card input{padding:.7rem;border:1px solid #d0d5dd;border-radius:.4rem;font:inherit}.auth-card button{padding:.75rem;border:0;border-radius:.4rem;background:#175cd3;color:white;font:inherit;cursor:pointer}.auth-card a{color:#175cd3}.error{color:#b42318}`] })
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
