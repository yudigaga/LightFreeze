package io.github.yudigaga.lightfreeze.control;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class BatchStatusTest {
    private static final OperationResult.Installation ORIGINAL =
            new OperationResult.Installation("example.app", 0, 10001, "certificate", 100L);

    @Test public void finalStateRequiresTheInstallationVerifiedByTheController() {
        OperationResult operation = new OperationResult(true, "已冻结").forInstallation(ORIGINAL);
        for (OperationResult.Installation replacement : List.of(
                new OperationResult.Installation("example.app", 0, 10001, "certificate", 101L),
                new OperationResult.Installation("example.app", 0, 10001, "other", 100L),
                new OperationResult.Installation("example.app", 0, 10002, "certificate", 100L),
                new OperationResult.Installation("example.app", 1, 110001, "certificate", 100L),
                new OperationResult.Installation("example.other", 0, 10001, "certificate", 100L))) {
            BatchStatus status = BatchStatus.fromEnabledSettings(Arrays.asList(operation.finalSetting(replacement, 3)));
            assertEquals(0, status.frozen);
            assertEquals(1, status.unconfirmed);
        }
        assertNull(operation.finalSetting(null, 3));
        assertNull(new OperationResult(false, "身份无法核实").finalSetting(ORIGINAL, 3));
    }

    @Test public void pendingReceiptAndPmReadbackAreIndependentForTheSameInstallation() {
        OperationResult pending = new OperationResult(false, "此前操作结果待核对").forInstallation(ORIGINAL);
        OperationResult.Installation same = new OperationResult.Installation("example.app", 0, 10001, "certificate", 100L);
        assertFalse(pending.success);
        assertEquals("已冻结", BatchStatus.fromEnabledSettings(List.of(pending.finalSetting(same, 3))).freezeSummary());
        assertEquals(1, BatchStatus.fromEnabledSettings(List.of(pending.finalSetting(same, 1))).notFrozen);
    }

    @Test public void allThreeDisabledSettingsCountAsFrozen() {
        BatchStatus status = BatchStatus.fromEnabledSettings(List.of(2, 3, 4));
        assertEquals(3, status.frozen);
        assertEquals(0, status.notFrozen);
        assertEquals(0, status.unconfirmed);
        assertEquals("已冻结", status.freezeSummary());
    }

    @Test public void reportsFinalStateCountsInsteadOfWriteSuccesses() {
        BatchStatus status = BatchStatus.fromEnabledSettings(List.of(3, 0, 2, 1));
        OperationResult result = new OperationResult(false, "其中一项操作失败", status);
        assertFalse(result.success);
        assertEquals("已冻结 2 个，未冻结 2 个", result.summary("freeze"));
        assertEquals("其中一项操作失败", result.message);
    }

    @Test public void pendingOperationDoesNotTurnConfirmedFrozenStateIntoNotFrozen() {
        OperationResult result = new OperationResult(false, "此前操作结果待核对",
                BatchStatus.fromEnabledSettings(List.of(3)));
        assertEquals("已冻结", result.summary("freeze"));
        assertFalse(result.success);
    }

    @Test public void unknownStateIsNotMisreportedAsUnfrozen() {
        BatchStatus status = BatchStatus.fromEnabledSettings(Arrays.asList(3, 0, null, -1, 5));
        assertEquals(1, status.frozen);
        assertEquals(1, status.notFrozen);
        assertEquals(3, status.unconfirmed);
        assertEquals("已冻结 1 个，未冻结 1 个，3 个状态未确认", status.freezeSummary());
    }

    @Test public void emptyTargetSetDoesNotClaimAlreadyFrozen() {
        assertEquals("没有可操作的应用", BatchStatus.fromEnabledSettings(List.of()).freezeSummary());
    }

    @Test public void uninstalledMembersAreSkippedWithoutChangingUnknownCount() {
        BatchStatus status = BatchStatus.fromEnabledSettings(Arrays.asList(3, 0, null), 2);
        assertEquals(1, status.unconfirmed);
        assertEquals("已冻结 1 个，未冻结 1 个，1 个状态未确认，已跳过 2 个未安装应用",
                status.freezeSummary());
    }

    @Test public void uninstalledMembersDoNotHideConfirmedFrozenOrEmptyResults() {
        assertEquals("已冻结，已跳过 1 个未安装应用",
                BatchStatus.fromEnabledSettings(List.of(3), 1).freezeSummary());
        assertEquals("没有可操作的应用，已跳过 2 个未安装应用",
                BatchStatus.fromEnabledSettings(List.of(), 2).freezeSummary());
    }

    @Test public void mixedFrozenCountDoesNotDependOnOperationSuccessFlag() {
        OperationResult result = new OperationResult(true, "写入成功后状态已被其他工具改变",
                BatchStatus.fromEnabledSettings(List.of(3, 1)));
        assertEquals("已冻结 1 个，未冻结 1 个", result.summary("freeze"));
    }

    @Test public void thawSummaryPreservesRuleFailureInsteadOfCallingEnabledAppsSuccess() {
        OperationResult result = new OperationResult(false, "回冻规则未确认",
                BatchStatus.fromEnabledSettings(List.of(1)));
        assertEquals("解冻未全部完成，请在轻冻中查看状态", result.summary("unfreeze"));
    }

    @Test public void validationFailureWithoutReadbackDoesNotClaimFinalCounts() {
        OperationResult result = new OperationResult(false, "标签不存在");
        assertEquals("冻结未全部完成，请在轻冻中查看状态", result.summary("freeze"));
    }
}
