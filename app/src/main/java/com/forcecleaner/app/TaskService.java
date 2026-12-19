package com.forcecleaner.app;
import java.io.*;
import java.util.concurrent.TimeUnit;
public class TaskService extends ITasks.Stub {
 public TaskService() {}
 private String run(String... args) {
  Process p=null;
  try {
   p=new ProcessBuilder(args).redirectErrorStream(true).start();
   final Process child=p;
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   Thread reader=new Thread(()->{try(InputStream in=child.getInputStream()){byte[] b=new byte[4096]; int n; while((n=in.read(b))!=-1) if(out.size()<2000000) out.write(b,0,n);}catch(IOException ignored){}});
   reader.start();
   if(!p.waitFor(12,TimeUnit.SECONDS)){p.destroyForcibly(); return "ERROR: timeout";}
   reader.join(2000);
   String s=out.toString("UTF-8"); return p.exitValue()==0?s:"ERROR: "+s;
  }catch(Exception e){return "ERROR: "+e;}finally{if(p!=null)p.destroy();}
 }
 public String processes(){return run("/system/bin/ps","-A","-o","UID,PID,NAME");}
 public String stop(String pkg,int user){if(pkg==null||!pkg.matches("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+")||user<0)return "ERROR: invalid package"; return run("/system/bin/am","force-stop","--user",String.valueOf(user),pkg);}
 public void destroy(){System.exit(0);}
}
