import { HttpClient, httpResource } from '@angular/common/http';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { Envio, Pagina, STATUS, Status, quando, transportadora } from './modelo';
import { Selo } from './selo';

/** Os filtros ficam na URL: dá para voltar, recarregar e mandar o link de uma busca. */
@Component({
  selector: 'app-busca',
  imports: [RouterLink, Selo],
  template: `
    <h1>Envios</h1>
    <form role="search" (submit)="buscar($event, n.value, c.value, s.value)">
      <div class="campo"><label class="campo__rotulo" for="numero">Número do envio</label>
        <input #n class="campo__entrada" id="numero" [value]="numero() ?? ''" maxlength="40" placeholder="ENV-00001" autocomplete="off" autocapitalize="characters"></div>
      <div class="campo"><label class="campo__rotulo" for="cidade">Cidade de destino</label>
        <input #c class="campo__entrada" id="cidade" [value]="cidade() ?? ''" maxlength="80" placeholder="Goiania" autocomplete="off"></div>
      <div class="campo"><label class="campo__rotulo" for="status">Situação</label>
        <select #s class="campo__entrada" id="status">
          <option value="" [selected]="!status()">Todas</option>
          @for (o of opcoes; track o[0]) { <option [value]="o[0]" [selected]="status() === o[0]">{{ o[1] }}</option> }
        </select></div>
      <button class="btn" type="submit">Buscar envios</button>
    </form>

    @if (pagina.error()) {
      <div class="aviso" role="alert"><p>Não foi possível carregar os envios. Verifique a conexão e tente de novo.</p>
        <button class="btn btn--secundario" type="button" (click)="pagina.reload()">Tentar de novo</button></div>
    } @else if (!pagina.hasValue()) {
      <p role="status">Carregando envios…</p>
    } @else if (envios().length === 0) {
      <div class="aviso" role="status">
        @if (filtrado()) { <p>Nenhum envio corresponde à busca. Confira o número ou use menos filtros.</p>
          <a class="btn btn--secundario" routerLink="/">Limpar filtros</a> }
        @else { <p>Nenhum envio por aqui ainda. Eles aparecem assim que forem cadastrados.</p> }
      </div>
    } @else {
      <ul>
        @for (e of envios(); track e.envioId) {
          <li><a [routerLink]="['/envios', e.envioId]">
            <strong>{{ e.envioId }}</strong><app-selo [status]="e.status" />
            <span>{{ e.cidadeDestino ?? 'Destino não informado' }}</span>
            <span class="suave">{{ nomeDaTransportadora(e) }}</span>
            <span class="suave">{{ quando(e.ultimoEventoEm) }}</span></a></li>
        }
      </ul>
      @if (falhou()) { <p role="alert">Não foi possível carregar mais envios. Tente de novo.</p> }
      @if (proxima()) { <button class="btn btn--secundario" type="button" [disabled]="carregando()" (click)="mais()">
        {{ carregando() ? 'Carregando…' : 'Carregar mais envios' }}</button> }
    }
  `,
  styles: `
    h1 { margin: 0 0 var(--espaco-4); font-size: var(--texto-2xl); }
    form { display: grid; gap: var(--espaco-3); align-items: end; margin-bottom: var(--espaco-5); }
    ul { list-style: none; margin: 0 0 var(--espaco-4); padding: 0; border-top: 1px solid var(--cor-borda); }
    li { border-bottom: 1px solid var(--cor-borda); }
    li a { display: grid; grid-template-columns: 1fr auto; gap: var(--espaco-1) var(--espaco-3); align-items: center;
      padding: var(--espaco-3) var(--espaco-2); color: var(--cor-texto); text-decoration: none; font-variant-numeric: tabular-nums; }
    li a:hover { background: var(--cor-superficie-2); }
    li a span:last-child { grid-column: 1 / -1; }
    li a > span:nth-of-type(2) { text-align: right; }
    app-selo { justify-self: start; }
    .suave { color: var(--cor-texto-suave); font-size: var(--texto-sm); }
    .aviso { padding: var(--espaco-5); border: 1px solid var(--cor-borda); border-radius: var(--raio-md); }
    .aviso p { margin-top: 0; }
    @media (min-width: 52rem) {
      form { grid-template-columns: 1fr 1fr 1fr auto; }
      li a { grid-template-columns: 9rem 14rem 1fr 7rem 9rem; }
      li a span:last-child { grid-column: auto; text-align: right; }
      li a > span:nth-of-type(2) { text-align: left; }
    }
  `,
})
export class Busca {
  readonly numero = input<string>();
  readonly cidade = input<string>();
  readonly status = input<Status>();

  protected readonly opcoes = Object.entries(STATUS);
  protected readonly quando = quando;
  protected readonly nomeDaTransportadora = transportadora;
  protected readonly filtrado = computed(() => !!(this.numero() || this.cidade() || this.status()));

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly parametros = computed(() => limpos({ numero: this.numero(), cidade: this.cidade(), status: this.status() }));

  protected readonly pagina = httpResource<Pagina>(() => ({ url: '/api/envios', params: this.parametros() }));
  private readonly primeira = computed(() => (this.pagina.hasValue() ? this.pagina.value() : undefined));
  // Recomeçam sozinhos quando a busca muda.
  protected readonly envios = linkedSignal<Envio[]>(() => this.primeira()?.envios ?? []);
  protected readonly proxima = linkedSignal<string | null>(() => this.primeira()?.proxima ?? null);
  protected readonly carregando = signal(false);
  protected readonly falhou = signal(false);

  protected buscar(evento: Event, numero: string, cidade: string, status: string): void {
    evento.preventDefault();
    void this.router.navigate(['/'], { queryParams: limpos({ numero: numero.trim(), cidade: cidade.trim(), status }) });
  }

  protected async mais(): Promise<void> {
    const busca = this.primeira();
    this.carregando.set(true);
    this.falhou.set(false);
    try {
      const p = await firstValueFrom(this.http.get<Pagina>('/api/envios', { params: { ...this.parametros(), apos: this.proxima() ?? '' } }));
      if (this.primeira() === busca) { // a pessoa pode ter mudado a busca enquanto isto carregava
        this.envios.update((atuais) => [...atuais, ...p.envios]);
        this.proxima.set(p.proxima);
      }
    } catch {
      this.falhou.set(true);
    } finally {
      this.carregando.set(false);
    }
  }
}

function limpos(valores: Record<string, string | undefined>): Record<string, string> {
  return Object.fromEntries(Object.entries(valores).filter((v): v is [string, string] => !!v[1]));
}
