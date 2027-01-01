import assert from 'node:assert/strict';
import {runJob,finalText} from '../assets/feiyu-plugin.mjs';
const id='session-fixture', question='2+3';
const msg=(...content)=>({type:'assistant/message',data:{message:{content}}});
const fixture=[msg({type:'text',text:'ignore'}),msg({type:'reasoning',text:'never'},{type:'text',text:'5'})];
let count=0,disposals=0,cancelled=0,finish;
const ctx={get:()=>undefined,agentDefaultModel:{currentSelection:()=>({model:'configured',provider:'local'})},
  agents:{async create(opts){
    assert.equal(opts.agentOptions.model,'configured');
    return {agent:{
      session:{snapshotEvents:()=>fixture},
      followup(m){assert.equal(m.content[0].text,question);count++;},
      async whenIdle(){if(count>1)await new Promise(r=>finish=r);},
      cancel(){cancelled++;finish?.();}
    },dispose(){disposals++;}};
  }}};
const call=async()=>({op:'active'});
const {signal}=new AbortController();
assert.equal(finalText({snapshotEvents:()=>[...fixture,msg({type:'tool-call'})]}),'');
assert.deepEqual(await runJob(ctx,{id,question},signal,call),{op:'done',id,text:'5'});
assert.equal((await runJob(ctx,{id,question},signal,async()=>{throw Error('offline')})).op,'error');
assert.equal((await runJob(ctx,{id,question},signal,async()=>({op:'cancel'}))).op,'stopped');
let checks=0;
assert.equal((await runJob(ctx,{id,question},signal,async()=>({op:++checks>1?'cancel':'active'}))).op,'stopped');
assert.equal(count,2);assert.equal(cancelled,1);assert.equal(disposals,4);
console.log('isolated final response, offline, before-start cancellation, running cancellation, disposal OK');
