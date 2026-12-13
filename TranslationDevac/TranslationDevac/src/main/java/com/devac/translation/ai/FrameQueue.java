package com.devac.translation.ai;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Нарезает переведённый звук на кадры по 20 мс (960 сэмплов). */
public class FrameQueue {
    public static final int FRAME = 960;
    private static final int MAX_FRAMES = 1500; // 30 секунд

    private final ArrayDeque<short[]> frames = new ArrayDeque<>();
    private final short[] rest = new short[FRAME];
    private int restLength;
    private long lastPush;

    public synchronized void push(short[] pcm) {
        for (short s : pcm) {
            rest[restLength++] = s;
            if (restLength == FRAME) {
                frames.add(rest.clone());
                restLength = 0;
                if (frames.size() > MAX_FRAMES) frames.poll();
            }
        }
        lastPush = System.currentTimeMillis();
    }

    /** @return следующий кадр или null */
    public synchronized short[] poll() {
        short[] frame = frames.poll();
        if (frame == null && restLength > 0 && System.currentTimeMillis() - lastPush > 300) {
            frame = Arrays.copyOf(Arrays.copyOf(rest, restLength), FRAME);
            restLength = 0;
        }
        return frame;
    }

    public synchronized void clear() {
        frames.clear();
        restLength = 0;
    }
}
