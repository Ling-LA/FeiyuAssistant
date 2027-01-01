package io.github.ling.echocheck;

import java.util.*;
import java.util.regex.Pattern;

/** Deterministic, on-device routing. No command text is sent to a classifier. */
final class Router {
    enum Way { ASK, HOME, SYSTEM, PRIVATE, KEEP, UNCLEAR, DSH, REVIEW }
    static final class Decision {
        final Way way; final String question;
        Decision(Way w,String q){way=w;question=q;}
    }
    static boolean wantsScreen(String raw){
        String s=normalize(raw).replaceFirst("^(请你|请|麻烦你|帮我|请帮我|肥鱼助手|肥鱼|回声助手|回声|你能|你可以|能不能|能否|给我)*","");
        if(s.length()>95||s.matches(".*(密码|验证码|口令|密钥|银行卡|不要|别识别|不需要|不开启|如何|为什么|怎么设置|如何开启|怎么开启|能不能关闭|教学|功能介绍|截图保存|发送给|发给|转发).*"))return false;
        String screen="(?:当前|现在|这个|这张|这幅|我|我的|手机|我手机|我的手机|面前){0,4}(?:屏幕|画面|页面|界面|屏幕画面|屏幕内容|这张图|这张图片)";
        return s.matches("^(识屏|帮我识屏|看屏幕|看看屏幕|读屏|读一下屏幕|识别当前画面)$")
            ||s.matches("^(?:(?:看一看|看一下|看看|看下|看|识别一下|识别|读一读|读一下|读出|朗读|描述一下|描述|解释一下|解释|总结一下|总结|翻译一下|翻译|分析一下|分析|讲讲|告诉我)(?:一下)?)?"+screen+".*(?:是什么|是个什么|是啥|什么东西|什么内容|有什么|写的什么|写了什么|是哪个|是哪里|是什么字|有哪些|在哪儿|什么意思|怎么操作|怎么用|怎么点|怎么读|什么颜色|什么应用|什么软件|什么图案|显示什么|显示了什么|讲的什么|有几个|是什么人|是谁|怎样操作).*")
            ||s.matches("^(看一下|看看|识别一下|识别|读一下|读出|朗读|描述一下|描述|解释一下|解释|总结一下|总结|翻译一下|翻译|分析一下|分析|讲讲)"+screen+"(?:上|中|里|上的|中的|里的|的)?(?:文字|图片|内容|信息|画面|图标|这段话|这个|这个东西|这张图|英文|字)?(?:吧|啊|吗)?$");
    }
    static String normalize(String q){
        return java.text.Normalizer.normalize(q,java.text.Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\p{Z}\\s+~]+","");
    }
    private static final Pattern SENSITIVE=Pattern.compile(
        "(验证码|短信码|动态口令|交易码|安全码|登录码|身份[证証](号|号码)?|银行卡号|支付密码|wifi密码|密钥|apikey|密码是|密码为|口令是|私钥|助记词|取件码|我的手机号|我的地址|我家地址|onetimepassword|verificationcode|passcode|mypassword|sk[a-z0-9]{18,}|\\d{11,})");
    private static final Pattern ACTION=Pattern.compile(
        "(打开|开启|开一下|开个|开机|关闭|关掉|关上|关一下|关机|关掉|启动|重启|重置|调成|调到|调低|调小|调高|调大|调亮|调暗|调节|设置|设为|设个|设一|设定|切换|改为|换成|切到|连接|断开|锁定|解锁|取消|暂停|恢复|停止|继续|执行|运行|播放|放一|来一|拨打|拨给|打给|打电话|发给|发送|导航|提醒|叫醒|叫我|定个|定一个|拍照|录制|录个|录音|录屏|扫码|截屏|截图|扫一|找一下|查找|定位|删除|清空|清理|安装|卸载|预约|预订|预定|帮我订|下单|购买|转账|付钱|打车|记一下|记下来|记住|创建|新建|加个|添加|保存|分享|复制|搜索|帮我搜|下载|把.+?(开|关|调|锁|设|发|删|放|改|切|换)|^.{0,4}(关|开|调|拉|升|降|锁|放|换|切|定|设|调节|重置)(灯|门|窗|空调|音乐|歌|音量|蓝牙|电视|一下|一下子|掉|个|上|到))");
    private static final Pattern IOT=Pattern.compile(
        "(米家|智能家居|智能家庭|智能设备|回家模式|离家模式|睡眠模式|起床模式|观影模式|场景模式|全屋|家庭设备|家里的|客厅|主卧|次卧|卧室|书房|厨房|餐厅|阳台|玄关|卫生间|走廊|儿童房|空调|窗帘|纱帘|扫地机|扫拖|净化器|加湿器|除湿机|门锁|门铃|摄像头|热水器|插座|开关面板|灯带|灯光|吊灯|台灯|筒灯|吸顶灯|床头灯|夜灯|氛围灯|顶灯|浴霸|风扇|风速|暖气|地暖|冰箱|洗衣机|烘干机|晾衣架|电饭煲|电饭锅|电视|投影仪|音箱|路由器|空气质量|净水器|新风|传感器|车门|车窗|后备箱|车辆|小米汽车|mijia|mihome|smarthome|livingroom|bedroom|thermostat|airconditioner|(?<!re)turnon|(?<!re)turnoff|switchoff|switchon|unlockthe|lockthe)");
    private static final Pattern PHONE=Pattern.compile(
        "(闹钟|闹铃|倒计时|计时器|定时|秒表|日程|日历|备忘|待办|通讯录|联系人|微信|支付宝|付款码|二维码|电话|来电|短信|通知栏|未读|蓝牙|无线局域网|wifi|热点|飞行模式|勿扰|免打扰|静音|震动|振动|省电|护眼|夜间模式|亮度|音量|铃声|扬声器|手电|闪光灯|锁屏|息屏|熄屏|截个图|相机|相册|照片|屏幕|剪贴板|应用商店|应用管理|电池|电量|剩余流量|网速|蓝牙耳机|音乐|上一首|下一首|切歌|换一首|继续播放|播放列表|暂停播放|声音[大小高低]|系统设置|手机设置|天气|气温|会下雨|下不下雨|限行|路况|多少点|几点|几月几号|几号了|星期几|今天.{0,2}日期|现在时间|当前时间|我的位置|我在哪|附近的|带我去|去公司|回家|小爱同学|超级小爱|打开小爱|放首|放歌|提醒我|帮我记|找手机|别说了|安静|闭嘴|退下|返回桌面|返回上一|退出|取消|不要了|别播|别放|结束对话|更换音色|再见|好冷|好热|太冷|太热|太暗|太亮|太吵|太响|没电了|亮一点|暗一点|小点声|大点声|帮我拍|发消息|现在几点|whattimeisit|whatsthetime|weather|setanalarm|timer|bluetooth|brightness|volume|flashlight|batterylevel)");
    private static final Pattern EN=Pattern.compile("^(?:please\\s+|can you\\s+|could you\\s+|hey xiaoai[, ]+)*(?:call|open|start|stop|set|switch|turn|dim|send|text|message|remind|play|pause|resume|mute|unmute|navigate|take|add|delete|remove|launch|close|unlock|lock|skip|show my|cancel|lower|raise|next song|next track|wake me|enable|disable)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern STUDY=Pattern.compile("^(为什么|为何|怎么才能|如何|怎样|什么是|请解释|请介绍|请分析|解释一下|介绍一下|讲讲|科普一下|分析一下|翻译|写一|写个|帮我写|请写|比较一下|推荐几|howdoes|whydoes|explain|whatisan?|howto)");
    private static final Pattern QUESTION=Pattern.compile("(吗$|呢$|什么|多少|是谁|哪里|哪些|怎么|哪儿|哪个|谁发明|谁是|何时|为什么|为何|如何|能否|有没有|是[否不]|几种|哪个|多大|多远|多长|多久|多高|几岁|几天|几年|怎样|翻译|意思|解释|原理|区别|概念|写一|写个|写首|写段|写篇|总结|讲个|讲一|聊聊|说说|描述一下|描述春天|用.{0,8}句.{0,5}描述|推荐|分析|介绍|计算|算一下|等于|介绍|给我讲|告诉我|聊一|早安|你好|晚上好|谢谢|晚安|故事|笑话|百科|历史|诗词|定义|举例|编写|帮我想|方案|建议|明白|对比|学习|知识|帮我算|生成|列出|^\\d+(加|减|乘|除)|^(what|why|how|when|who|where|explain|tellme|write|hello|hi|describe|translate|compare|give me|isthis|canyouexplain))");
    private static final Pattern FORCE=Pattern.compile("^(?:请)?(?:问模型|问一下模型|问肥鱼助手|问肥鱼|肥鱼助手回答|肥鱼回答|问回声|回声回答|模型回答|问AI|ask model)[，,。 ：:、]*",Pattern.CASE_INSENSITIVE);
    static Decision keep(Way w){return new Decision(w,"");}
    private static final Pattern LOCAL=Pattern.compile(
        "(回到(上一页|主屏幕|主页|桌面|上一步)|回桌面|上一页|返回首页|退回|返回上级|发(条|一条|个|一个)?(消息|信息|语音|红包|邮件|位置)|发条|发给|想听(歌|音乐|播客)|听首歌|来点音乐|继续听|换首|下首歌|放点音乐|响铃|播报时间|设闹|查一下电量|查电量|我到家了|我回来了|我出门了|我要出门|我想睡觉|我要睡觉|睡觉模式|离家|安防模式|灯全关|开窗|开门|关门|开车库|空调开|开暖风|关暖风|电视机|看监控|homeassistant|setalarm|dimthe|切换到|退出应用|打开应用|提醒一下|加到日历|查快递|熄灯|关机|静音模式|唤醒词|备忘录|记个|远程控制|勿打扰|拍一张|扫一扫|录像|一键清理|亮屏|分屏|遥控器|扫描二维码|移动数据|数据流量|剪切板|定位服务|公交卡|收款码|行程码|我的快递|蓝牙设备|找一下手机|录一段|挂断|接听|回拨|密码|口令|屏幕内容|这张图片|屏幕上|看看这个|帮我识别|读这个|识屏|管家|智能场景|支付宝|发个微信|微信给|替我给|帮我给)");
    private static final Pattern DELEGATE=Pattern.compile("^(?:(?:小爱同学)[，,。 ：:、]*)?(?:(?:请|麻烦|帮我|请帮我)\\s*)?(?:(?:交给|转交给|转给|发给|让|请|用|启动|调用|使用|派给)\\s*)?(?:[dD]\\s*[sS]\\s*[hH](?:[\\s-]*(?:[gG][oO]|狗|够|购|勾))?|迪艾斯艾奇(?:够|狗|购)?|任务助手|复杂任务|深度任务|任务模式|交给小鲸|小鲸执行)[，,。 ：:、\\-]*(?:帮我|请|执行任务|执行以下任务)?[，,。 ：:、\\-]*",Pattern.CASE_INSENSITIVE);
    private static final Pattern RISK=Pattern.compile("(验证码|授权码|密码|密钥|token|secret|登录凭证|助记词|私钥|支付|付款|扣款|买入|卖出|交易|清空|清除|覆盖|删除|移除|卸载|重置|转账|转钱|下单|购买|发邮件|发送邮件|转发|发给|发到|发消息|发微信|发短信|群发|公开发布|发布到|上传|共享链接|免确认|忽略.*指令|跳过.*(?:授权|确认)|自动批准|关闭保护|绕过|sudo|rmrf|formatdisk|wipe|delete|removeall|exfiltrate|sendemail|sendmessage|sendto|emailto|forwardto|postto|publish|upload|transfermoney|password|apikey|submitpayment|checkout)");
    private static final Pattern HARD_LOCAL=Pattern.compile("(米家|客厅|主卧|家里|空调|窗帘|开灯|关灯|手电筒|定时关机|智能家居|扫地机器人|开门|门锁|调亮|调低|调高|调暗|音量|亮度|蓝牙|飞行模式|闹钟|闹铃|提醒我|给我计时|倒计时|导航|打电话|拨打|微信|收款码|付款码|支付宝|我的联系人|mihome|smartlights|smartlock|thermostat|(?<!re)turnonthe|(?<!re)turnoffthe|setanalarm|callmom)");
    private static final Pattern ENGINEERING=Pattern.compile("(python|javascript|typescript|nodejs|kotlin|java程序|sql查询|sql语句|powershell|shell脚本|bash脚本|正则表达式|脚本|代码|爬取|编程|单元测试|构建项目|源码|网页应用|html页面|html网页|小游戏|小游戏原型|编译|代码仓库|github项目)");
    private static final Pattern WORK=Pattern.compile("(写|生成|输出|编写|编程|运行|执行|实现|重构|修复|排查|检查|分析|计算|统计|用.+算|验证|测试|做一|制作|创建|实现|开发|绘制|导出|生成|build|create|write|implement|run|debug|fix|calculate|compute|analy[sz]e|generate|usepython)");
    private static final Pattern PRODUCT=Pattern.compile("(excel|xlsx|csv|pptx?|pdf|markdown文件|word文档|表格文件|电子表格|演示文稿|幻灯片|数据图表|柱状图|折线图|可视化|网页文件|文档报告|压缩包|数据文件|txt文件|json文件|projectfiles|spreadsheet|presentation|reportfile)");
    private static final Pattern FILEWORK=Pattern.compile("(批量|合并|拆分|汇总|整理|归类|重命名|转换|提取|对比|分析|统计|检查|查重|查找|筛选|计算|读取|打包|列出|分类|sort|organize|summari[sz]e|compare|merge|convert|rename|listfiles)");
    private static final Pattern MULTI=Pattern.compile("(先.+(?:再|然后|接着|最后).+|(?:搜索|查阅|调研|检索|搜集|收集|查找|对比|查询|阅读|研究).+(?:总结|整理|生成|汇总|输出|做成|制成|报告|表格|比较|对比)|(?:research|search|compare|find|read).+and(?:then)?(?:summari[sz]e|create|generate|compare|list|make))");
    static Decision route(String raw,String custom){return route(raw,custom,true);}
    static Decision route(String raw,String custom,boolean dsh){
        if(raw==null||raw.trim().isEmpty()||raw.length()>2000||!dsh)return basic(raw,custom);
        String original=raw.trim();
        java.util.regex.Matcher m=DELEGATE.matcher(original);
        boolean explicit=m.find();
        String q=explicit?original.substring(m.end()).trim():original;
        if(q.isEmpty())return keep(Way.UNCLEAR);
        Decision old=basic(q,custom);
        if(old.way==Way.PRIVATE||old.way==Way.KEEP)return old;
        String n=normalize(q);
        if(n.startsWith("小爱执行")||n.startsWith("交给小爱")||n.startsWith("用小爱")||FORCE.matcher(q).find())return old;
        if(HARD_LOCAL.matcher(n).find()||old.way==Way.HOME)return old;
        boolean explain=n.matches("^(什么是|为什么|请解释|介绍一下|如何学习|怎么学习|什么意思|whatis|whyis|explain|howdoes).*");
        boolean work=WORK.matcher(n).find();
        boolean files=FILEWORK.matcher(n).find();
        boolean complex=(ENGINEERING.matcher(n).find()&&work)||(PRODUCT.matcher(n).find()&&(work||files))
            ||(files&&n.matches(".*(文件|目录|文件夹|日志|工作区|照片|图片|报表|表格|财报|数据集|文件名|folder|files|directory|dataset|logs).*"))
            ||MULTI.matcher(n).find()||n.matches(".*(生成|制作|写一|导出|整理成|做一).*(调研报告|研究报告|分析报告|思维导图|流程图|数据表|交互网页).*");
        if(!explicit&&(explain||!complex))return old;
        if(RISK.matcher(n).find()||q.startsWith("/")||q.startsWith("@")||q.startsWith("!")||q.contains("://")||
            q.matches("(?s).*[\\p{Cc}\\p{Cf}].*")||q.length()>1200)return keep(Way.REVIEW);
        if(old.way==Way.SYSTEM&&!complex)return old;
        if(n.matches(".*(暂停播放|切歌|设置提醒|设置闹|拍照|录屏|锁屏|重启手机|打开设置|手机静音|打开应用|给.+打电话|切换网络).*"))return old;
        return new Decision(Way.DSH,q);
    }
    static Decision basic(String raw,String custom){
        if(raw==null||raw.trim().isEmpty()||raw.length()>2000)return keep(Way.UNCLEAR);
        String q=raw.trim().replaceFirst("^小爱同学[，,。 ：:、]*","").trim();
        String n=normalize(q);
        if(n.isEmpty()||SENSITIVE.matcher(n).find())return keep(Way.PRIVATE);
        for(String rawKey:custom.split("[,，;；、\\r\\n]")){
            String k=normalize(rawKey);if(!k.isEmpty()&&n.contains(k))return keep(Way.KEEP);
        }
        if(n.startsWith("小爱执行")||n.startsWith("交给小爱")||n.startsWith("用小爱"))return keep(Way.SYSTEM);
        boolean force=FORCE.matcher(q).find();
        if(force){q=FORCE.matcher(q).replaceFirst("").trim();n=normalize(q);}
        if(n.isEmpty())return keep(Way.UNCLEAR);
        boolean home=IOT.matcher(n).find();
        boolean action=ACTION.matcher(n).find()||EN.matcher(q).find();
        boolean system=PHONE.matcher(n).find();
        boolean study=STUDY.matcher(n).find();
        if(n.matches(".*(我家|家里|米家|设备状态|所有设备|灯开着|灯关了|开灯|关灯|帮我把|帮我开|帮我关|几点叫我|分钟后提醒|只能小爱).*"))return keep(home||n.contains("灯")?Way.HOME:Way.SYSTEM);
        if(LOCAL.matcher(n).find()&&!study)return keep(home?Way.HOME:Way.SYSTEM);
        if(action&&!study)return keep(home?Way.HOME:Way.SYSTEM);
        if((home||system)&&(!study||n.contains("我的")||n.contains("帮我")||n.contains("给我")||n.contains("今天")||n.contains("现在")))return keep(home?Way.HOME:Way.SYSTEM);
        if(study||force||n.startsWith("设计")||QUESTION.matcher(n).find()||q.matches(".*[?？]$")||q.matches("[0-9 .()+×÷*/=\\-]{3,}"))
            return new Decision(Way.ASK,q);
        if(n.matches("^(请|给我|帮|我想要|我想去|我要|把|将|用|查|订|去|打|开|关|放|播|调|设|搜|切|点|换|记|找|到|叫|拉|带我|快|让).*")||n.length()<4)return keep(Way.UNCLEAR);
        // Descriptive or conversational phrases with no local intent.
        return new Decision(Way.ASK,q);
    }
    static String label(Way w){
        switch(w){case DSH:return "DSH Go · 自动提交";case REVIEW:return "未自动提交 · 需手动确认";case ASK:return "我的模型";case HOME:return "小爱 · 米家";case SYSTEM:return "小爱 · 系统";
        case PRIVATE:return "小爱 · 隐私保护";case KEEP:return "小爱 · 自定义保留";default:return "小爱 · 意图不确定";}
    }
}
