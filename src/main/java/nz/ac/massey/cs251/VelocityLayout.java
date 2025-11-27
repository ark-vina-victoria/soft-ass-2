package nz.ac.massey.cs251;

import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.plugins.Plugin;
import org.apache.logging.log4j.core.config.plugins.PluginAttribute;
import org.apache.logging.log4j.core.config.plugins.PluginConfiguration;
import org.apache.logging.log4j.core.config.plugins.PluginFactory;
import org.apache.logging.log4j.core.layout.ByteBufferDestination;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.io.StringWriter;

/**
 * 基于 Velocity 模板引擎的 Log4j 布局
 * 支持变量：$c(日志名)、$d(日期)、$m(消息)、$p(级别)、$t(线程)、$n(换行)
 */
@Plugin(
        name = "VelocityLayout",
        category = "Layout", // 直接使用字符串常量，避免CATEGORY符号问题
        elementType = Layout.ELEMENT_TYPE,
        printObject = true
)
public class VelocityLayout implements Layout<String> {
    // Velocity 引擎（单例，避免重复初始化开销）
    private static final VelocityEngine VELOCITY_ENGINE;
    // 日志模板（如："[$p] $c $d: $m$n"）
    private String pattern;
    // 字符集（默认 UTF-8，与 getCharset() 保持一致）
    private static final Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;

    // 静态初始化：Velocity 引擎仅初始化一次
    static {
        VELOCITY_ENGINE = new VelocityEngine();
        VELOCITY_ENGINE.init(); // 加载默认配置
    }

    /**
     * 构造方法（接收模板字符串）
     * @param pattern Velocity 日志模板
     * @throws NullPointerException 当 pattern 为 null 时抛出
     */
    public VelocityLayout(String pattern) {
        this.pattern = Objects.requireNonNull(pattern, "VelocityLayout pattern cannot be null");
    }

    /**
     * Log4j 插件工厂方法（用于配置文件中创建 Layout 实例）
     * @param pattern 模板字符串（通过配置文件传入）
     * @param config Log4j 配置（自动注入）
     * @return VelocityLayout 实例
     */
    @PluginFactory
    public static VelocityLayout createLayout(
            @PluginAttribute(value = "pattern", defaultString = "[$p] $m$n") String pattern,
            @PluginConfiguration Configuration config
    ) {
        return new VelocityLayout(pattern);
    }

    /**
     * 核心方法1：将 LogEvent 格式化为文本字符串（已实现）
     * @param event 日志事件
     * @return 格式化后的日志字符串
     */
    @Override
    public String toSerializable(LogEvent event) {
        if (event == null) return "";

        // 1. 创建 Velocity 上下文，绑定变量
        VelocityContext context = new VelocityContext();
        context.put("c", event.getLoggerName()); // 日志名称（logger name）
        context.put("d", new Date(event.getTimeMillis()).toString()); // 日期（默认 toString 格式）
        context.put("m", event.getMessage().getFormattedMessage()); // 日志消息
        context.put("p", event.getLevel().name()); // 日志级别（如 INFO、ERROR）
        context.put("t", event.getThreadName()); // 线程名
        context.put("n", System.lineSeparator()); // 换行符（适配不同系统）

        // 2. 渲染模板
        StringWriter writer = new StringWriter();
        VELOCITY_ENGINE.evaluate(context, writer, "VelocityLayout", pattern);
        return writer.toString();
    }

    /**
     * 核心方法2：新增实现！将 LogEvent 格式化为二进制字节数组
     * 逻辑：复用 toSerializable 的文本结果，通过 UTF-8 字符集转换为字节数组
     * @param event 日志事件
     * @return 二进制格式的日志数据
     */
    @Override
    public byte[] toByteArray(LogEvent event) {
        // 1. 先获取文本格式的日志（复用已有逻辑，避免代码重复）
        String serializedLog = toSerializable(event);
        // 2. 将文本转换为字节数组（使用默认字符集 UTF-8）
        return serializedLog.getBytes(DEFAULT_CHARSET);
    }

    @Override
    public Map<String, String> getContentFormat() {
        Map<String, String> formatMap = new HashMap<>();
        // 1. 内容类型（与 getContentType() 保持一致）
        formatMap.put("contentType", getContentType());
        // 2. 字符集（默认 UTF-8）
        formatMap.put("charset", DEFAULT_CHARSET.name());
        // 3. Velocity 模板模式（可选，用于描述日志格式规则）
        formatMap.put("velocityPattern", this.pattern);
        // 返回不可修改的 Map（避免外部篡改）
        return Collections.unmodifiableMap(formatMap);
    }


    // ------------------------------ 实现 Layout 接口的其他方法 ------------------------------
    @Override
    public String getContentType() {
        return "text/plain; charset=" + DEFAULT_CHARSET.name(); // 明确指定文本类型和字符集
    }

    @Override
    public byte[] getHeader() {
        return new byte[0]; // 无头部信息，返回空字节数组
    }

    @Override
    public byte[] getFooter() {
        return new byte[0]; // 无尾部信息，返回空字节数组
    }

    // ------------------------------ Getter/Setter ------------------------------
    public String getPattern() {
        return pattern;
    }

    /**
     * 动态修改模板
     * @param pattern 新的 Velocity 模板
     * @throws NullPointerException 当 pattern 为 null 时抛出
     */
    public void setPattern(String pattern) {
        this.pattern = Objects.requireNonNull(pattern, "VelocityLayout pattern cannot be null");
    }

    @Override
    public void encode(LogEvent event, ByteBufferDestination destination) {
        // 1. 获取二进制日志数据（复用 toByteArray 方法，避免代码重复）
        byte[] logBytes = toByteArray(event);
        if (logBytes.length == 0) return;

        // 2. 将字节数组写入目标（使用 Log4j 提供的工具方法，确保线程安全和缓冲区高效利用）
        ByteBuffer buffer = ByteBuffer.wrap(logBytes);
        destination.writeBytes(buffer);

        // 3. 可选：若目标需要强制刷新（如即时输出到控制台），调用 flush
        // 注意：WriterAppender 等会自动处理刷新，此处无需额外操作，避免性能损耗
    }
}