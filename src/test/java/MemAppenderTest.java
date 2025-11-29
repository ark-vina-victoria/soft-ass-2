import nz.ac.massey.cs251.VelocityLayout;
import nz.ac.massey.cs251.MemAppender;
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

/**
 * 测试 MemAppender 类的功能测试类
 * 包含单例模式、日志追加、线程安全、日志格式化等多方面测试
 */
class MemAppenderTest {
    // 待测试的内存日志追加器实例
    private MemAppender memAppender;
    // 存储日志事件的列表
    private List<LogEvent> testLogList;
    // 测试用的日志布局（格式化日志）
    private VelocityLayout testLayout;
    // 测试用的配置属性（空数组）
    private Property[] testProperties = new Property[0];

    /**
     * 测试前的初始化方法
     * 每次测试前创建新的布局、日志列表和日志追加器实例
     */
    @BeforeEach
    void setUp() {
        // 创建 velocity 布局，格式为 "[日志级别] 日志消息\n"
        testLayout = new VelocityLayout("[$p] $m$n");
        // 初始化日志存储列表
        testLogList = new ArrayList<>();
        // 获取 MemAppender 单例实例并启动
        memAppender = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties,true);
        memAppender.start();
    }

    /**
     * 测试后的清理方法
     * 确保资源释放和状态重置，避免测试间相互影响
     */
    @AfterEach
    void tearDown() {
        // 停止日志追加器（如果存在）
        if (memAppender != null) {
            memAppender.stop();
        }
        // 重置单例实例（关键：避免单例状态污染后续测试）
        MemAppender.resetSingleton();
        // 清空日志列表（如果存在）
        if (testLogList != null) {
            testLogList.clear();
        }
    }

    /**
     * 测试当布局为 null 时，getEventStrings() 方法应抛出异常
     * 验证边界条件：布局为空时的错误处理
     */
    @Test
    void getEventStrings_WithNullLayout_ShouldThrowException() {
        List<LogEvent> nullLayoutList = new ArrayList<>();
        // 创建一个布局为 null 的日志追加器
        MemAppender nullLayoutAppender = MemAppender.getInstance(
                "NullLayoutAppender", null, nullLayoutList, testProperties, true
        );
        nullLayoutAppender.start();

        // 断言调用 getEventStrings() 会抛出 IllegalStateException
        assertThrows(IllegalStateException.class, nullLayoutAppender::getEventStrings);

        // 手动清理当前测试创建的资源（避免污染其他测试）
        nullLayoutAppender.stop();
        MemAppender.resetSingleton();
    }

    /**
     * 测试 getInstance() 方法应返回相同实例（单例模式验证）
     * 确保单例模式实现正确
     */
    @Test
    void getInstance_ShouldReturnSameInstance() {
        // 多次调用 getInstance 获取实例
        MemAppender instance1 = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties);
        MemAppender instance2 = MemAppender.getInstance("TestMemAppender", testLayout, testLogList, testProperties);

        // 断言两个实例是同一个对象
        assertSame(instance1, instance2);
    }

    /**
     * 测试当日志数量超过最大容量时，应丢弃旧日志
     * 验证日志容量控制和旧日志丢弃逻辑
     */
    @Test
    void append_ShouldDiscardOldLogsWhenExceedMaxSize() {
        // 设置最大日志容量为 2
        memAppender.setMaxSize(2);

        // 创建 3 条测试日志
        LogEvent event1 = createTestLogEvent("Log 1", Level.INFO);
        LogEvent event2 = createTestLogEvent("Log 2", Level.INFO);
        LogEvent event3 = createTestLogEvent("Log 3", Level.INFO);
        // 追加日志
        memAppender.append(event1);
        memAppender.append(event2);
        memAppender.append(event3);

        // 获取当前存储的日志
        List<LogEvent> currentLogs = memAppender.getCurrentLogs();
        // 验证当前日志数量为 2（达到最大容量）
        assertEquals(2, currentLogs.size());
        // 验证保留的是最新的两条日志
        assertEquals("Log 2", currentLogs.get(0).getMessage().getFormattedMessage());
        assertEquals("Log 3", currentLogs.get(1).getMessage().getFormattedMessage());
        // 验证丢弃的日志数量为 1
        assertEquals(1, memAppender.getDiscardedLogCount());
    }

    /**
     * 测试 getEventStrings() 应返回格式化后的日志字符串
     * 验证日志格式化功能是否符合布局定义
     */
    @Test
    void getEventStrings_ShouldReturnFormattedLogs() {
        // 创建一条错误级别的测试日志
        LogEvent event = createTestLogEvent("Test Message", Level.ERROR);
        memAppender.append(event);

        // 获取格式化后的日志字符串列表
        List<String> eventStrings = memAppender.getEventStrings();

        // 验证格式化结果正确
        assertEquals(1, eventStrings.size());
        assertTrue(eventStrings.get(0).contains("[ERROR] Test Message"));
    }

    /**
     * 测试 printLogs() 方法应打印并清空日志
     * 验证日志打印和清空功能
     */
    @Test
    void printLogs_ShouldPrintAndClearLogs() {
        // 追加一条测试日志
        memAppender.append(createTestLogEvent("Print Test", Level.INFO));

        // 验证打印日志操作无异常
        assertDoesNotThrow(memAppender::printLogs);

        // 验证日志已被清空
        assertEquals(0, memAppender.getCurrentLogs().size());
        assertEquals(0, memAppender.getDiscardedLogCount());
    }

    /**
     * 测试多线程环境下 append() 方法的线程安全性
     * 验证并发追加日志时数据一致性
     */
    @Test
    void append_ShouldBeThreadSafe() throws InterruptedException {
        int threadCount = 10; // 线程数量
        int logsPerThread = 100; // 每个线程追加的日志数
        // 设置足够大的容量，避免日志被丢弃
        memAppender.setMaxSize(threadCount * logsPerThread);
        // 创建线程池
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        // 用于等待所有线程完成
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            int threadId = i;
            // 提交线程任务
            executor.submit(() -> {
                try {
                    // 每个线程追加指定数量的日志
                    for (int j = 0; j < logsPerThread; j++) {
                        LogEvent event = createTestLogEvent("Thread " + threadId + " Log " + j, Level.INFO);
                        memAppender.append(event);
                    }
                } finally {
                    // 线程完成后计数减一
                    latch.countDown();
                }
            });
        }
        // 等待所有线程完成
        latch.await();
        // 关闭线程池
        executor.shutdown();

        // 验证总日志数等于预期（线程安全：无丢失）
        assertEquals(threadCount * logsPerThread, memAppender.getCurrentLogs().size());
    }

    /**
     * 测试设置无效的最大容量值时应抛出异常
     * 验证参数校验逻辑
     */
    @Test
    void setMaxSize_WithInvalidValue_ShouldThrowException() {
        // 验证设置 0 会抛出异常
        assertThrows(IllegalArgumentException.class, () -> memAppender.setMaxSize(0));
        // 验证设置负数会抛出异常
        assertThrows(IllegalArgumentException.class, () -> memAppender.setMaxSize(-100));
    }

    /**
     * 测试当最大容量为 1 时，只保留最新的一条日志
     * 验证边界容量（1）时的日志保留逻辑
     */
    @Test
    void append_WhenMaxSizeIs1_ShouldKeepOnlyLatestLog() {
        // 设置最大容量为 1
        memAppender.setMaxSize(1);

        // 创建两条测试日志
        LogEvent event1 = createTestLogEvent("Log 1", Level.INFO);
        LogEvent event2 = createTestLogEvent("Log 2", Level.INFO);
        // 追加日志
        memAppender.append(event1);
        memAppender.append(event2);

        // 获取当前日志
        List<LogEvent> logs = memAppender.getCurrentLogs();
        // 验证只保留一条日志
        assertEquals(1, logs.size());
        // 验证保留的是最新的日志
        assertEquals("Log 2", logs.get(0).getMessage().getFormattedMessage());
        // 验证丢弃计数正确
        assertEquals(1, memAppender.getDiscardedLogCount());
    }

    /**
     * 测试并发调用 getInstance() 应返回相同实例
     * 验证单例模式在多线程环境下的安全性
     */
    @Test
    void getInstance_ConcurrentCalls_ShouldReturnSameInstance() throws InterruptedException {
        // 重置单例（确保测试环境干净）
        MemAppender.resetSingleton();
        int threadCount = 5; // 并发线程数
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);
        // 存储各线程获取的实例
        List<MemAppender> instances = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    // 每个线程获取实例
                    MemAppender instance = MemAppender.getInstance(
                            "ConcurrentInstance", testLayout, testLogList, testProperties
                    );
                    // 同步添加到列表（避免并发修改异常）
                    synchronized (instances) {
                        instances.add(instance);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        // 等待所有线程完成
        latch.await();
        // 关闭线程池
        executor.shutdown();

        // 验证所有实例都是同一个对象
        for (int i = 1; i < instances.size(); i++) {
            assertSame(instances.get(0), instances.get(i));
        }
    }

    /**
     * 测试 setMaxSize() 方法是否正确设置最大容量
     * 验证基本的 setter/getter 功能
     */
    @Test
    void setMaxSizeTest(){
        // 设置最大容量为 10
        memAppender.setMaxSize(10);
        // 验证设置生效
        assertEquals(10, memAppender.getMaxSize());
    }

    /**
     * 创建测试用的日志事件
     * @param message 日志消息内容
     * @param level 日志级别
     * @return 构造好的 LogEvent 实例
     */
    private LogEvent createTestLogEvent(String message, Level level) {
        // 创建简单消息对象
        Message logMessage = new SimpleMessage(message);

        // 构建并返回 Log4j 日志事件
        return Log4jLogEvent.newBuilder()
                .setLoggerName("TestLogger") // 日志器名称
                .setLevel(level) // 日志级别
                .setMessage(logMessage) // 日志消息
                .setThreadName("test-thread") // 线程名
                .setTimeMillis(System.currentTimeMillis()) // 时间戳
                .build();
    }
}
