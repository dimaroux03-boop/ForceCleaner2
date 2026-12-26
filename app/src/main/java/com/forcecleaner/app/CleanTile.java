package com.forcecleaner.app;

import android.app.NotificationManager;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.service.quicksettings.*;
import android.provider.Settings;
import java.util.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public class CleanTile extends TileService {
 private final Handler handler = new Handler(Looper.getMainLooper());
 private final ExecutorService worker = Executors.newSingleThreadExecutor();
 private volatile boolean busy, destroyed;
 private boolean bound;
 private volatile int generation;
 private String label = "Очистка";
 private final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(new ComponentName("com.forcecleaner.taskmanager", TaskService.class.getName())).daemon(false).processNameSuffix("tiletasks").version(3);
 private final ServiceConnection connection = new ServiceConnection() {
  public void onServiceConnected(ComponentName name, IBinder binder) {
   if (!busy || destroyed) return;
   final int token = generation;
   ITasks remote = ITasks.Stub.asInterface(binder);
   worker.execute(() -> clean(remote, token));
  }
  public void onServiceDisconnected(ComponentName name) { if (busy) finish("Shizuku отключён"); }
 };
 @Override public void onStartListening() { super.onStartListening(); update(); }
 private void update() {
  Tile tile = getQsTile(); if (tile == null) return;
  tile.setLabel(label); tile.setState(busy ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE); tile.updateTile();
 }
 @Override public void onClick() {
  super.onClick(); if (busy || destroyed) return;
  if (isLocked()) { unlockAndRun(this::start); } else start();
 }
 private void start() {
  if (busy || destroyed) return;
  if(CleanupGate.busy()){label="Уже выполняется";update();handler.postDelayed(()->{if(!busy&&!destroyed){label="Очистка";update();}},3000);return;}
  try {
   if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
    label = "Откройте ZetCleaner"; update(); return;
   }
   busy = true; label = "Очистка…"; update(); int token = ++generation;
   bound = true; Shizuku.bindUserService(args, connection);
   handler.postDelayed(() -> { if (busy && generation == token) finish("Тайм-аут"); }, 120000);
  } catch (Exception e) { finish("Ошибка Shizuku"); }
 }
 private void clean(ITasks remote, int token) {
  int ok = 0, fail = 0;
  CleanupGate.Lease lease=CleanupGate.acquire();if(lease==null){handler.post(()->{if(busy&&generation==token)finish("Уже выполняется");});return;}
  try (CleanupGate.Lease ignored=lease) {
   int user = android.os.Process.myUid()/100000;
   Map<String,Protection.Proc> running=Protection.processes(remote.processes(),user);
   PackageManager pm=getPackageManager();
   Set<String> critical=Protection.critical(this);
   TaskSnapshot.State state=TaskSnapshot.State.decode(remote.tasks());
   ArrayList<ApplicationInfo> apps=new ArrayList<>(pm.getInstalledApplications(0));apps.sort(Comparator.comparingLong((ApplicationInfo a)->running.containsKey(a.packageName)?running.get(a.packageName).rss:-1).reversed());
   for(ApplicationInfo a:apps){
    if(Thread.currentThread().isInterrupted()||destroyed||!busy||generation!=token)break;
    if(!running.containsKey(a.packageName)||Protection.blocked(this,a,critical,state))continue;
    try{String r=Protection.stop(this,remote,a,user);if(r.trim().isEmpty())ok++;else if(!r.startsWith("SKIP"))fail++;}catch(Exception e){fail++;}
   }
   final String result = "Команд: " + ok + (fail > 0 ? " / ошибки: " + fail : "");
   handler.post(() -> { if (busy && generation == token) finish(result); });
  } catch (Exception e) { handler.post(() -> { if (busy && generation == token) finish("Ошибка очистки"); }); }
 }
 private void finish(String result) {
  busy = false; generation++; release();
  NotificationManager nm = getSystemService(NotificationManager.class); if (nm != null) nm.cancelAll();
  label = result; update(); int token = generation;
  handler.postDelayed(() -> { if (!destroyed && !busy && generation == token) { label = "Очистка"; update(); } }, 4000);
 }
 private void release() { if (bound) { bound = false; try { Shizuku.unbindUserService(args,connection,true); } catch (Exception ignored) {} } }
 @Override public void onDestroy() { destroyed = true; busy = false; generation++; handler.removeCallbacksAndMessages(null); release(); worker.shutdownNow(); super.onDestroy(); }
}
