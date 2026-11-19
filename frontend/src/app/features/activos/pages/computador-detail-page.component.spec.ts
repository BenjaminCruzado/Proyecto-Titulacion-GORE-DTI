import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { CorreccionApiService } from '../services/correccion-api.service';
import { ComputadorDetailPageComponent } from './computador-detail-page.component';

describe('ComputadorDetailPageComponent',()=>{
 const api={activo:vi.fn(),hojaVida:vi.fn()};
 beforeEach(()=>{api.activo.mockReset().mockReturnValue(of({idActivo:6,requiereDetallePc:true,tipoEquipo:'Notebook',marca:'Marca',modelo:'Modelo',numeroSerie:'S6',estadoOperativo:'Asignado',categoriaEquipo:'Principal',fechaIngreso:'2026-01-01',detalleComputador:{marcaProcesador:'Intel',modeloFamiliaProcesador:'i5',memoriaRamGb:16,almacenamientoDisco:512}}));api.hojaVida.mockReset().mockReturnValue(of({idActivo:6,tipoEquipo:'Notebook',periodos:[{idAsignacion:12,idActivo:6,funcionario:'Custodio anterior',rut:'1-2',fechaAsignacion:'2025-01-01T10:00:00Z',fechaTermino:'2025-08-01T10:00:00Z',vigente:false}]}));TestBed.configureTestingModule({imports:[ComputadorDetailPageComponent],providers:[{provide:CorreccionApiService,useValue:api},{provide:ActivatedRoute,useValue:{snapshot:{paramMap:{get:()=> '6'}}}}]});});
 it('muestra detalle técnico y hoja de vida en períodos',()=>{const fixture=TestBed.createComponent(ComputadorDetailPageComponent);fixture.detectChanges();const text=fixture.nativeElement.textContent as string;expect(text).toContain('Intel');expect(text).toContain('Custodio anterior');expect(text).toContain('01-08-2025');expect(api.hojaVida).toHaveBeenCalledWith(6);fixture.destroy();});
});
