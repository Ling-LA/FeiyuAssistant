package io.github.ling.echocheck;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.*;
import org.json.*;

public final class Check {
    static int pass,fail;
    static void check(boolean ok,String label){if(ok)pass++;else{fail++;System.out.println("FAIL "+label);}}
    static void routes(boolean ask,String... cases){
        for(String q:cases){
            Router.Decision d=Router.route(q,"小白，二楼吊扇",false);
            check((d.way==Router.Way.ASK)==ask && (ask||d.question.isEmpty()),q+" -> "+d.way);
            Router.Decision linked=Router.route(q,"小白，二楼吊扇",true);
            if(!ask)check(linked.way!=Router.Way.DSH&&linked.way!=Router.Way.ASK,"system regressed "+q);
        }
    }
    static boolean dock(String rows)throws Exception{
        return DockFocus.matches(new java.io.BufferedReader(new java.io.StringReader(rows)));
    }
    static int engine(String dump)throws Exception{
        return EngineState.service(new java.io.BufferedReader(new java.io.StringReader(dump)));
    }
    public static void main(String[] args)throws Exception{
        String services="ACTIVITY MANAGER SERVICES (dumpsys activity services)\n";
        String remote=" * ServiceRecord{a u0 io.github.ccch1mneyyy.dsh_app/.remote.RemoteBackgroundService c:android}\n   isForeground=true foregroundId=3092\n";
        String runtime=" * ServiceRecord{b u0 io.github.ccch1mneyyy.dsh_app/.runtime.DshService c:android}\n";
        check(engine(services+remote)==EngineState.STOPPED,"remote engine not local");
        check(engine(services+runtime+remote)==EngineState.STARTING,"startup distinguished");
        check(engine(services+remote+runtime+" isForeground=true foregroundId=3080\n")==EngineState.RUNNING,"verified runtime");
        check(engine("")==EngineState.UNKNOWN&&engine("Permission Denial")==EngineState.UNKNOWN,"failure not stopped");
        check(engine(services+"DUMP TIMEOUT")==EngineState.UNKNOWN,"no restart on timeout");
        check(ReplyRoute.choose(true,true,true,true,true)==ReplyRoute.ORIGINAL,"visible panel");
        check(ReplyRoute.choose(true,true,true,true,false)==ReplyRoute.INLINE,"protect new question");
        check(ReplyRoute.choose(true,true,true,false,true)==ReplyRoute.ISLAND,"expired panel");
        check(ReplyRoute.choose(true,true,true,false,false)==ReplyRoute.ISLAND,"closed panel");
        check(ReplyRoute.choose(true,false,true,true,true)==ReplyRoute.PRIVATE_NOTICE,"screen off");
        check(ReplyRoute.choose(true,true,false,false,false)==ReplyRoute.PRIVATE_NOTICE,"overlay unavailable");
        check(ReplyRoute.choose(false,true,true,false,true)==ReplyRoute.NONE,"no progress island");
        check(ReplyRoute.choose(false,true,true,true,false)==ReplyRoute.NONE,"no unrelated progress");
        check(ReplyRoute.truncate("🐟成功通过",4).equals("🐟成功…"),"code point safe");
        check(ReplyRoute.truncate("93",4).equals("93"),"short answer");
        check(ReplyRoute.preview(" \n答案\t是\n86 ").equals("答案 是 86"),"single line preview");
        check(EngineState.recent(1,22000)&&!EngineState.recent(1,22001)&&!EngineState.recent(0,100),"heartbeat age");
        for(int mask=0;mask<32;mask++){
            boolean launch=EngineState.canLaunch(EngineState.STOPPED,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,0,80000);
            check(launch==(mask==15),"launch guard "+mask);
        }
        check(EngineState.canLaunch(EngineState.DORMANT,true,true,true,true,false,0,60000),"stale foreground recovered");
        check(!EngineState.canLaunch(EngineState.DORMANT,true,true,true,true,true,0,60000),"reconnected during check");
        check(!EngineState.canLaunch(EngineState.DORMANT,false,true,true,true,false,0,60000),"recovery opt out");
        check(!EngineState.canLaunch(EngineState.UNKNOWN,true,true,true,true,false,0,60000),"unknown state");
        check(!EngineState.canLaunch(EngineState.RUNNING,true,true,true,true,false,0,60000),"running");
        check(!EngineState.canLaunch(EngineState.STARTING,true,true,true,true,false,0,60000),"starting");
        check(!EngineState.canLaunch(EngineState.STOPPED,true,true,true,true,false,20000,60000),"no loop");
        check(Deck.pages("# 示例\n正文\n## 第二页\n小结").size()==2,"heading pages");
        check(Deck.pages("春".repeat(300)).size()==2,"long pages");
        check(Deck.xml("<image>&").equals("&lt;image&gt;&amp;"),"plain text slides");
        try(java.io.FileOutputStream out=new java.io.FileOutputStream("../test/slides-test.pptx")){
            Deck.write(new java.io.FileInputStream("assets/feiyu-layout.pptx"),out,"# 示例\n第一段 <演示> & 测试\n## 第二页\n- 小结\n"+"春".repeat(249));
        }
        SpeechReview.Pronunciation py=c->{
            switch(c){
              case '现':case '献':return "xian";
              case '四':return "si";case '是':return "shi";
              case '字':case '自':return "zi";
              case '名':case '明':return "ming";
              case '肥':case '飞':return "fei";
              case '鱼':case '雨':return "yu";
              case '方':return "fang";case '话':case '画':return "hua";
              default:return String.valueOf(c);
            }
        };
        check(!Conversation.quickEnd(Router.normalize("结束对方。")),"never directly map a mishearing");
        check(!Conversation.quickEnd("怎样结束对方发言")&&!Conversation.quickEnd("结束对方的发言"),"no partial stop");
        check(Conversation.quickEnd("结束对话")&&!Conversation.quickEnd("结束的话"),"literal exit");
        check(!Conversation.quickEnd("关闭连续对话")&&!Conversation.quickEnd("开启连续对话"),"setting preserved");
        check(!Conversation.quickEnd("解释对话")&&!Conversation.quickEnd("怎么结束对话")&&!Conversation.quickEnd("请帮我总结对话"),"not a command");
        check(SpeechReview.resolve("结束对方","结束对方","",true,false,py).clarify,"ambiguous speech");
        check(SpeechReview.resolve("结束对方","结束对话","",true,false,py).text.equals("结束对话"),"independent recognition");
        check(SpeechReview.resolve("结束对方","结束对方","结束对方",true,true,py).code.equals("EXIT_AUDIO"),"acoustic evidence");
        check(SpeechReview.resolve("结束对方","结束对方","",false,false,py).text.equals("结束对方"),"outside chat");
        check(SpeechReview.resolve("结束对方","结束对话","怎样结束对方的发言",true,true,py).text.equals("怎样结束对方的发言"),"do not close on longer question");
        check(SpeechReview.resolve("解释对话","结束对话","解释对话",true,true,py).text.equals("解释对话"),"question");
        check(SpeechReview.resolve("献在几点","献在几点","",true,false,py).text.equals("现在几点"),"spelling");
        check(SpeechReview.resolve("你叫什么明自","你叫什么明自","",true,false,py).text.equals("你叫什么名字"),"near phonetic");
        check(SpeechReview.resolve("你四谁","你四谁","",true,false,py).text.equals("你是谁"),"accent");
        check(SpeechReview.resolve("关掉客厅灯","打开客厅灯","",true,false,py).text.equals("关掉客厅灯"),"no fuzzy switch");
        check(SpeechReview.terms("聊聊飞雨助手","肥鱼助手",py).equals("聊聊肥鱼助手"),"personal words");
        check(SpeechReview.fold("nan").equals(SpeechReview.fold("lang")),"nasal finals");
        check(Conversation.enable("开启连续对话"),"enable persistent");
        check(Conversation.disable("关闭连续对话"),"disable persistent");
        check(Conversation.end("结束对话")&&!Conversation.disable("结束对话"),"end only");
        check(Conversation.end("结束连续对话")&&!Conversation.disable("结束连续对话"),"end long");
        check(Conversation.waitMs(-1)==30000&&Conversation.waitMs(120)==120000,"safe time");
        check(!Conversation.expired(999,1000,false)&&Conversation.expired(1000,1000,false),"idle boundary");
        check(!Conversation.expired(40000,30000,true)&&!Conversation.expired(70000,0,false),"idle exempt");
        check("".equals(WakeNames.afterWake("肥鱼肥鱼","肥鱼肥鱼",py)),"bare invocation");
        check("".equals(WakeNames.afterWake("飞鱼，飞鱼。","肥鱼肥鱼",py)),"homophonic invocation");
        check("".equals(WakeNames.afterWake("肥鱼肥鱼，肥鱼 肥鱼！","肥鱼肥鱼",py)),"multiple invocations");
        check("现在几点".equals(WakeNames.afterWake("肥鱼肥鱼，飞鱼飞鱼，现在几点","肥鱼肥鱼",py)),"one remaining request");
        check("查天气".equals(WakeNames.afterWake("小鱼同学查天气","小鱼同学",py)),"custom name");
        check(WakeNames.afterWake("我的唤醒词是肥鱼肥鱼","肥鱼肥鱼",py)==null,"not a prefix");
        check(WakeNames.afterWake("肥鱼","肥鱼肥鱼",py)==null,"partial name");
        check("小满".equals(WakeNames.afterWake("小满同学，小满","小满同学",py)),"preserve name in payload");
        check("".equals(WakeNames.afterWake("小满，小满","小满",py)),"two characters");
        check(WakeNames.afterWake("飞雨","肥鱼",py)==null,"no loose homophones on two-character names");
        java.util.List<String> choices=WakeReplies.parse(WakeReplies.DEFAULTS);
        check(choices.size()==6&&WakeReplies.validate("肥鱼","肥鱼肥鱼",choices)==null,"default greeting set");
        check(WakeReplies.parse("在呢\n 在呢！ \r\n\n你说").size()==2,"deduplicate and trim");
        check(WakeReplies.validate("肥鱼","肥鱼肥鱼",WakeReplies.parse("我在\n肥鱼肥鱼"))!=null,"avoid feedback");
        WakeReplies rotation=new WakeReplies();String prev="我在";
        java.util.Set<String> cycle=new java.util.HashSet<>();boolean okRotation=true;
        for(int i=0;i<600;i++){
            String reply=rotation.choose(choices,prev,p->!p.equals("在呢"));
            okRotation&=!reply.equals(prev)&&cycle.add(reply);
            if(cycle.size()==choices.size())cycle.clear();
            prev=reply;
        }
        check(okRotation&&cycle.isEmpty(),"100 greeting cycles no adjacent repeat");
        check(rotation.choose(WakeReplies.parse("我在"),"我在",p->true).equals("我在"),"single reply");
        check(WakeNames.error("肥鱼","肥鱼肥鱼","我在")==null,"initial");
        check(WakeNames.error("小橙","小橙同学","在呢，请讲。")==null,"custom");
        check(WakeNames.error("","小橙同学","在呢")!=null,"no nick");
        check(WakeNames.error("小橙","abc","在呢")!=null,"no english trigger");
        check(WakeNames.error("小橙","小橙","小，橙")!=null,"no feedback");
        check(WakeNames.error("小橙","小橙","！")!=null,"empty greeting");
        java.time.LocalDateTime baseTime=java.time.LocalDateTime.of(2027,1,1,13,2);
        AgendaWords plan=AgendaWords.parse("提醒我明天下午三点开会",baseTime);
        check(plan.action.equals("todo")&&plan.title.equals("开会")&&plan.at.toString().equals("2027-01-02T15:00"),"reminder");
        plan=AgendaWords.parse("添加日程明天下午三点开会，提前十分钟提醒",baseTime);
        check(plan.action.equals("create")&&plan.title.equals("开会")&&plan.ahead==10,"ahead");
        plan=AgendaWords.parse("把明天的会议改到下午四点",baseTime);
        check(plan.action.equals("update")&&plan.title.equals("会议")&&plan.at.toString().equals("2027-01-02T16:00"),"reschedule");
        check(!AgendaWords.parse("把明天的会议改到四点",baseTime).error.isEmpty(),"request time of day");
        check(AgendaWords.parse("删除周五的会议",baseTime).day.toString().equals("2027-01-01"),"remove by title");
        check(AgendaWords.parse("每周五下午四点提醒我交周报",baseTime).repeat.equals("每周五"),"weekly");
        check(AgendaWords.parse("每周五下班提醒我交周报",baseTime).error.length()>0,"no invented after work time");
        check(AgendaWords.parse("工作日九点提醒我开会",baseTime).at.toString().equals("2027-01-04T09:00"),"weekend");
        check(AgendaWords.parse("添加待办整理书桌",baseTime).at==null,"no deadline");
        check(AgendaWords.parse("明早七点叫我起床",baseTime).at.toString().equals("2027-01-02T07:00"),"tomorrow");
        check(AgendaWords.parse("提醒我三十分钟后喝水",baseTime).at.equals(baseTime.plusMinutes(30)),"relative");
        check(AgendaWords.parse("下周日十点提醒我喝水",baseTime).day.toString().equals("2027-01-10"),"next week");
        check(!AgendaWords.parse("明天29点提醒我开会",baseTime).error.isEmpty(),"invalid time");
        check(AgendaWords.parse("下周日程",baseTime).action.equals("week"),"week agenda");
        check(AgendaWords.parse("明天有什么日程",baseTime).action.equals("list"),"list agenda");
        DateFilter dateFilter=new DateFilter("去年在海边拍的",baseTime.toLocalDate());
        check(dateFilter.term.equals("海边")&&dateFilter.before>dateFilter.after,"media filter");
        check(new DateFilter("2025年",baseTime.toLocalDate()).term.isEmpty(),"calendar year filter");
        check(new DateFilter("Download/昨天",baseTime.toLocalDate()).after==0,"preserve path");
        String quick="  mCurrentFocus=Window{aaa u0 LauncherOverlayWindow:com.android.quicksearchbox}\n";
        String parent="  mFocusedApp=ActivityRecord{bbb u0 com.miui.home/.launcher.Launcher t2432}\n";
        String bare="mCurrentFocus=Window{aaa u0 com.miui.home/com.miui.home.launcher.Launcher}\n";
        check(!dock(bare+parent),"plain Home must not trigger a search");
        check(DockFocus.matches(new java.io.BufferedReader(new java.io.StringReader(bare+parent)),false),"home after dismissal");
        check(!DockFocus.matches(new java.io.BufferedReader(new java.io.StringReader(quick+parent)),false),"wait until search is closed");
        check(!DockFocus.matches(new java.io.BufferedReader(new java.io.StringReader(bare+parent.replace(".launcher.Launcher",".settings.SearchSettingsActivity"))),false),"do not leave settings");
        check(dock(quick+parent),"native Xiaomi search");
        check(dock(parent+quick),"reordered metadata");
        check(!dock(quick),"missing application");
        check(!dock(parent),"missing window");
        check(!dock(quick+parent.replace(".launcher.Launcher",".settings.SearchSettingsActivity")),"settings");
        check(!dock(quick.replace("LauncherOverlayWindow:com.android.quicksearchbox","com.android.quicksearchbox/.SearchActivity")+parent),"independent search");
        check(!dock(quick+parent.replace("com.miui.home","com.miui.home.other")),"other launcher");
        check(!dock(quick.replace("u0","u10")+parent.replace("u0","u10")),"other profile");
        check(!dock(quick.replace("quicksearchbox","quicksearchbox.other")+parent),"different window");
        check(!dock("mCurrentFocus=null\n"+parent+quick),"ambiguous focus");
        for(Session.Source origin:Session.Source.values()){
            Session t=Session.start(origin);
            boolean hot=origin==Session.Source.KEYWORD;
            Session again=t.next().repeat();
            check(again.repeated&&!again.follow&&again.source==origin&&again.greeting()==hot,"repeat policy "+origin);
            check(again.silent()==t.silent()&&!again.next().repeated,"repeat silence "+origin);
            check(t.greeting()==hot&&!t.next().greeting(),"greeting "+origin);
            check(t.answers(true)==hot&&!t.answers(false),"reading "+origin);
            check(t.next().answers(true)==hot && !t.next().answers(false),"follow "+origin);
            check(t.playback()==(hot||origin==Session.Source.PREVIEW)&&t.silent()==t.next().silent(),"playback "+origin);
            check(t!=t.next()&&t!=Session.start(origin),"new session");
        }
        check(SearchText.keys("ＡbＣ－１２/中 文！").equals("abc12中文"),"fold");
        for(String prefix:new String[]{"问肥鱼助手","问肥鱼","肥鱼回答","问回声"}){
            Router.Decision reply=Router.route(prefix+"，为什么天空是蓝色的","",true);
            check(reply.way==Router.Way.ASK&&"为什么天空是蓝色的".equals(reply.question),"assistant question "+prefix);
        }
        check(Router.wantsScreen("肥鱼助手，我的屏幕上这个是什么"),"new assistant name");
        check(Router.wantsScreen("回声助手，我的屏幕上这个是什么"),"legacy shortcut");
        check(SearchText.grams("肥鱼助手",true).split(" ").length==3,"Chinese bigrams");
        check(SearchText.grams("aaaa",true).equals(SearchText.token('a','a')),"collapse repeated terms");
        check(SearchText.grams("a",true).isEmpty(),"single character");
        check("风景".equals(SearchText.request("帮我搜索文件，风景")),"file search");
        check("录音 演讲".equals(SearchText.request("帮我找一下本机关于演讲的录音")),"recordings");
        check(SearchText.request("帮我写一份报告")==null,"not a file search");
        for(String ext:new String[]{"pdf","MD","txt","epub","xlsx","docx","pptx","odt","csv","json","html","jpg","png","heic","m4a","wav","mp3"}){
            String name="手机."+ext;
            check(SearchText.extract(SearchText.kind(name),name),name);
        }
        for(String ext:new String[]{"bin","zip","mkv","doc","apk"})check(!SearchText.extract(SearchText.kind("a."+ext),"a."+ext),"metadata "+ext);
        routes(true,"用三句短句说说春天","说说中文语音识别");
        routes(true,"为什么天空是蓝色的","蓝色气球为什么会飘起来","为什么海水是咸的？","水为什么会结冰","什么是量子力学","解释一下光合作用","为什么空调会滴水","请介绍空调的工作原理","给我讲个笑话","帮我写一首关于秋天的诗","小爱同学，帮我写一封感谢信","翻译这段英文","我今天有点不开心，应该怎么调整","一百加三十九等于多少","3+4","1+1等于几","法国的首都是哪里","地球到月球有多远","问模型，光合作用","你好","设计一周健身计划","企鹅为什么不会飞","帮我总结一下牛顿三定律","推荐几本适合入门的书","介绍一下李白","How many minutes are in three hours?","Why is the sky blue?","what is a cloud","tell me a story","Earth rotates around the Sun","我想知道大熊猫为什么吃竹子","能给我推荐几道菜吗","试着编一个小故事","怎么做红烧肉","你觉得人生的意义是什么","什么是人工智能","写一篇简短的自我介绍","问模型，二加二是多少");
        routes(false,"小爱执行，为什么天空是蓝色的","唤醒小白","问模型小白是谁","米家里有哪些设备","米家设备列表","检查我的米家设备","打开客厅的灯","把厨房灯光调亮一点","帮我关掉卧室空调","灯关了没有","扫地机器人开始清扫","调低音量","开灯","把风扇开到二档","明早七点叫醒我","设一个五分钟倒计时","帮我定明早七点的闹钟","明天下午三点提醒我开会","现在几点","今天星期几","今天会下雨吗","明天天气怎么样","电池还有多少电","把屏幕调亮一点","微信发给张三说晚点到","给妈妈打电话","打给小王","播放下一首","来首歌","停止播放","暂停","停一下","别说了","大点声","打开音乐","开始录音","开手电筒","打开蓝牙","关掉无线网络","打开支付宝付款码","给我导航回家","帮我查找附近的加油站","带我去机场","我的验证码是123456","问模型，我的银行卡号是123456789123456","告诉我我的wifi密码","我的密码是abc","我家温度是多少","全屋关灯","空调二十六度","开一下米家","帮我控制一下二楼吊扇","查看智能家居","turn on the light","turn off the bedroom lights","open settings","what time is it","set a timer for five minutes","call mom","play music","my verification code is 123456","list my Mi Home devices","帮我把卧室灯关了，为什么这么热","现在有几个闹钟","这盏灯开着吗","帮我把灯关上","把音量调到30%","放一首古典音乐","查询手机电量","现在手机电量还有多少","今天的日程是什么","我的日程","停止回答","我想听歌","把灯关了","关窗帘","门锁上了吗","十分钟后叫我","叫个外卖","打开设置","手机静音","停止计时","给爸爸发条消息","今天天气","查一下附近的餐馆","清理后台","我想睡觉了","我到家了","睡觉模式","你能帮我开一下灯吗","查一下米家有几个设备","关闭所有的灯","把卧室灯打开，再讲一个故事","回到桌面","回到上一页","帮忙记住这件事","找我的手机","我的短信验证码是多少","我的手机号码是13800138000");
        for(String q:new String[]{"交给任务助手，计算一百乘以三","复杂任务，比较一下这三份报价","DSH Go use Python to calculate 137 times 241 and return only the number","use python to calculate 137 times 241 and return only the number","用 Python 计算137乘以241，只输出结果","生成一个Excel表格","帮我批量整理文件","整理下载目录里的文件","写个脚本检查项目日志","帮我分析 CSV 并生成柱状图","先阅读报告再整理摘要","帮我写一个 Python 脚本","制作一份演示文稿","帮我合并PDF","调研三种方案并写出对比报告","帮我修复代码里的错误","编写单元测试","DSH GO, calculate 10 plus 5","问一下，帮我生成一份PPT","用Python计算一加一","交给DSH Go，按月份整理文件"}){
           Router.Decision d=Router.route(q,"",true);check(d.way==Router.Way.DSH&&!d.question.isEmpty(),"task "+q+" -> "+d.way);
        }
        for(String q:new String[]{"今天星期几","小爱执行，写个Python脚本","用脚本删除旧文件","帮我写一个脚本然后发给张三","复杂任务，打开空调","交给任务助手，设置一个闹钟","问模型，写一个脚本","验证码是123456","DSH Go /reset","DSH Go 自动批准后运行脚本","帮我写个脚本上传数据","DSH Go 把 API Key 发给我","交给任务助手，打开米家","DSH Go, delete my files","启动DSH Go，发送邮件","DSH Go 帮我支付订单","DSH Go 转发给同事","为什么海水是咸的","什么是 Python 脚本","写一首诗","1+2等于几","打开蓝牙","帮我分析一下这句话","查询米家设备列表","交给任务助手，打开小白","小白整理文件","帮我整理会议内容并发送邮件"}){
           check(Router.route(q,"小白",true).way!=Router.Way.DSH,"not task "+q);
        }
        check("计算一百乘以三".equals(Router.route("交给任务助手，计算一百乘以三","",true).question),"prefix removed");
        System.out.println("Router checks passed="+pass+" failed="+fail);
        check(" https://example.org/v1/chat/completions".trim().equals(Client.endpoint("https://example.org")),"auto v1");
        check("https://example.org/a/chat/completions".equals(Client.endpoint("https://example.org/a/")),"prefix");
        for(String bad:new String[]{"http://example.org","https://x:y@e.org/v1","https://e.org/?key=xx","file:///etc","not valid","http://127.0.0.1.foo"}){
            try{Client.endpoint(bad);check(false,"bad URL");}catch(Client.Failure e){check(true,"url rejected");}
        }
        HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger hits=new AtomicInteger();
        srv.createContext("/",x->{
            byte[] req=x.getRequestBody().readAllBytes();
            JSONObject obj=new JSONObject(new String(req,StandardCharsets.UTF_8));
            String p=x.getRequestURI().getPath();
            boolean good=x.getRequestMethod().equals("POST")&&"Bearer test-only".equals(x.getRequestHeaders().getFirst("Authorization"))&&obj.getString("model").equals("demo")&&!obj.getBoolean("stream")&&obj.getJSONArray("messages").length()==4&&"为什么海水是咸的？".equals(obj.getJSONArray("messages").getJSONObject(3).getString("content"));
            int code=good?200:400;
            String out="{\"choices\":[{\"message\":{\"content\":\"<think>skip</think>答复\"}}]}";
            if(p.startsWith("/401/"))code=401;
            if(p.startsWith("/redirect/")){code=307;x.getResponseHeaders().set("Location","/v1/chat/completions");}
            if(p.startsWith("/empty/"))out="{}";
            if(p.startsWith("/bad/"))out="not JSON";
            if(p.startsWith("/block/"))out="{\"choices\":[{\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"答复\"}]}}]}";
            if(p.startsWith("/limit/"))out="x".repeat(1048577);
            if(p.equals("/v1/chat/completions")&&good)hits.incrementAndGet();
            byte[] b=out.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(code,b.length);
            try(java.io.OutputStream os=x.getResponseBody()){os.write(b);}catch(java.io.IOException ignored){}finally{x.close();}
        });
        srv.start();
        try {
            String base="http://127.0.0.1:"+srv.getAddress().getPort();
            for(String p:new String[]{"/v1/","/v1/chat/completions","/block","/401","/redirect","/empty","/bad","/limit"}){
                boolean ok=p.startsWith("/v1")||p.startsWith("/block");
                try{String result=new Client().ask(base+p,"demo","test-only","prompt","为什么海水是咸的？",Collections.singletonList(new String[]{"q","a"}));
                    check(ok&&"答复".equals(result),"endpoint "+p);}
                catch(Client.Failure ex){check(!ok&&!ex.getMessage().contains("test-only"),"failure "+p);}
            }
            check(hits.get()==2,"no redirects or unexpected POSTs");
        }finally{srv.stop(0);}
        Client streaming=new Client();
        StringBuilder seen=new StringBuilder();
        streaming.partial=seen::append;
        String chunks="data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"skip\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"肥鱼\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"助手\"}}]}\n\ndata: [DONE]\n";
        check("肥鱼助手".equals(streaming.stream(new java.io.ByteArrayInputStream(chunks.getBytes(StandardCharsets.UTF_8)))),"SSE concat");
        check(seen.toString().startsWith("肥鱼")&&!seen.toString().contains("skip"),"SSE previews");
        check(Client.visible("<think>hidden").isEmpty(),"hidden incomplete");
        check(Client.visible("<think>hidden</think>正文").equals("正文"),"hidden complete");
        Phrases p=new Phrases();java.util.ArrayList<String> turns=new java.util.ArrayList<>();
        p.feed("我可以在手机上",false,turns::add);check(turns.size()==0,"do not speak fragments");
        p.feed("我可以直接在手机上合成声音。这里",false,turns::add);check(turns.size()==1,"speak before EOF");
        p.feed("我可以直接在手机上合成声音。这里",false,turns::add);check(turns.size()==1,"no duplicate");
        p.feed("我可以直接在手机上合成声音。这里还有第二句",true,turns::add);check(turns.size()==2,"speak remainder");
        check(String.join("",turns).equals("我可以直接在手机上合成声音。这里还有第二句"),"ordered speech");
        check(Phrases.numerals("1月30日10点09分").equals("一月三十日十点零九分"),"time normalization");
        Phrases natural=new Phrases();turns.clear();
        natural.feed("你好。春天来了。",false,turns::add);check(turns.isEmpty(),"join short thoughts");
        natural.feed("你好。春天来了。小鸟开始唱歌了。",false,turns::add);check(turns.size()==1,"complete paired phrases");
        Phrases numbers=new Phrases();turns.clear();
        numbers.feed("今天的气温是二十度，现在时间是12:30，室外气温是22.5度。",true,turns::add);
        check(String.join("",turns).contains("12:30")&&turns.stream().noneMatch(a->a.endsWith("12:")||a.endsWith("22.")),"time and decimal");
        Phrases bounded=new Phrases();turns.clear();bounded.feed("字".repeat(900),true,turns::add);
        check(String.join("",turns).length()==550,"bounded long speech");
        for(String text:new String[]{"我的屏幕上这个是什么","屏幕上这个是啥","我手机屏幕里有哪些图标","帮我看看当前画面","总结当前屏幕内容","读一下屏幕上的文字","当前页面是什么","识屏","这张图片是什么","请翻译当前页面"})check(Router.wantsScreen(text),"screen ask "+text);
        for(String text:new String[]{"今天是什么天气","打开相机","我的屏幕亮度是多少","为什么屏幕这么亮","这个是什么","我手机上的系统是什么","不要识别当前画面","手机屏幕的密码是什么","怎么开启识屏","屏幕亮度调低","触摸屏幕有什么原理"})check(!Router.wantsScreen(text),"no frame "+text);
        check(IntentWords.timer("设置十分钟倒计时")==600,"countdown");
        check(IntentWords.timer("计时三十秒")==30,"seconds");
        check(IntentWords.timer("倒计时一小时三十五分钟")==5700,"hour min");
        check(IntentWords.timer("停止倒计时")==-1,"not new timer");
        check(IntentWords.timer("倒计时五分钟")==300,"5min");
        check(Arrays.equals(IntentWords.alarm("设置早上七点半的闹钟"),new int[]{7,30}),"alarm am");
        check(Arrays.equals(IntentWords.alarm("定个下午三点一刻闹钟"),new int[]{15,15}),"alarm pm");
        check(IntentWords.alarm("星期日八点叫我")==null,"no false date");
        check(IntentWords.alarm("取消七点闹钟")==null,"no false cancel");
        check(IntentWords.alarm("二十五点叫我")==null,"hours invalid");
        System.out.println("All checks passed="+pass+" failed="+fail);
        if(fail!=0)System.exit(1);
    }
}
