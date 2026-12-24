import assert from 'node:assert/strict';
import { afterEach, test } from 'node:test';
import worker from './index.js';

const env = { API_ORIGEM: 'https://api.example.com', ASSETS: { fetch: async () => new Response('painel') } };
const original = globalThis.fetch;
afterEach(() => { globalThis.fetch = original; });
const chamar = (url, opcoes) => worker.fetch(new Request(`https://painel.example.com${url}`, opcoes), env);

test('repassa só GET de /api, sem cabeçalhos do visitante', async () => {
  let recebido;
  globalThis.fetch = async (url, opcoes) => { recebido = { url: String(url), opcoes }; return Response.json({ ok: true }); };
  const r = await chamar('/api/envios?numero=ENV', { headers: { Cookie: 'a=b', Authorization: 'Bearer x' } });
  assert.equal(r.status, 200);
  assert.equal(r.headers.get('cache-control'), 'no-store');
  assert.equal(recebido.url, 'https://api.example.com/api/envios?numero=ENV');
  assert.deepEqual(recebido.opcoes.headers, { Accept: 'application/json' });
});

test('não alcança rota interna nem outro método', async () => {
  globalThis.fetch = async () => assert.fail('não deveria chamar a VM');
  assert.equal((await chamar('/api/envios', { method: 'POST' })).status, 405);
  assert.equal(await (await chamar('/interno/reconstruir')).text(), 'painel');
  assert.equal(await (await chamar('/api/../interno/historico')).text(), 'painel');
});

test('VM fora do ar ou redirecionando vira 502', async () => {
  globalThis.fetch = async () => { throw new TypeError('sem rota'); };
  assert.equal((await chamar('/api/envios')).status, 502);
  globalThis.fetch = async () => new Response(null, { status: 302, headers: { Location: 'https://outro' } });
  assert.equal((await chamar('/api/envios')).status, 502);
});
