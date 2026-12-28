package io.github.yudigaga.lightfreeze.ui;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class SystemStatusTextTest {
    private final Map<String, Object> reply = new HashMap<>(Map.of(
            "ok", true, "ready", true, "moduleVersionCode", 21, "moduleVersionName", "0.8.6",
            "protocolVersion", 8, "sessions", 7, "unresolved", 2));

    @Test public void distinguishesTimeoutFromOldOrUnreadyModules() {
        assertTrue(SystemStatusText.summary(Map.of("unavailable", true)::get, 21).contains("未响应"));
        assertTrue(SystemStatusText.summary(reply::get, 22).contains("重启"));
        reply.put("ready", false);
        reply.put("message", "系统快照不可用");
        assertTrue(SystemStatusText.details(reply::get, 21).contains("系统快照不可用"));
    }

    @Test public void reportsOnlyUnavailableReasonsAndSeparatesPendingSessions() {
        reply.put("cardSupported", false);
        reply.put("cardReason", "缺少移除事件");
        reply.put("recentsProtectionSupported", false);
        reply.put("recentsProtectionReason", "查询被截断");
        reply.put("lockSupported", true);
        reply.put("frozenUrlSupported", true);
        reply.put("frozenUrlReason", "过期原因");
        reply.put("frozenUrlDigest", "privateDigest");
        reply.put("frozenUrlEpoch", "privateEpoch");
        String text = SystemStatusText.details(reply::get, 21);
        assertTrue(text.contains("协议 8"));
        assertTrue(text.contains("锁屏回冻 · 可用"));
        assertTrue(text.contains("缺少移除事件"));
        assertTrue(text.contains("查询被截断"));
        assertTrue(text.contains("活动 5"));
        assertTrue(text.contains("进行中或待核对 2"));
        assertFalse(text.contains("过期原因"));
        assertFalse(text.contains("private"));
    }

    @Test public void missingFieldsAreNotReportedAsFailuresOrZeroSessions() {
        String text = SystemStatusText.details(Map.of("ok", true, "ready", true)::get, 21);
        assertTrue(text.contains("协议 未知"));
        assertTrue(text.contains("划卡回冻 · 未知"));
        assertTrue(text.contains("会话 · 未知"));
    }

    @Test public void transportFailureIsNotDisplayedAsATimeout() {
        assertTrue(SystemStatusText.details(Map.of("unavailable", true, "message",
                "无法联系系统模块：SecurityException")::get, 21).contains("SecurityException"));
        assertTrue(SystemStatusText.summary(Map.of("unavailable", true, "message",
                "操作被中断，结果未确认")::get, 21).contains("中断"));
        assertFalse(SystemStatusText.details(Map.of("ok", false, "message",
                "拒绝请求 token=private")::get, 21).contains("private"));
    }
}
