package io.github.ling.echocheck;

/** A fresh identity for each capture. Only actual wake word detection starts an audible session. */
final class Session {
    enum Source { KEYWORD, BUTTON, TEXT, REGION, PREVIEW, IDLE }
    final Source source;
    final boolean follow,repeated;
    private Session(Source s, boolean f){this(s,f,false);}
    private Session(Source s,boolean f,boolean again){source=s;follow=f;repeated=again;}
    static Session start(Source s){return new Session(s,false);}
    Session next(){return new Session(source,true);}
    Session repeat(){return new Session(source,false,true);}
    boolean greeting(){return source==Source.KEYWORD&&!follow;}
    boolean answers(boolean enabled){return source==Source.KEYWORD&&enabled;}
    boolean playback(){return source==Source.KEYWORD||source==Source.PREVIEW;}
    boolean silent(){return !playback();}
}
