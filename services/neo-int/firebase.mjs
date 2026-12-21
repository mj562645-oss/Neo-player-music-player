import { randomBytes, createHash } from 'node:crypto';
import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getAppCheck } from 'firebase-admin/app-check';
import { getFirestore, Timestamp } from 'firebase-admin/firestore';
import { onRequest } from 'firebase-functions/v2/https';
import { defineSecret, defineString } from 'firebase-functions/params';
import { createServer, geminiInvoker } from './server.mjs';
import { firebaseGateway } from './gateway.mjs';

initializeApp();
const apiKey = defineSecret('GEMINI_API_KEY');
const model = defineString('GEMINI_MODEL', { description: 'Gemini model ID enabled for this project; no default is assumed' });
const operatorToken = randomBytes(32).toString('hex');
let handler;

// Transactional counters shared across instances. Quotas count attempts, including failed AI calls.
async function consumeQuota(uid) {
  const db = getFirestore();
  const now = Date.now();
  const minute = Math.floor(now / 60000), day = Math.floor(now / 86400000);
  const user = createHash('sha256').update(uid).digest('hex');
  const limits = [
    [`user_${user}_minute_${minute}`, 5],
    [`user_${user}_day_${day}`, 50],
    [`global_day_${day}`, 500]
  ];
  return db.runTransaction(async tx => {
    const refs = limits.map(([key]) => db.collection('_neoIntQuota').doc(key));
    const snapshots = await tx.getAll(...refs);
    if (snapshots.some((snap, i) => (snap.data()?.count || 0) >= limits[i][1])) return false;
    refs.forEach((ref, i) => tx.set(ref, {
      count: (snapshots[i].data()?.count || 0) + 1,
      expiresAt: Timestamp.fromMillis((day + 2) * 86400000)
    }));
    return true;
  });
}

export const neoInt = onRequest({
  region: 'us-central1', memory: '256MiB', timeoutSeconds: 30,
  maxInstances: 2, concurrency: 4, cors: false, secrets: [apiKey]
}, async (req, res) => {
  if (!handler) {
    const server = createServer({ token: operatorToken, invoke: geminiInvoker({
      GEMINI_API_KEY: apiKey.value(), GEMINI_MODEL: model.value()
    }) });
    handler = firebaseGateway({
      verifyIdentity: token => getAuth().verifyIdToken(token, true),
      verifyApp: token => getAppCheck().verifyToken(token),
      consumeQuota, operatorToken,
      forward: (request, response) => new Promise(resolve => {
        response.once('finish', resolve);
        response.once('close', resolve);
        server.emit('request', request, response);
      })
    });
  }
  return handler(req, res);
});
