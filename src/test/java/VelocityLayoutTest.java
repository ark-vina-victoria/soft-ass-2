import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.ByteBufferDestination;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;
import nz.ac.massey.cs251.VelocityLayout;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class VelocityLayoutTest {
    /**
     * 测试 1：模板变量映射（验证所有支持的变量是否正确渲染）
     */
    @Test
    void toSerializable_ShouldMapAllVariablesCorrectly() {
        // 1. 创建测试日志事件
        String loggerName = "UserServiceLogger";
        String message = "User login success";
        Level level = Level.INFO;
        String threadName = "main";
        long timestamp = System.currentTimeMillis();
        Message logMessage = new SimpleMessage(message);

        LogEvent event = Log4jLogEvent.newBuilder()
                .setLoggerName(loggerName)
                .setLevel(level)
                .setMessage(logMessage)
                .setThreadName(threadName)
                .setTimeMillis(timestamp)
                .build();

        // 2. 定义 Velocity 模板（包含所有变量）
        String pattern = "Logger: $c | Level: $p | Thread: $t | Date: $d | Message: $m$n";
        VelocityLayout layout = new VelocityLayout(pattern);

        // 3. 格式化日志并断言结果
        String formattedLog = layout.toSerializable(event);
        assertTrue(formattedLog.contains("Logger: " + loggerName));
        assertTrue(formattedLog.contains("Level: " + level.name()));
        assertTrue(formattedLog.contains("Thread: " + threadName));
        assertTrue(formattedLog.contains("Date: " + new java.util.Date(timestamp).toString()));
        assertTrue(formattedLog.contains("Message: " + message));
        assertTrue(formattedLog.contains(System.lineSeparator())); // 验证 $n 换行
    }

    /**
     * 测试 2：动态修改模板（setPattern 方法有效性）
     */
    @Test
    void setPattern_ShouldUpdateTemplateDynamically() {
        // 1. 创建测试事件和初始布局
        LogEvent event = createTestLogEvent("Dynamic Template Test", Level.DEBUG);
        VelocityLayout layout = new VelocityLayout("Old Template: $m$n");

        // 2. 初始格式化结果
        String oldFormatted = layout.toSerializable(event);
        assertTrue(oldFormatted.contains("Old Template: Dynamic Template Test"));

        // 3. 修改模板并重新格式化
        layout.setPattern("New Template: $p - $m$n");
        String newFormatted = layout.toSerializable(event);

        // 4. 断言模板已更新
        assertTrue(newFormatted.contains("New Template: DEBUG - Dynamic Template Test"));
        assertFalse(newFormatted.contains("Old Template"));
    }

    /**
     * 测试：模板语法错误时，toSerializable 应返回空字符串或处理异常
     */
    @Test
    void toSerializable_WithInvalidTemplate_ShouldHandleError() {
        // 非法模板（未闭合的变量）
        VelocityLayout invalidLayout = new VelocityLayout("[$p] $m $");
        LogEvent event = createTestLogEvent("Invalid Template Test", Level.ERROR);

        String result = invalidLayout.toSerializable(event);
        // 断言结果不为 null（Velocity 会忽略错误或返回部分内容）
        assertNotNull(result);
    }

    /**
     * 测试：getHeader 和 getFooter 方法返回空数组
     */
    @Test
    void getHeaderAndFooter_ShouldReturnEmptyArrays() {
        VelocityLayout layout = new VelocityLayout("test");
        assertArrayEquals(new byte[0], layout.getHeader());
        assertArrayEquals(new byte[0], layout.getFooter());
    }

    // ------------------------------ 工具方法 ------------------------------
    private LogEvent createTestLogEvent(String message, Level level) {
        // 1. 创建完整的 Message 实例（SimpleMessage 已实现所有抽象方法）
        Message logMessage = new SimpleMessage(message);

        // 2. 构建 LogEvent 时传入完整的 Message
        return Log4jLogEvent.newBuilder()
                .setLoggerName("TestLogger")
                .setLevel(level)
                .setMessage(logMessage) // 传递完整的 Message 实例
                .setThreadName("test-thread")
                .setTimeMillis(System.currentTimeMillis())
                .build();
    }

}