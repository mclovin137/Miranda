/**
 * Serve o painel e repassa /api para a VM. Só GET, só /api e sem cookies nem cabeçalhos do visitante:
 * cadastro, webhooks e rotas internas nunca passam por aqui.
 */
export default {
  async fetch(pedido, env) {
    const url = new URL(pedido.url);
    if (!url.pathname.startsWith('/api/')) {
      return env.ASSETS.fetch(pedido);
    }
    if (pedido.method !== 'GET') {
      return new Response(null, { status: 405, headers: { Allow: 'GET' } });
    }
    const destino = new URL(url.pathname + url.search, env.API_ORIGEM);
    if (destino.origin !== new URL(env.API_ORIGEM).origin || !destino.pathname.startsWith('/api/')) {
      return new Response(null, { status: 400 });
    }
    try {
      const resposta = await fetch(destino, { headers: { Accept: 'application/json' }, redirect: 'manual', signal: AbortSignal.timeout(8000) });
      return new Response(resposta.body, {
        status: resposta.status >= 300 && resposta.status < 400 ? 502 : resposta.status,
        headers: {
          'Content-Type': resposta.headers.get('Content-Type') ?? 'application/json',
          'Cache-Control': 'no-store',
          'X-Content-Type-Options': 'nosniff',
        },
      });
    } catch {
      return Response.json({ erro: 'serviço indisponível' }, { status: 502 });
    }
  },
};
