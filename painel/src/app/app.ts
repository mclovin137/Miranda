import { Component } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterOutlet],
  template: `
    <header><a routerLink="/">Miranda</a></header>
    <main><router-outlet /></main>
  `,
  styles: `
    header { border-bottom: 1px solid var(--cor-borda); background: var(--cor-superficie); }
    header a { display: inline-flex; align-items: center; min-height: var(--altura-controle); font-weight: 700;
      font-size: var(--texto-lg); color: var(--cor-primaria-texto); text-decoration: none; }
    header, main { padding-inline: max(var(--espaco-4), (100% - var(--largura-conteudo)) / 2); }
    main { padding-block: var(--espaco-5) var(--espaco-7); }
  `,
})
export class App {}
