package io.github.ling.echocheck;
import java.io.*;
import java.nio.file.Files;

public class PackCheck {
    public static void main(String[] args)throws Exception{
        File archive=new File(args[0]);
        File base=Files.createTempDirectory(new File(args[1]).toPath(),"pack-test-").toFile();
        File model=new File(base,"nano");
        File broken=new File(base,"broken");
        Files.write(broken.toPath(),new byte[8]);
        try{PackArchive.install(broken,model,(i,n)->{});throw new AssertionError();}
        catch(PackArchive.Invalid expected){System.out.println("incomplete input rejected");}finally{PackArchive.erase(broken);}
        int[] last={-1};
        PackArchive.install(archive,model,(i,n)->{if(i!=last[0]){System.out.println("stage="+i);last[0]=i;}});
        if(!PackArchive.complete(model))throw new AssertionError();
        System.out.println("archive ready "+model);
    }
}
