package com.seanshaffer.phototoascii;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class AsciiCoreTest {
    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static float meanRampIndex(char[] cells, String ramp, int cols, int rows, int x0, int x1) {
        float sum = 0f;
        int count = 0;
        for (int y = 0; y < rows; y++) {
            for (int x = x0; x < x1; x++) {
                sum += ramp.indexOf(cells[y * cols + x]);
                count++;
            }
        }
        return sum / count;
    }

    @Test
    public void gridSizeRespectsAspectCropAndBounds() {
        AsciiCore.Dimensions d1 = AsciiCore.gridSize(80, 40, 80, false);
        assertEquals(80, d1.cols);
        assertEquals(20, d1.rows);

        AsciiCore.Dimensions d2 = AsciiCore.gridSize(400, 800, 80, false);
        assertEquals(80, d2.cols);
        assertEquals(80, d2.rows);

        AsciiCore.Dimensions cropped = AsciiCore.gridSize(400, 800, 80, true);
        assertEquals(80, cropped.cols);
        assertEquals(40, cropped.rows);

        AsciiCore.Dimensions tall = AsciiCore.gridSize(10, 2000, 80, false);
        assertEquals(2, tall.cols);
        assertEquals(200, tall.rows);

        AsciiCore.Dimensions clamped = AsciiCore.gridSize(120, 80, 10000, false);
        assertEquals(200, clamped.cols);
        assertEquals(67, clamped.rows);

        AsciiCore.Dimensions ultraTall = AsciiCore.gridSize(1, 10000, 80, false);
        assertEquals(1, ultraTall.cols);
        assertEquals(200, ultraTall.rows);

        AsciiCore.Dimensions dense = AsciiCore.gridSize(120, 80, 160, false);
        assertEquals(160, dense.cols);
        assertEquals(53, dense.rows);
    }

    @Test(expected = IllegalArgumentException.class)
    public void gridSizeRejectsNonPositiveDimensions() {
        AsciiCore.gridSize(0, 100, 80, false);
    }

    @Test
    public void validRampEnforcesLengthPrintableAsciiAndDistinctness() {
        assertTrue(AsciiCore.validRamp(" .@"));
        assertTrue(AsciiCore.validRamp(AsciiCore.RAMP));
        assertTrue(AsciiCore.validRamp("a" + "b".repeat(47)));

        assertFalse(AsciiCore.validRamp(null));
        assertFalse(AsciiCore.validRamp(""));
        assertFalse(AsciiCore.validRamp("a"));
        assertFalse(AsciiCore.validRamp("xx"));
        assertFalse(AsciiCore.validRamp("a" + "b".repeat(48)));
        assertFalse(AsciiCore.validRamp("a\nb"));
        assertFalse(AsciiCore.validRamp("a\tb"));
        assertFalse(AsciiCore.validRamp("a\u007fb"));
        assertFalse(AsciiCore.validRamp("a\u263a"));
    }

    @Test
    public void luminanceAndShadowTonePreserveEndpointsAndAlpha() {
        assertEquals(0f, AsciiCore.luminance(argb(255, 0, 0, 0)), 1e-6f);
        assertEquals(1f, AsciiCore.luminance(argb(255, 255, 255, 255)), 1e-6f);
        assertEquals(0f, AsciiCore.luminance(argb(0, 255, 255, 255)), 1e-6f);
        assertEquals(0.2126f, AsciiCore.luminance(argb(255, 255, 0, 0)), 1e-4f);
        assertEquals(0.7152f, AsciiCore.luminance(argb(255, 0, 255, 0)), 1e-4f);
        assertEquals(0.0722f, AsciiCore.luminance(argb(255, 0, 0, 255)), 1e-4f);

        assertEquals(0f, AsciiCore.shadowTone(0f), 1e-6f);
        assertEquals(1f, AsciiCore.shadowTone(1f), 1e-6f);
        assertTrue(AsciiCore.shadowTone(0.05f) > 0.05f);
        assertEquals(0f, AsciiCore.clamp(Float.NaN), 0f);
        assertEquals(0f, AsciiCore.clamp(Float.NEGATIVE_INFINITY), 0f);
        assertEquals(0f, AsciiCore.clamp(-2f), 0f);
        assertEquals(1f, AsciiCore.clamp(2f), 0f);
    }

    @Test
    public void applyToneHandlesBrightnessContrastGammaInvertAndNeutralGamma() {
        assertEquals(0.3f, AsciiCore.applyTone(0.3f, 0f, 1f, 1f, false), 1e-6f);
        assertEquals(0.7f, AsciiCore.applyTone(0.3f, 0f, 1f, 1f, true), 1e-6f);
        assertEquals(0.5f, AsciiCore.applyTone(0.3f, 0.2f, 1f, 1f, false), 1e-6f);
        assertTrue(AsciiCore.applyTone(0.4f, 0f, 1f, 1.6f, false) > 0.4f);
        assertTrue(AsciiCore.applyTone(0.25f, 0f, 2f, 1f, false) < 0.25f);
        assertEquals(0f, AsciiCore.applyTone(0f, 0f, 1f, 1.6f, false), 1e-6f);
        assertEquals(1f, AsciiCore.applyTone(1f, 0f, 1f, 1.6f, false), 1e-6f);
        assertEquals(0.5f, AsciiCore.applyTone(0.5f, 0f, 1f, Float.NaN, false), 1e-6f);
    }

    @Test
    public void applyDetailZeroReusesRawBufferWithoutMutation() {
        int cols = 4, rows = 2;
        int[] pixels = new int[cols * rows];
        Arrays.fill(pixels, argb(255, 32, 32, 32));
        float[] raw = new float[pixels.length];
        float[] shadow = new float[pixels.length];
        AsciiCore.extractTones(pixels, raw, shadow);

        assertSame(raw, AsciiCore.applyDetail(raw, shadow, cols, rows, 0f));
    }

    @Test
    public void darkFoldsSeparateWithDetailAndDithering() {
        int cols = 80, rows = 20;
        int[] pixels = new int[cols * rows];
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int value = x < 40 ? 6 : 12;
                pixels[y * cols + x] = argb(255, value, value, value);
            }
        }
        float[] raw = new float[pixels.length];
        float[] shadow = new float[pixels.length];
        AsciiCore.extractTones(pixels, raw, shadow);

        float[] flatDetail = AsciiCore.applyDetail(raw, shadow, cols, rows, 0f);
        char[] flatChars = AsciiCore.mapToChars(flatDetail, cols, rows, AsciiCore.RAMP, 0f, 1f, 1f, false, false);
        float flatDiff = meanRampIndex(flatChars, AsciiCore.RAMP, cols, rows, 45, 75)
                - meanRampIndex(flatChars, AsciiCore.RAMP, cols, rows, 5, 35);
        assertEquals(0f, flatDiff, 1e-6f);

        float[] enhancedDetail = AsciiCore.applyDetail(raw, shadow, cols, rows, .85f);
        char[] enhancedChars = AsciiCore.mapToChars(enhancedDetail, cols, rows, AsciiCore.RAMP, 0f, 1f, 1f, false, true);
        float enhancedDiff = meanRampIndex(enhancedChars, AsciiCore.RAMP, cols, rows, 45, 75)
                - meanRampIndex(enhancedChars, AsciiCore.RAMP, cols, rows, 5, 35);
        assertTrue("Expected distinct dark tones to separate", enhancedDiff > .25f);
    }

    @Test
    public void ditherMatchesIntermediateMeanAndPreservesEndpoints() {
        int cols = 80, rows = 20;
        int[] pixels = new int[cols * rows];
        Arrays.fill(pixels, argb(255, 6, 6, 6));
        float[] raw = new float[pixels.length];
        float[] shadow = new float[pixels.length];
        AsciiCore.extractTones(pixels, raw, shadow);

        char[] dithered = AsciiCore.mapToChars(raw, cols, rows, AsciiCore.RAMP, 0f, 1f, 1f, false, true);
        float mean = meanRampIndex(dithered, AsciiCore.RAMP, cols, rows, 0, cols);
        assertEquals(6f / 255f * 9f, mean, .04f);

        for (int value : new int[]{0, 255}) {
            Arrays.fill(pixels, argb(255, value, value, value));
            AsciiCore.extractTones(pixels, raw, shadow);
            float[] detail = AsciiCore.applyDetail(raw, shadow, cols, rows, 1f);
            char[] out = AsciiCore.mapToChars(detail, cols, rows, AsciiCore.RAMP, 0f, 1f, 1f, false, true);
            char expected = value == 0 ? ' ' : '@';
            for (char c : out) assertEquals(expected, c);
        }
    }

    @Test
    public void rampChangeAndInversionWorkOnCachedDetailTones() {
        int cols = 16, rows = 4;
        float[] tones = new float[cols * rows];
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                tones[y * cols + x] = x / (float) (cols - 1);
            }
        }
        char[] normal = AsciiCore.mapToChars(tones, cols, rows, " .o@", 0f, 1f, 1f, false, false);
        char[] inverted = AsciiCore.mapToChars(tones, cols, rows, " .o@", 0f, 1f, 1f, true, false);
        char[] binary = AsciiCore.mapToChars(tones, cols, rows, " 01", 0f, 1f, 1f, false, false);

        assertEquals(' ', normal[0]);
        assertEquals('@', normal[cols - 1]);
        assertEquals('@', inverted[0]);
        assertEquals(' ', inverted[cols - 1]);
        assertNotEquals(String.valueOf(normal), String.valueOf(binary));
    }

    @Test
    public void typedCountIsMonotonicAndHandlesBoundaries() {
        int cells = 12;
        assertEquals(0, AsciiCore.typedCount(cells, Float.NaN));
        assertEquals(0, AsciiCore.typedCount(cells, -0.5f));
        assertEquals(0, AsciiCore.typedCount(cells, 0f));
        assertEquals(cells, AsciiCore.typedCount(cells, 1f));
        assertEquals(cells, AsciiCore.typedCount(cells, 2f));
        assertEquals(0, AsciiCore.typedCount(0, 0.5f));

        for (int i = 0; i <= cells; i++) {
            assertEquals(i, AsciiCore.typedCount(cells, (i + .01f) / cells));
        }

        int last = 0;
        for (int frame = 0; frame <= 100; frame++) {
            int count = AsciiCore.typedCount(1600, frame / 100f);
            assertTrue(count >= last && count <= 1600);
            last = count;
        }
    }

    @Test
    public void formatGridJoinsRowsWithNewlinesWithoutTrailingNewline() {
        char[] cells = {'a', 'b', 'c', 'd', 'e', 'f'};
        assertEquals("abc\ndef", AsciiCore.formatGrid(cells, 3, 2));
    }
}
