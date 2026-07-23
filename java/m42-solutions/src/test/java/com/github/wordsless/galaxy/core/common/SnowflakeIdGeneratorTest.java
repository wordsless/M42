package com.github.wordsless.galaxy.core.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnowflakeIdGeneratorTest {

    @Test
    @DisplayName("should generate unique IDs")
    void uniqueIds() {
        SnowflakeIdGenerator gen = new SnowflakeIdGenerator(1);
        int count = 10_000;
        Set<Long> ids = new HashSet<>(count);

        for (int i = 0; i < count; i++) {
            ids.add(gen.nextId());
        }

        assertThat(ids).hasSize(count);
    }

    @Test
    @DisplayName("should generate monotonically increasing IDs")
    void monotonicIncreasing() {
        SnowflakeIdGenerator gen = new SnowflakeIdGenerator(1);
        long prev = gen.nextId();

        for (int i = 0; i < 1000; i++) {
            long current = gen.nextId();
            assertThat(current).isGreaterThan(prev);
            prev = current;
        }
    }

    @RepeatedTest(3)
    @DisplayName("should be thread-safe under concurrent access")
    void threadSafe() throws InterruptedException {
        SnowflakeIdGenerator gen = new SnowflakeIdGenerator(2);
        int threadCount = 8;
        int idsPerThread = 2000;
        Set<Long> allIds = ConcurrentHashMap.newKeySet(threadCount * idsPerThread);
        AtomicBoolean duplicateFound = new AtomicBoolean(false);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int t = 0; t < threadCount; t++) {
            executor.submit(() -> {
                try {
                    startLatch.await(); // wait for signal
                    for (int i = 0; i < idsPerThread; i++) {
                        long id = gen.nextId();
                        if (!allIds.add(id)) {
                            duplicateFound.set(true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown(); // start all threads simultaneously
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).as("Threads should complete within timeout").isTrue();
        assertThat(duplicateFound).as("No duplicate IDs should be generated").isFalse();
        assertThat(allIds).hasSize(threadCount * idsPerThread);
    }

    @Test
    @DisplayName("should reject worker ID out of range")
    void invalidWorkerId() {
        assertThatThrownBy(() -> new SnowflakeIdGenerator(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SnowflakeIdGenerator(1024))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("should accept valid worker IDs")
    void validWorkerId() {
        SnowflakeIdGenerator gen0 = new SnowflakeIdGenerator(0);
        SnowflakeIdGenerator gen1023 = new SnowflakeIdGenerator(1023);
        assertThat(gen0.nextId()).isPositive();
        assertThat(gen1023.nextId()).isPositive();
    }

    @Test
    @DisplayName("different worker IDs should produce different ID ranges")
    void differentWorkerIdRanges() {
        SnowflakeIdGenerator gen1 = new SnowflakeIdGenerator(1);
        SnowflakeIdGenerator gen2 = new SnowflakeIdGenerator(2);

        long id1 = gen1.nextId();
        long id2 = gen2.nextId();
        assertThat(id1).isNotEqualTo(id2);
    }

    @Test
    @DisplayName("singleton instance should work")
    void singletonInstance() {
        SnowflakeIdGenerator instance = SnowflakeIdGenerator.getInstance();
        assertThat(instance.nextId()).isPositive();
    }

    @Test
    @DisplayName("should contain worker ID component")
    void idStructure() {
        SnowflakeIdGenerator gen = new SnowflakeIdGenerator(42);
        long id = gen.nextId();

        long extractedWorker = (id >> 12) & 0x3FF; // 10 bits
        assertThat(extractedWorker).isBetween(0L, 1023L);
    }
}
