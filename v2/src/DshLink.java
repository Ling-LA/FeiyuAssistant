package io.github.ling.echocheck;

import android.content.Context;
import android.content.pm.PackageManager;

/** Check the installed app for pairing. No intents or accessibility actions. */
final class DshLink {
    static final String PACKAGE="io.github.ccch1mneyyy.dsh_app";
    static final String CERT="1437149213cd8114b3f848dd2a0e66a8685877641ec327d7dd6cb700243452b3";
    static boolean trusted(Context c){
        try{
            byte[] digest=new byte[32];
            for(int i=0;i<32;i++)digest[i]=(byte)Integer.parseInt(CERT.substring(i*2,i*2+2),16);
            return c.getPackageManager().hasSigningCertificate(PACKAGE,digest,PackageManager.CERT_INPUT_SHA256);
        }catch(RuntimeException ex){return false;}
    }
}
