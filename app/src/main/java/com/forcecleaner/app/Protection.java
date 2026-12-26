package com.forcecleaner.app;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import java.util.*;
final class Protection {
 static final int AUTO=0, ALWAYS=1, NEVER=2;
 static final String[] MODES={"Авто","Всегда","Без защиты"};
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("cleaner",0);}
 static Set<String> set(Context c,String key){return new HashSet<>(prefs(c).getStringSet(key,Collections.emptySet()));}
 static int mode(Context c,String pkg){return prefs(c).getStringSet("whitelist",Collections.emptySet()).contains(pkg)?ALWAYS:prefs(c).getStringSet("unprotected",Collections.emptySet()).contains(pkg)?NEVER:AUTO;}
 static synchronized void mode(Context c,String pkg,int m){
  Set<String> yes=set(c,"whitelist"),no=set(c,"unprotected");yes.remove(pkg);no.remove(pkg);
  if(m==ALWAYS)yes.add(pkg);if(m==NEVER)no.add(pkg);
  prefs(c).edit().putStringSet("whitelist",yes).putStringSet("unprotected",no).apply();
 }
 static boolean active(Context c){return prefs(c).getBoolean("protect_active",true);}
 static boolean recent(Context c){return prefs(c).getBoolean("protect_recent",true);}
 static Set<String> critical(Context c){
  Set<String> p=new HashSet<>(Arrays.asList(c.getPackageName(),"moe.shizuku.privileged.api","android","com.android.systemui","com.android.phone","com.android.settings","com.android.permissioncontroller","com.google.android.permissioncontroller","com.android.providers.settings","com.android.providers.telephony","com.android.providers.contacts","com.android.providers.media","com.android.bluetooth","com.android.networkstack","com.google.android.networkstack","com.android.server.telecom","com.android.shell","com.android.keychain","com.android.packageinstaller","com.google.android.packageinstaller","com.google.android.gms","com.android.vending"));
  for(ResolveInfo r:c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0))p.add(r.activityInfo.packageName);
  String ime=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);if(ime!=null)p.add(ime.split("/")[0]);
  return p;
 }
 static boolean system(ApplicationInfo a){return (a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;}
 static boolean essential(ApplicationInfo a,Set<String> critical){
  return critical.contains(a.packageName)||a.uid%100000<10000||(a.flags&ApplicationInfo.FLAG_PERSISTENT)!=0;
 }
 static boolean hard(ApplicationInfo a,Set<String> critical){return essential(a,critical)||system(a);}
 static boolean manualSystemAllowed(Context c,ApplicationInfo a,Set<String> critical){
  return system(a)&&!essential(a,critical)&&mode(c,a.packageName)!=ALWAYS;
 }
 // Explicit one-package confirmation only. Never used by bulk cleanup or the quick-settings tile.
 static boolean recommendedAllowed(Context c,ApplicationInfo a,Set<String> critical,TaskSnapshot.State state){
  return RecommendedApps.contains(a.packageName)&&manualSystemAllowed(c,a,critical)&&!state.blocked(a.packageName,true,true);
 }
 static String stopRecommended(Context c,ITasks remote,ApplicationInfo a,int user)throws Exception{
  ApplicationInfo current;
  try{current=c.getPackageManager().getApplicationInfo(a.packageName,0);}catch(PackageManager.NameNotFoundException e){return "SKIP: removed";}
  if(!RecommendedApps.contains(current.packageName)||!manualSystemAllowed(c,current,critical(c)))return "SKIP: not recommended or protected";
  return remote.stopGuarded(current.packageName,user,true,true);
 }
 static String stopSystemManually(Context c,ITasks remote,ApplicationInfo a,int user)throws Exception{
  ApplicationInfo current;
  try{current=c.getPackageManager().getApplicationInfo(a.packageName,0);}catch(PackageManager.NameNotFoundException e){return "SKIP: removed";}
  if(!manualSystemAllowed(c,current,critical(c)))return "SKIP: protected system component or whitelist";
  return remote.stopGuarded(current.packageName,user,false,false);
 }
 static boolean blocked(Context c,ApplicationInfo a,Set<String> critical,TaskSnapshot.State state){
  if(hard(a,critical))return true;
  int m=mode(c,a.packageName);return m==ALWAYS||(m==AUTO&&state.blocked(a.packageName,active(c),recent(c)));
 }
 static String stop(Context c,ITasks remote,ApplicationInfo a,int user)throws Exception{
  // Resolve current application and protection settings again, including launcher/IME changes.
  ApplicationInfo current;
  try{current=c.getPackageManager().getApplicationInfo(a.packageName,0);}catch(PackageManager.NameNotFoundException e){return "SKIP: removed";}
  if(hard(current,critical(c)))return "SKIP: system";
  int m=mode(c,current.packageName);if(m==ALWAYS)return "SKIP: manual";
  return remote.stopGuarded(current.packageName,user,m==AUTO&&active(c),m==AUTO&&recent(c));
 }
 static final class Proc {long rss;int uid=-1;boolean unknown,conflict;final ArrayList<Integer> ids=new ArrayList<>();String pids="";}
 static Proc forApp(Map<String,Proc> procs,ApplicationInfo a){Proc p=procs.get(a.packageName);return p!=null&&!p.conflict&&p.uid==a.uid?p:null;}
 static Map<String,Proc> processes(String raw,int user){
  if(raw==null||raw.startsWith("ERROR:")||!raw.contains("RSS"))throw new IllegalStateException("Нет данных процессов");
  Map<String,Proc> result=new HashMap<>();
  for(String l:raw.split("\\n")){
   String[] x=l.trim().split("\\s+",4);if(x.length!=4)continue;
   try{int uid=MemoryParser.uid(x[0]);int pid=Integer.parseInt(x[1]);if(uid<0||uid/100000!=user||pid<=0)continue;long rss;try{rss=Long.parseLong(x[2]);}catch(NumberFormatException e){rss=-1;}
    String name=x[3].split(":",2)[0];Proc p=result.get(name);if(p==null){p=new Proc();result.put(name,p);}if(p.uid<0)p.uid=uid;else if(p.uid!=uid)p.conflict=true;if(p.ids.contains(pid))continue;p.ids.add(pid);if(rss<0)p.unknown=true;else p.rss+=rss*1024L;p.pids+=(p.pids.isEmpty()?"":", ")+pid;
   }catch(NumberFormatException ignored){}
  }
  if(result.isEmpty())throw new IllegalStateException("Не удалось прочитать процессы");for(Proc proc:result.values())if(proc.unknown)proc.rss=-1;
  return result;
 }
}
