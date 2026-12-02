import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { GoogleDriveApiService } from './google-drive-api.service';

describe('GoogleDriveApiService extraction detail',()=>{
  let api:GoogleDriveApiService;let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[GoogleDriveApiService,provideHttpClient(),provideHttpClientTesting()]});api=TestBed.inject(GoogleDriveApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('requests a bounded persisted page for the selected Drive document',()=>{
    api.extraction('folder/id','file/id',2,5,0,20000).subscribe();
    const req=http.expectOne(request=>request.url==='/api/integraciones/google-drive/expedientes/folder%2Fid/documentos/file%2Fid/extraccion'
      &&request.params.get('pagina')==='2'&&request.params.get('tamanoPagina')==='5'
      &&request.params.get('offsetCaracteres')==='0'&&request.params.get('limiteCaracteres')==='20000');
    expect(req.request.method).toBe('GET');req.flush({driveFileId:'file/id',estadoExtraccion:'VIGENTE',paginas:[]});
  });
});
