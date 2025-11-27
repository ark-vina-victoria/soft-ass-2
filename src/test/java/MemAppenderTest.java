import nz.ac.massey.cs251.MemAppender;
import nz.ac.massey.cs251.VelocityLayout;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class MemAppenderTest {
    private MemAppender memAppender;
    private List<LogEvent> testLogList;
    private VelocityLayout testLayout;
    private Property[] testProperties = new Property[0];

    // 测试前初始化：创建 Layout、日志列表、MemAppender 实例
    @BeforeEach
    void setUp() {
        testLayout = new VelocityLayout("[$p] $m$n");
        testLogList = new ArrayList<>();
        memAppender = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties);
        memAppender.start(); // 启动 Appender（Log4j 标准流程）
    }

    // 测试后重置单例：避免测试间污染
    @AfterEach
    void tearDown() {
        memAppender.stop();
        MemAppender.resetSingleton();
    }

    /**
     * 测试 1：单例模式有效性（多次获取实例是否相同）
     */
    @Test
    void getInstance_ShouldReturnSameInstance() {
        // 多次调用 getInstance
        MemAppender instance1 = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties);
        MemAppender instance2 = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties);

        assertSame(instance1, instance2); // 断言实例相同
    }

    /**
     * 测试 2：append 方法（日志追加与 maxSize 清理逻辑）
     */
    @Test
    void append_ShouldDiscardOldLogsWhenExceedMaxSize() {
        // 1. 设置 maxSize=2（最多存储 2 条日志）
        memAppender.setMaxSize(2);

        // 2. 追加 3 条日志
        LogEvent event1 = createTestLogEvent("Log 1", Level.INFO);
        LogEvent event2 = createTestLogEvent("Log 2", Level.INFO);
        LogEvent event3 = createTestLogEvent("Log 3", Level.INFO);
        memAppender.append(event1);
        memAppender.append(event2);
        memAppender.append(event3);

        // 3. 断言结果：内存中仅保留后 2 条，丢弃计数=1
        List<LogEvent> currentLogs = memAppender.getCurrentLogs();
        assertEquals(2, currentLogs.size());
        assertEquals("Log 2", currentLogs.get(0).getMessage().getFormattedMessage());
        assertEquals("Log 3", currentLogs.get(1).getMessage().getFormattedMessage());
        assertEquals(1, memAppender.getDiscardedLogCount());
    }

    /**
     * 测试 3：getEventStrings 方法（Layout 格式化日志）
     */
    @Test
    void getEventStrings_ShouldReturnFormattedLogs() {
        // 1. 追加测试日志
        LogEvent event = createTestLogEvent("Test Message", Level.ERROR);
        memAppender.append(event);

        // 2. 获取格式化后的日志
        List<String> eventStrings = memAppender.getEventStrings();

        // 3. 断言格式（匹配 Velocity 模板："[$p] $m$n"）
        assertEquals(1, eventStrings.size());
        assertTrue(eventStrings.get(0).contains("[ERROR] Test Message"));
    }

    /**
     * 测试 4：printLogs 方法（打印并清空日志）
     */
    @Test
    void printLogs_ShouldPrintAndClearLogs() {
        // 1. 追加测试日志
        memAppender.append(createTestLogEvent("Print Test", Level.INFO));

        // 2. 打印日志（无异常即通过）
        assertDoesNotThrow(memAppender::printLogs);

        // 3. 断言内存日志已清空
        assertEquals(0, memAppender.getCurrentLogs().size());
        // 断言丢弃计数未变（清空不影响丢弃计数）
        assertEquals(0, memAppender.getDiscardedLogCount());
    }

    /**
     * 测试 5：多线程并发追加日志（线程安全）
     */
    @Test
    void append_ShouldBeThreadSafe() throws InterruptedException {
        // 1. 配置：maxSize=1000，10 个线程各追加 100 条日志
        int threadCount = 10;
        int logsPerThread = 100;
        memAppender.setMaxSize(threadCount * logsPerThread);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        // 2. 多线程追加日志
        for (int i = 0; i < threadCount; i++) {
            int threadId = i;
            executor.submit(() -> {
                try {
                    for (int j = 0; j < logsPerThread; j++) {
                        LogEvent event = createTestLogEvent("Thread " + threadId + " Log " + j, Level.INFO);
                        memAppender.append(event);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(); // 等待所有线程完成
        executor.shutdown();

        // 3. 断言：日志总数正确，无丢失
        assertEquals(threadCount * logsPerThread, memAppender.getCurrentLogs().size());
    }

    // ------------------------------ 工具方法 ------------------------------
    /**
     * 创建测试用 LogEvent
     */
    // 正确示例：使用 SimpleMessage 实现 Message 接口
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
