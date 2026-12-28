package io.github.yudigaga.lightfreeze.control;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppEntryTest {
    private static AppEntry catalog(int setting, boolean enabled, boolean suspended) {
        return new AppEntry("example.app", "应用", 0, 10001, setting, false, enabled, suspended);
    }

    @Test public void anExternalRestrictionIsIndependentOfTheFrozenSetting() {
        for (int setting : new int[]{0, 1}) {
            assertEquals(AppEntry.Restriction.NONE, catalog(setting, true, false).restriction);
            assertEquals(AppEntry.Restriction.EXTERNAL, catalog(setting, false, false).restriction);
            assertEquals(AppEntry.Restriction.EXTERNAL, catalog(setting, true, true).restriction);
        }
        for (int setting : new int[]{2, 3, 4}) {
            assertTrue(catalog(setting, false, false).frozen);
            assertEquals(AppEntry.Restriction.NONE, catalog(setting, false, false).restriction);
            assertEquals(AppEntry.Restriction.EXTERNAL, catalog(setting, false, true).restriction);
        }
    }

    @Test public void anUnrecognizedSettingOrMissingApplicationInfoDoesNotConfirmAvailability() {
        assertEquals(AppEntry.Restriction.UNKNOWN, catalog(-1, true, false).restriction);
        assertEquals(AppEntry.Restriction.UNKNOWN,
                new AppEntry("example.app", "应用", 0, 10001, 0, false, false).restriction);
    }
}
