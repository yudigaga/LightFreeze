package io.github.yudigaga.lightfreeze.system;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class FollowStoreTest {
    private static final AutomationEngine.Target APP = new AutomationEngine.Target("example.app", 0);
    private static final class Host implements AutomationEngine.Host {
        int state, saves; boolean unknown;
        public long now() { return 0; }
        public AutomationEngine.Observation observe(AutomationEngine.Session s) {
            return new AutomationEngine.Observation(true, state, true, false, true, false, true, false);
        }
        public void freeze(AutomationEngine.Session s) throws Exception { state = 3; if (unknown) throw new Exception("unknown"); }
        public void persist(AutomationEngine e) { saves++; }
        public void schedule(AutomationEngine.Target t, long d, Runnable r) { throw new AssertionError("followed card app got launch timer"); }
        public void cancel(AutomationEngine.Target t) { }
    }
    private static AutomationEngine engine(Host h) throws Exception {
        AutomationEngine e = new AutomationEngine(h);
        e.setPolicy(new AutomationEngine.Policy(4, 3000, 10000, false, Set.of(APP.packageName()), Map.of()));
        return e;
    }
    private static List<AutomationEngine.FollowCandidate> candidates(AutomationEngine engine) throws Exception {
        List<AutomationEngine.FollowCandidate> candidates = new ArrayList<>();
        Set<String> managed = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            AutomationEngine.Target target = new AutomationEngine.Target("example.item" + i, 0);
            managed.add(target.packageName());
            candidates.add(new AutomationEngine.FollowCandidate(target, 10001 + i, "digest", 0));
        }
        engine.setPolicy(new AutomationEngine.Policy(4, 3000, 10000, false, managed, Map.of()));
        return candidates;
    }
    private static void checkReload(AutomationEngine engine, int count) throws Exception {
        String saved = SystemStateStore.snapshot(engine).toString();
        for (boolean coldBoot : new boolean[]{false, true}) {
            AutomationEngine restored = new AutomationEngine(new Host());
            SystemStateStore.restore(restored, new JSONObject(saved), 30000, coldBoot);
            assertEquals(count, restored.sessions.size());
            assertEquals(engine.sessions.keySet(), restored.sessions.keySet());
        }
    }
    @Test public void fullSessionSetAllowsReplacementAndFinishButRejectsNewLease() throws Exception {
        Host h = new Host(); AutomationEngine engine = new AutomationEngine(h);
        List<AutomationEngine.FollowCandidate> apps = candidates(engine);
        assertEquals(500, engine.followAll(apps)); checkReload(engine, 500);
        String before = SystemStateStore.snapshot(engine).toString(); int saves = h.saves;
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> engine.acquire(APP, "extra", 10501, "digest", 0, false));
        assertTrue(error.getMessage().contains("500"));
        assertTrue(engine.healthy); assertEquals(saves, h.saves);
        assertEquals(before, SystemStateStore.snapshot(engine).toString());
        AutomationEngine.Target replaced = apps.get(0).target();
        long lease = engine.acquire(replaced, "manual", 10001, "digest", 0, false);
        assertEquals(500, engine.sessions.size());
        engine.finish(replaced, "manual", lease, true, false, 0);
        checkReload(engine, 499);
        engine.acquire(APP, "extra", 10501, "digest", 0, false);
        checkReload(engine, 500);
    }
    @Test public void bulkFollowCountsDistinctNewTargetsAndRejectsOverflowAtomically() throws Exception {
        Host h = new Host(); AutomationEngine engine = new AutomationEngine(h);
        List<AutomationEngine.FollowCandidate> apps = candidates(engine);
        long lease = engine.acquire(APP, "manual", 10501, "digest", 0, false);
        engine.followAll(apps.subList(0, 498)); checkReload(engine, 499);
        engine.ownedFreezes.put(apps.get(498).target(), new AutomationEngine.OwnedFreeze(10499, "digest", 0, true));
        List<AutomationEngine.FollowCandidate> next = List.of(apps.get(0), apps.get(498), apps.get(498), apps.get(499));
        String before = SystemStateStore.snapshot(engine).toString(); int saves = h.saves;
        assertThrows(IllegalStateException.class, () -> engine.followAll(next));
        assertTrue(engine.healthy); assertEquals(saves, h.saves);
        assertEquals(before, SystemStateStore.snapshot(engine).toString());
        assertEquals(1, engine.followAll(next.subList(0, 3)));
        engine.finish(APP, "manual", lease, true, false, 0);
        assertEquals(1, engine.followAll(next)); checkReload(engine, 500);
    }
    @Test public void completedOwnershipSurvivesRestartAndRemovingTagForLaterRestore() throws Exception {
        Host h = new Host(); AutomationEngine e = engine(h); e.follow(APP, 10001, "digest", 0); e.onTaskRemoved(APP);
        e.setPolicy(new AutomationEngine.Policy(0, 3000, 10000, false, Set.of(), Map.of()));
        AutomationEngine restored = new AutomationEngine(h);
        SystemStateStore.restore(restored, SystemStateStore.snapshot(e), 30000);
        assertTrue(restored.sessions.isEmpty());
        assertEquals(Integer.valueOf(0), restored.ownedBaseline(APP, 10001, "digest"));
    }
    @Test public void pendingOwnershipIsRetainedButCannotClaimConfirmedRestoreAfterRestart() throws Exception {
        Host h = new Host(); h.unknown = true; AutomationEngine e = engine(h);
        e.follow(APP, 10001, "digest", 0); e.onTaskRemoved(APP);
        AutomationEngine restored = new AutomationEngine(h);
        SystemStateStore.restore(restored, SystemStateStore.snapshot(e), 30000);
        assertFalse(restored.ownedFreezes.get(APP).confirmed());
        assertNull(restored.ownedBaseline(APP, 10001, "digest"));
        assertEquals(AutomationEngine.Phase.UNRESOLVED, restored.sessions.get(APP).phase);
        assertFalse(restored.follow(APP, 10001, "digest", 0));
        assertThrows(IllegalStateException.class, () -> restored.acquire(APP, "restore", 10001, "digest", 0, false));
    }
    @Test public void restoredFollowedSessionCannotBecomeANewUnobservedLaunchTimeout() throws Exception {
        Host h = new Host(); AutomationEngine e = engine(h); e.follow(APP, 10001, "digest", 0);
        AutomationEngine restored = new AutomationEngine(h);
        SystemStateStore.restore(restored, SystemStateStore.snapshot(e), 30000);
        assertTrue(restored.sessions.get(APP).followed);
        assertTrue(restored.sessions.get(APP).firstVisible);
        restored.onEvent(); assertEquals(0, h.state);
        // The optional marker remains compatible with old session snapshots.
        JSONObject old = SystemStateStore.snapshot(e);
        old.getJSONArray("sessions").getJSONObject(0).remove("followed");
        old.remove("ownedFreezes");
        restored = new AutomationEngine(h); SystemStateStore.restore(restored, old, 30000);
        assertFalse(restored.sessions.get(APP).followed); restored.onEvent();
    }
    @Test public void malformedOrDuplicateRecoveryRecordsAreRejected() throws Exception {
        Host h = new Host(); AutomationEngine e = engine(h); e.follow(APP, 10001, "digest", 0); e.onTaskRemoved(APP);
        JSONObject root = SystemStateStore.snapshot(e);
        JSONObject record = root.getJSONArray("ownedFreezes").getJSONObject(0);
        root.put("ownedFreezes", new JSONArray().put(record).put(record));
        assertThrows(IOException.class, () -> SystemStateStore.restore(new AutomationEngine(h), root, 0));
        root.put("ownedFreezes", new JSONArray().put(new JSONObject(record.toString()).put("original", 3)));
        assertThrows(IOException.class, () -> SystemStateStore.restore(new AutomationEngine(h), root, 0));
        root.put("ownedFreezes", new JSONArray().put(new JSONObject(record.toString()).put("uid", 110001)));
        assertThrows(IOException.class, () -> SystemStateStore.restore(new AutomationEngine(h), root, 0));
        root.put("ownedFreezes", new JSONArray().put(new JSONObject(record.toString()).put("original", 0.5)));
        assertThrows(IOException.class, () -> SystemStateStore.restore(new AutomationEngine(h), root, 0));
        root.put("ownedFreezes", new JSONObject());
        assertThrows(IOException.class, () -> SystemStateStore.restore(new AutomationEngine(h), root, 0));
    }
}
