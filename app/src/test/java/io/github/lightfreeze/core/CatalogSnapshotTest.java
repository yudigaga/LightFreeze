package io.github.yudigaga.lightfreeze.core;

import io.github.yudigaga.lightfreeze.tags.AppTabs;
import io.github.yudigaga.lightfreeze.tags.HomeTabLayout;
import io.github.yudigaga.lightfreeze.tags.ManagementState;
import io.github.yudigaga.lightfreeze.tags.Tag;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogSnapshotTest {
    @Test public void searchingSwitchingTabsAndCheckingItemsReuseOneManagementRead() {
        List<Tag> tags = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            Set<String> members = new HashSet<>();
            for (int j = 0; j < 5; j++) members.add("example.app" + (5 * i + j));
            tags.add(new Tag(new UUID(0, i).toString(), "标签" + i, 0, members));
        }
        String encoded = ManagementState.checked(Set.of(), tags).encode();
        AtomicInteger reads = new AtomicInteger();
        Supplier<ManagementState> read = () -> {
            reads.incrementAndGet();
            return ManagementState.decode(encoded);
        };
        CatalogSnapshot snapshot = null;
        for (int i = 0; i < 30; i++) {
            CatalogSnapshot.Source source = new CatalogSnapshot.Source(encoded, Set.of(), null, 0, null);
            snapshot = CatalogSnapshot.read(snapshot, source, read);
            assertEquals(500, snapshot.managed.size());
            assertTrue(snapshot.matchesTab(AppTabs.MANAGED, "example.app499", false, true));
            assertTrue(snapshot.matchesTab(tags.get(i).id, "example.app" + (5 * i), false, true));
            assertFalse(snapshot.matchesTab(tags.get(i).id, "example.app499", false, true));
            assertTrue(snapshot.anyAssigned(Set.of("example.outside", "example.app" + i)));
            assertFalse(snapshot.anyAssigned(Set.of("example.outside")));
        }
        assertEquals(1, reads.get());
    }

    @Test public void layoutAndMembershipChangesAreVisibleWithoutMutatingTheOldPage() {
        String a = new UUID(0, 1).toString(), b = new UUID(0, 2).toString();
        ManagementState initial = ManagementState.checked(Set.of("example.direct"), List.of(
                new Tag(a, "甲", 0, Set.of("example.one")), new Tag(b, "乙", 0, Set.of())));
        CatalogSnapshot first = CatalogSnapshot.read(null,
                new CatalogSnapshot.Source(initial.encode(), Set.of(), null, 0, null), () -> initial);
        assertEquals(Set.of("example.direct", "example.one"), first.managed);
        assertFalse(first.anyAssigned(Set.of("example.direct")));
        String layout = HomeTabLayout.checked(List.of(b, a), Set.of(a), List.of(a, b)).encode();
        CatalogSnapshot reordered = CatalogSnapshot.read(first,
                new CatalogSnapshot.Source(initial.encode(), Set.of(), null, 0, layout), () -> initial);
        assertEquals(b, reordered.visibleTabs.keySet().iterator().next());
        assertFalse(reordered.visibleTabs.containsKey(a));
        assertTrue(reordered.anyAssigned(Set.of("example.one")));
        ManagementState moved = ManagementState.checked(Set.of(), List.of(new Tag(b, "乙", 0, Set.of("example.one"))));
        CatalogSnapshot current = CatalogSnapshot.read(reordered,
                new CatalogSnapshot.Source(moved.encode(), Set.of(), null, 0, layout), () -> moved);
        assertEquals(Set.of("example.one"), current.managed);
        assertTrue(current.matchesTab(b, "example.one", false, true));
        assertFalse(current.matchesTab(a, "example.one", false, true));
        assertTrue(first.matchesTab(a, "example.one", false, true));
    }

    @Test public void legacyChangesAndMigrationInvalidateTheDisplayAndCorruptionIsReported() {
        CatalogSnapshot first = CatalogSnapshot.read(null,
                new CatalogSnapshot.Source(null, Set.of(), null, 0, null),
                () -> ManagementState.checked(Set.of(), List.of()));
        Set<String> legacy = Set.of("example.one");
        CatalogSnapshot changed = CatalogSnapshot.read(first,
                new CatalogSnapshot.Source(null, legacy, null, 0, null),
                () -> ManagementState.checked(legacy, List.of()));
        assertEquals(legacy, changed.managed);
        assertThrows(IllegalArgumentException.class, () -> CatalogSnapshot.read(changed,
                new CatalogSnapshot.Source("{}", Set.of(), null, 0, null), () -> ManagementState.decode("{}")));
    }
}
