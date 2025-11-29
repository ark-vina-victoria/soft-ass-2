package nz.ac.massey.cs251;

import java.io.Serializable;
import java.util.List;

import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import java.util.Collections;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

public class MemAppender extends AbstractAppender {
    private static volatile MemAppender instance;
    private final List<LogEvent> logEventList;
    private int maxSize;
    private long discardedLogCount;
    private final ReentrantLock lock = new ReentrantLock();

    private MemAppender(String name,
                        Layout<? extends Serializable> layout,
                        List<LogEvent> logEventList,
                        Property[] properties) {
        super(name, null, layout, false, properties);
        this.logEventList = Objects.requireNonNull(logEventList, "LogEvent list cannot be null");
        this.maxSize = 1000;
        this.discardedLogCount = 0;
    }

    public static MemAppender getInstance(
            String name,
            Layout<?> layout,
            List<LogEvent> logEventList,
            Property[] properties,
            boolean reset
    ) {
        if (reset || instance == null) {
            synchronized (MemAppender.class) {
                if (reset || instance == null) {
                    instance = new MemAppender(name, layout, logEventList, properties);
                }
            }
        }
        return instance;
    }

    public static MemAppender getInstance(
            String name,
            Layout<?> layout,
            List<LogEvent> logEventList,
            Property[] properties
    ) {
        return getInstance(name, layout, logEventList, properties, false);
    }

    @Override
    public void append(LogEvent event) {
        if (event == null) return;
        lock.lock();
        try{
            LogEvent immutableEvent = event.toImmutable();
            if (logEventList.size() >= maxSize) {
                logEventList.remove(0);
                discardedLogCount++;
            }
            logEventList.add(immutableEvent);
        }finally {
            lock.unlock();
        }
    }

    public List<LogEvent> getCurrentLogs (){
        lock.lock();
        try {
            return Collections.unmodifiableList(logEventList);
        } finally {
            lock.unlock();
        }
    }

    public List<String> getEventStrings () {
        lock.lock();
        try{
            Layout<?> layout = getLayout();
            if (layout == null) {
                throw new IllegalStateException("VelocityLayout not configured for MemAppender");
            } else {
                return logEventList.stream()
                        .map(layout::toSerializable)
                        .map(String::valueOf)
                        .toList();
            }
        }finally {
            lock.unlock();
        }
    }

    public void printLogs (){
        List<String> formattedLogs = getEventStrings();
        lock.lock();
        try {
            formattedLogs.forEach(System.out::println);
            logEventList.clear();
        } finally {
            lock.unlock();
        }
    }

    public int getMaxSize() { return maxSize;}

    public void setMaxSize(int maxSize) {
        if (maxSize <= 0) {
            throw new IllegalArgumentException("maxSize must be greater than 0");
        }
        this.maxSize = maxSize;
    }

    public long getDiscardedLogCount() { return discardedLogCount; }

    public static void resetSingleton() {
        synchronized (MemAppender.class) {
            instance = null;
        }
    }
}