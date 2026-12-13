import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { BaseChartDirective, provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { ChartData, ChartOptions } from 'chart.js';
import { Subscription } from 'rxjs';
import { SupportDashboard, SupportDashboardAverage, SupportDashboardDistribution } from '../models/support-dashboard.model';
import { SupportDashboardApiService } from '../services/support-dashboard-api.service';

type PeriodMode='MES_ACTUAL'|'POR_MES'|'TRIMESTRE'|'ANIO'|'PERSONALIZADO';
type DoughnutKey='category'|'priority';

@Component({
  selector:'app-support-dashboard-page',standalone:true,imports:[CommonModule,BaseChartDirective],
  providers:[provideCharts(withDefaultRegisterables())],templateUrl:'./support-dashboard-page.component.html',
  styleUrl:'./support-dashboard-page.component.scss'
})
export class SupportDashboardPageComponent implements OnInit,OnDestroy {
  private readonly api=inject(SupportDashboardApiService);
  private request?:Subscription;
  readonly mode=signal<PeriodMode>('MES_ACTUAL');
  readonly loading=signal(false);readonly error=signal('');readonly data=signal<SupportDashboard|null>(null);
  readonly today=santiagoToday();readonly selectedMonth=signal(this.today.slice(0,7));
  readonly customFrom=signal('');readonly customTo=signal('');
  readonly rangeError=signal('');
  readonly periodLabel=computed(()=>{const d=this.data();return d?`${formatDate(d.fechaDesde)} – ${formatDate(d.fechaHasta)}`:'';});

  readonly categoryData=signal<ChartData<'doughnut'>>({labels:[],datasets:[{data:[],backgroundColor:[]}]});
  readonly priorityData=signal<ChartData<'doughnut'>>({labels:[],datasets:[{data:[],backgroundColor:[]}]});
  readonly trendData=signal<ChartData<'line'>>({labels:[],datasets:[]});
  readonly workloadData=signal<ChartData<'bar'>>({labels:[],datasets:[]});
  readonly resolutionCategoryData=signal<ChartData<'bar'>>({labels:[],datasets:[]});
  readonly resolutionPriorityData=signal<ChartData<'bar'>>({labels:[],datasets:[]});
  readonly resolutionOwnerData=signal<ChartData<'bar'>>({labels:[],datasets:[]});

  readonly doughnutOptions:ChartOptions<'doughnut'>={responsive:true,maintainAspectRatio:false,plugins:{legend:{position:'bottom',labels:{usePointStyle:true,padding:18}},tooltip:{callbacks:{label:(ctx)=>{
    const values=ctx.dataset.data as number[];const sum=values.reduce((a,b)=>a+b,0);const value=Number(ctx.parsed);const pct=sum?value*100/sum:0;
    return ` ${ctx.label}: ${value} (${pct.toFixed(1)}%)`;
  }}}}};
  readonly lineOptions:ChartOptions<'line'>={responsive:true,maintainAspectRatio:false,interaction:{mode:'index',intersect:false},plugins:{legend:{position:'bottom',labels:{usePointStyle:true,padding:18}},tooltip:{callbacks:{label:(ctx)=>` ${ctx.dataset.label}: ${ctx.parsed.y}`}}},scales:{y:{beginAtZero:true,ticks:{precision:0}}}};
  readonly horizontalBarOptions:ChartOptions<'bar'>={responsive:true,maintainAspectRatio:false,indexAxis:'y',plugins:{legend:{display:false},tooltip:{callbacks:{label:(ctx)=>` ${ctx.parsed.x} tickets`}}},scales:{x:{beginAtZero:true,title:{display:true,text:'Tickets'},ticks:{precision:0}}}};
  readonly hoursOptions:ChartOptions<'bar'>={responsive:true,maintainAspectRatio:false,indexAxis:'y',plugins:{legend:{display:false},tooltip:{callbacks:{label:(ctx)=>` ${Number(ctx.parsed.x).toFixed(1)} horas promedio`}}},scales:{x:{beginAtZero:true,title:{display:true,text:'Horas'}}}};

  ngOnInit():void { this.applyMode('MES_ACTUAL'); }
  ngOnDestroy():void { this.request?.unsubscribe(); }

  selectMode(value:string):void {
    if(!['MES_ACTUAL','POR_MES','TRIMESTRE','ANIO','PERSONALIZADO'].includes(value))return;
    const mode=value as PeriodMode;this.mode.set(mode);this.rangeError.set('');
    if(mode==='MES_ACTUAL')this.applyRange(startOfMonth(this.today),this.today);
    else if(mode==='POR_MES')this.applySelectedMonth();
    else if(mode==='TRIMESTRE')this.applyRange(...lastCompletedQuarter(this.today));
    else if(mode==='ANIO')this.applyRange(`${this.today.slice(0,4)}-01-01`,this.today);
    else if(this.customFrom()&&this.customTo())this.applyCustomRange();
  }
  monthChanged(value:string):void {
    if(!value)return;this.selectedMonth.set(value);
    if(value>this.today.slice(0,7)){this.rangeError.set('Selecciona un mes que no sea posterior al actual.');return;}
    if(this.mode()==='POR_MES')this.applySelectedMonth();
  }
  customDateChanged(which:'from'|'to',value:string):void {
    if(which==='from')this.customFrom.set(value);else this.customTo.set(value);
    if(this.mode()==='PERSONALIZADO'&&this.customFrom()&&this.customTo())this.applyCustomRange();
  }
  private applyMode(mode:PeriodMode):void {this.mode.set(mode);this.applyRange(startOfMonth(this.today),this.today);}
  private applySelectedMonth():void {
    if(this.selectedMonth()>this.today.slice(0,7)){this.rangeError.set('Selecciona un mes que no sea posterior al actual.');return;}
    const [year,month]=this.selectedMonth().split('-').map(Number);
    this.applyRange(`${year}-${String(month).padStart(2,'0')}-01`,`${year}-${String(month).padStart(2,'0')}-${String(new Date(Date.UTC(year,month,0)).getUTCDate()).padStart(2,'0')}`);
  }
  private applyCustomRange():void {
    const from=this.customFrom(),to=this.customTo();
    if(from>to){this.rangeError.set('La fecha inicial no puede ser posterior a la fecha final.');return;}
    this.applyRange(from,to);
  }
  private applyRange(from:string,to:string):void {
    if(from>to){this.rangeError.set('La fecha inicial no puede ser posterior a la fecha final.');return;}
    this.rangeError.set('');this.loading.set(true);this.error.set('');this.request?.unsubscribe();
    this.request=this.api.dashboard(from,to).subscribe({next:value=>{this.data.set(value);this.updateCharts(value);this.loading.set(false);},error:()=>{this.error.set('No se pudieron cargar las métricas de Mesa de Soporte.');this.loading.set(false);}});
  }
  retry():void {const d=this.data();if(d)this.applyRange(d.fechaDesde,d.fechaHasta);else this.applyMode('MES_ACTUAL');}

  variation(current:number,previous:number):string {
    if(previous===0)return current>0?'Nuevo en este período':'Sin variación';
    const value=(current-previous)*100/previous;return `${value>0?'+':''}${value.toFixed(1)}% vs. período anterior`;
  }
  hours(value:number|null):string{return value===null?'—':`${value.toFixed(1)} h`;}
  missingOwnerAssignmentDates():number{return (this.data()?.tiempoPorResponsable??[]).reduce((total,row)=>total+row.ticketsSinFechaAsignacion,0);}
  tooltipValue(key:DoughnutKey,index:number):string {
    const rows=key==='category'?this.data()?.porCategoria??[]:this.data()?.porPrioridad??[];
    const row=rows[index];return row?`${row.nombre}: ${row.cantidad} (${row.porcentaje.toFixed(1)}%)`:'';
  }

  private updateCharts(value:SupportDashboard):void {
    const colors=['#0b5685','#2563a6','#4f7fb3','#6e9bc5','#86b7c8','#25a36f','#e0a33a','#8d78b8','#dc7657','#607d8b'];
    this.categoryData.set({labels:value.porCategoria.map(r=>r.nombre),datasets:[{data:value.porCategoria.map(r=>r.cantidad),backgroundColor:colorList(value.porCategoria.length,colors),borderColor:'#fff',borderWidth:3,hoverOffset:8}]});
    const priorityRows=swapPriorityPositions(value.porPrioridad);
    this.priorityData.set({labels:priorityRows.map(r=>displayPriority(r.nombre)),datasets:[{data:priorityRows.map(r=>r.cantidad),backgroundColor:priorityRows.map(r=>priorityColor(r.nombre)),borderColor:'#fff',borderWidth:3,hoverOffset:8}]});
    this.trendData.set({labels:value.evolucion.map(r=>formatDate(r.periodo)),datasets:[
      {label:'Tickets creados',data:value.evolucion.map(r=>r.solicitudesCreadas),borderColor:'#0b5685',backgroundColor:'rgba(11,86,133,.12)',fill:true,tension:.3,pointRadius:2},
      {label:'Tickets resueltos',data:value.evolucion.map(r=>r.solicitudesResueltas),borderColor:'#25a36f',backgroundColor:'rgba(37,163,111,.08)',fill:false,tension:.3,pointRadius:2},
      {label:'Correos descartados',data:value.evolucion.map(r=>r.correosDescartados),borderColor:'#64748b',backgroundColor:'rgba(100,116,139,.1)',fill:false,tension:.3,pointRadius:2,borderDash:[5,3]}
    ]});
    const workload=value.cargaActualPorTecnico.filter(row=>row.nombre!=='Sin asignación');
    this.workloadData.set({labels:workload.map(r=>r.nombre),datasets:[{label:'Tickets en carga actual',data:workload.map(r=>r.ticketsActivos),
      backgroundColor:workload.map(r=>r.tipo==='SIN_TECNICO'?'#c34444':'#3279a8'),borderRadius:5,barThickness:18}]});
    this.resolutionCategoryData.set(averageChart(value.tiempoPorCategoria,colors));
    const priorityAverages=value.tiempoPorPrioridad;
    this.resolutionPriorityData.set({labels:priorityAverages.map(r=>displayPriority(r.nombre)),datasets:[{label:'Horas promedio',data:priorityAverages.map(r=>r.horasPromedio??0),backgroundColor:priorityAverages.map(r=>priorityColor(r.nombre)),borderRadius:5,barThickness:18}]});
    this.resolutionOwnerData.set(averageChart(value.tiempoPorResponsable,colors));
  }
}

function averageChart(rows:SupportDashboardAverage[],colors:string[]):ChartData<'bar'> {
  return {labels:rows.map(r=>r.nombre),datasets:[{label:'Horas promedio',data:rows.map(r=>r.horasPromedio??0),backgroundColor:colorList(rows.length,colors),borderRadius:5,barThickness:18}]};
}
function colorList(count:number,colors:string[]):string[]{return Array.from({length:count},(_,i)=>colors[i%colors.length]);}
function priorityColor(value:string):string {
  switch(value.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('es')) {
    case 'baja':return '#20a36a';
    case 'media':return '#f2c94c';
    case 'alta':return '#f39a24';
    case 'critica':return '#d14343';
    default:return '#8aa0b5';
  }
}
function swapPriorityPositions<T extends {nombre:string}>(rows:T[]):T[] {
  const ordered=[...rows];
  const alta=ordered.findIndex(row=>priorityKey(row.nombre)==='alta');
  const critica=ordered.findIndex(row=>priorityKey(row.nombre)==='critica');
  if(alta>=0&&critica>=0)[ordered[alta],ordered[critica]]=[ordered[critica],ordered[alta]];
  return ordered;
}
function priorityKey(value:string):string{return value.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('es');}
function santiagoToday():string {
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'America/Santiago',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
  const value=(type:Intl.DateTimeFormatPartTypes)=>parts.find(part=>part.type===type)?.value??'';
  return `${value('year')}-${value('month')}-${value('day')}`;
}
function startOfMonth(date:string):string{return `${date.slice(0,7)}-01`;}
function lastCompletedQuarter(today:string):[string,string]{
  const [year,month]=today.split('-').map(Number);const currentStartMonth=Math.floor((month-1)/3)*3;
  const start=new Date(Date.UTC(year,currentStartMonth-3,1));const end=new Date(Date.UTC(year,currentStartMonth,0));
  return [start.toISOString().slice(0,10),end.toISOString().slice(0,10)];
}
function formatDate(value:string):string {
  const [year,month,day]=value.slice(0,10).split('-');return `${day}/${month}/${year}`;
}
function displayPriority(value:string):string{return value==='Critica'?'Crítica':value;}
