"""USB integration stub, loopback only. Does not log request content or credentials."""
from http.server import BaseHTTPRequestHandler,HTTPServer
import json,re,time,os,unicodedata
from pathlib import Path
def norm(s):
    return re.sub(r'[^\w]','',unicodedata.normalize('NFKC',s)).lower()
allowed={
  '请只回复连接成功':('ping','连接成功'),
  'whyistheskyblue':('sky_en','回声模型回答。蓝光更容易被大气散射。'),
  'howmanyminutesareinthreehours':('hours','回声模型回答。三小时是一百八十分钟。'),
  '为什么天空是蓝色的':('sky_cn','回声模型回答。蓝光更容易被大气散射。'),
  '为什么天空是蓝色':('sky_cn','回声模型回答。蓝光更容易被大气散射。'),
  '企鹅为什么不会飞':('penguin','回声模型回答。企鹅的翅膀适合游泳。'),
  '为什么企鹅不会飞':('penguin','回声模型回答。企鹅的翅膀适合游泳。'),
  '水为什么会结冰':('water','回声模型回答。低温下水分子排列成冰晶。'),
  '为什么海水是咸的':('sea','回声模型回答。海水中溶有盐分。'),
  '讲一个笑话':('joke','回声模型已收到请求。')
}
class Mock(BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def do_POST(self):
        self.connection.settimeout(3)
        try:
            n=int(self.headers.get('Content-Length',0))
            if n<=0 or n>18000 or self.path!='/v1/chat/completions': raise ValueError()
            obj=json.loads(self.rfile.read(n))
            if obj['stream'] is not False or obj['model']!='echo-test' or self.headers.get('Authorization'): raise ValueError()
            m=obj['messages']
            if not m or m[-1]['role']!='user' or len(m)>2 or (len(m)==2 and m[0]['role']!='system'):raise ValueError()
            ident,answer=allowed[norm(m[-1]['content'])]
        except Exception:
            print(time.strftime('%H:%M:%S'),'REJECT unexpected request; content discarded',flush=True);self.send_error(400);return
        print(time.strftime('%H:%M:%S'),'POST',ident,'verified',flush=True)
        data=json.dumps({'id':'echo-qa','object':'chat.completion','model':'echo-test','choices':[{'index':0,'message':{'role':'assistant','content':answer},'finish_reason':'stop'}]}).encode()
        self.send_response(200);self.send_header('Content-type','application/json');self.send_header('Content-Length',str(len(data)));self.end_headers();self.wfile.write(data)
if __name__=='__main__':
    end=time.monotonic()+900
    stop=Path('end-echo-test.flag')
    with HTTPServer(('127.0.0.1',18764),Mock) as http:
        http.timeout=1
        print('Ready 127.0.0.1:18764',flush=True)
        while not stop.exists() and time.monotonic()<end:http.handle_request()
        print('Closed',flush=True)
