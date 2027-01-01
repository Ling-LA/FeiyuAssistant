// Optional regeneration only. Requires pptxgenjs 4.0.1.
const Pptx = require("pptxgenjs");
const deck = new Pptx();
deck.layout = "LAYOUT_WIDE";
deck.author = "肥鱼助手";
deck.company = "";
deck.subject = "";
deck.title = "任务结果";
deck.theme = {headFontFace:"Microsoft YaHei",bodyFontFace:"Microsoft YaHei",lang:"zh-CN"};
const page = deck.addSlide();
page.background = {color:"F7FAFC"};
const shape = (x,y,w,h,color) => page.addShape(deck.ShapeType.rect,{x,y,w,h,line:{transparency:100},fill:{color}});
const text = (value,x,y,w,h,size,color,other={}) => page.addText(value,{
  x,y,w,h,margin:0,fontFace:"Microsoft YaHei",fontSize:size,color,
  lang:"zh-CN",valign:"top",align:"left",paraSpaceBefore:0,paraSpaceAfter:0,breakLine:false,
  ...other
});
shape(.76,.60,.72,.072,"008976");
shape(.76,1.90,11.78,.015,"CBDEDF");
text("__TITLE__",.73,.91,11.83,.86,33,"123148",{bold:true,fit:"shrink"});
text("__BODY__",.77,2.21,11.78,4.37,21,"213E51",{lineSpacing:37,fit:"shrink"});
shape(.76,6.91,10.23,.014,"CBDEDF");
text("__PAGE__",11.1,6.699,1.43,.39,13,"006A60",{bold:true,align:"right"});
deck.writeFile({fileName:require("path").resolve(__dirname,"../assets/feiyu-layout.pptx"),compression:true});
