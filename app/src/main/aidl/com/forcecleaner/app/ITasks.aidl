package com.forcecleaner.app;
interface ITasks {
 String processes() = 0;
 String stop(String packageName, int userId) = 1;
 void destroy() = 16777114;
}
