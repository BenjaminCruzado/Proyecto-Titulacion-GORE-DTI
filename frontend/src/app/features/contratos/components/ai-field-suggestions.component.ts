import { Component, EventEmitter, Input, Output } from '@angular/core';
import { JsonPipe } from '@angular/common';

export interface AiFieldSuggestion {
  proposalId: string;
  processName: string;
  identificationState: string;
  fieldState: string;
  value: unknown;
  evidences: AiEvidence[];
  isCurrentRecommendation?: boolean;
}

export interface AiEvidence {
  tipo: string;
  driveFileId: string;
  nombreDocumento: string;
  pagina: number | null;
  ubicacion: string | null;
  fragmento: string;
}

@Component({
  selector: 'app-ai-field-suggestions',
  standalone: true,
  imports: [JsonPipe],
  template: `
    @if (suggestions.length) {
      <aside class="ai-field-suggestions" aria-label="Sugerencias de inteligencia artificial">
        <span class="ai-label">Sugerencias IA</span>
        @for (suggestion of suggestions; track suggestion.proposalId + ':' + $index) {
          <div class="ai-suggestion">
            <div class="ai-suggestion-heading">
              <span>{{ suggestion.processName }} · {{ suggestion.fieldState }}</span>
              <span>{{ suggestion.identificationState }}</span>
            </div>
            @if (suggestion.isCurrentRecommendation) {
              <p class="ai-current-state-note">Estado vigente sugerido a partir de la revisión de las evidencias.</p>
            }
            @if (hasInferredEvidence(suggestion)) {
              <p class="ai-inference-note">Incluye una propuesta inferida. Revísala antes de usarla como dato oficial.</p>
            }
            <p class="ai-suggestion-value">{{ suggestion.value | json }}</p>
            @for (evidence of suggestion.evidences; track $index) {
              <div class="ai-evidence">
                <small>{{ evidence.tipo }} · {{ evidence.nombreDocumento || evidence.driveFileId }}</small>
                @if (evidence.driveFileId) { <small>Drive {{ evidence.driveFileId }}</small> }
                @if (evidence.pagina) { <small>Pág. {{ evidence.pagina }}</small> }
                @if (evidence.ubicacion) { <small>{{ evidence.ubicacion }}</small> }
                @if (evidence.fragmento) { <blockquote>“{{ evidence.fragmento }}”</blockquote> }
              </div>
            }
            <button type="button" class="action" (click)="use.emit(suggestion)" [disabled]="!editable">Usar esta sugerencia</button>
          </div>
        }
      </aside>
    }
  `,
  styles: [`
    :host{display:block}
    .ai-field-suggestions{grid-column:1/-1;margin:-.45rem 0 .35rem;padding:.7rem .8rem;border-left:3px solid var(--accent,#3976a8);background:color-mix(in srgb,var(--surface,#fff) 92%,var(--accent,#3976a8));border-radius:.35rem}
    .ai-label{display:block;margin-bottom:.45rem;font-size:.78rem;font-weight:700;color:var(--accent,#28628f)}
    .ai-suggestion{padding:.55rem 0;border-top:1px solid var(--border,#d8dee5)}
    .ai-suggestion:first-of-type{border-top:0}
    .ai-suggestion-heading{display:flex;justify-content:space-between;gap:.75rem;font-size:.78rem;font-weight:600}
    .ai-inference-note{margin:.35rem 0;padding:.35rem .5rem;border-radius:.3rem;background:#fff4d6;color:#704d00;font-size:.78rem}
    .ai-current-state-note{margin:.35rem 0;padding:.35rem .5rem;border-radius:.3rem;background:#e9f5ed;color:#245b35;font-size:.78rem;font-weight:600}
    .ai-suggestion-value{margin:.25rem 0;overflow-wrap:anywhere}
    .ai-evidence{display:flex;flex-wrap:wrap;gap:.25rem .6rem;margin:.35rem 0;font-size:.78rem}
    .ai-evidence blockquote{flex-basis:100%;margin:.2rem 0;padding:.35rem .6rem;border-left:2px solid var(--border,#cbd3dc);font-style:italic}
  `],
})
export class AiFieldSuggestionsComponent {
  @Input() suggestions: AiFieldSuggestion[] = [];
  @Input() editable = false;
  @Output() use = new EventEmitter<AiFieldSuggestion>();

  hasInferredEvidence(suggestion: AiFieldSuggestion): boolean {
    return suggestion.evidences.some(evidence => evidence.tipo === 'INFERIDA');
  }
}
