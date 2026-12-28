package io.github.yudigaga.lightfreeze.ui;

import java.util.function.Function;

final class SystemStatusText {
    private SystemStatusText() { }

    static String summary(Function<String, ?> field, int installedVersion) {
        if (Boolean.TRUE.equals(field.apply("unavailable"))) {
            if (field.apply("message") instanceof String message) {
                if (message.matches("无法联系系统模块：[A-Za-z0-9_$]+")) return message;
                if (message.startsWith("操作被中断")) return "系统状态查询中断";
            }
            return "系统模块未响应";
        }
        if (!Boolean.TRUE.equals(field.apply("ok"))) return "尚未确认系统状态";
        String module = "系统模块 " + value(field.apply("moduleVersionName"));
        if (field.apply("moduleVersionCode") instanceof Integer loaded && loaded != installedVersion)
            return module + " · 请重启加载更新";
        if (!Boolean.TRUE.equals(field.apply("ready"))) return module + " · 尚未就绪";
        return module + " · 已就绪";
    }

    static String details(Function<String, ?> field, int installedVersion) {
        String summary = summary(field, installedVersion);
        if (!Boolean.TRUE.equals(field.apply("ok")))
            return summary + "\n请检查框架是否已启用轻冻并勾选系统框架作用域，重启后再刷新。";
        StringBuilder text = new StringBuilder(summary).append(" · 协议 ").append(value(field.apply("protocolVersion")));
        if (field.apply("message") instanceof String message && !message.isBlank() && !"系统控制桥已就绪".equals(message))
            text.append("\n").append(message);
        text.append("\n");
        capability(text, "锁屏回冻", field.apply("lockSupported"), null);
        capability(text, "划卡回冻", field.apply("cardSupported"), field.apply("cardReason"));
        capability(text, "最近任务保护", field.apply("recentsProtectionSupported"), field.apply("recentsProtectionReason"));
        capability(text, "本体 URL 入口", field.apply("frozenUrlSupported"), field.apply("frozenUrlReason"));
        if (field.apply("sessions") instanceof Integer total && field.apply("unresolved") instanceof Integer pending
                && pending >= 0 && total >= pending)
            text.append("\n\n会话 · 活动 ").append(total - pending).append("，进行中或待核对 ").append(pending);
        else text.append("\n\n会话 · 未知");
        return text.toString();
    }

    private static void capability(StringBuilder text, String name, Object supported, Object reason) {
        text.append("\n").append(name).append(" · ");
        if (!(supported instanceof Boolean available)) text.append("未知");
        else if (available) text.append("可用");
        else if (reason instanceof String detail && !detail.isBlank())
            text.append(detail.startsWith(name) ? detail.substring(name.length()) : "不可用，" + detail);
        else text.append("不可用");
    }

    private static String value(Object value) {
        return value == null ? "未知" : value.toString();
    }
}
