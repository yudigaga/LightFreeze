package io.github.yudigaga.lightfreeze.core;

import io.github.yudigaga.lightfreeze.tags.AppTabs;
import io.github.yudigaga.lightfreeze.tags.HomeTabLayout;
import io.github.yudigaga.lightfreeze.tags.ManagementState;
import io.github.yudigaga.lightfreeze.tags.Tag;
import io.github.yudigaga.lightfreeze.tags.TagRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Display only. Operations and authorization read the current rules independently. */
public final class CatalogSnapshot {
    record Source(String management, Set<String> legacyManaged, String legacyTags, int mode, String layout) { }

    private final Source source;
    private final Map<String, String> owner = new HashMap<>();
    public final Set<String> managed;
    public final Map<String, String> visibleTabs;

    static CatalogSnapshot read(CatalogSnapshot previous, Source source, Supplier<ManagementState> load) {
        if (previous != null && previous.source.equals(source)) return previous;
        return new CatalogSnapshot(source, load.get());
    }

    private CatalogSnapshot(Source source, ManagementState state) {
        this.source = source;
        managed = Set.copyOf(state.allManaged());
        Map<String, String> titles = new LinkedHashMap<>();
        for (Tag tag : TagRules.concreteTags(state.tags, source.mode)) {
            titles.put(tag.id, tag.name);
            for (String pkg : tag.packages) owner.put(pkg, tag.id);
        }
        HomeTabLayout layout = HomeTabLayout.read(source.layout, new ArrayList<>(titles.keySet()));
        Map<String, String> visible = new LinkedHashMap<>();
        for (String id : layout.order) {
            if (!layout.hidden.contains(id)) visible.put(id, AppTabs.isBuiltin(id) ? AppTabs.title(id) : titles.get(id));
        }
        visibleTabs = Collections.unmodifiableMap(visible);
    }

    public boolean matchesTab(String id, String pkg, boolean frozen, boolean available) {
        return AppTabs.isBuiltin(id) ? AppTabs.matchesBuiltin(id, managed.contains(pkg), frozen, available)
                : id.equals(owner.get(pkg));
    }

    public boolean anyAssigned(Set<String> packages) {
        return !Collections.disjoint(owner.keySet(), packages);
    }
}
