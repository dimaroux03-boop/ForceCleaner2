package com.forcecleaner.app;
import java.util.*;
/** Narrow, offline allowlist. Source candidates are reviewed, not imported wholesale. */
final class RecommendedApps {
 private static final Set<String> PACKAGES=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
  "com.oneplus.store","com.oneplus.card","com.oneplus.membership","com.coloros.compass2"
 )));
 static boolean contains(String pkg){return PACKAGES.contains(pkg);}
}
