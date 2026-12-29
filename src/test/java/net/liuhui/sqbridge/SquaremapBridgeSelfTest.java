/*
 * SquaremapPulse - Unofficial zero-lag Squaremap dirty-chunk refresh bridge
 * Copyright (C) 2026 Liuhui Studio / MrGratitudeMC
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License only (GPL-3.0-only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.liuhui.sqbridge;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/** Pure-Java unit & concurrency self-test for LiuhuiSquaremapBridge. */
public final class SquaremapBridgeSelfTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        testNegativeChunkPacking();
        testDebounceAndStage2Confirmation();
        testSouthNeighborShadingToggle();
        testObservingLongSetDelegationAndUnwrap();
        testConcurrentHammer();
        testExternalizedI18nBundles();
        System.out.println("ALL_SQBRIDGE_TESTS_PASSED tests=6 assertions=" + passed);
    }

    private static void testExternalizedI18nBundles() {
        Messages en = Messages.load(null);
        assertTrue("default lang is en_US", "en_US".equals(en.lang()));
        String enPerm = en.format("cmd.no_permission", "fallback");
        assertTrue("en_US no_permission loaded", "No permission.".equals(enPerm));
        assertTrue("en_US has zero CJK", !containsCjk(enPerm));

        Messages zh = Messages.load("zh_CN");
        assertTrue("zh_CN lang resolved", "zh_CN".equals(zh.lang()));
        String zhPerm = zh.format("cmd.no_permission", "fallback");
        assertTrue("zh_CN loaded from properties", containsCjk(zhPerm));
    }

    private static boolean containsCjk(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') return true;
        }
        return false;
    }

    private static void testNegativeChunkPacking() {
        int[][] cases = {
            {0, 0}, {1, 2}, {-1, -1}, {-37, -129}, {12345, -67890}, {-1875000, 1875000}
        };
        for (int[] c : cases) {
            long packed = SquaremapDirtyNotifier.packChunk(c[0], c[1]);
            int x = SquaremapDirtyNotifier.unpackChunkX(packed);
            int z = SquaremapDirtyNotifier.unpackChunkZ(packed);
            assertEq("packX(" + c[0] + "," + c[1] + ")", c[0], x);
            assertEq("packZ(" + c[0] + "," + c[1] + ")", c[1], z);
        }
    }

    private static void testDebounceAndStage2Confirmation() {
        AtomicLong clock = new AtomicLong(1_000L);
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        SquaremapDirtyNotifier notifier = new SquaremapDirtyNotifier(
                (w, x, z) -> {
                    events.add(w + ":" + x + ":" + z + "@" + clock.get());
                    return true;
                },
                clock::get,
                400L,
                false);

        // First edit at t=1000 -> forwarded immediately.
        notifier.markChunkDirty("world", 10, -5, SquaremapDirtyNotifier.DirtySource.FAWE);
        assertEq("stage1 count", 1, events.size());

        // Second & third edits within 400ms debounce -> NOT dropped, queued for stage-2 confirmation!
        clock.set(1_100L);
        notifier.markChunkDirty("world", 10, -5, SquaremapDirtyNotifier.DirtySource.FAWE);
        clock.set(1_250L);
        notifier.markChunkDirty("world", 10, -5, SquaremapDirtyNotifier.DirtySource.FAWE);
        assertEq("still 1 before window expires", 1, events.size());

        // Early flush at t=1300 -> still inside debounce window.
        clock.set(1_300L);
        assertEq("early flush", 0, notifier.flushDeferred());
        assertEq("still 1 after early flush", 1, events.size());

        // Flush at t=1450 -> stage-2 confirmation forwards the final edit cleanly!
        clock.set(1_450L);
        assertEq("stage2 flush", 1, notifier.flushDeferred());
        assertEq("forwarded after stage2", 2, events.size());
        assertEq("deferredFlushed stat", 1L, notifier.snapshotStats().get("deferredFlushed"));
        assertEq("pendingDeferred stat", 0L, notifier.snapshotStats().get("pendingDeferred"));
    }

    private static void testSouthNeighborShadingToggle() {
        Set<String> marked = ConcurrentHashMap.newKeySet();
        SquaremapDirtyNotifier withSouth = new SquaremapDirtyNotifier(
                (w, x, z) -> {
                    marked.add(x + "," + z);
                    return true;
                },
                () -> 5_000L,
                400L,
                true);
        withSouth.markChunkDirty("world", 4, 9, SquaremapDirtyNotifier.DirtySource.AXIOM_BUFFER);
        assertTrue("target chunk marked", marked.contains("4,9"));
        assertTrue("south neighbor marked for height shading", marked.contains("4,10"));
        assertEq("exact 2 chunks marked", 2, marked.size());
    }

    private static void testObservingLongSetDelegationAndUnwrap() {
        LongSet backing = new LongOpenHashSet();
        List<Long> observed = new ArrayList<>();
        ObservingLongSet wrapper = new ObservingLongSet(backing, observed::add);

        long k1 = SquaremapDirtyNotifier.packChunk(-12, 34);
        long k2 = SquaremapDirtyNotifier.packChunk(56, -78);
        assertTrue("add k1", wrapper.add(k1));
        assertTrue("add k2", wrapper.add(k2));
        assertTrue("backing contains k1", backing.contains(k1));
        assertEq("wrapper size", 2, wrapper.size());
        assertEq("observed count", 2, observed.size());

        // Duplicate add still fires observer (important if Axiom re-edits before tick drains!)
        wrapper.add(k1);
        assertEq("observed count after dup", 3, observed.size());

        wrapper.clear();
        assertTrue("backing cleared", backing.isEmpty());
        assertTrue("unwrap identity", wrapper.unwrap() == backing);
    }

    private static void testConcurrentHammer() throws Exception {
        AtomicLong clock = new AtomicLong(10_000L);
        Set<Long> seen = ConcurrentHashMap.newKeySet();
        SquaremapDirtyNotifier notifier = new SquaremapDirtyNotifier(
                (w, x, z) -> {
                    seen.add(SquaremapDirtyNotifier.packChunk(x, z));
                    return true;
                },
                clock::get,
                200L,
                false);

        int threads = 8;
        int perThread = 600;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            final int tid = t;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < perThread; i++) {
                        notifier.markChunkDirty("world_overworld", tid * 1000 + (i % 200), -i % 50,
                                SquaremapDirtyNotifier.DirtySource.FAWE);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        pool.shutdown();
        clock.addAndGet(500L);
        notifier.flushDeferred();

        assertTrue("concurrent saw >= 1600 unique chunks", seen.size() >= 1600);
        assertEq("all source marks accounted", (long) threads * perThread,
                notifier.snapshotStats().get("src.fawe"));
    }

    private static void assertEq(String name, long expected, long actual) {
        if (expected != actual) {
            throw new AssertionError(name + ": expected=" + expected + " actual=" + actual);
        }
        passed++;
    }

    private static void assertTrue(String name, boolean cond) {
        if (!cond) {
            throw new AssertionError(name + ": expected true");
        }
        passed++;
    }
}
