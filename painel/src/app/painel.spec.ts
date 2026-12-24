import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { Envio, quando, tituloDoFato } from './modelo';

const envio = (id: string, extra: Partial<Envio> = {}): Envio => ({
  envioId: id, transportadora: 'rotasul', cidadeDestino: 'Goiania', status: 'EM_TRANSITO', tentativas: 0, ultimoEventoEm: '2026-01-05T12:00:00Z', ...extra,
});

describe('painel', () => {
  let http: HttpTestingController;
  let tela: RouterTestingHarness;
  const texto = () => tela.routeNativeElement!.textContent!.replace(/\s+/g, ' ');
  const estavel = async () => { await TestBed.inject(ApplicationRef).whenStable(); tela.detectChanges(); };
  const abrir = async (url: string) => { tela = await RouterTestingHarness.create(); await tela.navigateByUrl(url); tela.detectChanges(); TestBed.tick(); };
  const pedido = (url: string) => http.expectOne((r) => r.url === url);

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(routes, withComponentInputBinding())] });
    http = TestBed.inject(HttpTestingController);
  });

  it('busca com os filtros da URL e acrescenta a página seguinte', async () => {
    await abrir('/?cidade=Goi&status=EM_TRANSITO');
    const r = pedido('/api/envios');
    expect(r.request.params.toString()).toBe('cidade=Goi&status=EM_TRANSITO');
    r.flush({ envios: [envio('ENV-1')], proxima: 'ENV-1' });
    await estavel();
    expect(texto()).toContain('ENV-1Em trânsito');
    expect(texto()).toContain('Rota Sul');
    [...tela.routeNativeElement!.querySelectorAll('button')].at(-1)!.click();
    const mais = pedido('/api/envios');
    expect(mais.request.params.get('apos')).toBe('ENV-1');
    mais.flush({ envios: [envio('ENV-2')], proxima: null });
    await estavel();
    expect(tela.routeNativeElement!.querySelectorAll('li').length).toBe(2);
    expect(texto()).not.toContain('Carregar mais');
  });

  it('diferencia busca vazia de falha', async () => {
    await abrir('/?numero=X');
    pedido('/api/envios').flush({ envios: [], proxima: null });
    await estavel();
    expect(texto()).toContain('Nenhum envio corresponde');
    await tela.navigateByUrl('/?numero=Y');
    TestBed.tick();
    pedido('/api/envios').flush('', { status: 502, statusText: 'x' });
    await estavel();
    expect(texto()).toContain('Não foi possível carregar os envios');
  });

  it('mostra a linha do tempo na ordem dos fatos, com atrasados e alerta', async () => {
    await abrir('/envios/ENV-1');
    pedido('/api/envios/ENV-1').flush({
      envio: envio('ENV-1', { tentativas: 1 }),
      linhaDoTempo: [
        { versao: 1, tipo: 'miranda.envio.Registrado', ocorridoEm: '2026-02-01T00:00:00Z', tardio: false, status: 'CRIADO', dados: {} },
        { versao: 2, tipo: 'miranda.envio.EmTransito', ocorridoEm: '2026-01-05T12:00:00Z', tardio: false, status: 'EM_TRANSITO', dados: { local: 'Anapolis' } },
        { versao: 3, tipo: 'miranda.envio.Coletado', ocorridoEm: '2026-01-04T12:00:00Z', tardio: true, status: 'EM_TRANSITO', dados: {} },
      ],
    });
    pedido('/api/avisos').flush([{ tipo: 'miranda.envio.Entregue', situacao: 'ENVIADO', atualizadoEm: '2026-01-05T12:00:00Z' }]);
    pedido('/api/alertas').flush([{ status: 'EM_TRANSITO', desde: '2026-01-05T12:00:00.000Z', criadoEm: '2026-01-06T12:00:00Z' }]);
    await estavel();
    const itens = [...tela.routeNativeElement!.querySelectorAll('ol li strong')].map((e) => e.textContent);
    expect(itens).toEqual(['Em trânsito', 'Coletado pela transportadora', 'Envio cadastrado']);
    for (const t of ['Informado com atraso', 'Anapolis', '1 tentativa sem sucesso', 'além do prazo', 'Entrega: enviado']) {
      expect(texto()).toContain(t);
    }
  });

  it('explica quando o envio não existe', async () => {
    await abrir('/envios/NADA');
    pedido('/api/envios/NADA').flush('', { status: 404, statusText: 'x' });
    pedido('/api/avisos').flush([]);
    pedido('/api/alertas').flush([]);
    await estavel();
    expect(texto()).toContain('Não encontramos este envio');
  });

  it('usa horário de Brasília e tolera tipo de evento novo', () => {
    expect(quando('2026-01-05T02:00:00Z')).toContain('04/01/2026');
    expect(quando(null)).toBe('Sem eventos ainda');
    expect(tituloDoFato({ tipo: 'miranda.envio.Inspecionado', dados: {} })).toBe('Inspecionado');
    expect(tituloDoFato({ tipo: 'miranda.envio.Ocorrencia', dados: { motivo: 'AVARIA' } })).toBe('Avaria na encomenda');
  });
});
