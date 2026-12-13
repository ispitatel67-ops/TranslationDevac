package com.devac.translation.ai;

/** PCM 16 бит моно: SVC использует 48 кГц, модель принимает 16 кГц и отдаёт 24 кГц. */
public final class Pcm {
    private Pcm() {}

    public static byte[] downsample48to16(short[] in) {
        byte[] out = new byte[in.length / 3 * 2];
        for (int i = 0; i < in.length / 3; i++) {
            int s = (in[i * 3] + in[i * 3 + 1] + in[i * 3 + 2]) / 3;
            out[i * 2] = (byte) s;
            out[i * 2 + 1] = (byte) (s >> 8);
        }
        return out;
    }

    public static short[] upsample24to48(byte[] in) {
        int n = in.length / 2;
        short[] out = new short[n * 2];
        for (int i = 0; i < n; i++) {
            short current = sample(in, i);
            short next = i + 1 < n ? sample(in, i + 1) : current;
            out[i * 2] = current;
            out[i * 2 + 1] = (short) ((current + next) / 2);
        }
        return out;
    }

    private static short sample(byte[] in, int i) {
        return (short) ((in[i * 2] & 0xFF) | (in[i * 2 + 1] << 8));
    }
}
