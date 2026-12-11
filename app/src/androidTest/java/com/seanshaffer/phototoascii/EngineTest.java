package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.graphics.Bitmap;
import android.graphics.Color;
import java.util.Arrays;
public class EngineTest extends InstrumentationTestCase {
    public void testToneEndpointsAndWhitespace() {
        Bitmap b=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.BLACK);AsciiEngine.Grid g=AsciiEngine.convert(b,false,1);
        assertEquals(20,g.rows);assertEquals(80,g.cols);
        assertEquals(20,g.text().split("\n",-1).length);
        assertEquals(80,g.text().split("\n",-1)[0].length());
        assertTrue(g.text().startsWith(" ".repeat(80)));
        b.eraseColor(Color.WHITE);g=AsciiEngine.convert(b,false,1);assertEquals('@',g.cells[0]);
        assertEquals(g.cells.length,AsciiEngine.typedCount(g,1));
        assertEquals(0,AsciiEngine.typedCount(g,0));
    }
    public void testAspectCropAndBounds() {
        Bitmap b=Bitmap.createBitmap(400,800,Bitmap.Config.ARGB_8888);
        assertEquals(80,AsciiEngine.convert(b,false,1).rows);
        assertEquals(40,AsciiEngine.convert(b,true,1).rows);
        Bitmap tall=Bitmap.createBitmap(10,2000,Bitmap.Config.ARGB_8888);
        assertEquals(200,AsciiEngine.convert(tall,false,2).rows);
    }
    public void testContrastAndFrames() {
        Bitmap b=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);
        for(int y=0;y<40;y++)for(int x=0;x<80;x++)b.setPixel(x,y,Color.rgb(x*255/79,x*255/79,x*255/79));
        AsciiEngine.Grid g=AsciiEngine.convert(b,false,1);
        int last=0;
        for(int frame=0;frame<=100;frame++){
            int count=AsciiEngine.typedCount(g,frame/100f);
            assertTrue(count>=last);assertTrue(count<=g.cells.length);last=count;
        }
        assertFalse(Arrays.equals(g.cells,AsciiEngine.convert(b,false,2).cells));
    }

    public void testRevealRestoresExactTextWithoutChangingExport() {
        Bitmap b=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888);
        for(int y=0;y<60;y++)for(int x=0;x<80;x++){
            int v=(x*17+y*29)%256;b.setPixel(x,y,Color.rgb(v,v,v));
        }
        AsciiEngine.Grid g=AsciiEngine.convert(b,false,1);
        String original=g.text();
        assertEquals(0,AsciiEngine.typedCount(g,0));
        assertEquals(g.cols,AsciiEngine.typedCount(g,1f/g.rows));
        assertEquals(g.cells.length,AsciiEngine.typedCount(g,1));
        assertEquals(original,g.text());
    }
}
