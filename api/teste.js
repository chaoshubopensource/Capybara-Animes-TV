// Teste: o Anistream aceita pedido vindo do servidor da Vercel? (um pedido só, endereço público, sem chave)
module.exports = async (req, res) => {
  try {
    const r = await fetch('https://app.anistream.biz/System/Info/Public', { signal: AbortSignal.timeout(8000) });
    const t = await r.text();
    res.setHeader('Cache-Control', 's-maxage=600');
    res.status(200).json({ status: r.status, json: t.trim().startsWith('{'), bloqueio: /cloudflare|just a moment|attention required/i.test(t) });
  } catch (e) {
    res.status(200).json({ erro: e.name });
  }
};
