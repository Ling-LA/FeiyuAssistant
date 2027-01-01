package io.github.ling.echocheck;

/** A task may finish after dismissal, screen-off, or a new question. */
enum ReplyRoute {
    ORIGINAL, INLINE, ISLAND, PRIVATE_NOTICE, NONE;
    static ReplyRoute choose(boolean terminal,boolean unlocked,boolean overlay,boolean visible,boolean same){
        if(unlocked&&visible&&same)return ORIGINAL;
        if(!terminal)return NONE;
        if(!unlocked||!overlay)return PRIVATE_NOTICE;
        return visible?INLINE:ISLAND;
    }
    static String truncate(String s,int limit){
        if(s.codePointCount(0,s.length())<=limit)return s;
        return s.substring(0,s.offsetByCodePoints(0,limit-1))+"…";
    }
    static String preview(String text){
        return text.replaceAll("[\\p{Cc}\\p{Z}\\s]+"," ").trim();
    }
}
