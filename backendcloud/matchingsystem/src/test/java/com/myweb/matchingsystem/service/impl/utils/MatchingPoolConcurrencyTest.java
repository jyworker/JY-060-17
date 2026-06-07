package com.myweb.matchingsystem.service.impl.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MatchingPoolConcurrencyTest {

    @BeforeEach
    void setUp() {
        MatchingPool.clearPlayersForTest();
    }

    @Test
    void testMultiInstanceConcurrency_afterFix_shouldBeSafe() throws Exception {
        MatchingPool pool1 = new MatchingPool();
        MatchingPool pool2 = new MatchingPool();

        int threadCount = 10;
        int operationsPerThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount * 2);
        CountDownLatch latch = new CountDownLatch(threadCount * 2);
        AtomicInteger errorCount = new AtomicInteger(0);

        for (int t = 0; t < threadCount; t++) {
            final int baseId = t * operationsPerThread;
            executor.submit(() -> {
                try {
                    for (int i = 0; i < operationsPerThread; i++) {
                        pool1.addPlayer(baseId + i, 1500, "simple");
                    }
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });

            executor.submit(() -> {
                try {
                    for (int i = 0; i < operationsPerThread; i++) {
                        pool2.removePlayer(baseId + i);
                    }
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        List<Player> players = MatchingPool.getPlayersForTest();

        System.out.println("Final players size: " + players.size());
        System.out.println("Error count: " + errorCount.get());

        assertEquals(0, errorCount.get(), "Should have no concurrency errors after fix");
    }

    @Test
    void testConcurrentAddAndRemove_afterFix_shouldBeSafe() throws Exception {
        MatchingPool pool = new MatchingPool();
        int addThreadCount = 5;
        int removeThreadCount = 5;
        int operationsPerThread = 200;
        ExecutorService executor = Executors.newFixedThreadPool(addThreadCount + removeThreadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(addThreadCount + removeThreadCount);
        AtomicInteger exceptionCount = new AtomicInteger(0);

        for (int t = 0; t < addThreadCount; t++) {
            final int threadId = t;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < operationsPerThread; i++) {
                        pool.addPlayer(threadId * 10000 + i, 1500, "simple");
                    }
                } catch (Exception e) {
                    exceptionCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        for (int t = 0; t < removeThreadCount; t++) {
            final int threadId = t;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < operationsPerThread; i++) {
                        pool.removePlayer(threadId * 10000 + i);
                    }
                } catch (Exception e) {
                    exceptionCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(15, TimeUnit.SECONDS);
        executor.shutdown();

        System.out.println("Exception count: " + exceptionCount.get());
        assertEquals(0, exceptionCount.get(), "Should have no concurrency exceptions after fix");
    }

    @Test
    void testCheckMatchRatingTimeUnitFixed() {
        Player p1 = new Player(1, 1500, 1, "simple");
        Player p2 = new Player(2, 1600, 1, "simple");
        
        MatchingPool pool = new MatchingPool();
        
        boolean result1 = pool.checkMatchForTest(p1, p2);
        assertFalse(result1, "Players with 100 rating diff and 1 waiting time should NOT match (1*10=10 < 100)");
        
        p1.setWaitingTime(10);
        p2.setWaitingTime(5);
        boolean result2 = pool.checkMatchForTest(p1, p2);
        assertTrue(result2, "Players with 100 rating diff should match when max waitingTime=10 (10*10=100 >= 100)");
        
        p1.setWaitingTime(5);
        p2.setWaitingTime(10);
        boolean result3 = pool.checkMatchForTest(p1, p2);
        assertTrue(result3, "Should use max waitingTime of both players");
        
        Player p3 = new Player(3, 1500, 5, "hard");
        Player p4 = new Player(4, 1550, 5, "simple");
        boolean result4 = pool.checkMatchForTest(p3, p4);
        assertFalse(result4, "Different difficulty should never match");
    }

    @Test
    void testIncreaseWaitingTime() {
        MatchingPool pool = new MatchingPool();
        pool.addPlayer(1, 1500, "simple");
        pool.addPlayer(2, 1500, "simple");

        pool.increaseWaitingTimeForTest();
        pool.increaseWaitingTimeForTest();
        pool.increaseWaitingTimeForTest();

        List<Player> players = MatchingPool.getPlayersForTest();
        for (Player p : players) {
            assertEquals(3, p.getWaitingTime(), "Waiting time should be 3 after 3 increments");
        }
    }

    @Test
    void testAddPlayerIsThreadSafe() throws Exception {
        MatchingPool pool = new MatchingPool();
        int threadCount = 20;
        int addsPerThread = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int t = 0; t < threadCount; t++) {
            final int baseId = t * addsPerThread;
            executor.submit(() -> {
                for (int i = 0; i < addsPerThread; i++) {
                    pool.addPlayer(baseId + i, 1500, "simple");
                }
                latch.countDown();
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        List<Player> players = MatchingPool.getPlayersForTest();
        assertEquals(threadCount * addsPerThread, players.size(), 
            "Should have exactly " + (threadCount * addsPerThread) + " players after concurrent adds");
    }

    @Test
    void testRemovePlayerIsThreadSafe() throws Exception {
        MatchingPool pool = new MatchingPool();
        int totalPlayers = 1000;
        for (int i = 0; i < totalPlayers; i++) {
            pool.addPlayer(i, 1500, "simple");
        }

        int threadCount = 10;
        int removesPerThread = totalPlayers / threadCount;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int t = 0; t < threadCount; t++) {
            final int startId = t * removesPerThread;
            final int endId = startId + removesPerThread;
            executor.submit(() -> {
                for (int i = startId; i < endId; i++) {
                    pool.removePlayer(i);
                }
                latch.countDown();
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        List<Player> players = MatchingPool.getPlayersForTest();
        assertTrue(players.isEmpty(), "All players should be removed after concurrent removals");
    }

    @Test
    void testStaticLockIsSharedAcrossInstances() {
        MatchingPool pool1 = new MatchingPool();
        MatchingPool pool2 = new MatchingPool();
        
        pool1.addPlayer(1, 1500, "simple");
        List<Player> playersFromPool2 = MatchingPool.getPlayersForTest();
        
        assertEquals(1, playersFromPool2.size(), "Both instances should share the same players list via static lock");
        assertEquals(1, playersFromPool2.get(0).getUserId(), "Player added via pool1 should be visible via pool2 view");
    }
}
