package com.forcecleaner.app;
import java.util.concurrent.atomic.AtomicBoolean;
/** Both UI and tile use the same process, as declared in the manifest. */
final class CleanupGate {
 private static final AtomicBoolean ACTIVE=new AtomicBoolean();
 static Lease acquire(){return ACTIVE.compareAndSet(false,true)?new Lease():null;}
 static boolean busy(){return ACTIVE.get();}
 static final class Lease implements AutoCloseable {
  private final AtomicBoolean released=new AtomicBoolean();
  public void close(){if(released.compareAndSet(false,true))ACTIVE.set(false);}
 }
}
