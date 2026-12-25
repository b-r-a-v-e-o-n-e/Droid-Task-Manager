package org.widelogic.droidtask;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

// Run bounded subprocesses through the existing su provider.
final class RootShell {
    record Result(int code,String text) {boolean ok(){return code==0;}}
    static Result run(String command,int seconds){
        java.lang.Process p=null;
        try{
            p=new ProcessBuilder("su","-c",command).redirectErrorStream(true).start();
            final InputStream in=p.getInputStream(); ByteArrayOutputStream data=new ByteArrayOutputStream();
            Thread reader=new Thread(()->{try(InputStream stream=in){byte[] b=new byte[8192];int n;while((n=stream.read(b))!=-1){if(data.size()+n<=2_000_000)data.write(b,0,n);}}catch(IOException ignored){}},"root-output");
            reader.setDaemon(true); reader.start();
            if(!p.waitFor(seconds,TimeUnit.SECONDS)){p.destroyForcibly();return new Result(-1,"Root command timed out");}
            reader.join(1500); if(reader.isAlive())return new Result(-1,"Incomplete root output");
            return new Result(p.exitValue(),new String(data.toByteArray(),StandardCharsets.UTF_8));
        }catch(Exception e){if(e instanceof InterruptedException)Thread.currentThread().interrupt();return new Result(-1,e.getClass().getSimpleName());}finally{if(p!=null&&p.isAlive())p.destroyForcibly();}
    }
}
