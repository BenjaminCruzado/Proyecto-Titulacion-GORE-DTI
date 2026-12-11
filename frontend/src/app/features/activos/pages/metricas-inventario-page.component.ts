import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BaseChartDirective, provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { ChartData, ChartOptions } from 'chart.js';
import { finalize } from 'rxjs';
import { ActivoApiService } from '../services/activo-api.service';
import { Dashboard } from '../models/activo.model';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';
import { Conteo, MetricasBodega } from '../../bodega/models/bodega.model';

interface DatoGrafico { nombre: string; cantidad: number; }

@Component({
  selector: 'app-metricas-inventario',
  standalone: true,
  imports: [CommonModule, BaseChartDirective],
  providers: [provideCharts(withDefaultRegisterables())],
  template: `
<main class="dashboard-page">
  <header class="dashboard-header">
    <div class="title-block">
      <p class="eyebrow">Módulo 2 · Inventario</p>
      <h1>Métricas de activos</h1>
      <p class="subtitle">Resumen del stock operativo y distribución de activos por ubicación.</p>
    </div>
    <div class="dashboard-context"><span class="material-symbols-outlined" aria-hidden="true">analytics</span><div><small>Vista general</small><strong>Stock y bodegas</strong></div></div>
  </header>

  @if(cargando()){<div class="loading-state" role="status"><span class="spinner" aria-hidden="true"></span>Cargando métricas de activos…</div>}
  @if(error()){<section class="error-state" role="alert"><span class="material-symbols-outlined" aria-hidden="true">cloud_off</span><div><strong>No se pudieron cargar todas las métricas</strong><p>Reintenta más tarde.</p></div></section>}

  @if(stock(); as s){
    <section class="kpi-grid" aria-label="Indicadores de stock operativo">
      <article class="kpi-card total"><div class="kpi-icon"><span class="material-symbols-outlined" aria-hidden="true">inventory_2</span></div><div class="kpi-label">Activos en stock operativo</div><strong class="kpi-value">{{s.totalStock}}</strong><p class="kpi-note">Total disponible en el stock operativo.</p></article>
      @for(categoria of categoriasStock(s).slice(0, 3); track categoria.nombre){
        <article class="kpi-card" [class.accent-1]="$index % 5 === 0" [class.accent-2]="$index % 5 === 1" [class.accent-3]="$index % 5 === 2" [class.accent-4]="$index % 5 === 3" [class.accent-5]="$index % 5 === 4">
          <div class="kpi-icon"><span class="material-symbols-outlined" aria-hidden="true">devices_other</span></div><div class="kpi-label">{{categoria.nombre}}</div><strong class="kpi-value">{{categoria.cantidad}}</strong><p class="kpi-note">Activos de esta categoría.</p>
        </article>
      }
      @if(categoriasStock(s).length > 3){<p class="kpi-footnote">Las demás categorías están disponibles en el desglose.</p>}
    </section>

    <section class="section-block" aria-label="Distribución del stock operativo">
      <header class="section-heading"><div><p class="chart-kicker">Stock operativo</p><h2>Distribución del inventario</h2><p>Desglose por tipo de activo y marca.</p></div></header>
      <div class="chart-grid">
        <article class="chart-card"><header><div><p class="chart-kicker">Composición</p><h3>Categoría de activo</h3><p>Unidades agrupadas por categoría.</p></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">donut_small</span></header>
          @if(categoriasStock(s).length){
            @if(usarDona(categoriasStock(s))) { <div class="chart-wrap doughnut"><canvas baseChart type="doughnut" [data]="doughnutData(categoriasStock(s))" [options]="doughnutOptions" aria-label="Distribución del stock por categoría"></canvas></div> }
            @else { <div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="categoriasStock(s).length"><canvas baseChart type="bar" [data]="barData(categoriasStock(s))" [options]="barOptions" aria-label="Distribución del stock por categoría"></canvas></div></div> }
          } @else { <div class="chart-empty">Sin categorías registradas.</div> }
        </article>
        <article class="chart-card"><header><div><p class="chart-kicker">Composición</p><h3>Tipo de activo</h3><p>Unidades agrupadas por tipo.</p></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">category</span></header>
          @if(tiposStock(s).length){
            @if(usarDona(tiposStock(s))) { <div class="chart-wrap doughnut"><canvas baseChart type="doughnut" [data]="doughnutData(tiposStock(s))" [options]="doughnutOptions" aria-label="Distribución del stock por tipo de activo"></canvas></div> }
            @else { <div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="tiposStock(s).length"><canvas baseChart type="bar" [data]="barData(tiposStock(s))" [options]="barOptions" aria-label="Distribución del stock por tipo de activo"></canvas></div></div> }
          } @else { <div class="chart-empty">Sin unidades disponibles.</div> }
        </article>
        <article class="chart-card"><header><div><p class="chart-kicker">Composición</p><h3>Marca</h3><p>Unidades registradas por marca.</p></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">sell</span></header>
          @if(s.porMarca.length){<div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="s.porMarca.length"><canvas baseChart type="bar" [data]="barData(s.porMarca.map(row => ({nombre: row.marca, cantidad: row.cantidad})) )" [options]="barOptions" aria-label="Distribución del stock por marca"></canvas></div></div>}
          @else { <div class="chart-empty">Sin marcas registradas.</div> }
        </article>
      </div>
    </section>
  } @else if(!cargando() && !error()) {
    <section class="chart-empty page-empty">No hay datos de stock operativo.</section>
  }

  @if(bodega(); as b){
    <section class="section-block warehouse-section" aria-label="Análisis de bodegas">
      <header class="section-heading"><div><p class="chart-kicker">Bodega</p><h2>Inventario por ubicación</h2><p>Comparación de categorías, tipos y marcas en cada ubicación registrada.</p></div><span class="section-icon material-symbols-outlined" aria-hidden="true">warehouse</span></header>
      @if(ubicacionesBodega(b).length){
        <div class="location-grid">
          @for(ubicacion of ubicacionesBodega(b); track ubicacion.nombre){
            <article class="location-card">
              <header class="location-heading"><div><p class="chart-kicker">Ubicación</p><h3>{{ubicacion.nombre}}</h3></div><span class="location-total"><strong>{{ubicacion.cantidad}}</strong><small>activos</small></span></header>
              <section class="location-kpis" [attr.aria-label]="'Activos por categoría en ' + ubicacion.nombre">
                @for(categoria of categoriasUbicacion(b, ubicacion.nombre).slice(0, 3); track categoria.nombre){<article><span>{{categoria.nombre}}</span><strong>{{categoria.cantidad}}</strong></article>}
                @if(categoriasBodega(b).length === 0){<p class="empty-inline">Sin categorías registradas.</p>}
                @if(categoriasUbicacion(b, ubicacion.nombre).length > 3){<p class="kpi-footnote">Las demás categorías están en el desglose.</p>}
              </section>
              <div class="location-chart-grid">
                <article class="chart-card compact-chart"><header><div><p class="chart-kicker">{{ubicacion.nombre}}</p><h4>Categoría de activo</h4></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">donut_small</span></header>
                  @if(categoriasUbicacion(b, ubicacion.nombre).length){
                    @if(usarDona(categoriasUbicacion(b, ubicacion.nombre))) { <div class="chart-wrap doughnut"><canvas baseChart type="doughnut" [data]="doughnutData(categoriasUbicacion(b, ubicacion.nombre))" [options]="doughnutOptions" [attr.aria-label]="'Categorías de activos en ' + ubicacion.nombre"></canvas></div> }
                    @else { <div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="categoriasUbicacion(b, ubicacion.nombre).length"><canvas baseChart type="bar" [data]="barData(categoriasUbicacion(b, ubicacion.nombre))" [options]="barOptions" [attr.aria-label]="'Categorías de activos en ' + ubicacion.nombre"></canvas></div></div> }
                  } @else { <div class="chart-empty compact-empty">Sin datos por categoría.</div> }
                </article>
                <article class="chart-card compact-chart"><header><div><p class="chart-kicker">{{ubicacion.nombre}}</p><h4>Tipo de activo</h4></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">category</span></header>
                  @if(tiposUbicacion(b, ubicacion.nombre).length){
                    @if(usarDona(tiposUbicacion(b, ubicacion.nombre))) { <div class="chart-wrap doughnut"><canvas baseChart type="doughnut" [data]="doughnutData(tiposUbicacion(b, ubicacion.nombre))" [options]="doughnutOptions" [attr.aria-label]="'Tipos de activo en ' + ubicacion.nombre"></canvas></div> }
                    @else { <div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="tiposUbicacion(b, ubicacion.nombre).length"><canvas baseChart type="bar" [data]="barData(tiposUbicacion(b, ubicacion.nombre))" [options]="barOptions" [attr.aria-label]="'Tipos de activo en ' + ubicacion.nombre"></canvas></div></div> }
                  } @else { <div class="chart-empty compact-empty">Sin equipos en esta bodega.</div> }
                </article>
                @for(categoria of categoriasBodega(b); track categoria){
                  <article class="chart-card compact-chart"><header><div><p class="chart-kicker">{{categoria}}</p><h4>Marca</h4></div><span class="material-symbols-outlined chart-icon" aria-hidden="true">sell</span></header>
                    @if(marcasUbicacionCategoria(b, ubicacion.nombre, categoria).length){<div class="chart-scroll"><div class="chart-wrap bars" [style.--chart-count]="marcasUbicacionCategoria(b, ubicacion.nombre, categoria).length"><canvas baseChart type="bar" [data]="barData(marcasUbicacionCategoria(b, ubicacion.nombre, categoria))" [options]="barOptions" [attr.aria-label]="'Marcas de ' + categoria + ' en ' + ubicacion.nombre"></canvas></div></div>}
                    @else { <div class="chart-empty compact-empty">Sin marcas registradas.</div> }
                  </article>
                }
              </div>
            </article>
          }
        </div>
      } @else { <div class="chart-empty">Sin activos registrados en bodegas.</div> }
    </section>
  } @else if(!cargando() && !error()) {
    <section class="chart-empty page-empty">No hay datos de bodegas.</section>
  }
</main>`,
  styles: [`
.dashboard-page{width:100%;max-width:1480px;margin:0 auto;padding:1.65rem 2rem 2.5rem;color:var(--civic-ink)}
.dashboard-header{display:flex;justify-content:space-between;align-items:center;gap:1.5rem;margin:.2rem 0 1.2rem;padding:1.25rem 1.5rem;border:1px solid var(--civic-border);border-top:5px solid var(--civic-cobalt);border-radius:.8rem;background:#fff;box-shadow:0 2px 8px rgb(16 24 40 / 5%)}
.eyebrow{margin:0 0 .35rem;color:var(--civic-cobalt);font-size:.72rem;font-weight:750;letter-spacing:.1em;text-transform:uppercase}.title-block h1{margin:0;color:var(--civic-navy);font-size:clamp(1.45rem,2.5vw,2rem);letter-spacing:-.025em}.subtitle{margin:.35rem 0 0;color:var(--civic-muted);font-size:.92rem}.dashboard-context{display:flex;align-items:center;gap:.7rem;flex:none;padding:.7rem .9rem;border:1px solid #d9e5f0;border-radius:.65rem;background:#f7fafe;color:var(--civic-cobalt)}.dashboard-context>.material-symbols-outlined{font-size:1.5rem}.dashboard-context div{display:grid;gap:.15rem}.dashboard-context small{color:var(--civic-muted);font-size:.7rem}.dashboard-context strong{color:var(--civic-navy);font-size:.88rem}
.loading-state{display:flex;align-items:center;gap:.6rem;margin:.7rem 0;padding:.75rem 1rem;border:1px solid #d7e7f2;border-radius:.55rem;background:#f5fafe;color:var(--civic-cobalt);font-size:.85rem}.spinner{width:1rem;height:1rem;border:2px solid #b7cedf;border-top-color:var(--civic-cobalt);border-radius:50%;animation:spin .8s linear infinite}@keyframes spin{to{transform:rotate(360deg)}}.error-state{display:flex;align-items:center;gap:.8rem;margin:.7rem 0;padding:.9rem 1rem;border:1px solid #fecaca;border-radius:.6rem;background:var(--civic-error-bg);color:var(--civic-error)}.error-state>.material-symbols-outlined{font-size:1.5rem}.error-state p{margin:.2rem 0 0;font-size:.82rem}
.kpi-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,190px),1fr));gap:.8rem;margin-bottom:1.1rem}.kpi-card{position:relative;min-width:0;min-height:136px;padding:1rem 1.05rem;border:1px solid var(--civic-border);border-radius:.75rem;background:#fff;box-shadow:0 2px 5px rgb(16 24 40 / 3%)}.kpi-icon{display:grid;place-items:center;width:2.15rem;height:2.15rem;margin-bottom:.65rem;border-radius:.6rem;background:#eaf3fa;color:var(--civic-cobalt)}.kpi-icon span{font-size:1.2rem}.kpi-label{color:var(--civic-muted);font-size:.78rem;font-weight:650}.kpi-value{display:block;margin:.12rem 0;color:var(--civic-navy);font-size:1.8rem;line-height:1.2;font-weight:750;letter-spacing:-.03em;font-variant-numeric:tabular-nums}.kpi-note{margin:.2rem 0 0;color:var(--civic-muted);font-size:.72rem}.kpi-footnote{grid-column:1/-1;margin:-.35rem 0 0;color:var(--civic-muted);font-size:.7rem}.kpi-card.total{border-color:#a9c9dd;border-top:4px solid var(--civic-cobalt);background:#f4f9fd}.kpi-card.accent-1 .kpi-icon{background:#e4f0f8;color:#0b5685}.kpi-card.accent-2 .kpi-icon{background:#e8f7ef;color:#25804d}.kpi-card.accent-3 .kpi-icon{background:#fff5e5;color:#a36508}.kpi-card.accent-4 .kpi-icon{background:#f1edfa;color:#7558a6}.kpi-card.accent-5 .kpi-icon{background:#fcebe7;color:#b6523c}
.section-block{margin-top:1.15rem}.section-heading{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin-bottom:.7rem;padding:.15rem .1rem}.section-heading h2{margin:0;color:var(--civic-navy);font-size:1.12rem;letter-spacing:-.015em}.section-heading>div>p:last-child{margin:.25rem 0 0;color:var(--civic-muted);font-size:.78rem}.section-icon{color:#7892aa;font-size:1.5rem}.chart-kicker{margin:0 0 .2rem;color:var(--civic-cobalt);font-size:.65rem;font-weight:750;letter-spacing:.09em;text-transform:uppercase}.chart-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.85rem}.chart-card{min-width:0;padding:1rem 1.1rem .9rem;border:1px solid var(--civic-border);border-radius:.75rem;background:#fff;box-shadow:0 2px 5px rgb(16 24 40 / 3%)}.chart-card>header{display:flex;justify-content:space-between;align-items:flex-start;gap:.8rem}.chart-card h3,.chart-card h4{margin:0;color:var(--civic-navy);font-size:1rem;letter-spacing:-.01em}.chart-card h4{font-size:.9rem}.chart-card header p:not(.chart-kicker){margin:.25rem 0 0;color:var(--civic-muted);font-size:.75rem;line-height:1.45}.chart-icon{flex:none;color:#7892aa;font-size:1.3rem}.chart-wrap{position:relative;width:100%;height:275px;margin-top:.7rem}.chart-wrap.doughnut{height:255px}.chart-wrap.bars{height:max(190px,calc(var(--chart-count,6)*31px));min-height:190px}.chart-scroll{max-height:400px;margin-top:.45rem;overflow:auto;scrollbar-width:thin}.chart-scroll .chart-wrap{margin-top:0}.chart-empty{display:grid;place-items:center;min-height:190px;margin-top:.65rem;padding:1rem;border:1px dashed #d8e1ec;border-radius:.55rem;background:#fafbfd;color:var(--civic-muted);font-size:.85rem;text-align:center}.page-empty{margin-top:1rem}.warehouse-section{padding-top:.2rem}.location-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,390px),1fr));align-items:start;gap:.85rem}.location-card{min-width:0;padding:1rem;border:1px solid var(--civic-border);border-radius:.8rem;background:#f9fbfd;box-shadow:0 2px 5px rgb(16 24 40 / 3%)}.location-heading{display:flex;justify-content:space-between;align-items:center;gap:.7rem;padding-bottom:.75rem;border-bottom:1px solid var(--civic-border)}.location-heading h3{margin:0;color:var(--civic-navy);font-size:1.05rem}.location-total{display:grid;justify-items:end;color:var(--civic-cobalt)}.location-total strong{font-size:1.35rem;line-height:1.1;font-variant-numeric:tabular-nums}.location-total small{color:var(--civic-muted);font-size:.68rem}.location-kpis{display:grid;grid-template-columns:repeat(auto-fit,minmax(120px,1fr));gap:.45rem;margin:.75rem 0}.location-kpis article{display:flex;align-items:center;justify-content:space-between;gap:.5rem;padding:.55rem .65rem;border:1px solid #dfe7ef;border-radius:.5rem;background:#fff;color:#475467;font-size:.75rem}.location-kpis article span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.location-kpis article strong{flex:none;color:var(--civic-navy);font-size:.84rem;font-variant-numeric:tabular-nums}.empty-inline{margin:.3rem 0;color:var(--civic-muted);font-size:.78rem}.location-chart-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,260px),1fr));gap:.65rem}.compact-chart{padding:.8rem}.compact-chart .chart-wrap.doughnut{height:225px}.compact-chart .chart-wrap.bars{height:max(180px,calc(var(--chart-count,5)*29px));min-height:180px}.compact-empty{min-height:130px;font-size:.78rem}
@media(max-width:1050px){.dashboard-page{padding:1.2rem 1.25rem 2rem}}@media(max-width:700px){.dashboard-page{padding:.8rem .7rem 1.5rem}.dashboard-header{align-items:flex-start;flex-direction:column;padding:1rem}.dashboard-context{width:100%;box-sizing:border-box}.chart-grid{grid-template-columns:minmax(0,1fr);gap:.65rem}.chart-card{padding:.8rem}.chart-wrap,.chart-wrap.doughnut{height:245px}.location-grid{grid-template-columns:minmax(0,1fr)}.location-chart-grid{grid-template-columns:minmax(0,1fr)}}
`],
})
export class MetricasInventarioPageComponent implements OnInit {
  private readonly activos = inject(ActivoApiService);
  private readonly bodegas = inject(BodegaApiService);
  private readonly destroyRef = inject(DestroyRef);
  private pendientes = 2;
  readonly bodega = signal<MetricasBodega | null>(null);
  readonly stock = signal<Dashboard | null>(null);
  readonly error = signal(false);
  readonly cargando = signal(true);

  readonly doughnutOptions: ChartOptions<'doughnut'> = {
    responsive: true, maintainAspectRatio: false, cutout: '64%',
    plugins: { legend: { position: 'bottom', labels: { usePointStyle: true, padding: 16, boxWidth: 8 } }, tooltip: { callbacks: { label: context => {
      const values = context.dataset.data as number[]; const total = values.reduce((sum, value) => sum + value, 0);
      const value = Number(context.parsed); return ` ${context.label}: ${value} (${total ? (value * 100 / total).toFixed(1) : '0.0'}%)`;
    } } } },
  };
  readonly barOptions: ChartOptions<'bar'> = {
    responsive: true, maintainAspectRatio: false, indexAxis: 'y',
    plugins: { legend: { display: false }, tooltip: { callbacks: { label: context => ` ${context.parsed.x} activos` } } },
    scales: { x: { beginAtZero: true, ticks: { precision: 0, color: '#607087' }, grid: { color: '#edf1f5' } }, y: { ticks: { color: '#34445c', autoSkip: false }, grid: { display: false } } },
  };

  ngOnInit(): void {
    this.cargarBodega();
    this.activos.dashboard().pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.terminarCarga()))
      .subscribe({ next: value => this.stock.set(value), error: () => this.error.set(true) });
  }

  private cargarBodega(): void {
    this.bodegas.metricas().pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.terminarCarga()))
      .subscribe({ next: value => this.bodega.set(value), error: () => this.error.set(true) });
  }

  private terminarCarga(): void { this.pendientes--; if (this.pendientes === 0) this.cargando.set(false); }

  categoriasStock(dashboard: Dashboard): DatoGrafico[] {
    return dashboard.porCategoria.map(row => ({ nombre: row.categoria, cantidad: row.cantidad })).sort(byQuantity);
  }

  tiposStock(dashboard: Dashboard): DatoGrafico[] {
    return dashboard.porTipo.map(row => ({ nombre: row.tipoEquipo, cantidad: row.cantidad })).sort(byQuantity);
  }

  ubicacionesBodega(metricas: MetricasBodega): Conteo[] {
    const names = new Set<string>([
      ...metricas.porUbicacion.map(row => row.nombre),
      ...metricas.porUbicacionCategoria.map(row => row.ubicacion),
      ...metricas.porTipoUbicacion.map(row => row.ubicacion),
      ...metricas.porMarcaUbicacionCategoria.map(row => row.ubicacion),
    ]);
    return Array.from(names, nombre => ({ nombre, cantidad: metricas.porUbicacion.find(row => row.nombre === nombre)?.cantidad ?? 0 }))
      .sort(byQuantity);
  }

  categoriasBodega(metricas: MetricasBodega): string[] {
    return Array.from(new Set([
      ...metricas.porCategoria.map(row => row.nombre),
      ...metricas.porUbicacionCategoria.map(row => row.categoria),
      ...metricas.porMarcaUbicacionCategoria.map(row => row.categoria),
    ]));
  }

  cantidadCategoria(metricas: MetricasBodega, ubicacion: string, categoria: string): number {
    return metricas.porUbicacionCategoria.find(row => row.ubicacion === ubicacion && row.categoria === categoria)?.cantidad ?? 0;
  }

  categoriasUbicacion(metricas: MetricasBodega, ubicacion: string): DatoGrafico[] {
    return this.categoriasBodega(metricas).map(nombre => ({ nombre, cantidad: this.cantidadCategoria(metricas, ubicacion, nombre) }))
      .filter(row => row.cantidad > 0).sort(byQuantity);
  }

  tiposUbicacion(metricas: MetricasBodega, ubicacion: string): DatoGrafico[] {
    return metricas.porTipoUbicacion.filter(row => row.ubicacion === ubicacion)
      .map(row => ({ nombre: row.nombre, cantidad: row.cantidad })).sort(byQuantity);
  }

  marcasUbicacionCategoria(metricas: MetricasBodega, ubicacion: string, categoria: string): DatoGrafico[] {
    return metricas.porMarcaUbicacionCategoria.filter(row => row.ubicacion === ubicacion && row.categoria === categoria)
      .map(row => ({ nombre: row.nombre, cantidad: row.cantidad })).sort(byQuantity);
  }

  usarDona(rows: DatoGrafico[]): boolean { return rows.length > 1 && rows.length <= 4; }

  doughnutData(rows: DatoGrafico[]): ChartData<'doughnut'> {
    return { labels: rows.map(row => row.nombre), datasets: [{ data: rows.map(row => row.cantidad), backgroundColor: colorList(rows.length), borderColor: '#fff', borderWidth: 3, hoverOffset: 7 }] };
  }

  barData(rows: DatoGrafico[]): ChartData<'bar'> {
    const sorted = [...rows].sort(byQuantity);
    return { labels: sorted.map(row => row.nombre), datasets: [{ data: sorted.map(row => row.cantidad), backgroundColor: colorList(sorted.length), borderRadius: 5, barThickness: 18 }] };
  }
}

function byQuantity(a: DatoGrafico | Conteo, b: DatoGrafico | Conteo): number {
  return b.cantidad - a.cantidad || a.nombre.localeCompare(b.nombre);
}

function colorList(count: number): string[] {
  const colors = ['#0b5685', '#2563a6', '#4f7fb3', '#6e9bc5', '#86b7c8', '#25a36f', '#e0a33a', '#8d78b8', '#dc7657', '#607d8b'];
  return Array.from({ length: count }, (_, index) => colors[index % colors.length]);
}
