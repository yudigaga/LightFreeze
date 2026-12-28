package io.github.yudigaga.lightfreeze.control;

import org.junit.Test;
import java.util.function.Supplier;
import static org.junit.Assert.*;

public class BatchConfigTest {
    private static final class Bridge implements Supplier<Boolean> {
        int requests;
        boolean ready;
        @Override public Boolean get() { requests++; return ready; }
    }

    @Test public void restoreReusesOneStatusForTheListPerPackageRecoveryAndEachLease() {
        for (int count : new int[]{1, 10, 50}) for (boolean online : new boolean[]{false, true}) {
            Bridge bridge = new Bridge();
            bridge.ready = online;
            FreezerController.Batch<Boolean> batch = new FreezerController.Batch<>();
            assertEquals(online, batch.status(bridge));
            int syncs = 0;
            for (int index = 0; index < count; index++) {
                assertEquals(online, batch.status(bridge));
                if (batch.status(bridge) && batch.needsSync("policy", true)) {
                    syncs++;
                    batch.confirmSync("policy", true, "confirmed");
                }
            }
            assertEquals(1, bridge.requests);
            assertEquals(online ? 1 : 0, syncs);
            bridge.ready = !online;
            assertEquals(!online, new FreezerController.Batch<Boolean>().status(bridge));
            assertEquals(2, bridge.requests);
        }
    }

    @Test public void legacySyncRemainsPerItemAndInvalidationRechecksCapabilities() {
        Bridge bridge = new Bridge();
        bridge.ready = true;
        FreezerController.Batch<Boolean> batch = new FreezerController.Batch<>();
        for (int index = 0; index < 10; index++) {
            assertTrue(batch.status(bridge));
            assertTrue(batch.needsSync("policy", false));
            batch.confirmSync("policy", true, null);
        }
        assertEquals(1, bridge.requests);
        batch.confirmSync("policy", true, "confirmed");
        bridge.ready = false;
        batch.invalidate();
        assertFalse(batch.status(bridge));
        assertTrue(batch.needsSync("policy", true));
        assertEquals(2, bridge.requests);
    }

    @Test public void missingSystemListIsDistinguishedFromAConfirmedEmptyList() {
        assertTrue(FreezerController.recoveryScopeWarning(false, false).contains("仅核对本地恢复记录"));
        assertTrue(FreezerController.recoveryScopeWarning(true, false).contains("仅核对本地恢复记录"));
        assertNull(FreezerController.recoveryScopeWarning(true, true));
    }

    @Test public void unchangedAcknowledgedConfigCanSkipOnlyWithinSameRequest() {
        FreezerController.Batch<Boolean> first = new FreezerController.Batch<>();
        assertTrue(first.needsSync("one", true));
        first.confirmSync("one", true, "server-one");
        assertFalse(first.needsSync("one", true));
        assertTrue(first.needsSync("changed", true));
        assertTrue(new FreezerController.Batch<>().needsSync("one", true));
    }
    @Test public void failedOrChangedConfigCannotReusePreviousAcknowledgement() {
        FreezerController.Batch<Boolean> scope = new FreezerController.Batch<>();
        scope.confirmSync("one", false, null);
        assertTrue(scope.needsSync("one", true));
        scope.confirmSync("one", true, "server-one");
        scope.confirmSync("two", false, "server-two");
        assertTrue(scope.needsSync("two", true));
        assertTrue(scope.needsSync("one", true));
    }
    @Test public void legacyOrTokenlessAcknowledgementNeverSkipsSynchronization() {
        FreezerController.Batch<Boolean> scope = new FreezerController.Batch<>();
        scope.confirmSync("one", true, "server-one");
        assertTrue(scope.needsSync("one", false));
        scope.confirmSync("one", true, null);
        assertTrue(scope.needsSync("one", true));
        scope.confirmSync("one", true, "");
        assertTrue(scope.needsSync("one", true));
    }
    @Test public void serverMismatchClearsBothCapabilitiesAndPolicyAcknowledgement() {
        FreezerController.Batch<Boolean> scope = new FreezerController.Batch<>();
        scope.confirmSync("one", true, "server-one");
        scope.invalidate();
        assertTrue(scope.needsSync("one", true));
        assertNull(scope.status);
        assertNull(scope.syncedReply);
    }
}
