package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class ShotWorkTest {
    @Test public void agentShotScalesToWidthKeepingAspect() {
        assertArrayEquals(new int[] {540, 1200}, ShotWork.scaledSize(1080, 2400, 540, 0));
        assertArrayEquals(new int[] {540, 1170}, ShotWork.scaledSize(1080, 2340, 540, 0));
    }

    @Test public void neverUpscales() {
        assertArrayEquals(new int[] {480, 800}, ShotWork.scaledSize(480, 800, 540, 0));
        assertArrayEquals(new int[] {540, 960}, ShotWork.scaledSize(540, 960, 540, 0));
    }

    @Test public void fullSizeKeptOnOrdinaryPhones() {
        assertArrayEquals(new int[] {1080, 2400}, ShotWork.scaledSize(1080, 2400, 0, ShotWork.MAX_FULL_SIDE));
        assertArrayEquals(new int[] {1440, 2560}, ShotWork.scaledSize(1440, 2560, 0, ShotWork.MAX_FULL_SIDE));
    }

    @Test public void bigScreensCappedOnLongSide() {
        assertArrayEquals(new int[] {1152, 2560}, ShotWork.scaledSize(1440, 3200, 0, 2560));
        assertArrayEquals(new int[] {2560, 1600}, ShotWork.scaledSize(2960, 1850, 0, 2560)); // landscape tablet
    }

    @Test public void capAppliesAfterWidth() {
        assertArrayEquals(new int[] {500, 2000}, ShotWork.scaledSize(1000, 4000, 800, 2000));
    }

    @Test public void oddSizesStaySane() {
        assertArrayEquals(new int[] {1, 1}, ShotWork.scaledSize(0, 0, 540, 0));
        assertArrayEquals(new int[] {1, 1}, ShotWork.scaledSize(2000, 1, 1, 0));
    }

    @Test public void executorIsSharedAndLazy() {
        assertSame(ShotWork.executor(), ShotWork.executor());
    }
}
