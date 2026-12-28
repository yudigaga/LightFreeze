package io.github.yudigaga.lightfreeze.system;

import java.util.*;
import java.util.function.Consumer;
import org.junit.Test;
import static org.junit.Assert.*;

public class WindowVisibilityTest {
    private record Window(int uid, String pkg, boolean visible, boolean requested) {
        public String owner() {
            if ("throw".equals(pkg)) throw new IllegalStateException("window package unavailable");
            return pkg;
        }
    }
    private static final class Tree {
        final List<Window> windows = new ArrayList<>();
        int scans;
        boolean unavailable;
        public void forAllWindows(Consumer<Object> visitor, boolean reverse) {
            assertTrue(Thread.holdsLock(this));
            scans++;
            if (unavailable) throw new IllegalStateException("window tree unavailable");
            windows.forEach(visitor);
        }
    }
    private static final class Host implements AutomationEngine.Host {
        final Tree tree = new Tree();
        final WindowVisibility visibility;
        final Set<AutomationEngine.Target> written = new HashSet<>();
        final Map<AutomationEngine.Target,Runnable> timers = new HashMap<>();
        long time;
        Runnable barrier;
        Host() throws Exception {
            visibility = new WindowVisibility(tree, tree,
                    Tree.class.getMethod("forAllWindows", Consumer.class, boolean.class),
                    Window.class.getMethod("uid"), Window.class.getMethod("owner"),
                    Window.class.getMethod("visible"), Window.class.getMethod("requested"));
        }
        public long now() { return time; }
        public AutomationEngine.Observation observe(AutomationEngine.Session s) { return observe(s, null); }
        public AutomationEngine.Observation observe(AutomationEngine.Session s, WindowVisibility.Frame frame) {
            boolean visible = false, known = true;
            try { visible = visibility.visible(s, frame); }
            catch (Exception e) { known = false; }
            return new AutomationEngine.Observation(true, written.contains(s.target) ? 3 : 0, known, visible,
                    true, false, true, false);
        }
        public void freeze(AutomationEngine.Session s) { assertTrue(written.add(s.target)); }
        public void persist(AutomationEngine engine) {
            if (barrier != null && engine.sessions.values().stream().anyMatch(s -> s.phase == AutomationEngine.Phase.UNRESOLVED)) {
                Runnable r = barrier; barrier = null; r.run();
            }
        }
        public void schedule(AutomationEngine.Target target, long delay, Runnable task) { timers.put(target, task); }
        public void cancel(AutomationEngine.Target target) { timers.remove(target); }
    }
    private static AutomationEngine active(Host host, int count) throws Exception {
        AutomationEngine engine = new AutomationEngine(host);
        List<AutomationEngine.FollowCandidate> candidates = new ArrayList<>();
        Set<String> managed = new HashSet<>();
        for (int i = 0; i < count; i++) {
            AutomationEngine.Target target = new AutomationEngine.Target("example.item" + i, 0);
            managed.add(target.packageName());
            candidates.add(new AutomationEngine.FollowCandidate(target, 10000 + i, "digest", 0));
        }
        engine.setPolicy(new AutomationEngine.Policy(4, 3000, 10000, true, managed, Map.of()));
        assertEquals(count, engine.followAll(candidates));
        host.tree.scans = 0;
        return engine;
    }
    @Test public void idleSkipsScanningAndEachEventScansOnceRegardlessOfSessionCount() throws Exception {
        for (int count : new int[]{0, 1, 50, 500}) {
            Host host = new Host(); AutomationEngine engine = active(host, count);
            engine.onEvent(); engine.onEvent();
            assertEquals(count == 0 ? 0 : 2, host.tree.scans);
            assertTrue(host.written.isEmpty());
        }
    }
    @Test public void sharedUidsAndOtherUsersCannotSupplyTheFirstWindow() throws Exception {
        Host host = new Host(); AutomationEngine engine = active(host, 2);
        AutomationEngine.Target first = new AutomationEngine.Target("example.item0", 0);
        long lease = engine.acquire(first, "launch", 10000, "digest", 0, true);
        host.tree.windows.add(new Window(10000, "example.item1", true, false));
        host.tree.windows.add(new Window(110000, first.packageName(), true, false));
        engine.finish(first, "launch", lease, true, false, 0);
        assertFalse(engine.sessions.get(first).firstVisible);
        Runnable timer = host.timers.get(first);
        host.tree.windows.add(new Window(10000, first.packageName(), false, true));
        host.time = 15000; host.tree.scans = 0; timer.run();
        assertTrue(engine.sessions.get(first).firstVisible);
        assertEquals(1, host.tree.scans); assertTrue(host.written.isEmpty());
    }
    @Test public void failedScanBlocksTheEventAndTheNextEventReadsFreshWindows() throws Exception {
        Host host = new Host(); AutomationEngine engine = active(host, 2);
        for (AutomationEngine.Session s : engine.sessions.values()) s.cardPending = true;
        host.tree.unavailable = true; engine.onEvent();
        assertEquals(1, host.tree.scans); assertTrue(host.written.isEmpty());
        host.tree.unavailable = false;
        host.tree.windows.add(new Window(10000, "example.item0", true, false));
        host.tree.windows.add(new Window(10001, "example.item1", false, true));
        engine.onEvent();
        assertEquals(2, host.tree.scans); assertTrue(host.written.isEmpty());
    }
    @Test public void packageLookupFailureOnlyBlocksTheAffectedUid() throws Exception {
        Host host = new Host(); AutomationEngine engine = active(host, 2);
        for (AutomationEngine.Session s : engine.sessions.values()) s.cardPending = true;
        host.tree.windows.add(new Window(10000, "throw", false, false));
        engine.onEvent();
        assertEquals(Set.of(new AutomationEngine.Target("example.item1", 0)), host.written);
        assertTrue(engine.sessions.containsKey(new AutomationEngine.Target("example.item0", 0)));
    }
    @Test public void missingOwnerBlocksOnlyMatchingUidIncludingFreshWriteChecks() throws Exception {
        for (String name : new String[]{null, ""}) {
            for (int count : new int[]{1, 2}) {
                Host host = new Host(); AutomationEngine engine = active(host, count);
                for (AutomationEngine.Session s : engine.sessions.values()) s.cardPending = true;
                host.tree.windows.add(new Window(10000, name, true, false));
                engine.onEvent();
                assertEquals(count - 1, host.written.size());
                assertTrue(engine.sessions.containsKey(new AutomationEngine.Target("example.item0", 0)));
                host.tree.windows.clear();
                host.barrier = () -> host.tree.windows.add(new Window(10000, name, true, false));
                engine.onEvent();
                assertEquals(count - 1, host.written.size());
            }
        }
    }
    @Test public void visibilityReturningAtWriteBarrierBlocksFreezeAndPostWriteUsesFreshState() throws Exception {
        Host host = new Host(); AutomationEngine engine = active(host, 2);
        AutomationEngine.Target target = new AutomationEngine.Target("example.item0", 0);
        engine.sessions.get(target).cardPending = true;
        host.barrier = () -> host.tree.windows.add(new Window(10000, target.packageName(), true, false));
        engine.onEvent();
        assertEquals(2, host.tree.scans); assertTrue(host.written.isEmpty());
        host.tree.windows.clear(); host.tree.scans = 0; engine.onEvent();
        assertEquals(3, host.tree.scans); assertEquals(Set.of(target), host.written);
        assertTrue(engine.ownedFreezes.get(target).confirmed());
    }
}
