import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { GoogleDriveApiService } from '../services/google-drive-api.service';
import { GoogleDrivePageComponent } from './google-drive-page.component';

describe('GoogleDrivePageComponent', () => {
  let api: Record<string, ReturnType<typeof vi.fn>>;
  beforeEach(() => {
    api = {
      status: vi.fn().mockReturnValue(of({ conectado: false, correoGoogle: null, estado: 'NO_CONECTADO' })),
      testDataResetAvailable: vi.fn().mockReturnValue(of({ habilitado: false })),
      resetTestData: vi.fn().mockReturnValue(of({ expedientesEliminados: 1, expedientesConRegistrosOficialesConservados: 0, expedientesReiniciados: 0, documentosEliminados: 2, versionesExtraccionEliminadas: 0, intentosExtraccionEliminados: 0, analisisEliminados: 1, resultadosIaEliminados: 1, propuestasEliminadas: 1, relacionesProcesoDocumentoEliminadas: 0, asociacionesManualesEliminadas: 0, cambiosRevisionEliminados: 0, erroresEliminados: 0, interaccionesEliminadas: 0, contextosEliminados: 0, relacionesAnalisisDocumentoEliminadas: 0, snapshotsGuardadoEliminados: 0, bloqueosEliminados: 0, referenciasVersionActivaAnuladas: 0 })),
      trackedExpedientes: vi.fn().mockReturnValue(of([])),
      analysisHistory: vi.fn().mockReturnValue(of([])),
      analysisErrors: vi.fn().mockReturnValue(of([])),
      proposals: vi.fn().mockReturnValue(of([])),
      analysisDocuments: vi.fn().mockReturnValue(of([])),
      analysisCatalog: vi.fn().mockImplementation((analysisId:string)=>of({analysisId,disponible:false,mensaje:'Manifiesto histórico no disponible.',documentos:[]})),
      processes: vi.fn().mockReturnValue(of([])),
      analyze: vi.fn().mockReturnValue(of({ analysisId: 'run-1', estado: 'EN_PROCESO', documentosProcesados: 1,
        documentosNuevos: 1, documentosModificados: 0, documentosSinCambios: 0, documentosEliminados: 0, documentosConError: 0 })),
      retryAnalysis: vi.fn().mockReturnValue(of({ analysisId: 'run-1', estado: 'EN_PROCESO', documentosProcesados: 1,
        documentosNuevos: 0, documentosModificados: 1, documentosSinCambios: 0, documentosEliminados: 0, documentosConError: 0 })),
      analysisStatus: vi.fn().mockReturnValue(of({ analysisId: 'run-1', estado: 'COMPLETADO', documentosProcesados: 1,
        documentosNuevos: 0, documentosModificados: 1, documentosSinCambios: 0, documentosEliminados: 0, documentosConError: 0 })),
      content: vi.fn().mockReturnValue(of({
        carpetaActual: { id: 'root', nombre: 'LICITACION' }, ruta: [{ id: 'root', nombre: 'LICITACION' }],
        elementos: [
          { id: 'folder-a', nombre: 'Licitación A', tipoMime: 'application/vnd.google-apps.folder', fechaModificacion: null, tamanoBytes: null, carpeta: true, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
          { id: 'folder-b', nombre: 'Licitación B', tipoMime: 'application/vnd.google-apps.folder', fechaModificacion: null, tamanoBytes: null, carpeta: true, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
          { id: 'doc-a', nombre: 'Bases.pdf', tipoMime: 'application/pdf', fechaModificacion: '2026-01-01T00:00:00Z', tamanoBytes: '2048', carpeta: false, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
        ], nextPageToken: null, busquedaIncompleta: false,
      })),
      folders: vi.fn().mockReturnValue(of({ raizNombre: 'LICITACION', carpetas: [
        { id: 'folder-a', nombre: 'Licitación A' }, { id: 'folder-b', nombre: 'Licitación B' },
      ] })),
      validateSelection: vi.fn((id: string) => of({ id, nombre: id === 'folder-a' ? 'Licitación A' : 'Licitación B', valida: true })),
      startProcessing: vi.fn().mockReturnValue(of({ jobId: 'job-1', estado: 'EN_COLA', carpetaId: 'root', carpetaNombre: 'LICITACION',
        documentosDescubiertos: 0, documentosCompletados: 0, documentosPendientes: 0, porcentaje: 0,
        descubrimientoCompleto: false, limiteDocumentosAlcanzado: false, limiteTiempoAlcanzado: false, busquedaIncompleta: false,
        mensaje: 'En cola', actualizado: 'now' })),
      processingStatus: vi.fn().mockReturnValue(of({ jobId: 'job-1', estado: 'COMPLETADO', carpetaId: 'root', carpetaNombre: 'LICITACION',
        documentosDescubiertos: 1, documentosCompletados: 1, documentosPendientes: 0, porcentaje: 100,
        descubrimientoCompleto: true, limiteDocumentosAlcanzado: false, limiteTiempoAlcanzado: false, busquedaIncompleta: false,
        mensaje: 'El procesamiento terminó.', actualizado: 'now' })),
      processingDocuments: vi.fn().mockReturnValue(of({ jobId: 'job-1', pagina: 0, tamano: 20, total: 1,
        documentos: [{ id: 'doc-a', nombre: 'Bases.pdf', tipoMime: 'application/pdf', tamanoBytes: '1024',
          estado: 'EXTRAIDO', texto: 'Texto temporal limitado', cantidadPaginas: 1, paginas: [{ pagina: 1, texto: '' }],
          textoTruncado: false, mensajeError: null }] })),
      extraction: vi.fn().mockReturnValue(of({ driveFileId:'doc-a',nombre:'Bases.pdf',tipoMime:'application/pdf',estadoDocumento:'EXTRAIDO',
        estadoExtraccion:'VIGENTE',disponible:true,textoTruncado:false,versionId:4,sha256:'hash',fechaExtraccion:'2026-11-26T10:00:00Z',
        totalPaginas:1,pagina:0,tamanoPagina:5,totalCaracteres:20,offsetCaracteres:0,limiteCaracteres:20000,
        texto:null,paginas:[{pagina:1,texto:'Texto persistido completo',origen:'DIGITAL',estado:'EXTRAIDO'}],tipoPaginacion:'PAGINAS',hayMas:false,mensaje:'Extracción persistida vigente.'})),
      resumeProcessing: vi.fn().mockReturnValue(of({ jobId: 'job-1', estado: 'EN_COLA' })),
      cancelProcessing: vi.fn().mockReturnValue(of({ jobId: 'job-1', estado: 'CANCELADO' })),
      disconnect: vi.fn().mockReturnValue(of(void 0)),
      connect: vi.fn(),
    };
    TestBed.configureTestingModule({
      imports: [GoogleDrivePageComponent],
      providers: [provideRouter([]), { provide: GoogleDriveApiService, useValue: api },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}) } } }],
    });
  });

  it('muestra el estado no conectado y permite iniciar el redirect de página completa', () => {
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No conectado');
    (fixture.nativeElement.querySelector('button.primary') as HTMLButtonElement).click();
    expect(api['connect']).toHaveBeenCalled(); fixture.destroy();
  });

  it('exige dos confirmaciones antes de solicitar el restablecimiento y explica la conservación de registros oficiales',()=>{
    api['testDataResetAvailable'].mockReturnValue(of({habilitado:true}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    const root=fixture.nativeElement as HTMLElement;
    (Array.from(root.querySelectorAll('button')) as HTMLButtonElement[]).find(button=>button.textContent?.trim()==='Restablecer datos de prueba')!.click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Las licitaciones y contratos oficiales');
    expect(api['resetTestData']).not.toHaveBeenCalled();
    (Array.from(root.querySelectorAll('[role="alertdialog"] button')) as HTMLButtonElement[]).find(button=>button.textContent?.includes('Continuar'))!.click();fixture.detectChanges();
    const confirm=(Array.from(root.querySelectorAll('[role="alertdialog"] button')) as HTMLButtonElement[]).find(button=>button.textContent?.includes('Confirmar restablecimiento'))!;
    expect(confirm.disabled).toBe(true);
    const input=fixture.nativeElement.querySelector('[role="alertdialog"] input') as HTMLInputElement;input.value='RESTABLECER';input.dispatchEvent(new Event('input'));fixture.detectChanges();
    expect(confirm.disabled).toBe(false);confirm.click();fixture.detectChanges();
    expect(api['resetTestData']).toHaveBeenCalledTimes(1);expect(fixture.nativeElement.textContent).toContain('Restablecimiento completado');
    fixture.destroy();
  });

  it('muestra carpetas reales y mantiene una única selección reemplazable validada por backend', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    const rows = fixture.nativeElement.querySelectorAll('.folder-item .item-main') as NodeListOf<HTMLButtonElement>;
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).not.toContain('folder-a');
    expect(rows[1].textContent).not.toContain('folder-b');
    rows[0].click(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Carpeta seleccionada:');
    expect(fixture.nativeElement.querySelectorAll('.folder-item.selected').length).toBe(1);
    rows[1].click(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Licitación B');
    expect(fixture.nativeElement.querySelectorAll('.folder-item.selected').length).toBe(1);
    expect(api['validateSelection']).toHaveBeenNthCalledWith(1, 'folder-a');
    expect(api['validateSelection']).toHaveBeenNthCalledWith(2, 'folder-b');
    fixture.destroy();
  });

  it('consulta páginas sucesivas y agrega sus elementos sin reemplazar los ya visibles', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['content'].mockImplementation((_folderId: string | null, pageToken: string | null) => of(pageToken ? {
      carpetaActual: { id: 'root', nombre: 'LICITACION' }, ruta: [{ id: 'root', nombre: 'LICITACION' }],
      elementos: [{ id: 'doc-b', nombre: 'Notas.md', tipoMime: 'text/markdown', fechaModificacion: null, tamanoBytes: null, carpeta: false, accesoDirecto: false, tipoDestinoAccesoDirecto: null }],
      nextPageToken: null, busquedaIncompleta: false,
    } : {
      carpetaActual: { id: 'root', nombre: 'LICITACION' }, ruta: [{ id: 'root', nombre: 'LICITACION' }],
      elementos: [
        { id: 'folder-a', nombre: 'Licitación A', tipoMime: 'application/vnd.google-apps.folder', fechaModificacion: null, tamanoBytes: null, carpeta: true, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
        { id: 'doc-a', nombre: 'Bases.pdf', tipoMime: 'application/pdf', fechaModificacion: null, tamanoBytes: '2048', carpeta: false, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
      ], nextPageToken: 'next-page', busquedaIncompleta: false,
    }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('PDF');
    expect(fixture.nativeElement.textContent).toContain('2.0 KB');
    (fixture.nativeElement.querySelector('.pagination button') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['content']).toHaveBeenLastCalledWith('root', 'next-page');
    expect(fixture.nativeElement.textContent).toContain('Bases.pdf');
    expect(fixture.nativeElement.textContent).toContain('Notas.md');
    expect(fixture.nativeElement.querySelectorAll('.drive-item').length).toBe(3);
    fixture.destroy();
  });

  it('abre carpetas con navegación explícita y permite volver con migas de pan', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['content'].mockImplementation((folderId: string | null) => of(folderId ? {
      carpetaActual: { id: folderId, nombre: 'Licitación A' }, ruta: [
        { id: 'root', nombre: 'LICITACION' }, { id: folderId, nombre: 'Licitación A' },
      ], elementos: [], nextPageToken: null, busquedaIncompleta: false,
    } : {
      carpetaActual: { id: 'root', nombre: 'LICITACION' }, ruta: [{ id: 'root', nombre: 'LICITACION' }],
      elementos: [{ id: 'folder-a', nombre: 'Licitación A', tipoMime: 'application/vnd.google-apps.folder', fechaModificacion: null, tamanoBytes: null, carpeta: true, accesoDirecto: false, tipoDestinoAccesoDirecto: null }],
      nextPageToken: null, busquedaIncompleta: false,
    }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    (fixture.nativeElement.querySelector('.open-folder') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['content']).toHaveBeenLastCalledWith('folder-a', null);
    expect(fixture.nativeElement.textContent).toContain('Licitación A');
    (fixture.nativeElement.querySelector('.breadcrumbs button') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['content']).toHaveBeenLastCalledWith(null, null);
    fixture.destroy();
  });

  it('muestra accesos directos como elementos sin navegación automática y conserva MIME desconocidos', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['content'].mockReturnValue(of({
      carpetaActual: { id: 'root', nombre: 'LICITACION' }, ruta: [{ id: 'root', nombre: 'LICITACION' }],
      elementos: [
        { id: 'shortcut', nombre: 'Destino compartido', tipoMime: 'application/vnd.google-apps.shortcut', fechaModificacion: null, tamanoBytes: null, carpeta: false, accesoDirecto: true, tipoDestinoAccesoDirecto: 'application/vnd.google-apps.folder' },
        { id: 'unknown', nombre: 'paquete.xyz', tipoMime: 'application/x-custom-format', fechaModificacion: null, tamanoBytes: null, carpeta: false, accesoDirecto: false, tipoDestinoAccesoDirecto: null },
      ], nextPageToken: null, busquedaIncompleta: false,
    }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se navega a su destino');
    expect(fixture.nativeElement.textContent).toContain('application/x-custom-format');
    expect(fixture.nativeElement.querySelectorAll('.open-folder').length).toBe(0);
    fixture.destroy();
  });

  it('inicia un trabajo con solo el ID y recupera el texto persistido cuando se selecciona el documento', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    (fixture.nativeElement.querySelector('.browser-actions button') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['validateSelection']).toHaveBeenCalledWith('root');
    (fixture.nativeElement.querySelector('.selection .primary') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['startProcessing']).toHaveBeenCalledWith('root');
    expect(api['processingStatus']).toHaveBeenCalledWith('job-1');
    expect(fixture.nativeElement.textContent).not.toContain('Texto temporal limitado');
    (fixture.nativeElement.querySelector('.text-button') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['extraction']).toHaveBeenCalledWith('root','doc-a',0,5,0,20000);
    expect(fixture.nativeElement.textContent).toContain('Texto persistido completo');
    expect(fixture.nativeElement.textContent).toContain('EXTRAIDO');
    fixture.destroy();
  });

  it('pagina las páginas guardadas sin depender del contenido temporal del trabajo',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'funcionario@gorearaucania.cl',estado:'CONECTADO'}));
    api['extraction'].mockImplementation((_folder:string,_file:string,pagina=0)=>of({driveFileId:'doc-a',nombre:'Bases.pdf',tipoMime:'application/pdf',estadoDocumento:'EXTRAIDO',
      estadoExtraccion:'VIGENTE',disponible:true,textoTruncado:false,versionId:4,sha256:'hash',fechaExtraccion:null,totalPaginas:6,pagina,tamanoPagina:5,totalCaracteres:10,
      offsetCaracteres:0,limiteCaracteres:20000,texto:null,paginas:[{pagina:pagina+1,texto:`Página persistida ${pagina+1}`}],tipoPaginacion:'PAGINAS',hayMas:pagina===0,mensaje:'Extracción persistida vigente.'}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    (fixture.nativeElement.querySelector('.browser-actions button') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.selection .primary') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.text-button') as HTMLButtonElement).click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Página persistida 1');
    const next=Array.from(fixture.nativeElement.querySelectorAll('.document-text button')) as HTMLButtonElement[];
    next.find(button=>button.textContent?.includes('Páginas siguientes'))!.click();fixture.detectChanges();
    expect(api['extraction']).toHaveBeenLastCalledWith('root','doc-a',1,5,0,20000);
    expect(fixture.nativeElement.textContent).toContain('Página persistida 2');fixture.destroy();
  });

  it('explica cuando el documento no tiene extracción persistida',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'funcionario@gorearaucania.cl',estado:'CONECTADO'}));
    api['extraction'].mockReturnValue(of({driveFileId:'doc-a',nombre:'Bases.pdf',tipoMime:'application/pdf',estadoDocumento:'ERROR',estadoExtraccion:'SIN_EXTRACCION',
      disponible:false,textoTruncado:false,versionId:null,sha256:null,fechaExtraccion:null,totalPaginas:0,pagina:0,tamanoPagina:5,totalCaracteres:0,offsetCaracteres:0,
      limiteCaracteres:20000,texto:null,paginas:[],tipoPaginacion:'CARACTERES',hayMas:false,mensaje:'No hay una extracción persistida disponible para este documento.'}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    (fixture.nativeElement.querySelector('.browser-actions button') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.selection .primary') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.text-button') as HTMLButtonElement).click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('SIN_EXTRACCION');
    expect(fixture.nativeElement.textContent).toContain('No hay texto de una extracción exitosa para mostrar.');fixture.destroy();
  });

  it('muestra un error visible si falla la recuperación persistida',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'funcionario@gorearaucania.cl',estado:'CONECTADO'}));
    api['extraction'].mockReturnValue(throwError(()=>new Error('HTTP error')));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    (fixture.nativeElement.querySelector('.browser-actions button') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.selection .primary') as HTMLButtonElement).click();fixture.detectChanges();
    (fixture.nativeElement.querySelector('.text-button') as HTMLButtonElement).click();fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('No se pudo recuperar la extracción persistida.');fixture.destroy();
  });

  it.each(['COMPLETADO', 'SIN_CAMBIOS'])('muestra el resumen histórico de una ejecución %s y deriva el registro al formulario', estado => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['trackedExpedientes'].mockReturnValue(of([{ id: 1, driveFolderId: 'folder-a', nombre: 'Expediente A', url: 'https://drive.google.com/folders/a' }]));
    api['analysisDocuments'].mockReturnValue(of([{driveFileId:'file-1',nombre:'Bases.pdf',estadoProcesamiento:'EXTRAIDO'}]));
    const run = { id: 'run-1', estado, proveedor: 'Groq', modelo: 'modelo', iniciado: '2026-11-24T20:00:00Z',
      finalizado: '2026-11-25T12:00:00Z', nuevos: 0, modificados: 1, sinCambios: 0, eliminados: 0 };
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    const component = fixture.componentInstance;
    component.selectedTrackedId.set(1); component.trackedHistory.set([run]); fixture.detectChanges();
    (fixture.nativeElement.querySelector('.job-actions button') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(api['analysisDocuments']).toHaveBeenCalledWith('run-1');
    expect(fixture.nativeElement.querySelector('.analysis-panel')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Bases.pdf');
    expect(fixture.nativeElement.textContent).toContain('Ingresar / revisar registros');
    expect(fixture.nativeElement.textContent).toContain('Finalización/último intento:');
    expect(fixture.nativeElement.textContent).not.toContain('Guardar corrección');
    expect(fixture.nativeElement.textContent).not.toContain('Descartar');
    expect(fixture.componentInstance.reviewExpedienteId()).toBe(1);
    fixture.destroy();
  });

  it('permite abrir el formulario manual aunque no existan análisis ni propuestas', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['trackedExpedientes'].mockReturnValue(of([{ id: 1, driveFolderId: 'folder-a', nombre: 'Expediente A', url: 'https://drive.google.com/folders/a' }]));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    expect(fixture.componentInstance.trackedExpedientes()).toHaveLength(1);
    expect(fixture.nativeElement.textContent).toContain('Ingresar / revisar registros');
    expect(fixture.nativeElement.textContent).not.toContain('Aceptar');
    expect(fixture.nativeElement.textContent).not.toContain('Guardar corrección');
    expect(fixture.nativeElement.textContent).not.toContain('Descartar');
    fixture.destroy();
  });

  it('muestra etapa, fecha, documento y detalle técnico saneado del error histórico', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['trackedExpedientes'].mockReturnValue(of([{ id: 1, driveFolderId: 'folder-a', nombre: 'Expediente A', url: 'https://drive.google.com/folders/a' }]));
    api['analysisErrors'].mockReturnValue(of([{ id: 1, analysisId: 'run-1', stage: 'SOLICITUD_PROVEEDOR', code: 'AI_PROVIDER_TIMEOUT',
      userMessage: 'El proveedor de IA no respondió dentro del tiempo esperado.', suggestedAction: 'Puedes reintentar.',
      exceptionType: 'ResourceAccessException', technicalDetail: 'SocketTimeoutException durante la solicitud.',
      analysisAttempt: 1, providerAttempt: 2, occurredAt: '2026-11-27T12:00:00Z', documentName: 'Bases.pdf', driveFileId: 'drive-1' }]));
    const run = { id: 'run-1', estado: 'ERROR', proveedor: 'Groq', modelo: 'modelo', iniciado: '2026-11-27T11:59:00Z',
      nuevos: 1, modificados: 0, sinCambios: 0, eliminados: 0, errores: 1 };
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    const component = fixture.componentInstance;
    component.selectedTrackedId.set(1); component.trackedExpedientes.set([{ id: 1, driveFolderId: 'folder-a', nombre: 'Expediente A', url: '' } as any]); component.trackedHistory.set([run]); fixture.detectChanges();
    const historyButtons = fixture.nativeElement.querySelectorAll('.job-actions button') as NodeListOf<HTMLButtonElement>;
    historyButtons[1].click(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('AI_PROVIDER_TIMEOUT');
    expect(fixture.nativeElement.textContent).toContain('SOLICITUD_PROVEEDOR');
    expect(fixture.nativeElement.textContent).toContain('Bases.pdf');
    expect(fixture.nativeElement.textContent).toContain('SocketTimeoutException');
    fixture.destroy();
  });

  it('presenta un error global sin atribuirlo como fallo individual a cada documento', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    api['analysisDocuments'].mockReturnValue(of([{ driveFileId: 'file-31', nombre: 'Documento.pdf', tipoMime: 'application/pdf',
      estadoProcesamiento: 'EXTRAIDO', estadoAsociacion: 'ANALISIS_NO_FINALIZADO', resultadoAnalisis: 'ANALISIS_GLOBAL_ERROR' }]));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({ id: 'run-global', estado: 'ERROR', proveedor: 'Groq', modelo: 'modelo',
      iniciado: '2026-11-27T18:00:00Z', nuevos: 31, modificados: 0, sinCambios: 0, eliminados: 0, errores: 31 } as any);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('error global');
    expect(fixture.nativeElement.textContent).toContain('Esto no significa que el documento haya fallado.');
    expect(fixture.nativeElement.textContent).not.toContain('la extracción de este documento no generó una propuesta');
    fixture.destroy();
  });

  it('refresca el historial persistente al finalizar el seguimiento de un reintento', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    const updated = { id: 'run-1', estado: 'COMPLETADO', proveedor: 'Groq', modelo: 'modelo', iniciado: '2026-11-24T20:00:00Z',
      finalizado: '2026-11-25T12:00:00Z', nuevos: 0, modificados: 1, sinCambios: 0, eliminados: 0 };
    api['analysisHistory'].mockReturnValue(of([updated]));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    const component = fixture.componentInstance; component.selectedTrackedId.set(1);
    component.retryHistoricalRun({ ...updated, estado: 'ERROR' }); fixture.detectChanges();
    expect(api['retryAnalysis']).toHaveBeenCalledWith('run-1');
    expect(api['analysisHistory']).toHaveBeenCalledWith(1);
    expect(component.trackedHistory()).toEqual([updated]);
    fixture.destroy();
  });

  it('mantiene el inicio y seguimiento del análisis iniciado desde un trabajo nuevo', () => {
    api['status'].mockReturnValue(of({ conectado: true, correoGoogle: 'funcionario@gorearaucania.cl', estado: 'CONECTADO' }));
    const fixture = TestBed.createComponent(GoogleDrivePageComponent); fixture.detectChanges();
    const component = fixture.componentInstance;
    component.processingJob.set({ jobId: 'job-new', estado: 'COMPLETADO', carpetaId: 'folder-a', carpetaNombre: 'Expediente nuevo',
      documentosDescubiertos: 1, documentosCompletados: 1, documentosPendientes: 0, porcentaje: 100,
      descubrimientoCompleto: true, limiteDocumentosAlcanzado: false, limiteTiempoAlcanzado: false,
      busquedaIncompleta: false, mensaje: 'Finalizado', actualizado: 'now' } as any);
    component.analyzeWithAi(); fixture.detectChanges();
    expect(api['analyze']).toHaveBeenCalledWith('job-new');
    expect(api['analysisStatus']).toHaveBeenCalledWith('run-1');
    expect(component.analysis()?.estado).toBe('COMPLETADO');
    fixture.destroy();
  });

  it('muestra cobertura y clasificación inicial de documentos en el historial de análisis',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    api['analysisStatus'].mockReturnValue(of({analysisId:'run-selection',estado:'COMPLETADO',documentosProcesados:2,documentosCompletados:1,
      documentosNuevos:1,documentosModificados:0,documentosSinCambios:0,documentosEliminados:0,documentosConError:0,etapaActual:'COMPLETADO',
      documentosDisponibles:3,documentosSeleccionados:1,documentosPospuestos:1,documentosRelevanciaDesconocida:1,documentosAnalizados:1,cobertura:'PARCIAL'}));
    api['analysisDocuments'].mockReturnValue(of([
      {driveFileId:'selected',nombre:'Bases.pdf',tipoMime:'application/pdf',estadoProcesamiento:'EXTRAIDO',clasificacionSeleccion:'SELECCIONADO',motivoSeleccion:'Bases del proceso',estadoAnalisisIA:'COMPLETADO'},
      {driveFileId:'postponed',nombre:'Lectura.pdf',tipoMime:'application/pdf',estadoProcesamiento:'EXTRAIDO',clasificacionSeleccion:'POSPUESTO',motivoSeleccion:'Metadatos de baja prioridad',estadoAnalisisIA:'NO_SELECCIONADO'},
      {driveFileId:'unknown',nombre:'Anexo.pdf',tipoMime:'application/pdf',estadoProcesamiento:'EXTRAIDO',clasificacionSeleccion:'RELEVANCIA_DESCONOCIDA',motivoSeleccion:'Metadatos insuficientes',estadoAnalisisIA:'NO_SELECCIONADO'},
    ]));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({id:'run-selection',estado:'COMPLETADO',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-27T12:00:00Z',nuevos:1,modificados:0,sinCambios:0,eliminados:0} as any);
    fixture.detectChanges();const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('1 seleccionados');expect(text).toContain('1 pospuestos');expect(text).toContain('1 con relevancia desconocida');
    expect(text).toContain('Bases del proceso');expect(text).toContain('Metadatos de baja prioridad');expect(text).toContain('Metadatos insuficientes');
    expect(text).toContain('cobertura PARCIAL');fixture.destroy();
  });

  it('distingue documentos encontrados, utilizables, enviados al catálogo y excluidos',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    api['analysisStatus'].mockReturnValue(of({analysisId:'run-catalog',estado:'COMPLETADO_CON_ERRORES',documentosProcesados:2,documentosCompletados:1,
      documentosNuevos:1,documentosModificados:0,documentosSinCambios:0,documentosEliminados:0,documentosConError:1,
      documentosDisponibles:1,documentosSeleccionados:1,documentosPospuestos:0,documentosRelevanciaDesconocida:0,documentosAnalizados:1,cobertura:'PARCIAL'}));
    api['analysisDocuments'].mockReturnValue(of([
      {driveFileId:'usable',nombre:'Bases.pdf',tipoMime:'application/pdf',estadoProcesamiento:'EXTRAIDO',extraccionUtilizable:true,enviadoCatalogo:true,clasificacionSeleccion:'SELECCIONADO'},
      {driveFileId:'excluded',nombre:'Anexo.pdf',tipoMime:'application/pdf',estadoProcesamiento:'EXTRAIDO',extraccionUtilizable:false,enviadoCatalogo:false,motivoExclusion:'TEXTO_TRUNCADO',detalleExclusion:'Extracción temporal incompleta'},
    ]));
    api['analysisCatalog'].mockReturnValue(of({analysisId:'run-catalog',disponible:true,generadoEn:'2026-11-27T12:00:00Z',totales:{considerados:3,extraccionUtilizable:2,enviados:2,clasificados:1,seleccionado:1,pospuesto:0,relevancia_desconocida:0,noEnviados:1,erroresSeleccion:1,pendientesClasificacion:0},lotes:[{id:'batch-1',idPadre:null,numero:1,documentosDriveIds:['usable'],estado:'COMPLETADO',intentos:1,codigoError:null,detalleError:null,fechaInicio:null,fechaFin:null}],documentos:[
      {driveFileId:'usable',nombre:'Bases.pdf',estadoExtraccion:'EXTRAIDO',versionExtraccion:1,sha256Extraccion:'hash',enviadoAGroq:true,estadoCatalogo:'CLASIFICADO',clasificacion:'SELECCIONADO',motivoClasificacion:'Bases',motivoExclusion:null,detalleExclusion:null},
      {driveFileId:'selection-error',nombre:'Anexo clasificado.pdf',estadoExtraccion:'EXTRAIDO',versionExtraccion:2,sha256Extraccion:'hash-2',enviadoAGroq:true,estadoCatalogo:'ERROR',clasificacion:null,motivoClasificacion:null,motivoExclusion:null,detalleExclusion:null,codigoErrorSeleccion:'AI_RESPONSE_TRUNCATED',detalleErrorSeleccion:'Respuesta incompleta'},
      {driveFileId:'excluded',nombre:'Anexo.pdf',estadoExtraccion:'ERROR_OCR',versionExtraccion:null,sha256Extraccion:null,enviadoAGroq:false,estadoCatalogo:'NO_ENVIADO',clasificacion:null,motivoClasificacion:null,motivoExclusion:'ERROR_EXTRACCION',detalleExclusion:'Extracción incompleta'}
    ]}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({id:'run-catalog',estado:'COMPLETADO_CON_ERRORES',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-27T12:00:00Z',nuevos:1,modificados:0,sinCambios:0,eliminados:0} as any);
    fixture.detectChanges();const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('Considerados 3');expect(text).toContain('extracción vigente utilizable 2');expect(text).toContain('enviados al catálogo 2');expect(text).toContain('clasificados 1');expect(text).toContain('con error de clasificación 1');expect(text).toContain('ERROR_EXTRACCION');expect(text).toContain('Error de clasificación: AI_RESPONSE_TRUNCATED');expect(text).toContain('Lotes de selección');
    fixture.destroy();
  });

  it('no presenta cobertura completa cuando falla o sigue pendiente la selección inicial',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    api['analysisStatus'].mockReturnValue(of({analysisId:'run-pending-selection',estado:'ERROR',documentosProcesados:0,documentosCompletados:0,
      documentosNuevos:0,documentosModificados:0,documentosSinCambios:0,documentosEliminados:0,documentosConError:0,etapaActual:'SELECCION_INICIAL',
      documentosDisponibles:0,documentosSeleccionados:0,documentosPospuestos:0,documentosRelevanciaDesconocida:0,documentosAnalizados:0,cobertura:'PENDIENTE'}));
    api['analysisDocuments'].mockReturnValue(of([]));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({id:'run-pending-selection',estado:'ERROR',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-27T12:00:00Z',nuevos:0,modificados:0,sinCambios:0,eliminados:0} as any);
    fixture.detectChanges();const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('cobertura PENDIENTE');expect(text).toContain('La selección inicial de documentos todavía no ha concluido');expect(text).not.toContain('cobertura COMPLETA');
    fixture.destroy();
  });

  it('ignora una respuesta atrasada del manifiesto de otra ejecución',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    const staleManifest=new Subject<any>();
    api['analysisCatalog'].mockImplementation((runId:string)=>runId==='run-old'?staleManifest:of({
      analysisId:'run-current',disponible:true,documentos:[{driveFileId:'current-file',nombre:'Manifiesto actual',clasificacion:'SELECCIONADO'}],
      totales:{considerados:1,extraccionUtilizable:1,enviados:1,clasificados:1,seleccionado:1,pospuesto:0,relevancia_desconocida:0,noEnviados:0,erroresSeleccion:0,pendientesClasificacion:0},lotes:[],
    }));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    const component=fixture.componentInstance;
    component.viewHistoricalRun({id:'run-old',estado:'ERROR',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-27T12:00:00Z',nuevos:0,modificados:0,sinCambios:0,eliminados:0} as any);
    component.viewHistoricalRun({id:'run-current',estado:'COMPLETADO',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-28T12:00:00Z',nuevos:1,modificados:0,sinCambios:0,eliminados:0} as any);
    staleManifest.next({analysisId:'run-old',disponible:true,documentos:[{driveFileId:'old-file',nombre:'Manifiesto anterior',clasificacion:'POSPUESTO'}],lotes:[]});
    staleManifest.complete();fixture.detectChanges();
    expect(api['analysisCatalog']).toHaveBeenNthCalledWith(1,'run-old');
    expect(api['analysisCatalog']).toHaveBeenNthCalledWith(2,'run-current');
    expect(component.analysisCatalogManifest()?.documentos[0].driveFileId).toBe('current-file');
    expect(fixture.nativeElement.textContent).toContain('Manifiesto actual');
    expect(fixture.nativeElement.textContent).not.toContain('Manifiesto anterior');
    fixture.destroy();
  });

  it('rechaza un manifiesto cuyo analysisId no coincide con la ejecución seleccionada',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    api['analysisCatalog'].mockReturnValue(of({analysisId:'otro-run',disponible:true,documentos:[{driveFileId:'foreign',nombre:'Otro análisis'}],lotes:[]}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({id:'selected-run',estado:'COMPLETADO',proveedor:'Groq',modelo:'modelo',iniciado:'2026-11-28T12:00:00Z',nuevos:1,modificados:0,sinCambios:0,eliminados:0} as any);fixture.detectChanges();
    expect(fixture.componentInstance.analysisCatalogManifest()).toBeNull();
    expect(fixture.componentInstance.analysisCatalogError()).toContain('corresponde a otra ejecución');
    fixture.destroy();
  });

  it('muestra por separado progreso de documentos, grupo, checkpoint, interacción y pausa de cuota',()=>{
    api['status'].mockReturnValue(of({conectado:true,correoGoogle:'staff@gorearaucania.cl',estado:'CONECTADO'}));
    api['analysisStatus'].mockReturnValue(of({analysisId:'run-quota',estado:'PAUSADO_CUOTA',documentosProcesados:2,documentosCompletados:1,
      documentosNuevos:2,documentosModificados:0,documentosSinCambios:0,documentosEliminados:0,documentosConError:0,etapaActual:'ESPERA_CUOTA',
      documentoDriveActual:'drive-current',documentosDisponibles:2,documentosSeleccionados:2,documentosPospuestos:0,documentosRelevanciaDesconocida:0,
      documentosAnalizados:1,cobertura:'COMPLETA',fragmentosCheckpoint:4,checkpointActualizadoEn:'2026-11-30T12:00:00Z',
      grupoActual:[{driveFileId:'drive-current',nombre:'Bases.pdf',parte:5,offsetInicio:4000,offsetFin:5000,paginas:'4-5'}],
      ultimaInteraccionSecuencia:7,ultimaInteraccionEstado:'ERROR',ultimaInteraccionEn:'2026-11-30T12:01:00Z',cuotaDimension:'TPD',cuotaEsperaDesconocida:true}));
    const fixture=TestBed.createComponent(GoogleDrivePageComponent);fixture.detectChanges();
    fixture.componentInstance.viewHistoricalRun({id:'run-quota',estado:'PAUSADO_CUOTA',proveedor:'Groq',modelo:'qwen',iniciado:'2026-11-30T11:00:00Z',nuevos:2,modificados:0,sinCambios:0,eliminados:0} as any);
    fixture.detectChanges();const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('Documento actual · Drive drive-current');expect(text).toContain('Documentos completados 1 de 2 seleccionados');
    expect(text).toContain('parte 5');expect(text).toContain('caracteres 4000–5000');expect(text).toContain('Último checkpoint persistido');expect(text).toContain('4 fragmentos registrados');
    expect(text).toContain('Última interacción Groq: #7 · ERROR');expect(text).toContain('Análisis pausado por cuota TPD');expect(text).toContain('No hay un tiempo de restablecimiento confiable.');
    fixture.destroy();
  });
});
