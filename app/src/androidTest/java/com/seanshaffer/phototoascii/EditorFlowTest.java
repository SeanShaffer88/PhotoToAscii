package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.content.*;
import android.view.MotionEvent;
import android.os.SystemClock;

public class EditorFlowTest extends InstrumentationTestCase {
    MainActivity open() throws Exception{
        MainActivity a=(MainActivity)getInstrumentation().startActivitySync(new Intent(getInstrumentation().getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(1200);getInstrumentation().waitForIdleSync();assertNotNull(a.grid);return a;
    }
    public void testRapidEditsAndComparisonRelease() throws Exception{
        MainActivity a=open();RenderSettings original=a.settings;
        try{
            getInstrumentation().runOnMainSync(()->{
                a.settings=new RenderSettings(120,2," .o@",.1f,1.2f,1.3f,false,true);a.bindEditor();a.editorChanged();
                a.densityBar.setProgress(140);a.editorChanged();
                a.densityBar.setProgress(80);a.editorChanged();
            });
            Thread.sleep(1300);getInstrumentation().waitForIdleSync();
            getInstrumentation().runOnMainSync(()->{
                assertEquals(100,a.grid.cols);assertEquals(2,a.grid.settings.style);assertTrue(a.grid.settings.invert);
                assertEquals(1f,a.terminal.progress);assertFalse(a.animator!=null&&a.animator.isRunning());
                long time=SystemClock.uptimeMillis();
                MotionEvent down=MotionEvent.obtain(time,time,MotionEvent.ACTION_DOWN,5,5,0);
                MotionEvent cancel=MotionEvent.obtain(time,time+1,MotionEvent.ACTION_CANCEL,5,5,0);
                a.compare.dispatchTouchEvent(down);assertTrue(a.compareOriginal);
                a.compare.dispatchTouchEvent(cancel);assertFalse(a.compareOriginal);down.recycle();cancel.recycle();
                a.compare.performClick();assertTrue(a.compareOriginal);
                a.compare.performClick();assertFalse(a.compareOriginal);
                assertEquals(a.settings.columns,RenderSettings.load(a.getPreferences(0)).columns);
            });
        }finally{getInstrumentation().runOnMainSync(()->{original.save(a.getPreferences(0));a.finish();});}
    }
    public void testInvalidCustomRampKeepsLastValidResult() throws Exception{
        MainActivity a=open();RenderSettings original=a.settings;
        try{
            getInstrumentation().runOnMainSync(()->{
                a.settings=new RenderSettings(80,5," .o@",0,1,1,false,false);a.bindEditor();a.editorChanged();
            });
            Thread.sleep(1000);getInstrumentation().waitForIdleSync();
            final String valid=a.grid.text();
            getInstrumentation().runOnMainSync(()->a.customRamp.setText("xx"));
            Thread.sleep(350);
            getInstrumentation().runOnMainSync(()->{
                assertNotNull(a.customRamp.getError());assertEquals(valid,a.grid.text());
                assertEquals(" .o@",a.settings.ramp());
            });
        }finally{getInstrumentation().runOnMainSync(()->{original.save(a.getPreferences(0));a.finish();});}
    }

    public void testRecoveryPresetRestoresShadowsWithoutChangingPhotoOrPace() throws Exception{
        MainActivity a=open();RenderSettings original=a.settings;int pace=a.revealSeconds;android.graphics.Bitmap photo=a.photo;
        try{
            getInstrumentation().runOnMainSync(()->{
                a.settings=new RenderSettings(188,0,AsciiEngine.RAMP,-.28f,1.34f,1.66f,true,true,.2f,false);
                a.bindEditor();a.recoverDetail();
                assertSame(photo,a.photo);assertEquals(pace,a.revealSeconds);
                assertEquals(188,a.settings.columns);assertTrue(a.settings.crop);assertTrue(a.settings.invert);
                assertEquals(1,a.settings.style);assertEquals(0f,a.settings.brightness);
                assertEquals(1f,a.settings.contrast);assertEquals(1f,a.settings.gamma);
                assertEquals(.85f,a.settings.detail);assertTrue(a.settings.dither);
            });
            Thread.sleep(1200);
            getInstrumentation().runOnMainSync(()->{
                assertEquals(.85f,a.grid.settings.detail);assertEquals(1f,a.terminal.progress);
            });
        }finally{getInstrumentation().runOnMainSync(()->{original.save(a.getPreferences(0));a.finish();});}
    }
}
