package com.forcecleaner.app;
import android.content.Context;
import android.content.pm.*;
import java.io.File;
import java.util.*;
/** Metadata only: never cache running state or permission decisions. */
final class AppCatalog {
 static final class Entry {
  final ApplicationInfo app;final String name,key,search;final long apk;
  Entry(ApplicationInfo a,String n,long size,String k){app=a;name=n;apk=size;key=k;search=(n+" "+a.packageName).toLowerCase(Locale.ROOT);}
 }
 private static final Map<String,Entry> cache=new HashMap<>();
 private static final Object LOCK=new Object();
 static List<Entry> cached(){synchronized(LOCK){return new ArrayList<>(cache.values());}}
 static List<Entry> load(Context c){
  PackageManager pm=c.getPackageManager();
  List<ApplicationInfo> apps=pm.getInstalledApplications(0);
  Map<String,Entry> next=new HashMap<>();
  String locale=Locale.getDefault().toLanguageTag();
  Map<String,Entry> previousEntries; synchronized(LOCK){previousEntries=new HashMap<>(cache);}
   for(ApplicationInfo a:apps){
    File base=new File(a.sourceDir==null?"":a.sourceDir);
    String key=a.packageName+"|"+locale+"|"+a.sourceDir+"|"+base.lastModified()+"|"+base.length()+"|"+Arrays.toString(a.splitSourceDirs);
    Entry previous=previousEntries.get(a.packageName);
    String name;long size;
    if(previous!=null&&key.equals(previous.key)){name=previous.name;size=previous.apk;}
    else{try{name=a.loadLabel(pm).toString();}catch(Exception e){name=a.packageName;}
     size=base.length();if(a.splitSourceDirs!=null)for(String path:a.splitSourceDirs)size+=new File(path).length();if(size<=0)size=-1;}
    next.put(a.packageName,new Entry(a,name,size,key));
   }
   synchronized(LOCK){cache.clear();cache.putAll(next);}
   return new ArrayList<>(next.values());
 }
}
