import { HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Alerta, Aviso, Detalhe, SITUACAO, finalizado, quando, tituloDoAviso, tituloDoFato, transportadora } from './modelo';
import { Selo } from './selo';

const INTERVALO = 10_000;

@Component({
  selector: 'app-detalhe',
  imports: [RouterLink, Selo],
  template: `
    <a routerLink="/" class="voltar">Voltar para os envios</a>
    <h1>{{ id() }}</h1>
    @if (dados(); as d) {
      <p class="resumo"><app-selo [status]="d.envio.status" />
        <span>{{ d.envio.cidadeDestino ?? 'Destino não informado' }} · {{ nomeDaTransportadora(d.envio) }}</span>
        @if (d.envio.tentativas) { <span>{{ d.envio.tentativas === 1 ? '1 tentativa sem sucesso' : d.envio.tentativas + ' tentativas sem sucesso' }}</span> }</p>
      @if (parado(); as a) { <p class="parado" role="status">Sem novidade desde {{ quando(a.desde) }}, além do prazo desta etapa.</p> }
      @if (detalhe.error()) { <p role="status" class="suave">Sem conexão. Mostrando a última atualização recebida.</p> }

      <h2>Linha do tempo</h2>
      <ol>
        @for (f of fatos(); track f.versao) {
          <li [class.tardio]="f.tardio"><strong>{{ titulo(f) }}</strong>
            <span class="suave">{{ quando(f.ocorridoEm) }}@if (f.dados.local) { · {{ f.dados.local }} }</span>
            @if (f.tardio) { <span class="suave">Informado com atraso; não mudou a situação do envio.</span> }</li>
        }
      </ol>
      @if (avisos.hasValue() && avisos.value().length) {
        <h2>Avisos</h2>
        <ul>@for (a of avisos.value(); track $index) { <li>{{ tituloDoAviso(a) }}: {{ SITUACAO[a.situacao] }} <span class="suave">{{ quando(a.atualizadoEm) }}</span></li> }</ul>
      }
    } @else if (naoExiste()) {
      <p role="status">Não encontramos este envio. Confira o número e busque de novo.</p>
    } @else if (detalhe.error()) {
      <p role="alert">Não foi possível carregar o envio. Verifique a conexão.</p>
      <button class="btn" type="button" (click)="detalhe.reload()">Tentar de novo</button>
    } @else { <p role="status">Carregando envio…</p> }
  `,
  styles: `
    .voltar { display: inline-flex; align-items: center; min-height: var(--altura-controle); }
    h1 { margin: 0 0 var(--espaco-3); font-size: var(--texto-2xl); overflow-wrap: anywhere; }
    h2 { margin: var(--espaco-6) 0 var(--espaco-3); font-size: var(--texto-lg); }
    .resumo { display: flex; flex-wrap: wrap; gap: var(--espaco-2) var(--espaco-4); align-items: center; margin: 0; }
    .parado { margin: var(--espaco-4) 0 0; padding: var(--espaco-3) var(--espaco-4); border: 1px solid var(--cor-aviso); border-radius: var(--raio-md); }
    .suave { color: var(--cor-texto-suave); font-size: var(--texto-sm); }
    ol { list-style: none; margin: 0; padding: 0; }
    ol li { position: relative; display: grid; gap: var(--espaco-1); padding: 0 0 var(--espaco-5) var(--espaco-6);
      border-left: 2px solid var(--cor-borda-forte); margin-left: var(--espaco-2); }
    ol li:last-child { border-left-color: transparent; padding-bottom: 0; }
    ol li::before { content: ''; position: absolute; left: calc(-1 * var(--espaco-2) - 1px); top: var(--espaco-1); width: var(--espaco-4);
      height: var(--espaco-4); border-radius: 50%; background: var(--cor-primaria-texto); }
    ol li.tardio::before { background: var(--cor-fundo); border: 2px solid var(--cor-borda-forte); }
    ol li.tardio strong { font-weight: 400; }
    ul { padding-left: var(--espaco-4); }
  `,
})
export class DetalheDoEnvio {
  readonly id = input.required<string>();

  protected readonly quando = quando;
  protected readonly titulo = tituloDoFato;
  protected readonly tituloDoAviso = tituloDoAviso;
  protected readonly SITUACAO = SITUACAO;
  protected readonly nomeDaTransportadora = transportadora;

  protected readonly detalhe = httpResource<Detalhe>(() => `/api/envios/${encodeURIComponent(this.id())}`);
  protected readonly avisos = httpResource<Aviso[]>(() => ({ url: '/api/avisos', params: { envio: this.id() } }));
  private readonly alertas = httpResource<Alerta[]>(() => ({ url: '/api/alertas', params: { envio: this.id() } }));

  private ultimo?: Detalhe;
  /** Se uma atualização falhar, mantém o que já estava na tela. */
  protected readonly dados = computed(() => {
    if (this.detalhe.hasValue()) {
      this.ultimo = this.detalhe.value();
    }
    return this.ultimo?.envio.envioId === this.id() ? this.ultimo : undefined;
  });
  /** Mais recente primeiro, pela ordem dos fatos e não pela de chegada. O cadastro fica no fim. */
  protected readonly fatos = computed(() =>
    [...(this.dados()?.linhaDoTempo ?? [])].sort((a, b) =>
      Number(a.versao === 1) - Number(b.versao === 1) || b.ocorridoEm.localeCompare(a.ocorridoEm) || b.versao - a.versao));
  protected readonly naoExiste = computed(() => {
    const erro = this.detalhe.error();
    return erro instanceof HttpErrorResponse && erro.status === 404;
  });
  /** Só o alerta que ainda descreve a situação atual. */
  protected readonly parado = computed(() => {
    const envio = this.dados()?.envio;
    return this.alertas.hasValue() && envio
      ? this.alertas.value().find((a) => a.status === envio.status && Date.parse(a.desde) === Date.parse(envio.ultimoEventoEm ?? ''))
      : undefined;
  });

  constructor() {
    const relogio = setInterval(() => {
      const status = this.dados()?.envio.status;
      if (!document.hidden && status && !finalizado(status)) {
        this.detalhe.reload();
        this.avisos.reload();
        this.alertas.reload();
      }
    }, INTERVALO);
    inject(DestroyRef).onDestroy(() => clearInterval(relogio));
  }
}
