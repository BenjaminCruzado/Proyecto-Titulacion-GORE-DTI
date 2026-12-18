import { TestBed } from '@angular/core/testing';
import { AiFieldSuggestion, AiFieldSuggestionsComponent } from './ai-field-suggestions.component';

describe('AiFieldSuggestionsComponent',()=>{
  it('muestra todas las alternativas con evidencia y emite solo la seleccionada',()=>{
    TestBed.configureTestingModule({imports:[AiFieldSuggestionsComponent]});
    const fixture=TestBed.createComponent(AiFieldSuggestionsComponent);
    const first:AiFieldSuggestion={proposalId:'p1',processName:'Proceso 1',identificationState:'IDENTIFICADO',fieldState:'CONTRADICTORIO',value:'Valor A',evidences:[{tipo:'EXPLICITA',driveFileId:'drive-a',nombreDocumento:'Bases.pdf',pagina:2,ubicacion:'Sección 3',fragmento:'Valor A citado'}]};
    const second:AiFieldSuggestion={proposalId:'p1',processName:'Proceso 1',identificationState:'IDENTIFICADO',fieldState:'CONTRADICTORIO',value:'Valor B',isCurrentRecommendation:true,evidences:[{tipo:'INFERIDA',driveFileId:'drive-b',nombreDocumento:'Anexo.pdf',pagina:4,ubicacion:'Tabla 2',fragmento:'Valor B citado'}]};
    fixture.componentRef.setInput('suggestions',[first,second]);fixture.componentRef.setInput('editable',true);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Valor A');expect(fixture.nativeElement.textContent).toContain('Bases.pdf');expect(fixture.nativeElement.textContent).toContain('Valor B');expect(fixture.nativeElement.textContent).toContain('Anexo.pdf');expect(fixture.nativeElement.textContent).toContain('Incluye una propuesta inferida');expect(fixture.nativeElement.textContent).toContain('Estado vigente sugerido');
    let selected:AiFieldSuggestion|undefined;fixture.componentInstance.use.subscribe(value=>selected=value);
    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    expect(selected).toEqual(first);
  });

  it('no muestra bloques vacíos y deshabilita selección cuando el formulario está bloqueado',()=>{
    TestBed.configureTestingModule({imports:[AiFieldSuggestionsComponent]});
    const fixture=TestBed.createComponent(AiFieldSuggestionsComponent);fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('aside')).toBeNull();
    fixture.componentRef.setInput('suggestions',[{proposalId:'p1',processName:'Proceso',identificationState:'AMBIGUO',fieldState:'IDENTIFICADO',value:'Dato',evidences:[]}]);
    fixture.componentRef.setInput('editable',false);fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('button') as HTMLButtonElement).disabled).toBe(true);
  });
});
