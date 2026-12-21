import test from 'node:test';
import assert from 'node:assert/strict';
import { firebaseGateway } from './gateway.mjs';
const request = () => ({ method:'POST',path:'/api/playlists/generate',rawBody:Buffer.from('{}'),headers:{authorization:'Bearer user-token','x-firebase-appcheck':'app-token'} });
const response = () => ({code:200,status(v){this.code=v;return this;},set(){return this;},json(v){this.body=v;return this;}});
function make(overrides={}) {
 return firebaseGateway({verifyIdentity:async token=>{assert.equal(token,'user-token');return {uid:'user-1'};},verifyApp:async token=>{assert.equal(token,'app-token');},consumeQuota:async uid=>{assert.equal(uid,'user-1');return true;},operatorToken:'internal',forward:(req,res)=>{res.forwarded=req.headers.authorization;},...overrides});
}
test('Firebase gateway forwards only verified identity and app with internal credential',async()=>{
 const res=response();await make()(request(),res);assert.equal(res.forwarded,'Bearer internal');
});
test('Firebase gateway rejects missing identity and App Check',async()=>{
 for(const name of ['authorization','x-firebase-appcheck']){const req=request();delete req.headers[name];const res=response();await make()(req,res);assert.equal(res.code,401);assert.equal(res.forwarded,undefined);}
});
test('Firebase rejects invalid credentials before quota or model call',async()=>{
 const res=response();await make({verifyIdentity:async()=>{throw Error('secret');},consumeQuota:async()=>assert.fail('quota reached')})(request(),res);assert.equal(res.code,401);assert.ok(!JSON.stringify(res.body).includes('secret'));
});
test('Firebase enforces quota and fails closed on Firestore outage',async()=>{
 for(const consumeQuota of [async()=>false,async()=>{throw Error('private');}]){const res=response();await make({consumeQuota})(request(),res);assert.ok([429,503].includes(res.code));assert.equal(res.forwarded,undefined);}
});
test('Firebase rejects invalid paths and large bodies before credentials',async()=>{
 for(const req of [{...request(),path:'/other'},{...request(),rawBody:Buffer.alloc(128*1024+1)}]){const res=response();await make({verifyIdentity:async()=>assert.fail('auth reached')})(req,res);assert.ok([404,413].includes(res.code));}
});
