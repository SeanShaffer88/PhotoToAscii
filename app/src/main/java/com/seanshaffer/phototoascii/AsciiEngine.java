package com.seanshaffer.phototoascii;

import android.graphics.Bitmap;

import java.lang.ref.WeakReference;

/** Final text is computed once; typing reveals it strictly in reading order. */
public final class AsciiEngine {
    public static final String RAMP = AsciiCore.RAMP;

    public static final class Grid {
        public final int cols, rows;
        public final char[] cells;
        public final RenderSettings settings;
        public final String ramp;

        Grid(int cols, int rows, char[] cells, RenderSettings settings) {
            this.cols = cols;
            this.rows = rows;
            this.cells = cells;
            this.settings = settings;
            this.ramp = settings.ramp();
        }

        public String text() {
            return AsciiCore.formatGrid(cells, cols, rows);
        }
    }

    /** Reuses downscaled luminance and detail-pass buffers across tone-slider edits. */
    public static final class ToneCache {
        private WeakReference<Bitmap> sourceRef = new WeakReference<>(null);
        private int generationId;
        private int sourceWidth, sourceHeight;
        private boolean crop;
        private int cols, rows;
        private float[] rawTones, shadowTones;
        private float cachedDetail = Float.NaN;
        private float[] detailTones;

        public synchronized void clear() {
            sourceRef = new WeakReference<>(null);
            rawTones = null;
            shadowTones = null;
            detailTones = null;
            cachedDetail = Float.NaN;
        }

        synchronized float[] getDetailTones(Bitmap source, AsciiCore.Dimensions dims, boolean crop, float detail) {
            int gen = source.getGenerationId();
            int sw = source.getWidth(), sh = source.getHeight();
            boolean baseHit = rawTones != null
                    && sourceRef.get() == source
                    && generationId == gen
                    && sourceWidth == sw
                    && sourceHeight == sh
                    && this.crop == crop
                    && this.cols == dims.cols
                    && this.rows == dims.rows;
            if (!baseHit) {
                int side = Math.min(sw, sh);
                Bitmap region = crop ? Bitmap.createBitmap(source, (sw - side) / 2, (sh - side) / 2, side, side) : source;
                Bitmap small = null;
                int[] pixels = new int[dims.cols * dims.rows];
                try {
                    small = Bitmap.createScaledBitmap(region, dims.cols, dims.rows, true);
                    small.getPixels(pixels, 0, dims.cols, 0, 0, dims.cols, dims.rows);
                } finally {
                    if (small != null && small != region) small.recycle();
                    if (region != source) region.recycle();
                }
                rawTones = new float[pixels.length];
                shadowTones = new float[pixels.length];
                AsciiCore.extractTones(pixels, rawTones, shadowTones);
                sourceRef = new WeakReference<>(source);
                generationId = gen;
                sourceWidth = sw;
                sourceHeight = sh;
                this.crop = crop;
                this.cols = dims.cols;
                this.rows = dims.rows;
                detailTones = null;
                cachedDetail = Float.NaN;
            }
            if (detailTones == null || Float.compare(cachedDetail, detail) != 0) {
                detailTones = AsciiCore.applyDetail(rawTones, shadowTones, dims.cols, dims.rows, detail);
                cachedDetail = detail;
            }
            return detailTones;
        }
    }

    public static Grid convert(Bitmap source, boolean crop, float contrast) {
        return convert(source, new RenderSettings(80, 0, RAMP, 0, contrast, 1, crop, false));
    }

    public static Grid convert(Bitmap source, RenderSettings options) {
        return convert(source, options, null);
    }

    public static Grid convert(Bitmap source, RenderSettings options, ToneCache cache) {
        AsciiCore.Dimensions dims = AsciiCore.gridSize(source.getWidth(), source.getHeight(), options.columns, options.crop);
        ToneCache targetCache = cache != null ? cache : new ToneCache();
        float[] detailTones = targetCache.getDetailTones(source, dims, options.crop, options.detail);
        char[] out = AsciiCore.mapToChars(
                detailTones, dims.cols, dims.rows, options.ramp(),
                options.brightness, options.contrast, options.gamma,
                options.invert, options.dither);
        return new Grid(dims.cols, dims.rows, out, options);
    }

    public static int typedCount(Grid grid, float progress) {
        return AsciiCore.typedCount(grid.cells.length, progress);
    }
}
