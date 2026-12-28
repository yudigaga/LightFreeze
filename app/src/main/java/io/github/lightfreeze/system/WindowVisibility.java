package io.github.yudigaga.lightfreeze.system;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Window ownership includes the Android user in the UID and the package for shared UIDs. */
record WindowVisibility(Object lock, Object root, Method allWindows, Method owningUid, Method owningPackage,
                        Method isVisible, Method visibleRequested) {
    private record Owner(int uid, String packageName) { }

    static final class Frame {
        private final Map<Owner, Boolean> owners = new HashMap<>();
        private final Set<Integer> unknownPackages = new HashSet<>();
        private boolean scanned;
        private Exception failure;
        Frame(Iterable<AutomationEngine.Session> active) {
            for (AutomationEngine.Session s : active) owners.put(new Owner(s.uid, s.target.packageName()), false);
        }
    }

    boolean visible(AutomationEngine.Session s, Frame frame) throws Exception {
        if (frame == null) {
            boolean[] found = {false};
            scan(window -> {
                try {
                    if ((int) owningUid.invoke(window) != s.uid) return;
                    String pkg = (String) owningPackage.invoke(window);
                    if (pkg == null || pkg.isEmpty()) throw new IllegalStateException("window package unavailable");
                    if (s.target.packageName().equals(pkg) && shown(window)) found[0] = true;
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            });
            return found[0];
        }
        if (!frame.scanned) {
            frame.scanned = true;
            try { scan(window -> collect(frame, window)); }
            catch (Exception e) { frame.failure = e; }
        }
        if (frame.failure != null) throw frame.failure;
        Boolean result = frame.owners.get(new Owner(s.uid, s.target.packageName()));
        if (result == null || frame.unknownPackages.contains(s.uid))
            throw new IllegalStateException("window visibility unavailable");
        return result;
    }

    private void collect(Frame frame, Object window) {
        int uid;
        try { uid = (int) owningUid.invoke(window); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        Owner owner;
        try { owner = new Owner(uid, (String) owningPackage.invoke(window)); }
        catch (ReflectiveOperationException e) { frame.unknownPackages.add(uid); return; }
        if (owner.packageName == null || owner.packageName.isEmpty()) { frame.unknownPackages.add(uid); return; }
        if (frame.owners.get(owner) == null) return;
        try { if (shown(window)) frame.owners.put(owner, true); }
        catch (ReflectiveOperationException e) { frame.owners.put(owner, null); }
    }
    private boolean shown(Object window) throws ReflectiveOperationException {
        return (boolean) isVisible.invoke(window) || (boolean) visibleRequested.invoke(window);
    }
    private void scan(Consumer<Object> visitor) throws ReflectiveOperationException {
        synchronized (lock) { allWindows.invoke(root, visitor, false); }
    }
}
