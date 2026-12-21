// Dependency-injected Firebase boundary; no trusted user identity comes from request JSON.
export function firebaseGateway({ verifyIdentity, verifyApp, consumeQuota, forward, operatorToken }) {
  return async (req, res) => {
    const send = (status, error) => res.status(status).set('Cache-Control', 'no-store').json({ error });
    const routes = new Set(['/api/tagging/identify', '/api/playlists/generate', '/api/playlists/weekly-refresh']);
    const path = req.path || req.url;
    if (req.method !== 'POST' || !routes.has(path)) return send(404, 'Not found');
    if (!Buffer.isBuffer(req.rawBody) || req.rawBody.length > 128 * 1024) return send(413, 'Invalid request size');
    const auth = req.headers.authorization;
    const appCheck = req.headers['x-firebase-appcheck'];
    if (typeof auth !== 'string' || !auth.startsWith('Bearer ') || typeof appCheck !== 'string') return send(401, 'Firebase sign-in and App Check required');
    let uid;
    try {
      const identity = await verifyIdentity(auth.slice(7));
      await verifyApp(appCheck);
      uid = identity.uid;
      if (typeof uid !== 'string' || !uid) throw new Error('Invalid identity');
    } catch { return send(401, 'Invalid or expired Firebase credentials'); }
    try {
      if (!await consumeQuota(uid)) return send(429, 'Intelligence usage limit reached; try later');
    } catch { return send(503, 'Usage controls unavailable'); }
    // Replace—not forward—any caller-supplied operator credential. Never expose this to Android.
    req.headers.authorization = `Bearer ${operatorToken}`;
    req.url = path;
    return forward(req, res);
  };
}
