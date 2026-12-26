package com.forcecleaner.app;
import java.util.regex.*;
final class MemoryParser {
 private static final Pattern SUMMARY=Pattern.compile("(?m)^\\s*TOTAL PSS:\\s*([0-9]+)\\b");
 private static final Pattern LEGACY=Pattern.compile("(?m)^\\s*TOTAL\\s+([0-9]+)\\s+[0-9]+\\s+[0-9]+\\b");
 static long pss(String raw){
  if(raw==null||raw.startsWith("ERROR:")||!raw.contains("MEMINFO"))return -1;
  Matcher m=SUMMARY.matcher(raw);if(!m.find()){m=LEGACY.matcher(raw);if(!m.find())return -1;}
  try{return Math.multiplyExact(Long.parseLong(m.group(1)),1024L);}catch(RuntimeException e){return -1;}
 }
 static int uid(String raw){
  try{return Integer.parseInt(raw);}catch(NumberFormatException e){
   Matcher m=Pattern.compile("u([0-9]+)_a([0-9]+)").matcher(raw);
   if(!m.matches())return -1;
   try{int user=Integer.parseInt(m.group(1)),app=Integer.parseInt(m.group(2));if(app<0||app>=90000)return -1;return Math.addExact(Math.multiplyExact(user,100000),10000+app);}catch(RuntimeException ignored){return -1;}
  }
 }
}
