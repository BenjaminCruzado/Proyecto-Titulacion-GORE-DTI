import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AsignacionApiService } from '../services/asignacion-api.service';
import { ParqueComputacionalPageComponent } from './parque-computacional-page.component';

describe('ParqueComputacionalPageComponent',()=>{
 const api={listarVigentes:vi.fn()};const page={contenido:[{idAsignacion:1,idActivo:7,identificadorVisual:'PC-7',tipoEquipo:'Notebook',categoriaEquipo:'Principal',marca:'Marca',modelo:'Modelo',numeroSerie:'S7',idFuncionario:4,funcionario:'Nombre Apellido',rut:'1-2',estadoOperativo:'Asignado',fechaEntrega:'2026-01-01'}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1};
 beforeEach(()=>{api.listarVigentes.mockReset().mockReturnValue(of(page));TestBed.configureTestingModule({imports:[ParqueComputacionalPageComponent],providers:[{provide:AsignacionApiService,useValue:api},provideRouter([])]});});
 it('consulta solo computadores y presenta los datos del equipo y custodio',()=>{const fixture=TestBed.createComponent(ParqueComputacionalPageComponent);fixture.detectChanges();expect(api.listarVigentes).toHaveBeenCalledWith('',0,20,true);const text=fixture.nativeElement.textContent as string;expect(text).toContain('Notebook');expect(text).toContain('Nombre Apellido');expect(text).toContain('1-2');fixture.destroy();});
});
