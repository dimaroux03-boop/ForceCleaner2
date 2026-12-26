package com.forcecleaner.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class PerformanceTest {
 @Test public void exclusiveLeaseAndIdempotentRelease(){
  CleanupGate.Lease a=CleanupGate.acquire();assertNotNull(a);try{assertNull(CleanupGate.acquire());}finally{a.close();}
  CleanupGate.Lease b=CleanupGate.acquire();assertNotNull(b);try{a.close();assertTrue(CleanupGate.busy());assertNull(CleanupGate.acquire());}finally{b.close();}
  assertFalse(CleanupGate.busy());
 }
 @Test public void memoryFormats(){
  assertEquals(1024L*1234,MemoryParser.pss("MEMINFO in pid 42\n TOTAL PSS: 1234 TOTAL RSS: 4321"));
  assertEquals(1024L*456,MemoryParser.pss("MEMINFO in pid 42\n TOTAL 456 10 20 30"));
  assertEquals(-1,MemoryParser.pss("ERROR: timeout"));
  assertEquals(-1,MemoryParser.pss("MEMINFO in pid 42\n TOTAL RSS: 4321"));
 }
 @Test public void uidFormats(){assertEquals(10123,MemoryParser.uid("u0_a123"));assertEquals(110123,MemoryParser.uid("u1_a123"));assertEquals(10123,MemoryParser.uid("10123"));assertEquals(-1,MemoryParser.uid("u0_i123"));}
 @Test public void partialDiagnosticsFailClosed(){assertNull(TaskSnapshot.visible("ACTIVITY MANAGER VISIBLE ACTIVITIES\n packageName=com.example.game\n Permission Denial"));assertNull(TaskSnapshot.recent("ACTIVITY MANAGER RECENT TASKS\n * Recent #0: Task{}\n realActivity=com.example.chat/.Main\n DUMP TIMEOUT"));}
 @Test public void incompleteRecents(){assertNull(TaskSnapshot.recent("ACTIVITY MANAGER RECENT TASKS\nunexpected"));assertNotNull(TaskSnapshot.recent("ACTIVITY MANAGER RECENT TASKS\n (nothing)"));}
}
