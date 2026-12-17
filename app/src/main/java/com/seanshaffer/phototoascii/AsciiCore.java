package com.seanshaffer.phototoascii;

import java.util.Arrays;

/** Pure Java conversion math with no Android framework dependencies. */
public final class AsciiCore {
    public static final String RAMP = " .:-=+*#%@";
    private static final double LOG_13 = Math.log(13.0);
    private static final float DETAIL_THRESHOLD = .16f;
    private static final float DETAIL_STRENGTH = .6f;

    private AsciiCore() {}

    public static final class Dimensions {
        public final int cols, rows;

        public Dimensions(int cols, int rows) {
            this.cols = cols;
            this.rows = rows;
        }
    }

    public static Dimensions gridSize(int width, int height, int requestedColumns, boolean crop) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Source dimensions must be positive");
        }
        int clampedRequest = Math.max(1, Math.min(200, requestedColumns));
        int side = Math.min(width, height);
        int w = crop ? side : width;
        int h = crop ? side : height;
        int cols = Math.max(1, Math.min(clampedRequest, Math.round(400f * w / h)));
        int rows = Math.max(1, Math.min(200, Math.round(cols * (float) h / w / 2f)));
        return new Dimensions(cols, rows);
    }

    public static boolean validRamp(String s) {
        if (s == null || s.length() < 2 || s.length() > 48) return false;
        boolean different = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 32 || c > 126) return false;
            if (c != s.charAt(0)) different = true;
        }
        return different;
    }

    public static float clamp(float v) {
        if (!Float.isFinite(v)) return 0f;
        return Math.max(0f, Math.min(1f, v));
    }

    public static float luminance(int argb) {
        float alpha = (argb >>> 24) / 255f;
        float r = (argb >> 16) & 255;
        float g = (argb >> 8) & 255;
        float b = argb & 255;
        return (.2126f * r + .7152f * g + .0722f * b) * alpha / 255f;
    }

    public static float shadowTone(float v) {
        float c = clamp(v);
        return (float) (Math.log1p(12 * c) / LOG_13);
    }

    /** Extract normalized luminance and precomputed shadow-toe tones from packed ARGB pixels. */
    public static void extractTones(int[] argbPixels, float[] rawTones, float[] shadowTones) {
        int n = argbPixels.length;
        if (rawTones.length < n || shadowTones.length < n) {
            throw new IllegalArgumentException("Tone buffers smaller than pixel array");
        }
        for (int i = 0; i < n; i++) {
            float v = luminance(argbPixels[i]);
            rawTones[i] = v;
            // Endpoints remain exact; the toe distributes more of the ramp to shadows.
            shadowTones[i] = (float) (Math.log1p(12 * v) / LOG_13);
        }
    }

    /** Apply shadow lift and bounded 5x5 edge-aware detail recovery without mutating inputs. */
    public static float[] applyDetail(float[] rawTones, float[] shadowTones, int cols, int rows, float detail) {
        int count = cols * rows;
        if (cols <= 0 || rows <= 0 || rawTones.length < count || shadowTones.length < count) {
            throw new IllegalArgumentException("Invalid grid buffers for detail pass");
        }
        float d = clamp(detail);
        if (d == 0f) return rawTones;

        float[] lifted = new float[count];
        for (int i = 0; i < count; i++) {
            float v = rawTones[i];
            lifted[i] = v + d * (shadowTones[i] - v);
        }
        float[] out = new float[count];
        for (int y = 0; y < rows; y++) {
            int rowOffset = y * cols;
            int y0 = Math.max(0, y - 2);
            int y1 = Math.min(rows - 1, y + 2);
            for (int x = 0; x < cols; x++) {
                int i = rowOffset + x;
                float v = lifted[i];
                float raw = rawTones[i];
                if (raw > 0f && raw < 1f) {
                    // A bounded edge-aware neighbourhood reveals folds without crossing
                    // a dark-subject/bright-background boundary.
                    float sum = 0f, weight = 0f;
                    int x0 = Math.max(0, x - 2);
                    int x1 = Math.min(cols - 1, x + 2);
                    for (int yy = y0; yy <= y1; yy++) {
                        int nRow = yy * cols;
                        for (int xx = x0; xx <= x1; xx++) {
                            float neighbour = lifted[nRow + xx];
                            float delta = Math.abs(neighbour - v);
                            if (delta < DETAIL_THRESHOLD) {
                                float wgt = 1f - delta / DETAIL_THRESHOLD;
                                sum += neighbour * wgt;
                                weight += wgt;
                            }
                        }
                    }
                    if (weight > 0f) {
                        v = clamp(v + d * DETAIL_STRENGTH * (v - sum / weight));
                    }
                }
                out[i] = v;
            }
        }
        return out;
    }

    public static float applyTone(float value, float brightness, float contrast, float gamma, boolean invert) {
        boolean applyGamma = Float.isFinite(gamma) && gamma > 0f && gamma != 1f;
        float invGamma = applyGamma ? 1f / gamma : 1f;
        float v = clamp((value - .5f) * contrast + .5f);
        v = clamp(v + brightness);
        if (applyGamma) v = (float) Math.pow(v, invGamma);
        if (invert) v = 1f - v;
        return clamp(v);
    }

    /** Map post-detail tones into characters using optional Floyd-Steinberg dithering. */
    public static char[] mapToChars(
            float[] detailTones, int cols, int rows,
            String ramp, float brightness, float contrast, float gamma,
            boolean invert, boolean dither) {
        if (cols <= 0 || rows <= 0 || detailTones.length < cols * rows) {
            throw new IllegalArgumentException("Invalid tone grid dimensions");
        }
        if (ramp == null || ramp.length() < 2) {
            throw new IllegalArgumentException("Ramp must contain at least two characters");
        }
        int count = cols * rows;
        char[] out = new char[count];
        int levels = ramp.length() - 1;
        boolean applyGamma = Float.isFinite(gamma) && gamma > 0f && gamma != 1f;
        float invGamma = applyGamma ? 1f / gamma : 1f;
        float[] currentError = dither ? new float[cols + 2] : null;
        float[] nextError = dither ? new float[cols + 2] : null;
        for (int y = 0; y < rows; y++) {
            int rowOffset = y * cols;
            for (int x = 0; x < cols; x++) {
                int i = rowOffset + x;
                float v = clamp((detailTones[i] - .5f) * contrast + .5f);
                v = clamp(v + brightness);
                if (applyGamma) v = (float) Math.pow(v, invGamma);
                if (invert) v = 1f - v;
                boolean endpoint = v <= 0f || v >= 1f;
                float target = clamp(v + (dither && !endpoint ? currentError[x + 1] : 0f));
                int tone = Math.round(target * levels);
                out[i] = ramp.charAt(tone);
                if (dither && !endpoint) {
                    float error = target - tone / (float) levels;
                    currentError[x + 2] += error * 7 / 16;
                    nextError[x] += error * 3 / 16;
                    nextError[x + 1] += error * 5 / 16;
                    nextError[x + 2] += error / 16;
                }
            }
            if (dither) {
                float[] swap = currentError;
                currentError = nextError;
                nextError = swap;
                Arrays.fill(nextError, 0f);
            }
        }
        return out;
    }

    public static int typedCount(int cellCount, float progress) {
        if (cellCount <= 0 || Float.isNaN(progress) || progress <= 0f) return 0;
        if (progress >= 1f) return cellCount;
        return (int) (progress * cellCount);
    }

    public static String formatGrid(char[] cells, int cols, int rows) {
        StringBuilder b = new StringBuilder((cols + 1) * rows);
        for (int y = 0; y < rows; y++) {
            b.append(cells, y * cols, cols);
            if (y < rows - 1) b.append('\n');
        }
        return b.toString();
    }
}
