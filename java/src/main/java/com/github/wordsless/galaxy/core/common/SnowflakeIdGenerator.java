package com.github.wordsless.galaxy.core.common;

import java.lang.management.ManagementFactory;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * SnowflakeIdGenerator — 雪花算法 ID 生成器。
 *
 * <p>生成全局唯一、趋势递增的 64 位 long 型 ID。
 * 结构：1 bit 符号位 + 41 bit 时间戳（毫秒） + 10 bit 工作节点 ID + 12 bit 序列号。
 *
 * <p><b>线程安全：</b>使用 {@code synchronized} 保证 nextId() 的原子性。
 */
public class SnowflakeIdGenerator {

    private static final long EPOCH = 1700000000000L;

    private static final long WORKER_ID_BITS = 10L;
    private static final long SEQUENCE_BITS = 12L;

    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);
    private static final long MAX_SEQUENCE = ~(-1L << SEQUENCE_BITS);

    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;
    private static final long TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS;

    private final long workerId;
    private long lastTimestamp = -1L;
    private long sequence = 0L;

    private static volatile SnowflakeIdGenerator instance = new SnowflakeIdGenerator();

    public SnowflakeIdGenerator() {
        this.workerId = resolveWorkerId();
    }

    public SnowflakeIdGenerator(long workerId) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("Worker ID must be between 0 and " + MAX_WORKER_ID);
        }
        this.workerId = workerId;
    }

    public static SnowflakeIdGenerator getInstance() {
        return instance;
    }

    public static synchronized void setInstance(SnowflakeIdGenerator generator) {
        instance = generator;
    }

    public synchronized long nextId() {
        long currentTimestamp = System.currentTimeMillis();

        if (currentTimestamp < lastTimestamp) {
            // Clock moved backwards, wait until clock catches up
            while (currentTimestamp < lastTimestamp) {
                currentTimestamp = System.currentTimeMillis();
            }
        }

        if (currentTimestamp == lastTimestamp) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {
                // Sequence exhausted within the same millisecond, wait for next ms
                while (System.currentTimeMillis() <= currentTimestamp) {
                    Thread.yield();
                }
                currentTimestamp = System.currentTimeMillis();
            }
        } else {
            sequence = 0L;
        }

        lastTimestamp = currentTimestamp;

        return ((currentTimestamp - EPOCH) << TIMESTAMP_SHIFT)
                | (workerId << WORKER_ID_SHIFT)
                | sequence;
    }

    private static long resolveWorkerId() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) {
                while (interfaces.hasMoreElements()) {
                    NetworkInterface ni = interfaces.nextElement();
                    if (ni.isLoopback() || ni.isVirtual() || !ni.isUp()) continue;
                    byte[] mac = ni.getHardwareAddress();
                    if (mac != null && mac.length > 0) {
                        long hash = 0L;
                        for (byte b : mac) {
                            hash = (hash << 8) | (b & 0xFF);
                        }
                        return hash & MAX_WORKER_ID;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String name = ManagementFactory.getRuntimeMXBean().getName();
        int pid = 0;
        try {
            pid = Integer.parseInt(name.split("@")[0]);
        } catch (Exception ignored) {
        }
        return pid & MAX_WORKER_ID;
    }
}
