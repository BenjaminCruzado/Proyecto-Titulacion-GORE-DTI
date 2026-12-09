import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-modulo3-shell', standalone: true, imports: [RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <section class="m3-shell">
      <header class="m3-heading"><div><p class="eyebrow"><span class="material-symbols-outlined" aria-hidden="true">folder_shared</span>Módulo 3</p><h1>Contratos y licitaciones</h1></div></header>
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
    .m3-shell{width:100%;max-width:1480px;margin:0 auto;padding:2rem clamp(1rem,3vw,2.5rem) 3rem;color:var(--civic-ink)}.m3-heading{display:flex;justify-content:space-between;align-items:flex-end;gap:1.5rem;margin:1.25rem 0 1.5rem}.eyebrow{display:flex;align-items:center;gap:.35rem;color:var(--civic-cobalt);text-transform:uppercase;letter-spacing:.1em;font-size:.72rem;font-weight:700;margin:0 0 .45rem}.m3-heading h1{font-size:clamp(1.65rem,3vw,2.2rem);font-weight:700;letter-spacing:-.035em;color:var(--civic-navy);margin:0}.m3-heading .material-symbols-outlined{font-size:1.15rem}.m3-tabs{display:flex;gap:.4rem;border-bottom:1px solid #dbe3ed;margin-bottom:1.35rem;overflow:auto}.m3-tabs a{padding:.8rem 1rem;color:#52627a;text-decoration:none;border-bottom:3px solid transparent;white-space:nowrap;font-weight:600}.m3-tabs a.active{color:#145c9e;border-color:#1874ba}
  `],
})
export class Modulo3ShellComponent {}

