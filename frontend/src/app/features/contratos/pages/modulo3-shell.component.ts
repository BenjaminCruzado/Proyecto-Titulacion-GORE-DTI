import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-modulo3-shell', standalone: true, imports: [RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <section class="m3-shell">
      <header class="m3-heading"><div><p class="eyebrow">Módulo 3 · Gestión institucional</p><h1>Contratos y Licitaciones</h1><p>Administra procesos, contratos, garantías y alertas del área DTI.</p></div></header>
      <nav class="m3-tabs" aria-label="Secciones de Contratos y Licitaciones">
        <a routerLink="expedientes" routerLinkActive="active">Expedientes</a>
        <a routerLink="licitaciones" routerLinkActive="active">Licitaciones</a>
        <a routerLink="contratos" routerLinkActive="active">Contratos</a>
        <a routerLink="alertas" routerLinkActive="active">Alertas</a>
      </nav>
      <router-outlet />
    </section>
  `,
  styles: [`
    .m3-shell{max-width:1400px;margin:0 auto;padding:1.5rem clamp(1rem,3vw,2.5rem) 3rem}.m3-heading{display:flex;justify-content:space-between;align-items:center;margin-bottom:1.4rem}.eyebrow{color:#5b6d86;text-transform:uppercase;letter-spacing:.08em;font-size:.72rem;font-weight:700;margin:0 0 .45rem}.m3-heading h1{font-size:clamp(1.6rem,3vw,2.25rem);color:#132743;margin:0}.m3-heading p:last-child{color:#5b6d86;margin:.45rem 0 0}.m3-tabs{display:flex;gap:.4rem;border-bottom:1px solid #dbe3ed;margin-bottom:1.35rem;overflow:auto}.m3-tabs a{padding:.8rem 1rem;color:#52627a;text-decoration:none;border-bottom:3px solid transparent;white-space:nowrap;font-weight:600}.m3-tabs a.active{color:#145c9e;border-color:#1874ba}
  `],
})
export class Modulo3ShellComponent {}
