package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.graphics.*;
import android.content.SharedPreferences;
import java.io.*;

public class DetailTest extends InstrumentationTestCase {
    RenderSettings settings(float detail,boolean dither){return new RenderSettings(80,0,AsciiEngine.RAMP,0,1,1,false,false,detail,dither);}
    float regionMean(AsciiEngine.Grid g,int x0,int x1){
        float sum=0;int count=0;
        for(int y=0;y<g.rows;y++)for(int x=x0;x<x1;x++){sum+=g.ramp.indexOf(g.cells[y*g.cols+x]);count++;}
        return sum/count;
    }
    public void testDarkFoldsSeparateInsteadOfClippingToOneCharacter() throws Exception {
        Bitmap b=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);
        for(int y=0;y<40;y++)for(int x=0;x<80;x++){
            int value=x<40?6:12;b.setPixel(x,y,Color.rgb(value,value,value));
        }
        AsciiEngine.Grid old=AsciiEngine.convert(b,settings(0,false));
        AsciiEngine.Grid improved=AsciiEngine.convert(b,settings(.85f,true));
        float oldDifference=regionMean(old,45,75)-regionMean(old,5,35);
        float newDifference=regionMean(improved,45,75)-regionMean(improved,5,35);
        assertEquals(0f,oldDifference);
        assertTrue("Distinct dark source tones must retain a visible tonal difference",newDifference>.25f);
        assertEquals(old.cols,improved.cols);assertEquals(old.rows,improved.rows);
        b.recycle();
        if("true".equals(((android.test.InstrumentationTestRunner)getInstrumentation()).getArguments().getString("snapshotCachedPhoto"))){
            snapshotCachedPhoto();
        }
    }
    void snapshotCachedPhoto() throws Exception {
        android.content.Context c=getInstrumentation().getTargetContext();
        Bitmap photo=BitmapFactory.decodeFile(new File(c.getFilesDir(),"source.png").getPath());
        assertNotNull(photo);
        RenderSettings[] settings={
            new RenderSettings(188,0,AsciiEngine.RAMP,-.28f,1.34f,1.66f,false,false,0,false),
            new RenderSettings(188,0,AsciiEngine.RAMP,0,1,1,false,false,0,false),
            new RenderSettings(188,0,AsciiEngine.RAMP,0,1,1,false,false,.7f,true),
            new RenderSettings(188,1,AsciiEngine.RAMP,0,1,1,false,false,.85f,true)
        };
        String[] names={"recorded-old","old-neutral","new-neutral","recovered"};
        for(int i=0;i<settings.length;i++){
            Bitmap image=GridDrawing.png(AsciiEngine.convert(photo,settings[i]));
            try(OutputStream out=new FileOutputStream(new File(c.getCacheDir(),names[i]+".png"))){
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
            }finally{image.recycle();}
        }
        photo.recycle();
    }
    public void testDitherRepresentsInBetweenShadesWithoutChangingEndpoints(){
        Bitmap b=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.rgb(6,6,6));
        AsciiEngine.Grid g=AsciiEngine.convert(b,settings(0,true));
        float mean=regionMean(g,0,g.cols);
        assertEquals(6/255f*9,mean,.04f);
        for(int value:new int[]{0,255}){
            b.eraseColor(Color.rgb(value,value,value));g=AsciiEngine.convert(b,settings(1,true));
            char expected=value==0?' ':'@';for(char c:g.cells)assertEquals(expected,c);
        }
        b.recycle();
    }
    public void testDetailControlsPersist(){
        SharedPreferences p=getInstrumentation().getContext().getSharedPreferences("detail-test",0);
        try{
            RenderSettings s=settings(.4f,false);s.save(p);
            RenderSettings copy=RenderSettings.load(p);assertEquals(.4f,copy.detail);assertFalse(copy.dither);
            assertEquals(.7f,RenderSettings.defaults().detail);assertTrue(RenderSettings.defaults().dither);
        }finally{p.edit().clear().commit();}
    }

    public void testPortraitAndClutterRetainMoreShadowGrades() throws Exception {
        for(String name:new String[]{"portrait","clutter"}){
            Bitmap photo;
            try(InputStream in=getInstrumentation().getContext().getAssets().open(name+".png")){photo=BitmapFactory.decodeStream(in);}
            assertNotNull(photo);
            RenderSettings old=new RenderSettings(160,0,AsciiEngine.RAMP,0,1,1,false,false,0,false);
            RenderSettings enhanced=new RenderSettings(160,0,AsciiEngine.RAMP,0,1,1,false,false,.7f,true);
            AsciiEngine.Grid a=AsciiEngine.convert(photo,old),b=AsciiEngine.convert(photo,enhanced);
            assertEquals(a.cols,b.cols);assertEquals(a.rows,b.rows);
            Bitmap samples=Bitmap.createScaledBitmap(photo,a.cols,a.rows,true);
            boolean[] oldGrades=new boolean[10],newGrades=new boolean[10];int shadows=0;
            for(int i=0;i<a.cells.length;i++){
                int rgb=samples.getPixel(i%a.cols,i/a.cols);
                float v=(.2126f*((rgb>>16)&255)+.7152f*((rgb>>8)&255)+.0722f*(rgb&255))/255f;
                if(v>0&&v<.12f){oldGrades[a.ramp.indexOf(a.cells[i])]=true;newGrades[b.ramp.indexOf(b.cells[i])]=true;shadows++;}
            }
            int before=0,after=0;for(boolean used:oldGrades)if(used)before++;for(boolean used:newGrades)if(used)after++;
            assertTrue(name+" needs actual dark samples",shadows>100);
            assertTrue(name+" lost shadow discrimination",after>before);
            Bitmap image=GridDrawing.png(b);
            try(OutputStream out=new FileOutputStream(new File(getInstrumentation().getTargetContext().getCacheDir(),name+"-quality.png"))){
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
            }
            image.recycle();samples.recycle();photo.recycle();
        }
    }
}
