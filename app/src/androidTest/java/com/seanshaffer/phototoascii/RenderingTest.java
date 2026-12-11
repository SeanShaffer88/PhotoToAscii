package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.graphics.*;
import android.content.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.util.*;

public class RenderingTest extends InstrumentationTestCase {
    Bitmap gradient(){
        Bitmap b=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        for(int y=0;y<80;y++)for(int x=0;x<120;x++){int v=x*255/119;b.setPixel(x,y,Color.rgb(v,v,v));}
        return b;
    }
    RenderSettings options(int columns,int style,String ramp,float brightness,float gamma,boolean invert){
        return new RenderSettings(columns,style,ramp,brightness,1,gamma,false,invert);
    }
    double mean(AsciiEngine.Grid g){double total=0;for(char c:g.cells)total+=g.ramp.indexOf(c);return total/g.cells.length;}
    public void testDensityRampsToneControls(){
        Bitmap b=gradient();
        AsciiEngine.Grid normal=AsciiEngine.convert(b,RenderSettings.defaults());
        AsciiEngine.Grid dense=AsciiEngine.convert(b,options(160,0," .o@",0,1,false));
        assertEquals(160,dense.cols);assertEquals(53,dense.rows);
        assertTrue(mean(AsciiEngine.convert(b,options(80,0," .o@",.2f,1,false)))>mean(normal));
        assertTrue(mean(AsciiEngine.convert(b,options(80,0," .o@",0,1.6f,false)))>mean(normal));
        AsciiEngine.Grid inverted=AsciiEngine.convert(b,options(80,0," .o@",0,1,true));
        assertEquals('@',inverted.cells[0]);assertEquals(' ',inverted.cells[79]);
        for(int style=0;style<6;style++){
            AsciiEngine.Grid g=AsciiEngine.convert(b,options(80,style," .o@",0,1,false));
            for(char c:g.cells)assertTrue(g.ramp.indexOf(c)>=0);
            assertEquals(g.cells.length,AsciiEngine.typedCount(g,1));
        }
        assertFalse(RenderSettings.validRamp("xx"));assertFalse(RenderSettings.validRamp("a\nb"));
        assertFalse(RenderSettings.validRamp("a\tb"));assertFalse(RenderSettings.validRamp("a\u263a"));
        assertTrue(RenderSettings.validRamp(" .@"));
        assertEquals(" .@",options(80,5," .@",0,1,false).ramp());
        b.recycle();
    }
    public void testPngGeometryAndBlankImage() throws Exception{
        Bitmap b=gradient();
        AsciiEngine.Grid g=AsciiEngine.convert(b,options(200,5," .o@",0,1,false));
        Bitmap image=GridDrawing.png(g);
        assertEquals(1600,Math.max(image.getWidth(),image.getHeight()));
        assertEquals(g.cols/(g.rows*2d),(image.getWidth()-48d)/(image.getHeight()-48),.003);
        assertEquals(GridDrawing.BACKGROUND,image.getPixel(0,0));
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        GridDrawing.Layout layout=GridDrawing.layout(g,image.getWidth(),image.getHeight(),24,paint);
        assertTrue("Left padding lost to rounded font advances",layout.left>=23.5f);
        assertTrue("Top padding lost to rounded font advances",layout.top>=23.5f);
        for(int x=0;x<image.getWidth();x++){
            assertEquals(GridDrawing.BACKGROUND,image.getPixel(x,10));
            assertEquals(GridDrawing.BACKGROUND,image.getPixel(x,image.getHeight()-10));
        }
        for(int y=0;y<image.getHeight();y++){
            assertEquals(GridDrawing.BACKGROUND,image.getPixel(10,y));
            assertEquals(GridDrawing.BACKGROUND,image.getPixel(image.getWidth()-10,y));
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,bytes));
        Bitmap decoded=BitmapFactory.decodeByteArray(bytes.toByteArray(),0,bytes.size());
        assertEquals(image.getWidth(),decoded.getWidth());assertEquals(image.getHeight(),decoded.getHeight());
        b.eraseColor(Color.BLACK);Bitmap blank=GridDrawing.png(AsciiEngine.convert(b,RenderSettings.defaults()));
        for(int y=0;y<blank.getHeight();y+=7)for(int x=0;x<blank.getWidth();x+=7)assertEquals(GridDrawing.BACKGROUND,blank.getPixel(x,y));
        b.recycle();image.recycle();decoded.recycle();blank.recycle();
    }
    public void testSettingsPersistAndClamp(){
        SharedPreferences p=getInstrumentation().getContext().getSharedPreferences("v03-test-settings",0);
        try{
            RenderSettings s=new RenderSettings(160,5," .o@",.2f,1.3f,1.6f,true,true);s.save(p);
            RenderSettings r=RenderSettings.load(p);
            assertEquals(160,r.columns);assertEquals(5,r.style);assertEquals(" .o@",r.custom);
            assertEquals(.2f,r.brightness);assertEquals(1.6f,r.gamma);assertTrue(r.crop);assertTrue(r.invert);
            assertEquals(200,options(10000,0," .o@",0,1,false).columns);
        }finally{p.edit().clear().commit();}
    }
    public void testSharedImageProviderIsReadOnlyAndScoped() throws Exception{
        Context c=getInstrumentation().getTargetContext();File folder=new File(c.getCacheDir(),"exports");folder.mkdirs();
        File f=new File(folder,UUID.randomUUID()+".png");
        try{
            try(OutputStream out=new FileOutputStream(f)){out.write(new byte[]{1,2,3});}
            Uri uri=new Uri.Builder().scheme("content").authority(c.getPackageName()+".exports").appendPath(f.getName()).build();
            try(InputStream in=c.getContentResolver().openInputStream(uri)){assertEquals(1,in.read());}
            try(Cursor cursor=c.getContentResolver().query(uri,null,null,null,null)){
                assertNotNull(cursor);assertTrue(cursor.moveToFirst());
                assertEquals("photo-ascii.png",cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)));
                assertEquals(3,cursor.getLong(cursor.getColumnIndexOrThrow(OpenableColumns.SIZE)));
            }
            try{c.getContentResolver().openFileDescriptor(uri,"rw");fail("Writable export grant");}catch(FileNotFoundException expected){}
            Uri traversal=new Uri.Builder().scheme("content").authority(c.getPackageName()+".exports").appendPath("../source.png").build();
            try{c.getContentResolver().openInputStream(traversal);fail("Unscoped path");}catch(FileNotFoundException expected){}
        }finally{f.delete();}
    }
}
