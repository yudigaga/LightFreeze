package io.github.yudigaga.lightfreeze.control;

public final class AppEntry {
    public enum Restriction { NONE, EXTERNAL, UNKNOWN }
    public final String packageName, label;
    public final int userId, uid, enabledSetting;
    public final boolean systemApp, frozen;
    public final Restriction restriction;
    public static boolean isDisabledSetting(int setting) { return setting >= 2 && setting <= 4; }
    public AppEntry(String packageName, String label, int userId, int uid, int enabledSetting, boolean systemApp, boolean frozen) {
        this(packageName, label, userId, uid, enabledSetting, systemApp, Restriction.UNKNOWN);
    }
    AppEntry(String packageName, String label, int userId, int uid, int setting,
             boolean systemApp, boolean enabled, boolean suspended) {
        this(packageName, label, userId, uid, setting, systemApp,
                setting < 0 || setting > 4 ? Restriction.UNKNOWN
                        : suspended || (!isDisabledSetting(setting) && !enabled) ? Restriction.EXTERNAL : Restriction.NONE);
    }
    private AppEntry(String packageName, String label, int userId, int uid, int enabledSetting, boolean systemApp, Restriction restriction) {
        this.packageName = packageName; this.label = label; this.userId = userId; this.uid = uid;
        this.enabledSetting = enabledSetting; this.systemApp = systemApp; this.frozen = isDisabledSetting(enabledSetting);
        this.restriction = restriction;
    }
}
