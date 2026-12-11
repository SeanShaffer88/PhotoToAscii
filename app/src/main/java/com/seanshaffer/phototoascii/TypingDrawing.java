package com.seanshaffer.phototoascii;

import android.graphics.*;

/** Photo underlay plus an opaque, row-major prefix of final ASCII cells. */
final class TypingDrawing {
    private final Rect sourceRect=new Rect();
    private final RectF bounds=new RectF();
    void original(Canvas canvas,Bitmap photo,AsciiEngine.Grid grid,GridDrawing.Layout l,Paint paint){
        int w=photo.getWidth(),h=photo.getHeight(),side=Math.min(w,h);
        if(grid.settings.crop)sourceRect.set((w-side)/2,(h-side)/2,(w+side)/2,(h+side)/2);
        else sourceRect.set(0,0,w,h);
        bounds.set(l.left,l.top,l.left+grid.cols*l.cw,l.top+grid.rows*l.ch);
        paint.setAlpha(255);paint.setFilterBitmap(true);canvas.drawBitmap(photo,sourceRect,bounds,paint);
    }
    void draw(Canvas c,Bitmap photo,AsciiEngine.Grid grid,GridDrawing.Layout l,Paint paint,int count,boolean cursor){
        count=Math.max(0,Math.min(grid.cells.length,count));
        paint.setStyle(Paint.Style.FILL);
        if(count==grid.cells.length){GridDrawing.text(c,grid,grid.cells,l,paint);return;}
        if(photo!=null)original(c,photo,grid,l,paint);
        int rows=count/grid.cols,columns=count%grid.cols;
        // Both rectangles end on cell boundaries, including whitespace cells.
        paint.setColor(GridDrawing.BACKGROUND);
        if(rows>0)c.drawRect(l.left,l.top,l.left+grid.cols*l.cw,l.top+rows*l.ch,paint);
        if(columns>0)c.drawRect(l.left,l.top+rows*l.ch,l.left+columns*l.cw,l.top+(rows+1)*l.ch,paint);
        paint.setColor(GridDrawing.FOREGROUND);paint.setTypeface(Typeface.MONOSPACE);paint.setTextSize(l.size);
        for(int y=0;y<rows;y++)c.drawText(grid.cells,y*grid.cols,grid.cols,l.left,l.top+y*l.ch+l.baseline,paint);
        if(columns>0)c.drawText(grid.cells,rows*grid.cols,columns,l.left,l.top+rows*l.ch+l.baseline,paint);
        if(cursor&&count<grid.cells.length){
            float x=l.left+columns*l.cw,y=l.top+rows*l.ch;
            paint.setColor(0xffb5dd84);c.drawRect(x,y,x+l.cw,y+l.ch,paint);
        }
    }
}
