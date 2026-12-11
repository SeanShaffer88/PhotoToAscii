package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.graphics.*;
import java.util.Arrays;

public class TypingTest extends InstrumentationTestCase {
    public void testUntypedCellsRemainOriginalAndWhitespaceReplacesPhoto(){
        char[] cells=new char[12];Arrays.fill(cells,' ');cells[0]='@';cells[4]='#';
        AsciiEngine.Grid g=new AsciiEngine.Grid(4,3,cells,RenderSettings.defaults());
        Bitmap source=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);source.eraseColor(0xffc85032);
        Bitmap output=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(output);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        GridDrawing.Layout l=GridDrawing.layout(g,320,320,16,p);TypingDrawing drawing=new TypingDrawing();
        String original=g.text();
        for(int count:new int[]{0,1,3,4,5,11,12}){
            canvas.drawColor(GridDrawing.BACKGROUND);drawing.draw(canvas,source,g,l,p,count,false);
            for(int i=0;i<12;i++){
                int x=Math.round(l.left+(i%4+.5f)*l.cw),y=Math.round(l.top+(i/4+.5f)*l.ch);
                int pixel=output.getPixel(x,y);
                if(i>=count)assertEquals("Future cell "+i+" changed at prefix "+count,0xffc85032,pixel);
                else assertTrue("Completed cell retained original photo",pixel!=0xffc85032);
            }
            if(count>=3){
                int x=Math.round(l.left+1.5f*l.cw),y=Math.round(l.top+.5f*l.ch);
                assertEquals("Whitespace must erase the original too",GridDrawing.BACKGROUND,output.getPixel(x,y));
            }
            assertEquals(original,g.text());
        }
        // Complete typing produces the same final image as the normal export renderer.
        Bitmap expected=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
        Canvas ec=new Canvas(expected);ec.drawColor(GridDrawing.BACKGROUND);
        GridDrawing.text(ec,g,g.cells,l,p);
        assertTrue(expected.sameAs(output));
        source.recycle();output.recycle();expected.recycle();
    }
    public void testReadingOrderAtEachRowBoundaryAndReplay(){
        AsciiEngine.Grid g=new AsciiEngine.Grid(4,3,new char[12],RenderSettings.defaults());
        for(int i=0;i<=12;i++){
            float p=(i+.01f)/12;
            assertEquals(i,AsciiEngine.typedCount(g,p));
        }
        assertEquals(0,AsciiEngine.typedCount(g,0));
        assertEquals(12,AsciiEngine.typedCount(g,1));
        assertEquals(0,AsciiEngine.typedCount(g,Float.NaN));
    }
}
