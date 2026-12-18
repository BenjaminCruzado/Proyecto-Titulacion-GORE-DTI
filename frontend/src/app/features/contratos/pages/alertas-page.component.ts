import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Alerta, Modulo3ApiService, Pagina } from '../services/modulo3-api.service';

@Component({selector:'app-modulo3-alertas-page',standalone:true,imports:[FormsModule],templateUrl:'./alertas-page.component.html',styleUrls:['./modulo3-pages.scss']})
export class AlertasPageComponent implements OnInit{
  readonly page=signal<Pagina<Alerta>|null>(null);readonly rows=signal<Alerta[]>([]);readonly busy=signal(false);readonly saving=signal(false);readonly error=signal('');readonly notice=signal('');readonly pageNo=signal(0);readonly totalActive=signal(0);
  category='';type='';status='ACTIVA';daysTender=0;daysContract=60;daysGuarantee=30;configLoaded=false;editingConfig=false;
  private readonly manualOnly:boolean;
  constructor(private readonly api:Modulo3ApiService,private readonly router:Router,route:ActivatedRoute){this.manualOnly=!!route.snapshot.data['manualOnly'];}
  ngOnInit():void{this.api.configuracionAlertas().subscribe({next:c=>{this.daysTender=c.diasAnticipacionCierreLicitacion;this.daysContract=c.diasAnticipacionContrato;this.daysGuarantee=c.diasAnticipacionGarantia;this.configLoaded=true;},error:e=>this.error.set(this.message(e,'No se pudo cargar la configuración.'))});this.cargar();}
  cargar():void{this.busy.set(true);this.error.set('');this.api.alertas({categoria:this.category||undefined,tipo:this.type||undefined,estado:this.status||undefined,page:this.pageNo(),size:20}).subscribe({next:r=>{this.page.set(r);this.rows.set(r.contenido);this.busy.set(false);if(this.status==='ACTIVA')this.totalActive.set(r.totalElementos);},error:e=>{this.busy.set(false);this.error.set(this.message(e,'No se pudieron cargar las alertas.'));}});}
  buscar():void{this.pageNo.set(0);this.cargar();}cambiarPagina(n:number):void{const next=this.pageNo()+n;if(next<0||next>=(this.page()?.totalPaginas??1))return;this.pageNo.set(next);this.cargar();}
  guardarConfig():void{if(!Number.isInteger(this.daysTender)||this.daysTender<0||this.daysTender>365||!Number.isInteger(this.daysContract)||this.daysContract<0||this.daysContract>3650||!Number.isInteger(this.daysGuarantee)||this.daysGuarantee<0||this.daysGuarantee>3650){this.error.set('Ingresa días enteros válidos. Licitaciones admite 0 a 365, contratos y garantías 0 a 3650.');return;}this.saving.set(true);this.api.actualizarConfiguracion(this.daysTender,this.daysContract,this.daysGuarantee).subscribe({next:r=>{this.daysTender=r.diasAnticipacionCierreLicitacion;this.daysContract=r.diasAnticipacionContrato;this.daysGuarantee=r.diasAnticipacionGarantia;this.saving.set(false);this.editingConfig=false;this.notice.set('Configuración de umbrales actualizada.');this.cargar();},error:e=>{this.saving.set(false);this.error.set(this.message(e,'No se pudo actualizar la configuración.'));}});}
  cancelarConfig():void{this.api.configuracionAlertas().subscribe({next:c=>{this.daysTender=c.diasAnticipacionCierreLicitacion;this.daysContract=c.diasAnticipacionContrato;this.daysGuarantee=c.diasAnticipacionGarantia;this.editingConfig=false;}});}
  revisar(a:Alerta):void{this.api.revisarAlerta(a.id).subscribe({next:()=>{this.notice.set('Alerta marcada como revisada. Sigue activa hasta que se resuelva.');this.cargar();},error:e=>this.error.set(this.message(e,'No se pudo marcar la alerta.'))});}
  resolver(a:Alerta):void{if(!window.confirm(`¿Marcar como resuelta la alerta “${a.titulo}”? La alerta quedará en el historial.`))return;this.api.resolverAlerta(a.id,'Resuelta por PersonalDTI.').subscribe({next:()=>{this.notice.set('Alerta resuelta y conservada en el historial.');this.cargar();},error:e=>this.error.set(this.message(e,'No se pudo resolver la alerta.'))});}
  destino(a:Alerta):void{if(a.idLicitacion)void this.router.navigate(this.manualOnly?['/contratos-licitaciones/prueba/licitaciones',a.idLicitacion]:['/contratos-licitaciones/licitaciones',a.idLicitacion]);else if(a.idContrato)void this.router.navigate(this.manualOnly?['/contratos-licitaciones/prueba/contratos',a.idContrato]:['/contratos-licitaciones/contratos',a.idContrato]);}
  fecha(x:string):string{return x.split('-').reverse().join('-');}fechaHora(x:string):string{return new Date(x).toLocaleString('es-CL',{timeZone:'America/Santiago'});}
  categoriaNombre(x:string):string{return ({LICITACION:'Licitación',CONTRATO:'Contrato',GARANTIA:'Garantía'} as Record<string,string>)[x]??x;}
  tipoNombre(x:string):string{return ({LICITACION_CIERRE:'Cierre de licitación',CONTRATO_VENCIMIENTO:'Vencimiento de contrato',CONTRATO_RENOVACION:'Recordatorio de renovación',GARANTIA_VENCIMIENTO:'Vencimiento de garantía'} as Record<string,string>)[x]??x;}
  prioridadNombre(a:Alerta):string{
    const eventoDeVencimiento=a.tipoEvento==='CONTRATO_VENCIMIENTO'||a.tipoEvento==='GARANTIA_VENCIMIENTO';
    return eventoDeVencimiento&&a.fechaReferencia.slice(0,10)<this.hoySantiago()?'VENCIDA':a.prioridad;
  }
  private hoySantiago():string{
    const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'America/Santiago',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
    const values=Object.fromEntries(parts.map(part=>[part.type,part.value]));
    return `${values['year']}-${values['month']}-${values['day']}`;
  }
  private message(e:any,fallback:string):string{return e?.error?.detail||e?.error?.message||fallback;}
}
