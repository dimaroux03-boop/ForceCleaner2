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
 private boolean busy, bound, destroyed;
 private int generation;
 private String label = "Очистка";
 private final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(new ComponentName("com.forcecleaner.taskmanager", TaskService.class.getName())).daemon(false).processNameSuffix("tiletasks").version(1);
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
  try {
   if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
    label = "Откройте Force Cleaner"; update(); return;
   }
   busy = true; label = "Очистка…"; update(); int token = ++generation;
   bound = true; Shizuku.bindUserService(args, connection);
   handler.postDelayed(() -> { if (busy && generation == token) finish("Тайм-аут"); }, 120000);
  } catch (Exception e) { finish("Ошибка Shizuku"); }
 }
 private void clean(ITasks remote, int token) {
  int ok = 0, fail = 0;
  try {
   int user = android.os.Process.myUid()/100000;
   String raw = remote.processes(); if (raw.startsWith("ERROR:")) throw new IllegalStateException(raw);
   Set<String> running = new HashSet<>();
   for (String line : raw.split("\n")) {
    String[] x = line.trim().split("\\s+",3); if (x.length != 3) continue;
    try { if (Integer.parseInt(x[0])/100000 == user) running.add(x[2].split(":",2)[0]); } catch (NumberFormatException ignored) {}
   }
   PackageManager pm = getPackageManager();
   Set<String> protect = new HashSet<>(Arrays.asList(getPackageName(), "moe.shizuku.privileged.api", "android", "com.android.systemui", "com.android.phone", "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller"));
   for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)) protect.add(r.activityInfo.packageName);
   String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD); if (ime != null) protect.add(ime.split("/")[0]);
   protect.addAll(getSharedPreferences("cleaner",0).getStringSet("whitelist",Collections.emptySet()));
   for (ApplicationInfo a : pm.getInstalledApplications(0)) {
    if (Thread.currentThread().isInterrupted()) break;
    if (!running.contains(a.packageName) || protect.contains(a.packageName) || getSharedPreferences("cleaner",0).getStringSet("whitelist",Collections.emptySet()).contains(a.packageName) || a.uid%100000 < 10000 || (a.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_PERSISTENT | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0) continue;
    try { if (remote.stop(a.packageName,user).trim().isEmpty()) ok++; else fail++; } catch (Exception e) { fail++; }
   }
   final String result = "Стоп: " + ok + (fail > 0 ? " / ошибки: " + fail : "");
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
