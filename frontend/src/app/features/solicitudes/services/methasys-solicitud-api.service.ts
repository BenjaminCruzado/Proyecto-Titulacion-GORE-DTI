import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface PerfilMethasysAsignado {
  idSistema: number;
  codigoCatalogo: string;
  subgrupo: string | null;
  nombreSistema: string;
  estadoSistema: string;
}

@Injectable({ providedIn: 'root' })
export class MethasysSolicitudApiService {
  private readonly http = inject(HttpClient);

  listarPerfilesHabilitados(idFuncionario: number): Observable<PerfilMethasysAsignado[]> {
    return this.http.get<PerfilMethasysAsignado[]>(
      `/api/funcionarios/${idFuncionario}/accesos/methasys`,
    );
  }
}
