// Feiyu local worker. The paired copy is created on the phone only.
// Uses DSH public Agent and Preset services, never the client UI or other sessions.
import {randomBytes, randomUUID, createCipheriv, createDecipheriv} from 'node:crypto';
import {request} from 'node:http';
const key=Buffer.from('__FEIYU_LOCAL_KEY__','base64url');
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));

export function exchange(data, signal) {
  const iv=randomBytes(12), nonce=iv.toString('base64');
  const enc=createCipheriv('aes-256-gcm',key,iv);
  enc.setAAD(Buffer.from('feiyu/request/v1'));
  const body=Buffer.from(JSON.stringify({iv:nonce,data:Buffer.concat([
    enc.update(JSON.stringify({...data,time:Date.now()})),enc.final(),enc.getAuthTag()
  ]).toString('base64')}));
  return new Promise((resolve,reject)=>{
    const req=request({hostname:'127.0.0.1',port:18766,path:'/background',method:'POST',
      agent:false, signal, timeout:data.op==='pull'?17000:3500,
      headers:{'Content-Type':'application/json','Content-Length':body.length}},res=>{
      let size=0;
      const chunks=[];
      res.on('error',reject);
      res.on('data',b=>{if((size+=b.length)>32000)res.destroy(new Error('size'));else chunks.push(b);});
      res.on('end',()=>{
        try {
          if(res.statusCode!==200)throw new Error('offline');
          const wrap=JSON.parse(Buffer.concat(chunks).toString('utf8'));
          const bytes=Buffer.from(wrap.data,'base64');
          const dec=createDecipheriv('aes-256-gcm',key,Buffer.from(wrap.iv,'base64'));
          dec.setAAD(Buffer.from('feiyu/reply/v1/'+nonce));
          dec.setAuthTag(bytes.subarray(-16));
          resolve(JSON.parse(Buffer.concat([dec.update(bytes.subarray(0,-16)),dec.final()]).toString('utf8')));
        }catch(e){reject(e);}
      });
    });
    req.on('timeout',()=>req.destroy(new Error('timeout')));
    req.on('error',reject);
    req.end(body);
  });
}

export function finalText(session) {
  const events=session.snapshotEvents();
  for(let i=events.length-1;i>=0;i--){
    const event=events[i];
    if(event.type!=='assistant/message')continue;
    const blocks=event.data.message.content;
    if(blocks.some(b=>b.type==='tool-call'))return '';
    const value=blocks.filter(b=>b.type==='text').map(b=>b.text).join('\n').trim();
    return value.length>5800?value.slice(0,5799)+'…':value;
  }
  return '';
}

export async function runJob(ctx,job,signal,call=exchange){
  const id=job.id;
  let handle,watch,stopping=false,busy=false,missed=0;
  let stage='创建会话';
  const cancel=()=>{
    if(stopping)return;
    stopping=true;
    try{handle?.agent.cancel({kind:'user'});}catch{}
  };
  signal.addEventListener('abort',cancel,{once:true});
  try {
    const presets=ctx.get('agentPresets');
    const preset=presets?(await presets.resolve(undefined)).id:undefined;
    const selection=ctx.agentDefaultModel.currentSelection();
    if(!selection?.provider||!selection?.model)throw new Error('missing model');
    handle=await ctx.agents.create({
      sessionId:'session-'+randomUUID(),agentOptions:selection,
      ...(preset?{meta:{agentPreset:preset},setup:async scope=>{await presets.mount(scope,preset);}}:{})
    });
    stage='确认任务';
    if(signal.aborted||(await call({op:'status',id},signal)).op!=='active')return {op:'stopped',id};
    watch=setInterval(async()=>{
      if(busy||stopping)return;
      busy=true;
      try{
        const reply=await call({op:'status',id},signal);
        missed=0;
        if(reply.op!=='active')cancel();
      }catch{if(++missed>=3)cancel();}
      finally{busy=false;}
    },1300);
    stage='提交问题';
    handle.agent.followup({id:randomUUID(),role:'user',content:[{type:'text',text:job.question}],source:{kind:'user'}});
    stage='等待本机模型';
    await handle.agent.whenIdle();
    if(stopping)return {op:'stopped',id};
    stage='读取本轮答复';
    const text=finalText(handle.agent.session);
    return text?{op:'done',id,text}:{op:'error',id,text:'本机引擎没有返回最终文字，请核对模型或工具授权。'};
  }catch{
    return stopping?{op:'stopped',id}:{op:'error',id,text:stage+'失败。请检查本机引擎、模型和插件。'};
  }finally{
    clearInterval(watch);
    signal.removeEventListener('abort',cancel);
    try{await handle?.dispose();}catch{}
  }
}

export const name='feiyu-background';
export const inject=['agents','agentDefaultModel'];
export function apply(ctx){
  ctx.effect(()=>{
    const controller=new AbortController(),signal=controller.signal;
    const serve=async()=>{
      let delay=1000;
      while(!signal.aborted){
        try{
          const job=await exchange({op:'pull'},signal);
          delay=1000;
          if(job.op!=='run'){await sleep(350);continue;}
          if(!/^[a-f0-9-]{36}$/.test(job.id)||typeof job.question!=='string'||job.question.length>1200)continue;
          const result=await runJob(ctx,job,signal);
          for(let tries=0;tries<3&&!signal.aborted;tries++){
            try{await exchange(result,signal);break;}catch{await sleep(900);}
          }
        }catch{
          if(!signal.aborted)await sleep(delay);
          delay=Math.min(10000,delay*2);
        }
      }
    };
    void serve();
    return ()=>controller.abort();
  },'feiyu.localWorker()');
}
export default {name,inject,apply};
