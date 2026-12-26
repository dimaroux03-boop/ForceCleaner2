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
 final int BG=0xff000000,FG=0xffeeeeee,MUTED=0xffa0a0a0,ACCENT=0xffd0d0d0,SURFACE=0xff101010,CONTROL=0xff181818,PRIMARY=0xff292929,LINE=0xff262626;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ExecutorService detailsWorker=Executors.newSingleThreadExecutor();
 final Handler handler=new Handler(Looper.getMainLooper());
 final ArrayList<Item> items=new ArrayList<>(),visible=new ArrayList<>();
 final android.util.LruCache<String,android.graphics.drawable.Drawable> icons=new android.util.LruCache<>(96);
 ITasks service; boolean busy,bound; volatile boolean closed,cancelRequested; boolean cleaning,resumed,permissionAsked; int reconnectAttempts; int user,sort,scope; long lastRefresh;
 TextView status,ram,summary; EditText search; Button refresh,clean,settings,filterButton,whiteButton,recommendedButton; LinearLayout filterPanel; ScrollView filterScroll; TextView filterSummary; ProgressBar memoryBar; Adapter adapter;
 Set<String> critical=Collections.emptySet();
 TaskSnapshot.State tasks=new TaskSnapshot.State(null,null);
 String completion="";
 static class Item {ApplicationInfo app;String name,search,key;long rss=-1,apk=-1;boolean running;}
 Item item(AppCatalog.Entry e,Protection.Proc p){Item i=new Item();i.app=e.app;i.name=e.name;i.search=e.search;i.key=e.key;i.apk=e.apk;i.running=p!=null;i.rss=p==null?-1:p.rss;return i;}
 final Runnable searchFilter=()->filter();
 final Runnable reconnect=()->{if(resumed&&!closed&&service==null&&!bound&&reconnectAttempts<3){reconnectAttempts++;connect();}};
 final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName("com.forcecleaner.taskmanager",TaskService.class.getName())).daemon(false).processNameSuffix("tasks").version(3);
 final ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName n,IBinder b){if(closed||!bound)return;service=ITasks.Stub.asInterface(b);reconnectAttempts=0;handler.removeCallbacks(reconnect);reload();}
  public void onServiceDisconnected(ComponentName n){disconnect("Shizuku отключён");}
 };
 final Shizuku.OnRequestPermissionResultListener permission=(code,result)->runOnUiThread(()->{if(closed)return;if(code==10&&result==PackageManager.PERMISSION_GRANTED)connect();else status.setText("Нет разрешения Shizuku");});
 final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::connect);
 final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(()->disconnect("Запустите Shizuku"));
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable bg(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(color!=BG)d.setStroke(dp(1),color==PRIMARY?0xff414141:LINE);return d;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);return t;}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setStateListAnimator(null);b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff686868,primary?0xfff0f0f0:FG}));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x20ffffff),bg(primary?PRIMARY:CONTROL,10),null));b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));b.setPadding(dp(8),0,dp(8),0);b.setMinimumWidth(0);b.setMinWidth(0);return b;}
 void add(LinearLayout parent,View child,int height,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(margin);parent.addView(child,p);}
 void pair(LinearLayout parent,View a,View b){parent.addView(a,new LinearLayout.LayoutParams(0,dp(46),1));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);p.leftMargin=dp(8);parent.addView(b,p);}
 String bytes(long value){return value<0?"—":Formatter.formatShortFileSize(this,value);}
 void ramInfo(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(m);ram.setText(bytes(m.totalMem-m.availMem)+" / "+bytes(m.totalMem));if(memoryBar!=null)memoryBar.setProgress(m.totalMem>0?(int)(100.0*(m.totalMem-m.availMem)/m.totalMem):0);}
 void setBusy(boolean b){busy=b;refresh.setEnabled(!b||cleaning);refresh.setText(cleaning?"Отмена":"Обновить");clean.setEnabled(!b&&service!=null);if(recommendedButton!=null)recommendedButton.setEnabled(!b&&service!=null);if(adapter!=null)adapter.notifyDataSetChanged();}
 void disconnect(String message){service=null;cancelRequested=true;boolean wasBound=bound;bound=false;if(wasBound)try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}tasks=new TaskSnapshot.State(null,null);if(!closed){for(Item i:items){i.running=false;i.rss=-1;}filter();status.setText(message);if(resumed&&reconnectAttempts<3){handler.removeCallbacks(reconnect);handler.postDelayed(reconnect,1500);}clean.setEnabled(false);if(recommendedButton!=null)recommendedButton.setEnabled(false);if(adapter!=null)adapter.notifyDataSetChanged();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);user=android.os.Process.myUid()/100000;
  LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(8),dp(16),dp(6));root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  TextView title=text("ZetCleaner",27,FG);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);LinearLayout header=row();header.addView(title,new LinearLayout.LayoutParams(0,-2,1));header.addView(text("2.0",11,MUTED));root.addView(header);
  status=text("Подключение Shizuku…",12,MUTED);add(root,status,-2,5);
  LinearLayout card=column();card.setPadding(dp(12),dp(11),dp(12),dp(11));card.setBackground(bg(SURFACE,12));card.addView(text("Оперативная память",11,MUTED));ram=text("",19,FG);ram.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));add(card,ram,-2,6);memoryBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);memoryBar.setMax(100);memoryBar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));memoryBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(CONTROL));add(card,memoryBar,4,9);summary=text("",12,MUTED);add(card,summary,-2,8);add(root,card,-2,12);ramInfo();
  refresh=button("Обновить",false);clean=button("Очистить фон",true);clean.setEnabled(false);LinearLayout actions=row();pair(actions,refresh,clean);add(root,actions,-2,8);
  refresh.setOnClickListener(v->{if(cleaning){cancelRequested=true;refresh.setEnabled(false);status.setText("Отмена после текущей команды…");return;}if(service==null){permissionAsked=false;reconnectAttempts=0;connect();}reload();});clean.setOnClickListener(v->preview());
  whiteButton=button("Белый список · "+Protection.set(this,"whitelist").size(),false);settings=button("Настройки",false);LinearLayout second=row();pair(second,whiteButton,settings);add(root,second,-2,6);recommendedButton=button("Очистить рекомендуемые",false);recommendedButton.setEnabled(false);add(root,recommendedButton,44,6);recommendedButton.setOnClickListener(v->cleanRecommended());whiteButton.setOnClickListener(v->whitelistScreen());sort=Protection.prefs(this).getInt("sort",0);if(sort<0||sort>2)sort=0;scope=Protection.prefs(this).getInt("scope",0);if(scope<0||scope>2)scope=0;
  settings.setOnClickListener(v->protectionSettings());
  search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(FG);search.setHintTextColor(MUTED);search.setHint("Поиск приложений");search.setPadding(dp(12),0,dp(12),0);search.setBackground(bg(SURFACE,10));add(root,search,44,8);
  LinearLayout filterHeader=row();filterSummary=text("",11,MUTED);filterSummary.setMaxLines(2);filterHeader.addView(filterSummary,new LinearLayout.LayoutParams(0,-2,1));filterButton=button("Фильтр  ▾",false);filterHeader.addView(filterButton,new LinearLayout.LayoutParams(dp(96),dp(44)));add(root,filterHeader,-2,8);
  filterPanel=column();filterPanel.setBackground(bg(SURFACE,12));filterPanel.setPadding(dp(12),dp(10),dp(12),dp(8));
  filterPanel.addView(text("ОТОБРАЖЕНИЕ",11,MUTED));
  RadioGroup scopes=new RadioGroup(this);scopes.setOrientation(RadioGroup.VERTICAL);
  String[] scopeNames={"Запущенные пользовательские","Все приложения","Только системные"};
  for(int j=0;j<scopeNames.length;j++){RadioButton rb=new RadioButton(this);rb.setId(1000+j);rb.setText(scopeNames[j]);rb.setTextColor(FG);rb.setTextSize(13);rb.setMinHeight(dp(40));scopes.addView(rb);}
  scopes.check(1000+scope);filterPanel.addView(scopes);
  View separator=new View(this);separator.setBackgroundColor(LINE);add(filterPanel,separator,1,6);
  add(filterPanel,text("СОРТИРОВКА",11,MUTED),-2,12);
  RadioGroup sorts=new RadioGroup(this);sorts.setOrientation(RadioGroup.VERTICAL);
  String[] sortNames={"Оперативная память ↓","Размер приложения (APK) ↓","Название А — Я / A — Z"};
  for(int j=0;j<sortNames.length;j++){RadioButton rb=new RadioButton(this);rb.setId(1010+j);rb.setText(sortNames[j]);rb.setTextColor(FG);rb.setTextSize(13);rb.setMinHeight(dp(40));sorts.addView(rb);}
  sorts.check(1010+sort);filterPanel.addView(sorts);
  Button apply=button("Готово",true);add(filterPanel,apply,44,5);filterScroll=new ScrollView(this);filterScroll.setFillViewport(false);filterScroll.addView(filterPanel);add(root,filterScroll,Math.min(330,(int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density*0.40f)),5);filterScroll.setVisibility(View.GONE);
  scopes.setOnCheckedChangeListener((g,id)->{scope=id-1000;saveFilters();});sorts.setOnCheckedChangeListener((g,id)->{sort=id-1010;saveFilters();});
  filterButton.setOnClickListener(v->toggleFilter());apply.setOnClickListener(v->toggleFilter());updateFilterLabel();
  ListView list=new ListView(this);list.setDivider(null);list.setClipToPadding(false);list.setPadding(0,dp(4),0,0);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));TextView noApps=text("Нет приложений по выбранному фильтру",13,MUTED);noApps.setGravity(Gravity.CENTER);root.addView(noApps,new LinearLayout.LayoutParams(-1,0,1));list.setEmptyView(noApps);adapter=new Adapter();list.setAdapter(adapter);
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){handler.removeCallbacks(searchFilter);handler.postDelayed(searchFilter,120);}public void afterTextChanged(Editable e){}});
  Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderDeadListener(dead);Shizuku.addBinderReceivedListenerSticky(received);
  List<AppCatalog.Entry> cached=AppCatalog.cached();if(!cached.isEmpty()){for(AppCatalog.Entry e:cached)items.add(item(e,null));filter();}
  reload();
 }
 void connect(){if(closed||bound)return;try{
  if(!Shizuku.pingBinder()){status.setText("Запустите Shizuku");return;}
  if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){if(!permissionAsked){permissionAsked=true;Shizuku.requestPermission(10);}else status.setText("Нет разрешения Shizuku");return;}
  bound=true;status.setText("Подключение…");Shizuku.bindUserService(args,connection);
  handler.postDelayed(()->{if(!closed&&bound&&service==null){try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}bound=false;status.setText("Нет ответа Shizuku. Нажмите Обновить.");if(resumed&&reconnectAttempts<3){handler.removeCallbacks(reconnect);handler.postDelayed(reconnect,1500);}}},15000);
 }catch(Exception e){bound=false;status.setText("Ошибка подключения Shizuku");}}
 static long apkSize(ApplicationInfo a){try{long n=new File(a.sourceDir).length();if(a.splitSourceDirs!=null)for(String s:a.splitSourceDirs)n+=new File(s).length();return n>0?n:-1;}catch(Exception e){return -1;}}
 void reload(){if(closed||busy)return;setBusy(true);final ITasks remote=service;worker.execute(()->{
  Map<String,Protection.Proc> procs=Collections.emptyMap();TaskSnapshot.State snapshot=new TaskSnapshot.State(null,null);String error="";
  if(remote!=null){try{procs=Protection.processes(remote.processes(),user);}catch(Exception e){error="Нет данных ОЗУ";}try{snapshot=TaskSnapshot.State.decode(remote.tasks());}catch(Exception e){error="Нет данных задач";}}
  ArrayList<Item> result=new ArrayList<>();Set<String> hard;
  try{hard=Protection.critical(this);for(AppCatalog.Entry e:AppCatalog.load(this))result.add(item(e,Protection.forApp(procs,e.app)));}
  catch(Exception e){runOnUiThread(()->{if(!closed){setBusy(false);status.setText("Ошибка чтения приложений");}});return;}
  final TaskSnapshot.State state=snapshot;final String issue=error;
  runOnUiThread(()->{if(closed)return;items.clear();items.addAll(result);critical=hard;lastRefresh=SystemClock.elapsedRealtime();tasks=remote==service?state:new TaskSnapshot.State(null,null);if(remote!=service){for(Item i:items){i.running=false;i.rss=-1;}}ramInfo();setBusy(false);filter();
   status.setText((completion.isEmpty()?"":completion+" · ")+(service==null?"Shizuku не подключён":issue.isEmpty()?(tasks.active==null||tasks.recent==null?"Часть данных задач недоступна":"Shizuku подключён"):issue));completion="";
   if(remote!=service&&service!=null)reload();});
 });}
 String reason(Item i){if(Protection.essential(i.app,critical))return "Критический компонент";if(Protection.system(i.app))return Protection.manualSystemAllowed(this,i.app,critical)?(RecommendedApps.contains(i.app.packageName)?"Рекомендуемое · системное":"Системная защита · вручную"):"В белом списке";int m=Protection.mode(this,i.app.packageName);if(m==Protection.ALWAYS)return "Защищено вручную";if(m==Protection.NEVER)return "Без защиты";String p=i.app.packageName;if(Protection.active(this)&&tasks.active!=null&&tasks.active.contains(p))return "Открытое окно";if(Protection.recent(this)&&tasks.recent!=null&&tasks.recent.contains(p))return "Недавняя задача";if(Protection.active(this)&&tasks.active==null||Protection.recent(this)&&tasks.recent==null)return "Защита: нет данных задач";return i.running?"Фоновый процесс":"Не обнаружено";}
 boolean blocked(Item i){return Protection.blocked(this,i.app,critical,tasks);}
 void filter(){if(adapter==null)return;if(whiteButton!=null)whiteButton.setText("Белый список · "+Protection.set(this,"whitelist").size());String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();int running=0,protectedCount=0;for(Item i:items){if(i.running){running++;if(blocked(i))protectedCount++;}boolean sys=(i.app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;boolean shown=scope==1||(scope==2?sys:!sys&&i.running);if(shown&&i.search.contains(q))visible.add(i);}
  Comparator<Item> byName=Comparator.comparing(i->i.search);visible.sort(sort==0?Comparator.<Item>comparingLong(i->i.rss).reversed().thenComparing(byName):sort==1?Comparator.<Item>comparingLong(i->i.apk).reversed().thenComparing(byName):byName);summary.setText("Запущено "+running+"  ·  Защищено "+protectedCount+"  ·  Доступно "+(running-protectedCount));adapter.notifyDataSetChanged();}
 void updateFilterLabel(){if(filterSummary!=null)filterSummary.setText(new String[]{"Запущенные","Все приложения","Системные"}[scope]+"  ·  "+new String[]{"ОЗУ ↓","APK ↓","А — Я"}[sort]);}
 void saveFilters(){Protection.prefs(this).edit().putInt("scope",scope).putInt("sort",sort).apply();updateFilterLabel();filter();}
 void toggleFilter(){boolean open=filterScroll.getVisibility()!=View.VISIBLE;filterScroll.setVisibility(open?View.VISIBLE:View.GONE);filterButton.setText(open?"Фильтр  ▴":"Фильтр  ▾");if(open){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();}}
 int measureContent(View content){int w=getResources().getDisplayMetrics().widthPixels-dp(56);content.measure(View.MeasureSpec.makeMeasureSpec(Math.max(w,dp(100)),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));return content.getMeasuredHeight()+dp(12);}
 Dialog panel(String title,LinearLayout content){Dialog d=new Dialog(this);LinearLayout body=column();body.setBackground(bg(SURFACE,14));body.setPadding(dp(16),dp(18),dp(16),dp(12));TextView head=text(title,23,FG);head.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(head);ScrollView sc=new ScrollView(this);sc.addView(content);LinearLayout.LayoutParams scrollParams=new LinearLayout.LayoutParams(-1,-2);scrollParams.topMargin=dp(12);body.addView(sc,scrollParams);int maxHeight=Math.round(getResources().getDisplayMetrics().heightPixels*0.68f);sc.setLayoutParams(new LinearLayout.LayoutParams(-1,Math.min(maxHeight,Math.max(dp(120),measureContent(content)))));Button close=button("Закрыть",false);add(body,close,46,12);close.setOnClickListener(v->d.dismiss());d.setContentView(body);d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setStatusBarColor(BG);d.getWindow().setNavigationBarColor(BG);d.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels-dp(24),-2);}return d;}

 class WhiteRow{
  final LinearLayout outer,info;final ImageView iv;final TextView name,pkg;final Switch toggle;
  WhiteRow(){outer=column();outer.setPadding(0,dp(3),0,dp(3));LinearLayout r=row();r.setBackground(bg(SURFACE,10));r.setPadding(dp(10),dp(8),dp(10),dp(8));outer.addView(r);
   iv=new ImageView(MainActivity.this);r.addView(iv,new LinearLayout.LayoutParams(dp(38),dp(38)));
   info=column();info.setPadding(dp(10),0,dp(5),0);name=text("",15,FG);name.setMaxLines(2);info.addView(name);pkg=text("",11,MUTED);pkg.setMaxLines(1);pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(pkg);r.addView(info,new LinearLayout.LayoutParams(0,-2,1));
   toggle=new Switch(MainActivity.this);r.addView(toggle);outer.setTag(this);
  }
 }
 void whitelistScreen(){
  final Dialog d=new Dialog(this);
  LinearLayout body=column();body.setBackgroundColor(BG);body.setPadding(dp(16),dp(16),dp(16),dp(12));
  TextView title=text("Белый список",25,FG);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(title);
  TextView count=text("",13,ACCENT);add(body,count,-2,4);
  add(body,text("Эти приложения не будут остановлены ни при обычной очистке, ни через шторку. Системная защита действует отдельно.",12,MUTED),-2,5);
  EditText query=new EditText(this);query.setSingleLine(true);query.setTextSize(14);query.setTextColor(FG);query.setHintTextColor(MUTED);query.setHint("Поиск приложений");query.setPadding(dp(12),0,dp(12),0);query.setBackground(bg(SURFACE,10));add(body,query,46,12);
  CheckBox only=new CheckBox(this);only.setText("Только в белом списке");only.setTextColor(MUTED);body.addView(only);
  ListView list=new ListView(this);list.setDivider(null);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  TextView empty=text("Загрузка приложений…",14,MUTED);empty.setGravity(Gravity.CENTER);body.addView(empty,new LinearLayout.LayoutParams(-1,-2));list.setEmptyView(empty);
  Button done=button("Готово",true);add(body,done,48,8);done.setOnClickListener(v->d.dismiss());
  final ArrayList<Item> candidates=new ArrayList<>(),shown=new ArrayList<>();
  final Runnable[] apply=new Runnable[1];
  BaseAdapter wa=new BaseAdapter(){
   public int getCount(){return shown.size();}
   public Object getItem(int p){return shown.get(p);}
   public long getItemId(int p){return p;}
   public View getView(int p,View old,ViewGroup parent){
    Item i=shown.get(p);WhiteRow h=old!=null&&old.getTag() instanceof WhiteRow?(WhiteRow)old.getTag():new WhiteRow();
    h.name.setText(i.name);h.pkg.setText((Protection.system(i.app)?"Системное · ":"")+i.app.packageName);
    android.graphics.drawable.Drawable icon=icons.get(i.key);if(icon==null){try{icon=i.app.loadIcon(getPackageManager());icons.put(i.key,icon);}catch(Exception e){icon=getPackageManager().getDefaultActivityIcon();}}h.iv.setImageDrawable(icon);
    h.toggle.setOnCheckedChangeListener(null);h.toggle.setChecked(Protection.mode(MainActivity.this,i.app.packageName)==Protection.ALWAYS);h.toggle.setContentDescription("Постоянная защита: "+i.name);
    h.toggle.setOnCheckedChangeListener((v,checked)->{Protection.mode(MainActivity.this,i.app.packageName,checked?Protection.ALWAYS:Protection.AUTO);filter();apply[0].run();});
    h.info.setOnClickListener(v->h.toggle.setChecked(!h.toggle.isChecked()));return h.outer;
   }
  };
  list.setAdapter(wa);
  apply[0]=()->{String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);shown.clear();int n=0;for(Item i:candidates){boolean selected=Protection.mode(this,i.app.packageName)==Protection.ALWAYS;if(selected)n++;if((!only.isChecked()||selected)&&(i.search.contains(q)))shown.add(i);}count.setText("В белом списке: "+n+" · сохраняется сразу");wa.notifyDataSetChanged();empty.setText("Нет подходящих приложений");};
  only.setOnCheckedChangeListener((v,c)->apply[0].run());query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){apply[0].run();}public void afterTextChanged(Editable e){}});
  d.setContentView(body);d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setStatusBarColor(BG);d.getWindow().setNavigationBarColor(BG);d.getWindow().setLayout(-1,-1);d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
  body.setFocusableInTouchMode(true);body.requestFocus();
  // Independent of process enumeration and Shizuku availability.
  detailsWorker.execute(()->{try{Set<String> hard=Protection.critical(this);ArrayList<Item> found=new ArrayList<>();for(AppCatalog.Entry e:AppCatalog.load(this)){if(Protection.essential(e.app,hard))continue;found.add(item(e,null));}found.sort(Comparator.comparing(i->i.search));runOnUiThread(()->{if(!closed&&d.isShowing()){candidates.addAll(found);apply[0].run();}});}catch(Exception e){runOnUiThread(()->{if(d.isShowing())empty.setText("Не удалось загрузить список приложений");});}});
 }

 void protectionSettings(){LinearLayout c=column();Switch a=new Switch(this);a.setText("Защищать открытые окна");a.setTextColor(FG);a.setChecked(Protection.active(this));add(c,a,48,0);Switch r=new Switch(this);r.setText("Защищать недавние задачи");r.setTextColor(FG);r.setChecked(Protection.recent(this));add(c,r,48,4);
  a.setOnCheckedChangeListener((v,b)->{Protection.prefs(this).edit().putBoolean("protect_active",b).apply();filter();});r.setOnCheckedChangeListener((v,b)->{Protection.prefs(this).edit().putBoolean("protect_recent",b).apply();filter();});
  add(c,text("Авто — учитывает эти переключатели. Всегда — не останавливать. Без защиты — разрешить остановку. Системные компоненты не отключаются.",13,MUTED),-2,10);
  Button manage=button("Открыть белый список",true);add(c,manage,46,12);
  add(c,text("Для полного размера приложения (код и данные) можно отдельно разрешить доступ к статистике использования Android. Без разрешения виден размер APK.",13,MUTED),-2,12);
  Button usage=button("Доступ к статистике",false);add(c,usage,46,8);usage.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(Exception e){Toast.makeText(this,"Настройки недоступны",Toast.LENGTH_SHORT).show();}});
  Dialog d=panel("Защита приложений",c);manage.setOnClickListener(v->{d.dismiss();whitelistScreen();});
 }
 void chooseMode(Item i){if(Protection.hard(i.app,critical))return;LinearLayout c=column();add(c,text(i.name,16,FG),-2,0);String[] titles={"Автоматически","Всегда защищать","Не защищать"};int selected=Protection.mode(this,i.app.packageName);final Button[] buttons=new Button[3];for(int m=0;m<3;m++){buttons[m]=button((selected==m?"✓  ":"")+titles[m],selected==m);add(c,buttons[m],46,8);}Dialog d=panel("Режим защиты",c);for(int m=0;m<3;m++){final int mode=m;buttons[m].setOnClickListener(v->{Protection.mode(this,i.app.packageName,mode);filter();d.dismiss();});}}
 void details(Item i){LinearLayout c=column();add(c,text(i.app.packageName,12,MUTED),-2,0);add(c,text("ОЗУ (RSS): "+bytes(i.rss),16,FG),-2,10);TextView pss=text("PSS: "+(i.running?"проверка…":"нет данных"),14,MUTED);add(c,pss,-2,6);add(c,text("APK: "+bytes(i.apk),16,FG),-2,6);TextView full=text("Полный размер: проверка…",14,MUTED);add(c,full,-2,8);add(c,text(reason(i),14,ACCENT),-2,8);Button change=button("Изменить защиту",false);boolean manualSystem=Protection.manualSystemAllowed(this,i.app,critical);if(manualSystem)change.setText("Остановить вручную");change.setEnabled(manualSystem?(!busy&&service!=null):!Protection.hard(i.app,critical));add(c,change,46,8);Dialog d=panel(i.name,c);change.setOnClickListener(v->{d.dismiss();if(manualSystem)confirmSystemStop(i);else chooseMode(i);});
  final ITasks memRemote=service;final boolean measure=i.running&&!busy&&memRemote!=null;detailsWorker.execute(()->{String value;try{StorageStats s=getSystemService(StorageStatsManager.class).queryStatsForPackage(i.app.storageUuid,i.app.packageName,android.os.Process.myUserHandle());value="Код: "+bytes(s.getAppBytes())+"\nДанные (включая кэш): "+bytes(s.getDataBytes())+"\nКэш: "+bytes(s.getCacheBytes())+"\nВсего: "+bytes(s.getAppBytes()+s.getDataBytes());}catch(Exception e){value="Полный размер недоступен. Разрешите статистику использования в настройках защиты.";}final String result=value;runOnUiThread(()->{if(d.isShowing()){full.setText(result);View scroll=(View)c.getParent();if(scroll instanceof ScrollView)scroll.getLayoutParams().height=Math.min(Math.round(getResources().getDisplayMetrics().heightPixels*0.68f),measureContent(c));if(scroll!=null)scroll.requestLayout();}});String measured="PSS: недоступно";if(measure&&!CleanupGate.busy())try{Protection.Proc proc=Protection.forApp(Protection.processes(memRemote.processes(),user),i.app);if(proc!=null&&proc.ids.size()<=8){long total=0;boolean valid=true;for(int pid:proc.ids){if(closed||CleanupGate.busy()||Thread.currentThread().isInterrupted()){valid=false;break;}long n=MemoryParser.pss(memRemote.memoryPss(pid));if(n<0){valid=false;break;}total+=n;}Protection.Proc after=Protection.forApp(Protection.processes(memRemote.processes(),user),i.app);if(valid&&after!=null&&new HashSet<>(after.ids).equals(new HashSet<>(proc.ids)))measured="PSS: "+bytes(total)+" (снимок)";}}catch(Exception ignored){}final String label=measured;runOnUiThread(()->{if(d.isShowing())pss.setText(label);});});
 }
 void preview(){if(busy||service==null)return;ArrayList<Item> targets=new ArrayList<>();for(Item i:items)if(i.running&&!blocked(i))targets.add(i);if(targets.isEmpty()){status.setText("Нет доступных фоновых приложений");return;}LinearLayout c=column();add(c,text("Будет проверено и остановлено до "+targets.size()+" приложений. Защита повторно проверяется перед каждой остановкой. Уведомления и фоновые задачи могут прерваться.",14,FG),-2,0);Button go=button("Очистить · "+targets.size(),true);add(c,go,48,12);Dialog d=panel("Очистка фона",c);go.setOnClickListener(v->{d.dismiss();stop(targets);});}
 long available(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(m);return m.availMem;}
 void cleanRecommended(){
  if(busy||service==null||closed)return;
  cancelRequested=false;cleaning=true;setBusy(true);status.setText("Проверка рекомендуемых приложений…");ITasks remote=service;
  worker.execute(()->{
   int ok=0,skip=0,fail=0;long before=available();String error=null;
   CleanupGate.Lease lease=CleanupGate.acquire();
   if(lease==null){finishOperation("Очистка уже выполняется через шторку");return;}
   try(CleanupGate.Lease ignored=lease){
    Map<String,Protection.Proc> running=Protection.processes(remote.processes(),user);
    TaskSnapshot.State snapshot=TaskSnapshot.State.decode(remote.tasks());
    Set<String> hard=Protection.critical(this);
    if(snapshot.active==null||snapshot.recent==null)error="Защита: данные открытых задач недоступны";
    else for(ApplicationInfo a:getPackageManager().getInstalledApplications(0)){
     if(closed||cancelRequested||Thread.currentThread().isInterrupted())break;
     if(Protection.forApp(running,a)==null||!RecommendedApps.contains(a.packageName)||!Protection.system(a))continue;
     if(!Protection.recommendedAllowed(this,a,hard,snapshot)){skip++;continue;}
     try{String r=Protection.stopRecommended(this,remote,a,user);if(r.trim().isEmpty())ok++;else if(r.startsWith("SKIP"))skip++;else fail++;}catch(Exception e){fail++;}
    }
   }catch(Exception e){error="Не удалось проверить рекомендуемые приложения";}
   long delta=available()-before;
   final String result=error!=null?error:cancelRequested?"Отменено · команд: "+ok+" · пропуск: "+skip+" · ошибки: "+fail:ok==0&&skip==0&&fail==0?"Нет запущенных рекомендуемых приложений":"Рекомендуемые: "+ok+" · пропуск: "+skip+" · ошибки: "+fail+" · ОЗУ "+(delta>=0?"+":"−")+bytes(Math.abs(delta));
   finishOperation(result);
  });
 }
 void confirmSystemStop(Item i){
  if(busy||service==null||closed||!Protection.manualSystemAllowed(this,i.app,critical))return;
  LinearLayout c=column();add(c,text(i.name,16,FG),-2,0);
  add(c,text("Остановить только это системное приложение? Автоматическая защита для этой операции будет пропущена. Возможны сбои функций Android, уведомлений и фоновой работы. Белый список и массовая защита не изменятся.",14,MUTED),-2,12);
  Button go=button("Остановить вручную",true);add(c,go,48,14);Dialog d=panel("Системное приложение",c);
  go.setOnClickListener(v->{d.dismiss();if(Protection.manualSystemAllowed(this,i.app,critical))stop(Collections.singletonList(i),true);});
 }
 void stop(List<Item> targets){stop(targets,false);}
 void finishOperation(String result){runOnUiThread(()->{if(closed)return;cleaning=false;completion=result;setBusy(false);reload();});}
 void stop(List<Item> targets,boolean manualSystem){
  if(busy||service==null||closed||(manualSystem&&targets.size()!=1))return;
  cancelRequested=false;cleaning=true;setBusy(true);status.setText("Проверка и остановка…");ITasks remote=service;
  ArrayList<Item> ordered=new ArrayList<>(targets);ordered.sort(Comparator.comparingLong((Item i)->i.rss).reversed());
  worker.execute(()->{
   CleanupGate.Lease lease=CleanupGate.acquire();if(lease==null){finishOperation("Очистка уже выполняется через шторку");return;}
   int ok=0,skip=0,fail=0;long before=available();Set<String> seen=new HashSet<>(),accepted=new HashSet<>();String check="";
   try(CleanupGate.Lease ignored=lease){
    Map<String,Protection.Proc> current=Collections.emptyMap();if(!manualSystem)try{current=Protection.processes(remote.processes(),user);}catch(Exception e){finishOperation("Очистка отменена: не удалось проверить процессы");return;}
    for(Item i:ordered){
     if(closed||cancelRequested||Thread.currentThread().isInterrupted())break;
     if(!seen.add(i.app.packageName))continue;if(!manualSystem&&Protection.forApp(current,i.app)==null){skip++;continue;}
     try{String r=manualSystem?Protection.stopSystemManually(this,remote,i.app,user):Protection.stop(this,remote,i.app,user);if(r.trim().isEmpty()){ok++;accepted.add(i.app.packageName);}else if(r.startsWith("SKIP"))skip++;else fail++;}
     catch(Exception e){fail++;if(e instanceof android.os.DeadObjectException)break;}
    }
    if(!accepted.isEmpty()&&!closed&&!cancelRequested)try{Map<String,Protection.Proc> remaining=Protection.processes(remote.processes(),user);int still=0;for(String pkg:accepted)if(remaining.containsKey(pkg))still++;check=" · ещё обнаружено: "+still;}catch(Exception e){check=" · проверка недоступна";}
   }
   long delta=available()-before;finishOperation((cancelRequested?"Отменено · ":"")+"Команд: "+ok+" · пропуск: "+skip+" · ошибки: "+fail+check+" · доступная ОЗУ "+(delta>=0?"+":"−")+bytes(Math.abs(delta)));
  });
 }
 class AppRow {
  final LinearLayout outer,info;final ImageView icon;final TextView name,metrics,mode;final Button control;
  AppRow(){
   outer=column();outer.setPadding(0,dp(3),0,dp(3));LinearLayout r=row();r.setBackground(bg(SURFACE,10));r.setPadding(dp(10),dp(9),dp(9),dp(9));r.setMinimumHeight(dp(78));outer.addView(r);
   icon=new ImageView(MainActivity.this);r.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
   info=column();info.setPadding(dp(9),0,dp(5),0);name=text("",15,FG);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);
   metrics=text("",12,MUTED);info.addView(metrics);mode=text("",11,MUTED);mode.setMaxLines(2);info.addView(mode);r.addView(info,new LinearLayout.LayoutParams(0,-2,1));
   control=button("",false);r.addView(control,new LinearLayout.LayoutParams(dp(76),dp(44)));outer.setTag(this);
  }
  void bind(Item i){
   android.graphics.drawable.Drawable d=icons.get(i.key);if(d==null){try{d=i.app.loadIcon(getPackageManager());icons.put(i.key,d);}catch(Exception ignored){d=getPackageManager().getDefaultActivityIcon();}}icon.setImageDrawable(d);
   name.setText(i.name);metrics.setText("ОЗУ "+bytes(i.rss)+" · APK "+bytes(i.apk));
   boolean protectedApp=blocked(i),hard=Protection.hard(i.app,critical),manual=Protection.manualSystemAllowed(MainActivity.this,i.app,critical),canStop=i.running&&!protectedApp;
   mode.setText((hard?"":Protection.MODES[Protection.mode(MainActivity.this,i.app.packageName)]+" · ")+reason(i));mode.setTextColor(protectedApp?ACCENT:MUTED);
   info.setOnClickListener(v->details(i));name.setOnClickListener(v->details(i));mode.setOnClickListener(hard?null:v->chooseMode(i));mode.setContentDescription(hard?null:"Изменить защиту: "+i.name+", "+mode.getText());
   control.setText(manual?"Вручную":canStop?"Стоп":hard?"Система":"Защита");control.setEnabled(manual||canStop?(!busy&&service!=null):!hard);
   control.setContentDescription((manual?"Остановить системное приложение вручную ":canStop?"Остановить ":hard?"Системная защита ":"Настроить защиту ")+i.name);
   control.setOnClickListener(v->{if(manual)confirmSystemStop(i);else if(canStop)stop(Collections.singletonList(i));else chooseMode(i);});
  }
 }
 class Adapter extends BaseAdapter {
  public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
  public View getView(int p,View old,ViewGroup parent){AppRow h=old!=null&&old.getTag() instanceof AppRow?(AppRow)old.getTag():new AppRow();h.bind(visible.get(p));return h.outer;}
 }
 @Override protected void onResume(){super.onResume();resumed=true;if(ram!=null){ramInfo();if(service==null){reconnectAttempts=0;connect();}else if(!busy&&SystemClock.elapsedRealtime()-lastRefresh>3000)reload();}}
 @Override protected void onPause(){resumed=false;handler.removeCallbacks(reconnect);super.onPause();}
 @Override protected void onDestroy(){closed=true;cancelRequested=true;handler.removeCallbacksAndMessages(null);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);if(bound)try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}worker.shutdownNow();detailsWorker.shutdownNow();super.onDestroy();}
}
