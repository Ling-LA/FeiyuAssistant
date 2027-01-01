package io.github.ling.echocheck;

import java.nio.charset.StandardCharsets;

/** Render only text. No links, scripts, embedded images, or automatic network activity. */
final class AnswerCopy {
    static String html(String s){
        String body=android.text.TextUtils.htmlEncode(s);
        return "<!doctype html><html lang=zh-CN><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"+
          "<meta http-equiv=Content-Security-Policy content=\"default-src 'none'; style-src 'unsafe-inline'\">"+
          "<title>肥鱼助手 · 任务结果</title><style>html{color-scheme:light dark}main{max-width:43em;margin:7vh auto;padding:1.4em;font:18px/1.85 system-ui;"+
          "overflow-wrap:anywhere;white-space:pre-wrap}h1{font-size:.85em;letter-spacing:.09em;color:#139988}</style>"+
          "<main><h1>肥鱼助手 · 任务结果</h1>"+body+"</main></html>";
    }
    static void choose(Dashboard a,String text){
        if(!Phone.unlocked(a)||text.isEmpty())return;
        new FrostDialog.Builder(a).setTitle("另存答复到下载目录").setSymbol(Glass.FOLDER)
          .setItems(new String[]{"纯文本 · TXT","离线网页 · HTML","分页演示文稿 · PPTX"},(dlg,i)->{
              if(!Phone.unlocked(a))return;
              if(i==2){
                  PhoneSave.copy(a,"pptx",Deck.MIME,out->Deck.write(a.getAssets().open("feiyu-layout.pptx"),out,text));return;
              }
              PhoneSave.copy(a,i==0?"txt":"html",i==0?"text/plain":"text/html",
                  out->out.write((i==0?text:html(text)).getBytes(StandardCharsets.UTF_8)));
          }).setNegativeButton("取消",null).show();
    }
}
