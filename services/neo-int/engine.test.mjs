import test from 'node:test';
import assert from 'node:assert/strict';
import { playlistInput, taggingInput, validatePlaylist, validateTags, generate } from './engine.mjs';
import { createServer, openAiInvoker } from './server.mjs';
const body = () => ({ prompt: 'midnight drive', libraryTracks: [{ id: '1', title: 'A', artist: 'B', contentUri: 'private', lyrics: 'secret' }, { id: '2', title: 'C' }], maxTracks: 2 });
const output = () => ({ title: 'Midnight', description: 'A quiet sequence', sequencedTracks: [{ trackId: '1', matchScore: 80, transitionReason: 'Fits the request' }] });
test('request projects only bounded metadata, never paths, lyrics or arbitrary taste payload', () => {
 const value = playlistInput({ ...body(), tasteProfile: { secret: 'private' } });
 assert.ok(!JSON.stringify(value).includes('private')); assert.ok(!JSON.stringify(value).includes('secret'));
});
test('rejects malformed, oversized, duplicate and non-local candidate IDs', () => {
 for (const input of [{}, {...body(), prompt: 'x'.repeat(501)}, {...body(), libraryTracks: [{id:'1'},{id:'1'}]}, {...body(), libraryTracks:[{id:'-1'}]}, {...body(), libraryTracks:[{id:'9223372036854775808'}]}]) assert.throws(() => playlistInput(input));
});
test('small libraries and limits work without demanding three songs', () => {
 assert.equal(playlistInput({...body(), libraryTracks:[{id:'1'}]}).maxTracks,1);
 assert.throws(() => playlistInput({...body(),maxTracks:2.5}));
});
test('rejects invented, duplicate, fractional score, empty and oversized sequences', () => {
 const input=playlistInput(body());
 for (const tracks of [[], [{trackId:'9',matchScore:1,transitionReason:'x'}], [...output().sequencedTracks,...output().sequencedTracks], [{trackId:'1',matchScore:1.5,transitionReason:'x'}]]) assert.throws(() => validatePlaylist({...output(),sequencedTracks:tracks},input));
});
test('weekly delta is calculated from actual IDs including removed unavailable songs', () => {
 const input=playlistInput({...body(),playlist:{prompt:'drive',tracks:['2','3']}},true);
 const result=validatePlaylist({...output(),addedTrackIds:['99'],removedTrackIds:[]},input,true);
 assert.deepEqual(result.addedTrackIds,['1']); assert.deepEqual(result.removedTrackIds,['2','3']);
});
test('tagger cannot self-verify identity or invent artwork', () => {
 const input=taggingInput({filename:'x.mp3',embeddedTitle:'A'});
 const result=validateTags({suggested:{title:'A',artist:'B',coverArtUrl:'https://coverartarchive.org/fake'},provenance:{artist:'verified'},confidence:{overall:100}},input);
 assert.equal(result.result.provenance.artist,'inferred'); assert.equal(result.result.provenance.title,'unchanged');
 assert.equal(result.result.suggested.coverArtUrl,''); assert.equal(result.musicBrainzStatus,'not_queried');
});
test('tag payload omits supplied audio and library context', () => {
 assert.ok(!JSON.stringify(taggingInput({filename:'x',audioFeatures:{energy:1},libraryContext:['secret']})).includes('secret'));
});
test('provider only receives sanitized data', async () => {
 await generate('playlist',body(),async (task,input)=>{assert.equal(input.libraryTracks[0].contentUri,undefined);return output();});
});
test('OpenAI model must be explicitly configured', async () => {
 await assert.rejects(openAiInvoker({OPENAI_API_KEY:'fake'})('task',{}));
});
test('OpenAI adapter sends key in header and rejects incomplete output', async () => {
 const invoke=openAiInvoker({OPENAI_API_KEY:'fake',OPENAI_MODEL:'configured-model'}, async (url,options)=>{
  assert.ok(!url.includes('fake')); assert.equal(url,'https://api.openai.com/v1/responses'); assert.equal(options.headers.authorization,'Bearer fake'); assert.equal(JSON.parse(options.body).store,false);
  return new Response(JSON.stringify({candidates:[{finishReason:'MAX_TOKENS',content:{parts:[{text:'{}'}]}}]}));
 });
 await assert.rejects(invoke('task',{}));
});
test('HTTP server fails closed, validates before provider, never leaks provider errors', async t => {
 let calls=0;
 const server=createServer({token:'test-only',invoke:async()=>{calls++;throw new Error('SECRET');}});
 await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
 t.after(()=>new Promise(resolve=>server.close(resolve)));
 const url=`http://127.0.0.1:${server.address().port}/api/playlists/generate`;
 assert.equal((await fetch(url,{method:'POST'})).status,401);
 const post=data=>fetch(url,{method:'POST',headers:{authorization:'Bearer test-only','content-type':'application/json'},body:JSON.stringify(data)});
 assert.equal((await post({})).status,400);assert.equal(calls,0);
 const res=await post(body());assert.equal(res.status,502);assert.ok(!(await res.text()).includes('SECRET'));
});
test('unconfigured access does not allow AI calls', async t=>{
 const server=createServer({token:''});await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
 t.after(()=>new Promise(resolve=>server.close(resolve)));
 const res=await fetch(`http://127.0.0.1:${server.address().port}/api/tagging/identify`,{method:'POST'});assert.equal(res.status,503);
});
test('OpenAI completed Responses output is parsed and validated', async () => {
 const invoke=openAiInvoker({OPENAI_API_KEY:'fake',OPENAI_MODEL:'configured-model'},async()=>new Response(JSON.stringify({
  status:'completed',output:[{type:'message',content:[{type:'output_text',text:JSON.stringify(output())}]}]
 })));
 const result=await generate('playlist',body(),invoke);
 assert.equal(result.source,'openai');assert.equal(result.sequencedTracks[0].trackId,'1');
});
test('OpenAI refusals, empty and truncated responses never become recommendations', async () => {
 for(const envelope of [
  {status:'completed',output:[{type:'message',content:[{type:'refusal',refusal:'no'}]}]},
  {status:'completed',output:[]},
  {status:'incomplete',output:[{type:'message',content:[{type:'output_text',text:'{}'}]}]}
 ]){
  const invoke=openAiInvoker({OPENAI_API_KEY:'fake',OPENAI_MODEL:'configured-model'},async()=>new Response(JSON.stringify(envelope)));
  await assert.rejects(invoke('task',{}));
 }
});
test('OpenAI error and oversized response are rejected', async () => {
 for(const response of [new Response('private provider error',{status:429}),new Response('x'.repeat(256*1024+1))]){
  const invoke=openAiInvoker({OPENAI_API_KEY:'fake',OPENAI_MODEL:'configured-model'},async()=>response);
  await assert.rejects(invoke('task',{}));
 }
});
