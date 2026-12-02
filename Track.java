package com.animstudio;

import java.util.Map;
import java.util.TreeMap;

/** Дорожка кейфреймов: кадр -> массив значений. */
public class Track {
    public final int n;
    public final TreeMap<Integer, float[]> keys = new TreeMap<>();

    public Track(int n) { this.n = n; }

    public void set(int t, float[] v) { keys.put(t, v.clone()); }

    public boolean has() { return !keys.isEmpty(); }

    public float[] eval(float time, boolean smooth) {
        if (keys.isEmpty()) return null;
        int ft = (int) Math.floor(time);
        Map.Entry<Integer, float[]> lo = keys.floorEntry(ft);
        Map.Entry<Integer, float[]> hi = keys.higherEntry(ft);
        if (lo == null) return hi.getValue().clone();
        if (hi == null) return lo.getValue().clone();
        float f = (time - lo.getKey()) / (hi.getKey() - lo.getKey());
        if (smooth) f = f * f * (3 - 2 * f);
        float[] r = new float[n];
        for (int i = 0; i < n; i++) r[i] = lo.getValue()[i] + (hi.getValue()[i] - lo.getValue()[i]) * f;
        return r;
    }
}
