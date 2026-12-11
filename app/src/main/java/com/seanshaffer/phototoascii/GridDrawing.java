package com.seanshaffer.phototoascii;

import android.graphics.*;

/** Shared character metrics for the terminal and a bounded, final-grid PNG. */
public final class GridDrawing {
    public static final int BACKGROUND=0xff192019, FOREGROUND=0xffd1ddc8;
    public static final class Layout {
        final float left,top,cw,ch,size,baseline;
        Layout(float x,float y,float cw,float ch,float size,float base){left=x;top=y;this.cw=cw;this.ch=ch;this.size=size;baseline=base;}
    }
    public static Layout layout(AsciiEngine.Grid g,int width,int height,float padding,Paint p){
        p.setTypeface(Typeface.MONOSPACE);p.setSubpixelText(true);p.setLinearText(true);p.setTextSize(100);
        float[] advance=new float[1];p.getTextWidths("M",advance);
        float unit=advance[0]/100f;
        float size=Math.max(.1f,Math.min((width-padding*2)/(g.cols*unit),(height-padding*2)/(g.rows*unit*2)));
        p.setTextSize(size);
        p.getTextWidths("M",advance);
        float cw=advance[0],ch=cw*2;
        Paint.FontMetrics fm=p.getFontMetrics();
        return new Layout((width-g.cols*cw)/2,(height-g.rows*ch)/2,cw,ch,size,(ch-fm.descent-fm.ascent)/2);
    }
    public static void text(Canvas c,AsciiEngine.Grid g,char[] cells,Layout l,Paint p){
        p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.MONOSPACE);p.setTextSize(l.size);p.setColor(FOREGROUND);
        for(int y=0;y<g.rows;y++)c.drawText(cells,y*g.cols,g.cols,l.left,l.top+y*l.ch+l.baseline,p);
    }
    public static Bitmap png(AsciiEngine.Grid g){
        float cell=1552f/Math.max(g.cols,g.rows*2);
        int width=Math.round(g.cols*cell)+48,height=Math.round(g.rows*2*cell)+48;
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bitmap);c.drawColor(BACKGROUND);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        text(c,g,g.cells,layout(g,width,height,24,p),p);
        return bitmap;
    }
}
