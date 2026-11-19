import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { CorreccionApiService } from '../services/correccion-api.service';
import { SolicitudCorreccionDialogComponent } from './solicitud-correccion-dialog.component';

describe('SolicitudCorreccionDialogComponent',()=>{
  const api={solicitar:vi.fn()};
  beforeEach(()=>{api.solicitar.mockReset().mockReturnValue(of({}));TestBed.configureTestingModule({imports:[SolicitudCorreccionDialogComponent],providers:[{provide:CorreccionApiService,useValue:api}]});});
  const assignment={idAsignacion:44,idActivo:9,identificadorVisual:'INV-9',tipoEquipo:'Teclado',categoriaEquipo:'Accesorio' as const,marca:'Marca',modelo:'Modelo',numeroSerie:null,idFuncionario:7,funcionario:'Persona',rut:'1-9',estadoOperativo:'Asignado',fechaEntrega:'2026-01-01'};
  it('envía motivo libre y el id de asignación para un accesorio',()=>{const fixture=TestBed.createComponent(SolicitudCorreccionDialogComponent);fixture.componentRef.setInput('asignacion',assignment);fixture.detectChanges();fixture.componentInstance.motivo='Registro equivocado';fixture.componentInstance.guardar();expect(api.solicitar).toHaveBeenCalledWith(44,'Registro equivocado');fixture.destroy();});
  it('no envía la solicitud si el motivo está vacío',()=>{const fixture=TestBed.createComponent(SolicitudCorreccionDialogComponent);fixture.componentRef.setInput('asignacion',assignment);fixture.detectChanges();fixture.componentInstance.guardar();expect(api.solicitar).not.toHaveBeenCalled();expect(fixture.componentInstance.error()).toContain('motivo');fixture.destroy();});
  it('muestra el conflicto de asignación pendiente que devuelve el backend',()=>{api.solicitar.mockReturnValue(throwError(()=>new HttpErrorResponse({status:409,error:{detail:'Ya existe una solicitud pendiente.'}})));const fixture=TestBed.createComponent(SolicitudCorreccionDialogComponent);fixture.componentRef.setInput('asignacion',assignment);fixture.detectChanges();fixture.componentInstance.motivo='Motivo';fixture.componentInstance.guardar();expect(fixture.componentInstance.error()).toContain('Ya existe');fixture.destroy();});
});
