package io.github.yudigaga.lightfreeze.control;

public final class OperationResult {
    record Installation(String packageName, int userId, int uid, String signature, long installedAt) {}
    private final Installation installation;
    public final boolean success;
    public final String message;
    public final BatchStatus finalState;
    public OperationResult(boolean success, String message) { this(success, message, null); }
    public OperationResult(boolean success, String message, BatchStatus finalState) {
        this(success, message, finalState, null);
    }
    private OperationResult(boolean success, String message, BatchStatus finalState, Installation installation) {
        this.success = success; this.message = message; this.finalState = finalState; this.installation = installation;
    }
    OperationResult forInstallation(Installation verified) {
        return new OperationResult(success, message, finalState, verified);
    }
    Integer finalSetting(Installation current, int setting) {
        return installation != null && installation.equals(current) ? setting : null;
    }
    public String summary(String operation) {
        if ("freeze".equals(operation) && finalState != null) return finalState.freezeSummary();
        String verb = "freeze".equals(operation) ? "冻结" : "解冻";
        return success ? verb + "完成" : verb + "未全部完成，请在轻冻中查看状态";
    }
}
