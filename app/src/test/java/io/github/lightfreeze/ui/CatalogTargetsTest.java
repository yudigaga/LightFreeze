package io.github.yudigaga.lightfreeze.ui;

import io.github.yudigaga.lightfreeze.control.AppEntry;
import io.github.yudigaga.lightfreeze.control.OperationResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogTargetsTest {
    private final AppEntry managed = app("example.managed");
    private final AppEntry outside = app("example.outside");
    private final AppEntry unselected = app("example.unselected");
    private static AppEntry app(String pkg) { return new AppEntry(pkg, pkg, 0, 10001, 0, false, false); }
    @Test public void emptySelectionFreezesOnlyVisibleManagedApplications() {
        assertEquals(List.of(managed), CatalogTargets.forFreeze(List.of(managed, outside),
                List.of(managed, outside), Set.of(), Set.of(managed.packageName)));
    }
    @Test public void hiddenManagedApplicationsAreNotAddedToTheDefaultAction() {
        assertTrue(CatalogTargets.forFreeze(List.of(managed, outside), List.of(outside),
                Set.of(), Set.of(managed.packageName)).isEmpty());
    }
    @Test public void explicitSelectionCanManageAnUnmanagedApplicationWithoutExpandingToOthers() {
        assertEquals(List.of(outside), CatalogTargets.forFreeze(List.of(managed, outside, unselected),
                List.of(managed), Set.of(outside.packageName), Set.of(managed.packageName)));
    }
    @Test public void selectionCannotInventAnUninstalledTarget() {
        assertTrue(CatalogTargets.forFreeze(List.of(managed), List.of(managed),
                Set.of("example.removed"), Set.of(managed.packageName)).isEmpty());
    }
    @Test public void refreshFailurePreservesReceiptsAndSkipsReadOnlyPackage() {
        List<AppEntry> executed = new ArrayList<>();
        AppEntry gone = app("example.removed");
        CatalogTargets.BatchReport report = CatalogTargets.change(List.of(managed, app("android"), gone), work -> {
            executed.addAll(work);
            return List.of(new OperationResult(true, "已冻结"), new OperationResult(false, "当前用户未安装"));
        }, packages -> {
            assertEquals(Set.of(managed.packageName, gone.packageName), packages);
            throw new IllegalStateException("目录暂不可用");
        });
        assertEquals(List.of(managed, gone), executed);
        assertTrue(report.text().contains("example.managed：成功 · 已冻结"));
        assertTrue(report.text().contains("android：只读，已跳过"));
        assertTrue(report.text().contains("example.removed：失败 · 当前用户未安装"));
        assertTrue(report.text().contains("目录刷新失败"));
        assertTrue(report.text().contains("目录暂不可用"));
        assertNull(report.refreshed());
    }
    @Test public void platformOnlySelectionDoesNotInvokeBackendOrRefresh() {
        CatalogTargets.BatchReport report = CatalogTargets.change(List.of(app("android")),
                work -> { throw new AssertionError(); }, packages -> { throw new AssertionError(); });
        assertTrue(report.touched().isEmpty());
        assertTrue(report.text().contains("只读"));
    }
    @Test public void emptySuccessfulRefreshRemovesUninstalledItemsButPreservesResult() {
        CatalogTargets.BatchReport report = CatalogTargets.change(List.of(managed),
                work -> List.of(new OperationResult(true, "已解冻")), packages -> List.of());
        assertEquals(Set.of(managed.packageName), report.touched());
        assertEquals(List.of(), report.refreshed());
        assertTrue(report.text().contains("已解冻"));
    }
}
