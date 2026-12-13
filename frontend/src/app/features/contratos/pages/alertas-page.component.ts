import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Alerta, Modulo3ApiService, Pagina } from '../services/modulo3-api.service';

@Component({selector:'app-modulo3-alertas-page',standalone:true,imports:[FormsModule],templateUrl:'./alertas-page.component.html',styleUrls:['./modulo3-pages.scss']})
export class AlertasPageComponent implements OnInit{
  readonly page=signal<Pagina<Alerta>|null>(null);readonly rows=signal<Alerta[]>([]);readonly busy=signal(false);readonly saving=signal(false);readonly error=signal('');readonly notice=signal('');readonly pageNo=signal(0);readonly totalActive=signal(0);
  category='';type='';status='ACTIVA';days=0;configLoaded=false;
  private readonly manualOnly:boolean;
  constructor(private readonly api:Modulo3ApiService,private readonly router:Router,route:ActivatedRoute){this.manualOnly=!!route.snapshot.data['manualOnly'];}
  ngOnInit():void{this.api.configuracionAlertas().subscribe({next:c=>{this.days=c.diasAnticipacionCierreLicitacion;this.configLoaded=true;},error:e=>this.error.set(this.message(e,'No se pudo cargar la configuración.'))});this.cargar();}
  cargar():void{this.busy.set(true);this.error.set('');this.api.alertas({categoria:this.category||undefined,tipo:this.type||undefined,estado:this.status||undefined,page:this.pageNo(),size:20}).subscribe({next:r=>{this.page.set(r);this.rows.set(r.contenido);this.busy.set(false);if(this.status==='ACTIVA')this.totalActive.set(r.totalElementos);},error:e=>{this.busy.set(false);this.error.set(this.message(e,'No se pudieron cargar las alertas.'));}});}
  buscar():void{this.pageNo.set(0);this.cargar();}cambiarPagina(n:number):void{const next=this.pageNo()+n;if(next<0||next>=(this.page()?.totalPaginas??1))return;this.pageNo.set(next);this.cargar();}
  guardarConfig():void{if(!Number.isInteger(this.days)||this.days<0||this.days>365){this.error.set('La anticipación debe estar entre 0 y 365 días.');return;}this.saving.set(true);this.api.actualizarConfiguracion(this.days).subscribe({next:r=>{this.days=r.diasAnticipacionCierreLicitacion;this.saving.set(false);this.notice.set('Anticipación de cierre de licitación actualizada.');this.cargar();},error:e=>{this.saving.set(false);this.error.set(this.message(e,'No se pudo actualizar la configuración.'));}});}
  revisar(a:Alerta):void{this.api.revisarAlerta(a.id).subscribe({next:()=>{this.notice.set('Alerta marcada como revisada. Sigue activa hasta que se resuelva.');this.cargar();},error:e=>this.error.set(this.message(e,'No se pudo marcar la alerta.'))});}
  resolver(a:Alerta):void{if(!window.confirm(`¿Marcar como resuelta la alerta “${a.titulo}”? La alerta quedará en el historial.`))return;this.api.resolverAlerta(a.id,'Resuelta por PersonalDTI.').subscribe({next:()=>{this.notice.set('Alerta resuelta y conservada en el historial.');this.cargar();},error:e=>this.error.set(this.message(e,'No se pudo resolver la alerta.'))});}
  destino(a:Alerta):void{if(a.idLicitacion)void this.router.navigate(this.manualOnly?['/contratos-licitaciones/prueba/licitaciones',a.idLicitacion]:['/contratos-licitaciones/licitaciones',a.idLicitacion]);else if(a.idContrato)void this.router.navigate(this.manualOnly?['/contratos-licitaciones/prueba/contratos',a.idContrato]:['/contratos-licitaciones/contratos',a.idContrato]);}
  fecha(x:string):string{return x.split('-').reverse().join('-');}fechaHora(x:string):string{return new Date(x).toLocaleString('es-CL',{timeZone:'America/Santiago'});}
  categoriaNombre(x:string):string{return ({LICITACION:'Licitación',CONTRATO:'Contrato',GARANTIA:'Garantía'} as Record<string,string>)[x]??x;}
  tipoNombre(x:string):string{return ({LICITACION_CIERRE:'Cierre de licitación',CONTRATO_VENCIMIENTO:'Vencimiento de contrato',CONTRATO_RENOVACION:'Recordatorio de renovación',GARANTIA_VENCIMIENTO:'Vencimiento de garantía'} as Record<string,string>)[x]??x;}
  private message(e:any,fallback:string):string{return e?.error?.detail||e?.error?.message||fallback;}
}
