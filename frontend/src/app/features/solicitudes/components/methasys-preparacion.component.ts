import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { DecisionPreparacion, JsonValue, PreparacionMethasys, SolicitudPreparacion } from '../models/solicitud.model';

type DecisionMethasys = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';

interface PerfilMethasys {
  sistema: SistemaCatalogo;
  decision: DecisionMethasys;
}

interface SubgrupoMethasys {
  nombre: string;
  perfiles: PerfilMethasys[];
}

interface GrupoMethasys {
  nombre: string;
  subgrupos: SubgrupoMethasys[];
}

@Component({
  selector: 'app-methasys-preparacion',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './methasys-preparacion.component.html',
  styleUrl: './methasys-preparacion.component.scss',
})
export class MethasysPreparacionComponent implements OnChanges {
  @Input() payload: JsonValue | undefined;
  @Input() progreso: SolicitudPreparacion | null = null;

  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly methasysSolicitado = signal(false);
  readonly grupos = signal<GrupoMethasys[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');

  ngOnChanges(): void {
    const solicitado = this.valorSolicitado();
    this.methasysSolicitado.set(solicitado);
    this.grupos.set([]);
    this.error.set('');
    if (!solicitado) {
      this.cargando.set(false);
      return;
    }

    this.cargando.set(true);
    this.api.listarPerfilesMethasys().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        this.grupos.set(this.agruparPerfiles(catalogo));
        this.cargando.set(false);
      },
      error: (error: unknown) => {
        this.error.set(error instanceof HttpErrorResponse && error.status
          ? `No se pudo consultar el catálogo de Methasys (HTTP ${error.status}).`
          : 'No se pudo conectar con el catálogo de Methasys.');
        this.cargando.set(false);
      },
    });
  }

  cambiarDecision(idSistema: number, decision: DecisionMethasys): void {
    this.grupos.set(this.grupos().map((item) => ({
      ...item,
      subgrupos: item.subgrupos.map((subgrupo) => ({
        ...subgrupo,
        perfiles: subgrupo.perfiles.map((perfil) => perfil.sistema.idSistema === idSistema
          ? { ...perfil, decision } : perfil),
      })),
    })));
  }

  exportarPreparacion(): PreparacionMethasys[] {
    return this.grupos().flatMap((grupo) => grupo.subgrupos.flatMap((subgrupo) => subgrupo.perfiles.map((perfil) => ({
      idSistema: perfil.sistema.idSistema,
      codigo: perfil.sistema.codigoCatalogo,
      decision: perfil.decision as DecisionPreparacion,
    }))));
  }

  validarParaAprobacion(): boolean {
    return !this.methasysSolicitado() || (this.grupos().length > 0 && this.grupos().every((grupo) => grupo.subgrupos.every((subgrupo) =>
      subgrupo.perfiles.every((perfil) => perfil.decision !== 'PENDIENTE'
        && (perfil.decision !== 'HABILITAR' || perfil.sistema.estadoSistema === 'Activo')))));
  }

  private valorSolicitado(): boolean {
    const payload = this.objeto(this.payload);
    const value = payload['methasysSolicitado'];
    if (value === true || value === 1) return true;
    if (typeof value !== 'string') return false;
    const normalizado = value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase();
    return ['si', 'true', 'yes', '1'].includes(normalizado);
  }

  private agruparPerfiles(catalogo: SistemaCatalogo[]): GrupoMethasys[] {
    const methasys = catalogo.filter((sistema) => this.normalizar(sistema.grupo) === 'methasys');
    const grupos = new Map<string, Map<string, SistemaCatalogo[]>>();
    for (const sistema of methasys) {
      const subgrupo = sistema.subgrupo?.trim();
      if (!subgrupo) continue;
      const perfiles = grupos.get(sistema.grupo) ?? new Map<string, SistemaCatalogo[]>();
      const sistemas = perfiles.get(subgrupo) ?? [];
      sistemas.push(sistema);
      perfiles.set(subgrupo, sistemas);
      grupos.set(sistema.grupo, perfiles);
    }
    return [...grupos.entries()].sort(([a], [b]) => a.localeCompare(b, 'es')).map(([nombre, subgrupos]) => ({
      nombre,
      subgrupos: [...subgrupos.entries()].sort(([a], [b]) => a.localeCompare(b, 'es')).map(([subgrupo, sistemas]) => ({
        nombre: subgrupo,
        perfiles: sistemas.map((sistema) => ({
          sistema,
          decision: this.progreso?.methasys.find((item) => item.idSistema === sistema.idSistema
            && item.codigo === sistema.codigoCatalogo)?.decision ?? 'PENDIENTE' as const,
        })),
      })),
    }));
  }

  private objeto(value: JsonValue | undefined): Record<string, JsonValue> {
    return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, JsonValue> : {};
  }

  private normalizar(value: string): string {
    return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase();
  }
}
