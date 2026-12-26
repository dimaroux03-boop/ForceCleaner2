package com.forcecleaner.app;
import java.util.*;
import java.util.regex.*;
/** Conservative parsing of Android diagnostics; unrecognised data is not an empty task list. */
final class TaskSnapshot {
 static final Pattern COMPONENT=Pattern.compile("([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/[A-Za-z0-9_.$]+");
 static final Pattern PACKAGE=Pattern.compile("\\bpackageName=([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)");
 static final Pattern RECENT=Pattern.compile("^\\s*\\*?\\s*Recent #\\d+:.*");
 static Set<String> packages(String line) {
  Set<String> result=new HashSet<>();
  for(Pattern p:Arrays.asList(COMPONENT,PACKAGE)){Matcher m=p.matcher(line);while(m.find())result.add(m.group(1));}
  return result;
 }
 static boolean invalid(String raw){if(raw==null)return true;String x=raw.toLowerCase(Locale.ROOT);return x.startsWith("error:")||x.contains("permission denial")||x.contains("permission denied")||x.contains("dump timeout")||x.contains("timed out")||x.contains("dumping timed out");}
 static Set<String> visible(String raw) {
  if(invalid(raw)||!raw.contains("ACTIVITY MANAGER VISIBLE ACTIVITIES"))return null;
  Set<String> set=packages(raw);
  return set.isEmpty()&&!raw.contains("(nothing)")?null:set;
 }
 // Android versions without the visible command: conservatively protect every activity in the stack.
 static Set<String> olderActivities(String raw) {
  if(invalid(raw)||!raw.contains("ACTIVITY MANAGER ACTIVITIES"))return null;
  Set<String> result=new HashSet<>();
  for(String line:raw.split("\\n"))if(line.contains("ActivityRecord{"))result.addAll(packages(line));
  return result.isEmpty()?null:result;
 }
 static Set<String> recent(String raw) {
  if(invalid(raw)||!raw.contains("ACTIVITY MANAGER RECENT TASKS"))return null;
  Set<String> all=new HashSet<>(), current=null;
  for(String line:raw.split("\\n")){
   if(RECENT.matcher(line).matches()){
    if(current!=null&&current.isEmpty())return null;
    current=new HashSet<>();
   }
   if(current!=null){current.addAll(packages(line));all.addAll(current);}
  }
  if(current!=null&&current.isEmpty())return null;
  if(current==null&&!raw.contains("(nothing)")&&!raw.contains("No recent tasks"))return null;
  return all;
 }
 static final class State {
  final Set<String> active,recent;
  State(Set<String> a,Set<String> r){active=a;recent=r;}
  boolean blocked(String pkg,boolean a,boolean r){return (a&&(active==null||active.contains(pkg)))||(r&&(recent==null||recent.contains(pkg)));}
  static State decode(String raw){
   Set<String> a=null,r=null;
   if(raw!=null)for(String line:raw.split("\\n")){
    if(line.equals("A"))a=new HashSet<>();
    else if(line.equals("R"))r=new HashSet<>();
    else if(line.startsWith("A\t")&&a!=null)a.add(line.substring(2));
    else if(line.startsWith("R\t")&&r!=null)r.add(line.substring(2));
   }
   return new State(a,r);
  }
  String encode(){StringBuilder b=new StringBuilder();if(active!=null){b.append("A\n");for(String p:active)b.append("A\t").append(p).append('\n');}if(recent!=null){b.append("R\n");for(String p:recent)b.append("R\t").append(p).append('\n');}return b.toString();}
 }
}
