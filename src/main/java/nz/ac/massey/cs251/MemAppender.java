package nz.ac.massey.cs251;

import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.List;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 自定义 Log4j 内存日志追加器，实现单例模式、依赖注入及日志内存管理
 * 功能：内存存储日志、按 maxSize 清理旧日志、支持日志查询与打印
 */
public class MemAppender extends AbstractAppender {
    // 单例实例（volatile 保证多线程可见性）
    private static volatile MemAppender instance;
    // 日志存储列表（外部注入，支持 ArrayList/LinkedList 切换）
    private final List<LogEvent> logEventList;
    // 最大日志数量（可配置）
    private int maxSize;
    // 丢弃日志计数器（long 类型，支持大量日志场景）
    private long discardedLogCount;
    // 重入锁（保证多线程并发安全）
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * 私有构造方法（单例模式禁止外部实例化）
     * @param name Appender 名称（必填）
     * @param layout 日志布局（可外部注入，允许为 null）
     * @param logEventList 日志存储列表（外部注入，不可为 null）
     * @param properties 配置属性（Log4j 标准参数）
     */
    private MemAppender(String name, Layout<?> layout, List<LogEvent> logEventList, Property[] properties) {
        super(name, null, layout, false, properties);
        // 依赖注入校验：日志列表不可为 null
        this.logEventList = Objects.requireNonNull(logEventList, "LogEvent list cannot be null");
        // 默认 maxSize：1000（可通过 setter 修改）
        this.maxSize = 1000;
        this.discardedLogCount = 0;
    }

    /**
     * 单例获取方法（线程安全，双重检查锁）
     * @param name Appender 名称
     * @param layout 日志布局
     * @param logEventList 日志存储列表
     * @param properties 配置属性
     * @return MemAppender 单例实例
     */
    public static MemAppender getInstance(String name, Layout<?> layout, List<LogEvent> logEventList, Property[] properties) {
        if (instance == null) {
            synchronized (MemAppender.class) {
                if (instance == null) {
                    instance = new MemAppender(name, layout, logEventList, properties);
                }
            }
        }
        return instance;
    }

    /**
     * Log4j 核心方法：追加日志到内存
     * 逻辑：检查日志数量是否超过 maxSize，若超过则删除最旧日志并计数
     * @param event 日志事件（不可为 null）
     */
    @Override
    public void append(LogEvent event) {
        if (event == null) return;

        lock.lock(); // 加锁保证并发安全
        try {
            // 转换为不可变 LogEvent（避免外部修改）
            LogEvent immutableEvent = event.toImmutable();
            // 超过 maxSize：删除最旧日志，丢弃计数+1
            if (logEventList.size() >= maxSize) {
                logEventList.remove(0);
                discardedLogCount++;
            }
            logEventList.add(immutableEvent);
        } finally {
            lock.unlock(); // 确保锁释放
        }
    }

    /**
     * 获取当前内存中的所有日志（不可修改列表，防止外部篡改）
     * @return 不可变 LogEvent 列表
     */
    public List<LogEvent> getCurrentLogs() {
        lock.lock();
        try {
            return Collections.unmodifiableList(logEventList);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 通过 Layout 格式化日志，返回不可修改的字符串列表
     * @return 格式化后的日志字符串列表
     * @throws IllegalStateException 当 Layout 未配置时抛出
     */
    public List<String> getEventStrings() {
        Layout<?> layout = getLayout();
        // 前置校验：Layout 未配置时无法格式化
        if (layout == null) {
            throw new IllegalStateException("VelocityLayout not configured for MemAppender");
        }

        lock.lock();
        try {
            return logEventList.stream()
                    .map(layout::toSerializable) // 用 Layout 格式化每个日志
                    .map(String::valueOf)
                    .toList();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 打印日志到控制台并清空内存（清空不影响丢弃计数）
     * @throws IllegalStateException 当 Layout 未配置时抛出
     */
    public void printLogs() {
        List<String> formattedLogs = getEventStrings(); // 复用格式化逻辑，触发 Layout 校验

        lock.lock();
        try {
            formattedLogs.forEach(System.out::println); // 打印到控制台
            logEventList.clear(); // 清空内存日志
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------ Getter/Setter ------------------------------
    public int getMaxSize() {
        return maxSize;
    }

    /**
     * 设置最大日志数量（需为正数）
     * @param maxSize 最大日志数量
     * @throws IllegalArgumentException 当 maxSize ≤ 0 时抛出
     */
    public void setMaxSize(int maxSize) {
        if (maxSize <= 0) {
            throw new IllegalArgumentException("maxSize must be greater than 0");
        }
        this.maxSize = maxSize;
    }

    public long getDiscardedLogCount() {
        return discardedLogCount;
    }

    /**
     * 重置单例（仅用于单元测试，避免测试污染）
     */
    public static void resetSingleton() {
        instance = null;
    }
}