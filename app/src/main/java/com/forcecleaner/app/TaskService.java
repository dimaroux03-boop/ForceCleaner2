package com.forcecleaner.app;
import java.io.*;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
public class TaskService extends ITasks.Stub {
 public TaskService(){}
 private String run(String... args){
  Process p=null;
  try{
   p=new ProcessBuilder(args).redirectErrorStream(true).start();
   final Process child=p;
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   AtomicBoolean truncated=new AtomicBoolean();
   Thread reader=new Thread(()->{try(InputStream in=child.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n<=4000000)out.write(b,0,n);else truncated.set(true);}}catch(IOException e){truncated.set(true);}});
   reader.setDaemon(true);reader.start();
   if(!p.waitFor(12,TimeUnit.SECONDS)){p.destroyForcibly();return "ERROR: timeout";}
   reader.join(2000);
   if(reader.isAlive()||truncated.get())return "ERROR: incomplete output";
   String s=out.toString("UTF-8");return p.exitValue()==0?s:"ERROR: "+s;
  }catch(Exception e){return "ERROR: "+e;}finally{if(p!=null)p.destroy();}
 }
 public String processes(){return run("/system/bin/ps","-A","-o","UID,PID,RSS,NAME");}
 public String memoryPss(int pid){if(pid<=0)return "ERROR: invalid pid";return run("/system/bin/dumpsys","-t","5","meminfo",String.valueOf(pid));}
 private TaskSnapshot.State snapshot(boolean active,boolean recent){
  Set<String> a=null,r=null;
  if(active){a=TaskSnapshot.visible(run("/system/bin/dumpsys","-t","4","activity","visible"));
   if(a==null)a=TaskSnapshot.olderActivities(run("/system/bin/dumpsys","-t","4","activity","activities"));}
  if(recent)r=TaskSnapshot.recent(run("/system/bin/dumpsys","-t","4","activity","-a","recents"));
  return new TaskSnapshot.State(a,r);
 }
 public String tasks(){return snapshot(true,true).encode();}
 public String stop(String pkg,int user){return stopGuarded(pkg,user,true,true);}
 public synchronized String stopGuarded(String pkg,int user,boolean active,boolean recent){
  if(pkg==null||!pkg.matches("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+")||user<0)return "ERROR: invalid package";
  if(snapshot(active,recent).blocked(pkg,active,recent))return "SKIP: protected or unavailable task data";
  String result=run("/system/bin/am","force-stop","--user",String.valueOf(user),pkg);if(result.startsWith("ERROR:"))return result;if(result.trim().isEmpty())return "";return "ERROR: "+result;
 }
 public void destroy(){System.exit(0);}
}
