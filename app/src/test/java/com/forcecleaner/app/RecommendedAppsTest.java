package com.forcecleaner.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecommendedAppsTest {
 @Test public void exactOptionalPackagesOnly(){
  assertTrue(RecommendedApps.contains("com.oneplus.store"));
  assertTrue(RecommendedApps.contains("com.oneplus.card"));
  assertTrue(RecommendedApps.contains("com.oneplus.membership"));
  assertTrue(RecommendedApps.contains("com.coloros.compass2"));
  assertFalse(RecommendedApps.contains("com.android.systemui"));
  assertFalse(RecommendedApps.contains("com.google.android.gms"));
  assertFalse(RecommendedApps.contains("com.oplus.games"));
  assertFalse(RecommendedApps.contains("com.oneplus.store.fake"));
  assertFalse(RecommendedApps.contains("com.oneplus.weather"));
 }
}
