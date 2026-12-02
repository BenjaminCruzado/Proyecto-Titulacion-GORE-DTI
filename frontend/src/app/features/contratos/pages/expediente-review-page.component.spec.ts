import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { GoogleDriveApiService } from '../services/google-drive-api.service';
import { Modulo3ApiService } from '../services/modulo3-api.service';
import { ExpedienteReviewPageComponent } from './expediente-review-page.component';

describe('ExpedienteReviewPageComponent',()=>{
  let drive:Record<string,ReturnType<typeof vi.fn>>;
  beforeEach(()=>{
    drive={
      trackedExpedientes:vi.fn().mockReturnValue(of([{id:7,estadoExtraccion:'COMPLETA',estadoAnalisis:'COMPLETADO',estadoRegistroOficial:'SIN_REGISTROS'}])),
      folderRecords:vi.fn().mockReturnValue(of({expedienteId:7,driveFolderId:'folder-7',licitaciones:[],contratos:[],bloqueo:{driveFolderId:'folder-7',bloqueada:false,propia:false,funcionario:null,venceEn:null,token:null,generacion:0}})),
      analysisHistory:vi.fn().mockReturnValue(of([])),proposals:vi.fn().mockReturnValue(of([])),
      acquireFolderLock:vi.fn().mockReturnValue(of({driveFolderId:'folder-7',bloqueada:true,propia:true,funcionario:'Ana',venceEn:'2026-11-27T13:00:00Z',token:'opaque-test-token',generacion:1})),
      renewFolderLock:vi.fn().mockReturnValue(of({driveFolderId:'folder-7',bloqueada:true,propia:true,funcionario:'Ana',venceEn:'2026-11-27T13:05:00Z',token:'opaque-test-token',generacion:1})),
      releaseFolderLock:vi.fn().mockReturnValue(of(void 0)),saveFolderRecords:vi.fn().mockReturnValue(of({})),compareAnalyses:vi.fn().mockReturnValue(of({nuevas:[],modificadas:[],sinCambios:[],yaNoAparecen:[]})),
    };
    TestBed.configureTestingModule({imports:[ExpedienteReviewPageComponent],providers:[provideRouter([]),{provide:GoogleDriveApiService,useValue:drive},{provide:Modulo3ApiService,useValue:{catalogos:vi.fn().mockReturnValue(of({estadosLicitacion:[],tiposContrato:[],estadosContrato:[],tiposGarantia:[]})),proveedores:vi.fn().mockReturnValue(of([]))}},{provide:ActivatedRoute,useValue:{snapshot:{paramMap:convertToParamMap({id:'7'}),queryParamMap:convertToParamMap({})}}}]});
  });
  it('muestra los estados por separado y adquiere el bloqueo antes de habilitar la edición',()=>{
    const fixture=TestBed.createComponent(ExpedienteReviewPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Extracción: COMPLETA');
    expect(fixture.nativeElement.textContent).toContain('Análisis IA: COMPLETADO');
    expect(fixture.nativeElement.textContent).toContain('Registro oficial: SIN_REGISTROS');
    (fixture.nativeElement.querySelector('button.primary') as HTMLButtonElement).click();fixture.detectChanges();
    expect(drive['acquireFolderLock']).toHaveBeenCalledWith(7);
    expect(fixture.nativeElement.textContent).toContain('Bloqueo vigente para esta carpeta');
    expect(fixture.nativeElement.textContent).toContain('Formulario de licitación');
    fixture.destroy();
  });

  it('presenta alternativas por campo y mantiene separada la sugerencia del valor editado',()=>{
    const fixture=TestBed.createComponent(ExpedienteReviewPageComponent);fixture.detectChanges();
    const page=fixture.componentInstance;const evidence={tipo:'EXPLICITA',driveFileId:'file-1',nombreDocumento:'Bases.pdf',pagina:3,ubicacion:'Párrafo 2',fragmento:'Nombre respaldado'};
    const proposal:any={id:'proposal-1',tipo:'LICITACION',estadoRevision:'PENDIENTE',datos:{identificacion:'LP-1',estadoIdentificacion:'IDENTIFICADO',campos:{nombreLicitacion:{estado:'CONTRADICTORIO',alternativas:[{valor:'Nombre A',evidencias:[evidence]},{valor:'Nombre B',evidencias:[{...evidence,driveFileId:'file-2',nombreDocumento:'Anexo.pdf',fragmento:'Nombre alternativo'}]}]}}}};
    page.proposals.set([proposal]);page.editEnabled.set(true);page.saveTender.set(true);page.tenderProposalId.set(proposal.id);
    const suggestions=page.fieldSuggestions('LICITACION','nombreLicitacion',proposal.id);
    expect(suggestions).toHaveLength(2);expect(suggestions[0].evidences[0].nombreDocumento).toBe('Bases.pdf');expect(page.tender().nombreLicitacion).toBe('');
    const original=JSON.stringify(proposal);page.useTenderSuggestion('nombreLicitacion',suggestions[1]);
    expect(page.tender().nombreLicitacion).toBe('Nombre B');expect((page.tenderTrace()['nombreLicitacion'] as any).proposalId).toBe(proposal.id);
    page.updateTender('nombreLicitacion','Valor escrito manualmente');
    expect(page.tender().nombreLicitacion).toBe('Valor escrito manualmente');expect(page.tenderTrace()['nombreLicitacion']).toBeUndefined();expect(JSON.stringify(proposal)).toBe(original);
    fixture.destroy();
  });

  it('agrega contratos de IA bajo demanda y permite contratos manuales adicionales',()=>{
    const fixture=TestBed.createComponent(ExpedienteReviewPageComponent);fixture.detectChanges();
    const page=fixture.componentInstance;page.editEnabled.set(true);
    page.proposals.set([{id:'contract-proposal',tipo:'CONTRATO',estadoRevision:'PENDIENTE',datos:{identificacion:'Contrato A',estadoIdentificacion:'AMBIGUO',campos:{numeroContrato:{estado:'IDENTIFICADO',alternativas:[{valor:'CT-01',evidencias:[{tipo:'EXPLICITA',driveFileId:'file-2',nombreDocumento:'Contrato.pdf',pagina:1,ubicacion:null,fragmento:'CT-01'}]}]}}}} as any]);
    page.contractProposalToAdd.set('contract-proposal');page.addContractFromProposal();
    expect(page.contracts()).toHaveLength(1);expect(page.contracts()[0].numeroContrato).toBe('');
    const suggestion=page.fieldSuggestions('CONTRATO','numeroContrato','contract-proposal')[0];page.useContractSuggestion(0,'numeroContrato',suggestion);
    expect(page.contracts()[0].numeroContrato).toBe('CT-01');expect((page.contracts()[0].sourceTrace['numeroContrato'] as any).evidencias[0].driveFileId).toBe('file-2');
    page.updateContract(0,'numeroContrato','CT-MANUAL');expect(page.contracts()[0].sourceTrace['numeroContrato']).toBeUndefined();
    page.addContract();expect(page.contracts()).toHaveLength(2);expect(page.contracts()[1].proposalId).toBeNull();
    fixture.destroy();
  });
});
