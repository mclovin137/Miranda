import { Component, computed, input } from '@angular/core';
import { STATUS, Status } from './modelo';

@Component({
  selector: 'app-selo',
  template: `{{ texto() }}`,
  host: { '[class]': 'tom()' },
  styles: `
    :host { --tom: var(--cor-primaria-texto); display: inline-block; padding: var(--espaco-1) var(--espaco-3);
      border-radius: var(--raio-pill); border: 1px solid var(--tom); color: var(--tom); font-size: var(--texto-sm);
      font-weight: 600; white-space: nowrap; }
    :host(.bom) { --tom: var(--cor-sucesso); }
    :host(.atencao) { --tom: var(--cor-aviso); }
    :host(.neutro) { --tom: var(--cor-texto-suave); }
  `,
})
export class Selo {
  readonly status = input.required<Status>();
  readonly texto = computed(() => STATUS[this.status()] ?? this.status());
  readonly tom = computed(() => {
    switch (this.status()) {
      case 'ENTREGUE': return 'bom';
      case 'COM_OCORRENCIA': return 'atencao';
      case 'CRIADO': case 'DEVOLVIDO': return 'neutro';
      default: return 'andamento';
    }
  });
}
