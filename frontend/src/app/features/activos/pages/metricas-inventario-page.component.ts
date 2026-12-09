import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivoApiService } from '../services/activo-api.service';
import { Dashboard } from '../models/activo.model';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';
import { MetricasBodega } from '../../bodega/models/bodega.model';

@Component({ selector: 'app-metricas-inventario', standalone: true, imports: [CommonModule], template: `
<main class="metrics-page">
  <header class="page-header"><div><p class="eyebrow"><span class="material-symbols-outlined" aria-hidden="true">analytics</span>Módulo 2</p><h1>Métricas de activos</h1></div></header>
  @if(error()){<p class="error" role="alert">No se pudieron cargar todas las métricas. Reintenta más tarde.</p>}
  <section class="dashboard-grid" aria-label="Dashboard de activos">
    <article class="panel bodega-panel">
      <header class="panel-heading bodega-heading"><h2><span class="material-symbols-outlined" aria-hidden="true">analytics</span>Bodega</h2></header>
      @if(bodega(); as d){
        <section class="section-group">
          <div class="warehouse-labels"><span>DTI</span><span>MAQUEHUE</span></div>
          <div class="warehouse-grid totals-grid">
            @for (ubicacion of ubicaciones; track ubicacion.name) {
              <div class="category-column">@for(categoria of categorias; track categoria.key){<div class="category-card"><span>{{categoria.label}}</span><strong>{{cantidadCategoria(d, ubicacion.name, categoria.key)}}</strong></div>}</div>
            }
          </div>
        </section>
        <section class="section-group">
          <h3 class="section-title">Tipo de activo</h3>
          <div class="warehouse-grid type-grid">
            @for(ubicacion of ubicaciones; track ubicacion.name){<div class="warehouse-items">
              @if(tiposUbicacion(d, ubicacion.name).length){<ul class="metric-list type-list">@for(tipo of tiposUbicacion(d, ubicacion.name); track tipo.nombre){<li><span>{{tipo.nombre}}</span><strong>{{tipo.cantidad}}</strong></li>}</ul>}
              @else{<p class="empty">Sin equipos en esta bodega.</p>}
            </div>}
          </div>
        </section>
        <section class="section-group">
          <h3 class="section-title">Marca</h3>
          <div class="warehouse-grid brand-location-grid">
            @for(ubicacion of ubicaciones; track ubicacion.name){<div class="warehouse-items brand-location">
              @for(categoria of categorias; track categoria.key){<section class="brand-category">
                <h4>{{categoria.label}}</h4>
                @if(marcasUbicacionCategoria(d, ubicacion.name, categoria.key).length){<ul class="metric-list brand-list">@for(marca of marcasUbicacionCategoria(d, ubicacion.name, categoria.key); track marca.nombre){<li><span [title]="marca.nombre">{{marca.nombre}}</span><strong>{{marca.cantidad}}</strong></li>}</ul>}
                @else{<p class="empty">Sin marcas registradas.</p>}
              </section>}
            </div>}
          </div>
        </section>
      }
    </article>
    <article class="panel stock-panel">
      <header class="panel-heading"><div><h2><span class="material-symbols-outlined" aria-hidden="true">devices</span>Stock operativo</h2></div></header>
      @if(stock(); as s){
        <section class="stock-categories" aria-label="Totales por categoría">
          <article class="stock-category-card principal"><span>Activos principales</span><strong>{{cantidadCategoriaStock(s, 'Principal')}}</strong></article>
          <article class="stock-category-card accesorio"><span>Accesorios</span><strong>{{cantidadCategoriaStock(s, 'Accesorio')}}</strong></article>
        </section>
        <section class="breakdown stock-types"><h3>Tipo de activo</h3>
          @if(s.porTipo.length){<ul class="brand-count-list">@for(tipo of s.porTipo;track tipo.tipoEquipo){<li><span [title]="tipo.tipoEquipo">{{tipo.tipoEquipo}}</span><strong>{{tipo.cantidad}}</strong></li>}</ul>}@else{<p class="empty">Sin unidades disponibles.</p>}
        </section>
        <section class="breakdown stock-brands"><h3>Marca</h3>
          @if(s.porMarca.length){<ul class="brand-count-list">@for(marca of s.porMarca;track marca.marca){<li><span [title]="marca.marca">{{marca.marca}}</span><strong>{{marca.cantidad}}</strong></li>}</ul>}
          @else{<p class="empty">Sin marcas registradas.</p>}
        </section>
      }
    </article>
  </section>
</main>`, styles: [`
.metrics-page{width:100%;max-width:1480px;margin:0 auto;padding:2rem clamp(1rem,3vw,2.5rem);color:var(--civic-ink)}
.page-header{display:flex;align-items:flex-end;justify-content:space-between;gap:1.5rem;margin:1.25rem 0 1rem}.eyebrow{display:flex;align-items:center;gap:.35rem;margin:0 0 .45rem;color:var(--civic-cobalt);font-size:.72rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h1{margin:0;color:var(--civic-navy);font-size:clamp(1.65rem,3vw,2.2rem);font-weight:700;letter-spacing:-.035em}
.dashboard-grid{display:grid;grid-template-columns:minmax(0,1fr);grid-template-areas:"stock" "bodega";gap:1.5rem}.stock-panel{grid-area:stock}.bodega-panel{grid-area:bodega}.panel{min-width:0;padding:1rem;border:1px solid var(--civic-border);border-radius:.8rem;background:#fff;box-shadow:0 1px 3px rgb(15 23 42 / 5%)}.panel-heading{display:flex;align-items:center;justify-content:space-between;margin-bottom:.9rem}.kicker{margin:0 0 .2rem;color:var(--civic-muted);font-size:.68rem;font-weight:700;letter-spacing:.08em;text-transform:uppercase}.panel-heading h2{display:flex;align-items:center;gap:.45rem;margin:0;color:var(--civic-navy);font-size:1.15rem}.panel-heading h2 .material-symbols-outlined{color:var(--civic-cobalt);font-size:1.2rem}
.warehouse-grid{display:grid;grid-template-columns:minmax(0,1fr);gap:.65rem}.bodega-heading{display:flex;align-items:center;gap:1rem}.bodega-heading h2{flex:none}.section-group{display:grid;gap:.55rem;margin-top:1rem}.section-title{margin:0;color:var(--civic-navy);font-size:.92rem;font-weight:700}.warehouse-labels{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));color:#526984;font-size:.75rem;font-weight:750;letter-spacing:.07em;text-align:center;text-transform:uppercase}.category-column{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.5rem}.category-card,.metric-list li{display:flex;min-width:0;min-height:0;align-items:center;justify-content:space-between;gap:.5rem;padding:.5rem .6rem;border:1px solid #e3eaf3;border-radius:.5rem;background:#f8fafc;color:#475467;font-size:.76rem}.category-card span,.metric-list li span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.category-card{font-weight:500}.category-card strong,.metric-list li strong{flex:none;color:var(--civic-navy);font-size:.76rem;font-variant-numeric:tabular-nums}.metric-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));max-height:10rem;gap:.45rem .55rem;overflow:auto;margin:0;padding:0;list-style:none;scrollbar-width:thin}.empty{margin:.3rem 0;color:var(--civic-muted);font-size:.78rem}.brand-location{display:grid;align-content:start;gap:.65rem}.brand-category{min-width:0;padding-top:.1rem}.brand-category h4{margin:0 0 .45rem;color:#34445c;font-size:.76rem;font-weight:650}.brand-category .metric-list{max-height:7rem}.type-list,.brand-list{grid-template-columns:minmax(0,1fr)}
.stock-categories{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.65rem;margin-top:.1rem}.stock-category-card{display:flex;min-width:0;align-items:center;justify-content:space-between;gap:.5rem;padding:.7rem .8rem;border:1px solid #d7e4f4;border-radius:.65rem;background:#f6f9fe}.stock-category-card span{color:#34445c;font-size:.76rem;font-weight:650}.stock-category-card strong{font-size:1.25rem;font-variant-numeric:tabular-nums}.stock-category-card.principal strong,.stock-category-card.accesorio strong{color:#1d4ed8}.stock-types,.stock-brands{margin-top:.9rem}.stock-types h3,.stock-brands h3{margin:0 0 .55rem;color:var(--civic-navy);font-size:.92rem;font-weight:700}.brand-count-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.45rem .6rem;max-height:10rem;overflow-y:auto;margin:0;padding:0;list-style:none;scrollbar-width:thin}.brand-count-list li{display:flex;min-width:0;align-items:center;justify-content:space-between;gap:.5rem;padding:.5rem .6rem;border:1px solid #e3eaf3;border-radius:.5rem;background:#f8fafc;color:#475467;font-size:.76rem}.brand-count-list li span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.brand-count-list li strong{flex:none;color:var(--civic-navy);font-variant-numeric:tabular-nums}.reading-note{display:flex;flex-wrap:wrap;gap:.35rem .65rem;margin-top:1rem;padding:.75rem .9rem;border:1px solid #e6ebf2;border-radius:.65rem;background:#f8fafc;color:#596b83;font-size:.76rem;line-height:1.45}.reading-note strong{color:#34445c}.error{color:var(--civic-error)}
@media(min-width:640px){.warehouse-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.type-list,.brand-list{grid-template-columns:repeat(2,minmax(0,1fr))}.brand-location-grid{align-items:start}}@media(max-width:639px){.metrics-page{padding:1.2rem 1rem}}@media(min-width:1024px){.dashboard-grid{grid-template-columns:repeat(2,minmax(0,1fr));grid-template-areas:"stock bodega"}}
`] })
export class MetricasInventarioPageComponent implements OnInit {
  private readonly activos = inject(ActivoApiService);
  private readonly bodegas = inject(BodegaApiService);
  private readonly destroyRef = inject(DestroyRef);
  readonly bodega = signal<MetricasBodega | null>(null);
  readonly stock = signal<Dashboard | null>(null);
  readonly error = signal(false);
  readonly ubicaciones = [{ name: 'Bodega DTI', label: 'DTI' }, { name: 'Bodega Maquehue', label: 'MAQUEHUE' }];
  readonly categorias = [{ key: 'Principal', label: 'Principal' }, { key: 'Accesorio', label: 'Accesorios' }];

  ngOnInit(): void {
    this.cargarBodega();
    this.activos.dashboard().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: value => this.stock.set(value), error: () => this.error.set(true) });
  }

  cantidadCategoriaStock(dashboard: Dashboard, categoria: 'Principal' | 'Accesorio'): number {
    return dashboard.porCategoria.find(item => item.categoria === categoria)?.cantidad ?? 0;
  }

  private cargarBodega(): void {
    this.bodegas.metricas().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => { this.bodega.set(value); this.error.set(false); },
      error: () => this.error.set(true),
    });
  }

  cantidadCategoria(metricas: MetricasBodega, ubicacion: string, categoria: string): number {
    return metricas.porUbicacionCategoria.find(item => item.ubicacion === ubicacion && item.categoria === categoria)?.cantidad ?? 0;
  }

  tiposUbicacion(metricas: MetricasBodega, ubicacion: string): { nombre: string; cantidad: number }[] {
    return metricas.porTipoUbicacion.filter(item => item.ubicacion === ubicacion);
  }

  marcasUbicacionCategoria(metricas: MetricasBodega, ubicacion: string, categoria: string): { nombre: string; cantidad: number }[] {
    return metricas.porMarcaUbicacionCategoria.filter(item => item.ubicacion === ubicacion && item.categoria === categoria);
  }
}
