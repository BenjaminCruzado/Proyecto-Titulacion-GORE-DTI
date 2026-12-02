import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { GrupoCorreoCatalogo, SistemaCatalogo } from '../../funcionarios/models/funcionario.model';

@Injectable({ providedIn: 'root' })
export class SolicitudCatalogoApiService {
  private readonly http = inject(HttpClient);

  listarSistemas(): Observable<SistemaCatalogo[]> {
    return this.http.get<SistemaCatalogo[]>('/api/sistemas-institucionales/catalogo-completo');
  }

  listarGruposCorreo(): Observable<GrupoCorreoCatalogo[]> {
    return this.http.get<GrupoCorreoCatalogo[]>('/api/grupos-correo/catalogo-completo');
  }

}
