package com.forcecleaner.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class TaskSnapshotTest {
 @Test public void visibleAndUnknown(){
  assertTrue(TaskSnapshot.visible("ACTIVITY MANAGER VISIBLE ACTIVITIES\n packageName=com.example.game").contains("com.example.game"));
  assertNull(TaskSnapshot.visible("Permission Denial"));
  assertNull(TaskSnapshot.visible("ACTIVITY MANAGER VISIBLE ACTIVITIES\nunexpected"));
 }
 @Test public void recentAndIncomplete(){
  String h="ACTIVITY MANAGER RECENT TASKS\n Recent tasks:\n";
  assertTrue(TaskSnapshot.recent(h+" * Recent #0: Task{}\n realActivity=com.example.chat/.Main").contains("com.example.chat"));
  assertNull(TaskSnapshot.recent(h+" * Recent #0: Task{}\n no component"));
  assertNull(TaskSnapshot.recent(h+" * Recent #0: Task{}\n realActivity=com.example.chat/.Main\n * Recent #1: Task{}"));
 }
 @Test public void failClosedAndOverride(){
  TaskSnapshot.State s=new TaskSnapshot.State(null,new HashSet<>(Arrays.asList("com.example.game")));
  assertTrue(s.blocked("com.example.other",true,false));
  assertTrue(s.blocked("com.example.game",false,true));
  assertFalse(s.blocked("com.example.game",false,false));
  assertEquals(s.recent,TaskSnapshot.State.decode(s.encode()).recent);
 }
}
