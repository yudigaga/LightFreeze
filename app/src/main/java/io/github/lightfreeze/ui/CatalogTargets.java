package io.github.yudigaga.lightfreeze.ui;

import io.github.yudigaga.lightfreeze.control.AppEntry;
import io.github.yudigaga.lightfreeze.control.OperationResult;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** A general freeze action never turns an unselected application directory into management. */
final class CatalogTargets {
    private CatalogTargets() { }
    record BatchReport(String text, Set<String> touched, List<AppEntry> refreshed) { }

    static BatchReport change(List<AppEntry> targets,
                              Function<List<AppEntry>, List<OperationResult>> execute,
                              Function<Set<String>, List<AppEntry>> reload) {
        List<AppEntry> work = new ArrayList<>();
        Set<String> touched = new LinkedHashSet<>();
        for (AppEntry app : targets) {
            if ("android".equals(app.packageName)) continue;
            work.add(app);
            touched.add(app.packageName);
        }
        List<OperationResult> results = work.isEmpty() ? List.of() : execute.apply(work);
        StringBuilder report = new StringBuilder();
        int index = 0;
        for (AppEntry app : targets) {
            report.append(app.label);
            if ("android".equals(app.packageName)) {
                report.append("：只读，已跳过\n");
                continue;
            }
            OperationResult result = results.get(index++);
            report.append(result.success ? "：成功 · " : "：失败 · ").append(result.message).append('\n');
        }
        List<AppEntry> refreshed;
        try {
            refreshed = touched.isEmpty() ? List.of() : reload.apply(touched);
        } catch (RuntimeException e) {
            // A failed refresh cannot undo or repeat an already completed batch.
            report.append("\n目录刷新失败：").append(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                    .append("。请刷新应用状态后核对。");
            refreshed = null;
        }
        return new BatchReport(report.toString(), touched, refreshed);
    }

    static List<AppEntry> forFreeze(List<AppEntry> catalog, List<AppEntry> visible,
                                   Set<String> selected, Set<String> managed) {
        List<AppEntry> result = new ArrayList<>();
        for (AppEntry app : selected.isEmpty() ? visible : catalog) {
            if (selected.isEmpty() ? managed.contains(app.packageName) : selected.contains(app.packageName))
                result.add(app);
        }
        return List.copyOf(result);
    }
}
