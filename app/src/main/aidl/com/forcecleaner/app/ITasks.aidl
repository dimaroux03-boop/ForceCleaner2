package com.forcecleaner.app;
interface ITasks {
 String processes() = 0;
 String stop(String packageName, int userId) = 1;
 String tasks() = 2;
 String stopGuarded(String packageName, int userId, boolean protectActive, boolean protectRecent) = 3;
 void destroy() = 16777114;
}
