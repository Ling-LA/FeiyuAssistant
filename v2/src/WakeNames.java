package io.github.ling.echocheck;

final class WakeNames {
    private static boolean separator(char c){
        return Character.isWhitespace(c)||Character.isSpaceChar(c)||"，,。！？!?、.：:…～~·".indexOf(c)>=0;
    }
    // Only at the beginning of a microphone turn. Return null when the utterance
    // does not address us, and "" for one or more invocations without a request.
    static String afterWake(String raw,String word,SpeechReview.Pronunciation pronunciation){
        if(raw==null||word==null||word.length()<2)return null;
        int end=0;
        for(;;){
            int p=end;
            for(int i=0;i<word.length();i++){
                while(p<raw.length()&&separator(raw.charAt(p)))p++;
                if(p>=raw.length())return end==0?null:raw.substring(end).trim();
                char x=raw.charAt(p++),y=word.charAt(i);
                if(x==y)continue;
                if(x<'一'||x>'龥'||word.length()<3)return end==0?null:raw.substring(end).trim();
                String a=pronunciation.syllable(x);
                if(a.isEmpty()||!a.equals(pronunciation.syllable(y)))return end==0?null:raw.substring(end).trim();
            }
            while(p<raw.length()&&separator(raw.charAt(p)))p++;
            end=p;
            if(end==raw.length())return "";
        }
    }
    static String error(String name,String word,String reply){
        if(!name.matches("[\\u4e00-\\u9fa5A-Za-z0-9]{1,10}"))return "昵称请用 1 至 10 个汉字、字母或数字。";
        if(!word.matches("[\\u4e00-\\u9fa5]{2,8}"))return "唤醒词请用 2 至 8 个常用汉字。";
        if(!reply.matches("[\\u4e00-\\u9fa5A-Za-z0-9，。！？、,.!? ]{1,12}")||!reply.matches(".*[\\u4e00-\\u9fa5A-Za-z0-9].*"))return "回应请用 1 至 12 个字，如「我在，请讲」。";
        if(reply.replaceAll("[，。！？、,.!? ]","").contains(word))return "回应里请避开唤醒词，防止重复唤醒。";
        return null;
    }
}
