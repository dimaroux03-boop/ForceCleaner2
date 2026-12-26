package com.forcecleaner.app;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.text.format.Formatter;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
 final int FG=0xfff4f4f4,MUTED=0xffa4a4a4,ACCENT=0xffa8e6cf,SURFACE=0xff161616;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final Handler handler=new Handler(Looper.getMainLooper());
 final ArrayList<Item> items=new ArrayList<>(),visible=new ArrayList<>();
 final android.util.LruCache<String,android.graphics.drawable.Drawable> icons=new android.util.LruCache<>(96);
 ITasks service; boolean busy,bound,closed; int user,sort;
 TextView status,ram,summary; EditText search; CheckBox all,system; Button refresh,clean,settings,sortButton; Adapter adapter;
 Set<String> critical=Collections.emptySet();
 TaskSnapshot.State tasks=new TaskSnapshot.State(null,null);
 String completion="";
 static class Item {ApplicationInfo app;String name;long rss=-1,apk=-1;boolean running;}
 final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName("com.forcecleaner.taskmanager",TaskService.class.getName())).daemon(false).processNameSuffix("tasks").version(2);
 final ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName n,IBinder b){if(closed)return;service=ITasks.Stub.asInterface(b);reload();}
  public void onServiceDisconnected(ComponentName n){disconnect("Shizuku отключён");}
 };
 final Shizuku.OnRequestPermissionResultListener permission=(code,result)->runOnUiThread(()->{if(closed)return;if(code==10&&result==PackageManager.PERMISSION_GRANTED)connect();else status.setText("Нет разрешения Shizuku");});
 final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::connect);
 final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(()->disconnect("Запустите Shizuku"));
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable bg(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(primary?Color.BLACK:FG);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),bg(primary?ACCENT:SURFACE,14),null));b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));b.setPadding(dp(9),0,dp(9),0);return b;}
 void add(LinearLayout parent,View child,int height,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(margin);parent.addView(child,p);}
 void pair(LinearLayout parent,View a,View b){parent.addView(a,new LinearLayout.LayoutParams(0,dp(46),1));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);p.leftMargin=dp(8);parent.addView(b,p);}
 String bytes(long value){return value<0?"—":Formatter.formatShortFileSize(this,value);}
 void ramInfo(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(m);ram.setText("ОЗУ: "+bytes(m.totalMem-m.availMem)+" / "+bytes(m.totalMem)+" · доступно "+bytes(m.availMem));}
 void setBusy(boolean b){busy=b;refresh.setEnabled(!b);clean.setEnabled(!b&&service!=null);if(adapter!=null)adapter.notifyDataSetChanged();}
 void disconnect(String message){service=null;bound=false;tasks=new TaskSnapshot.State(null,null);if(!closed){status.setText(message);clean.setEnabled(false);if(adapter!=null)adapter.notifyDataSetChanged();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);user=android.os.Process.myUid()/100000;
  LinearLayout root=column();root.setBackgroundColor(Color.BLACK);root.setPadding(dp(16),dp(10),dp(16),dp(8));root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
  getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  TextView title=text("ZetCleaner",28,FG);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);root.addView(title);
  status=text("Подключение Shizuku…",12,MUTED);add(root,status,-2,2);
  LinearLayout card=column();card.setPadding(dp(12),dp(12),dp(12),dp(12));card.setBackground(bg(SURFACE,16));ram=text("",14,FG);card.addView(ram);summary=text("",12,ACCENT);add(card,summary,-2,5);add(root,card,-2,10);ramInfo();
  refresh=button("Обновить",false);clean=button("Очистить фон",true);clean.setEnabled(false);LinearLayout actions=row();pair(actions,refresh,clean);add(root,actions,-2,8);
  refresh.setOnClickListener(v->{if(service==null)connect();reload();});clean.setOnClickListener(v->preview());
  settings=button("Настройки защиты",false);sortButton=button("ОЗУ ↓",false);LinearLayout second=row();pair(second,settings,sortButton);add(root,second,-2,6);
  settings.setOnClickListener(v->protectionSettings());sortButton.setOnClickListener(v->{sort=(sort+1)%3;sortButton.setText(new String[]{"ОЗУ ↓","Размер ↓","А — Я"}[sort]);filter();});
  search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(FG);search.setHintTextColor(MUTED);search.setHint("Поиск приложений");search.setPadding(dp(12),0,dp(12),0);search.setBackground(bg(SURFACE,14));add(root,search,44,8);
  LinearLayout flags=row();all=new CheckBox(this);all.setText("Все приложения");all.setTextColor(MUTED);system=new CheckBox(this);system.setText("Системные");system.setTextColor(MUTED);flags.addView(all,new LinearLayout.LayoutParams(0,-2,1));flags.addView(system);root.addView(flags);
  TextView legend=text("ОЗУ — RSS, общие страницы могут учитываться повторно. Размер — APK. Нажмите на название для деталей.",11,MUTED);root.addView(legend);
  ListView list=new ListView(this);list.setDivider(null);list.setClipToPadding(false);list.setPadding(0,dp(4),0,0);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));adapter=new Adapter();list.setAdapter(adapter);
  all.setOnCheckedChangeListener((v,c)->filter());system.setOnCheckedChangeListener((v,c)->filter());search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){filter();}public void afterTextChanged(Editable e){}});
  Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderDeadListener(dead);Shizuku.addBinderReceivedListenerSticky(received);
  reload();
 }
 void connect(){if(closed||bound)return;try{
  if(!Shizuku.pingBinder()){status.setText("Запустите Shizuku");return;}
  if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){Shizuku.requestPermission(10);return;}
  bound=true;status.setText("Подключение…");Shizuku.bindUserService(args,connection);
  handler.postDelayed(()->{if(!closed&&bound&&service==null){try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}bound=false;status.setText("Нет ответа Shizuku. Нажмите Обновить.");}},15000);
 }catch(Exception e){bound=false;status.setText("Ошибка подключения Shizuku");}}
 static long apkSize(ApplicationInfo a){try{long n=new File(a.sourceDir).length();if(a.splitSourceDirs!=null)for(String s:a.splitSourceDirs)n+=new File(s).length();return n>0?n:-1;}catch(Exception e){return -1;}}
 void reload(){if(closed||busy)return;setBusy(true);final ITasks remote=service;worker.execute(()->{
  Map<String,Protection.Proc> procs=Collections.emptyMap();TaskSnapshot.State snapshot=new TaskSnapshot.State(null,null);String error="";
  if(remote!=null){try{procs=Protection.processes(remote.processes(),user);}catch(Exception e){error="Нет данных ОЗУ";}try{snapshot=TaskSnapshot.State.decode(remote.tasks());}catch(Exception e){error="Нет данных задач";}}
  ArrayList<Item> result=new ArrayList<>();Set<String> hard;
  try{PackageManager pm=getPackageManager();hard=Protection.critical(this);for(ApplicationInfo a:pm.getInstalledApplications(0)){Item i=new Item();i.app=a;i.name=a.loadLabel(pm).toString();i.apk=apkSize(a);Protection.Proc p=procs.get(a.packageName);i.running=p!=null;i.rss=p==null?-1:p.rss;result.add(i);}}
  catch(Exception e){runOnUiThread(()->{if(!closed){setBusy(false);status.setText("Ошибка чтения приложений");}});return;}
  final TaskSnapshot.State state=snapshot;final String issue=error;
  runOnUiThread(()->{if(closed)return;items.clear();items.addAll(result);critical=hard;tasks=remote==service?state:new TaskSnapshot.State(null,null);ramInfo();setBusy(false);if(service==null)all.setChecked(true);filter();
   status.setText(service==null?"Shizuku не подключён":(completion.isEmpty()?"":completion+" · ")+(issue.isEmpty()?(tasks.active==null||tasks.recent==null?"Часть данных задач недоступна":"Shizuku подключён"):issue));completion="";
   if(remote!=service&&service!=null)reload();});
 });}
 String reason(Item i){if(Protection.hard(i.app,critical))return "Системная защита";int m=Protection.mode(this,i.app.packageName);if(m==Protection.ALWAYS)return "Защищено вручную";if(m==Protection.NEVER)return "Без защиты";String p=i.app.packageName;if(Protection.active(this)&&tasks.active!=null&&tasks.active.contains(p))return "Открытое окно";if(Protection.recent(this)&&tasks.recent!=null&&tasks.recent.contains(p))return "Недавняя задача";if(Protection.active(this)&&tasks.active==null||Protection.recent(this)&&tasks.recent==null)return "Защита: нет данных задач";return i.running?"Фоновый процесс":"Не обнаружено";}
 boolean blocked(Item i){return Protection.blocked(this,i.app,critical,tasks);}
 void filter(){if(adapter==null)return;String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();int running=0,protectedCount=0;for(Item i:items){if(i.running){running++;if(blocked(i))protectedCount++;}boolean sys=Protection.hard(i.app,critical);if((all.isChecked()||i.running||Protection.mode(this,i.app.packageName)!=Protection.AUTO)&&(system.isChecked()||!sys)&&(i.name.toLowerCase(Locale.ROOT).contains(q)||i.app.packageName.toLowerCase(Locale.ROOT).contains(q)))visible.add(i);}
  Comparator<Item> byName=Comparator.comparing(i->i.name.toLowerCase(Locale.ROOT));visible.sort(sort==0?Comparator.<Item>comparingLong(i->i.rss).reversed().thenComparing(byName):sort==1?Comparator.<Item>comparingLong(i->i.apk).reversed().thenComparing(byName):byName);summary.setText("Процессы: "+running+" · защищено: "+protectedCount+" · доступно: "+(running-protectedCount));adapter.notifyDataSetChanged();}
 Dialog panel(String title,LinearLayout content){Dialog d=new Dialog(this);LinearLayout body=column();body.setBackgroundColor(Color.BLACK);body.setPadding(dp(16),dp(18),dp(16),dp(12));TextView head=text(title,23,FG);head.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(head);ScrollView sc=new ScrollView(this);sc.addView(content);add(body,sc,-2,12);Button close=button("Закрыть",false);add(body,close,46,12);close.setOnClickListener(v->d.dismiss());d.setContentView(body);d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setLayout(-1,-2);}return d;}
 void protectionSettings(){LinearLayout c=column();Switch a=new Switch(this);a.setText("Защищать открытые окна");a.setTextColor(FG);a.setChecked(Protection.active(this));add(c,a,48,0);Switch r=new Switch(this);r.setText("Защищать недавние задачи");r.setTextColor(FG);r.setChecked(Protection.recent(this));add(c,r,48,4);
  a.setOnCheckedChangeListener((v,b)->{Protection.prefs(this).edit().putBoolean("protect_active",b).apply();filter();});r.setOnCheckedChangeListener((v,b)->{Protection.prefs(this).edit().putBoolean("protect_recent",b).apply();filter();});
  add(c,text("Авто — учитывает эти переключатели. Всегда — не останавливать. Без защиты — разрешить остановку. Системные компоненты не отключаются.",13,MUTED),-2,10);
  Button manage=button("Настроить отдельные приложения",true);add(c,manage,46,12);
  add(c,text("Для полного размера приложения (код и данные) можно отдельно разрешить доступ к статистике использования Android. Без разрешения виден размер APK.",13,MUTED),-2,12);
  Button usage=button("Доступ к статистике",false);add(c,usage,46,8);usage.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(Exception e){Toast.makeText(this,"Настройки недоступны",Toast.LENGTH_SHORT).show();}});
  Dialog d=panel("Защита приложений",c);manage.setOnClickListener(v->{all.setChecked(true);d.dismiss();});
 }
 void chooseMode(Item i){if(Protection.hard(i.app,critical))return;LinearLayout c=column();add(c,text(i.name,16,FG),-2,0);Dialog d=panel("Режим защиты",c);String[] titles={"Автоматически","Всегда защищать","Не защищать"};int selected=Protection.mode(this,i.app.packageName);for(int m=0;m<3;m++){final int mode=m;Button b=button((selected==m?"✓  ":"")+titles[m],selected==m);add(c,b,46,8);b.setOnClickListener(v->{Protection.mode(this,i.app.packageName,mode);filter();d.dismiss();});}}
 void details(Item i){LinearLayout c=column();add(c,text(i.app.packageName,12,MUTED),-2,0);add(c,text("ОЗУ (RSS): "+bytes(i.rss),16,FG),-2,10);add(c,text("APK: "+bytes(i.apk),16,FG),-2,6);TextView full=text("Полный размер: проверка…",14,MUTED);add(c,full,-2,8);add(c,text(reason(i),14,ACCENT),-2,8);Dialog d=panel(i.name,c);
  worker.execute(()->{String value;try{StorageStats s=getSystemService(StorageStatsManager.class).queryStatsForPackage(i.app.storageUuid,i.app.packageName,android.os.Process.myUserHandle());value="Код: "+bytes(s.getAppBytes())+"\nДанные (включая кэш): "+bytes(s.getDataBytes())+"\nКэш: "+bytes(s.getCacheBytes())+"\nВсего: "+bytes(s.getAppBytes()+s.getDataBytes());}catch(Exception e){value="Полный размер недоступен. Разрешите статистику использования в настройках защиты.";}final String result=value;runOnUiThread(()->{if(d.isShowing())full.setText(result);});});
 }
 void preview(){if(busy||service==null)return;ArrayList<Item> targets=new ArrayList<>();for(Item i:items)if(i.running&&!blocked(i))targets.add(i);if(targets.isEmpty()){status.setText("Нет доступных фоновых приложений");return;}LinearLayout c=column();add(c,text("Будет проверено и остановлено до "+targets.size()+" приложений. Защита повторно проверяется перед каждой остановкой. Уведомления и фоновые задачи могут прерваться.",14,FG),-2,0);Button go=button("Максимальная производительность",true);add(c,go,48,12);Dialog d=panel("Очистка фона",c);go.setOnClickListener(v->{d.dismiss();stop(targets);});}
 long available(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(m);return m.availMem;}
 void stop(List<Item> targets){if(busy||service==null||closed)return;setBusy(true);status.setText("Проверка и остановка…");ITasks remote=service;long before=available();worker.execute(()->{int ok=0,skip=0,fail=0;for(Item i:targets){if(Thread.currentThread().isInterrupted())break;try{String r=Protection.stop(this,remote,i.app,user);if(r.trim().isEmpty())ok++;else if(r.startsWith("SKIP"))skip++;else fail++;}catch(Exception e){fail++;}}long delta=available()-before;final String result="Стоп: "+ok+" · пропуск: "+skip+" · ошибки: "+fail+" · доступная ОЗУ "+(delta>=0?"+":"−")+bytes(Math.abs(delta));runOnUiThread(()->{if(closed)return;completion=result;setBusy(false);reload();});});}
 class Adapter extends BaseAdapter {
  public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
  public View getView(int p,View old,ViewGroup parent){Item i=visible.get(p);LinearLayout outer=column();outer.setPadding(0,dp(3),0,dp(3));LinearLayout r=row();r.setBackground(bg(SURFACE,14));r.setPadding(dp(9),dp(9),dp(9),dp(9));outer.addView(r);
   ImageView iv=new ImageView(MainActivity.this);android.graphics.drawable.Drawable icon=icons.get(i.app.packageName);if(icon==null){icon=i.app.loadIcon(getPackageManager());icons.put(i.app.packageName,icon);}iv.setImageDrawable(icon);r.addView(iv,new LinearLayout.LayoutParams(dp(38),dp(38)));
   LinearLayout info=column();info.setPadding(dp(9),0,dp(5),0);TextView name=text(i.name,15,FG);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);info.addView(text("ОЗУ "+bytes(i.rss)+" · APK "+bytes(i.apk),12,MUTED));info.addView(text(reason(i),11,blocked(i)?ACCENT:MUTED));r.addView(info,new LinearLayout.LayoutParams(0,-2,1));info.setOnClickListener(v->details(i));
   LinearLayout controls=column();Button mode=button(Protection.hard(i.app,critical)?"Система":Protection.MODES[Protection.mode(MainActivity.this,i.app.packageName)],false);mode.setTextColor(blocked(i)?ACCENT:FG);mode.setEnabled(!Protection.hard(i.app,critical));controls.addView(mode,new LinearLayout.LayoutParams(dp(100),dp(44)));mode.setOnClickListener(v->chooseMode(i));Button halt=button("Стоп",false);halt.setEnabled(!busy&&service!=null&&i.running&&!blocked(i));controls.addView(halt,new LinearLayout.LayoutParams(dp(100),dp(44)));halt.setOnClickListener(v->stop(Collections.singletonList(i)));r.addView(controls);return outer;
  }
 }
 @Override protected void onResume(){super.onResume();if(ram!=null){ramInfo();if(service!=null&&!busy)reload();}}
 @Override protected void onDestroy(){closed=true;handler.removeCallbacksAndMessages(null);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);if(bound)try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}worker.shutdownNow();super.onDestroy();}
}
