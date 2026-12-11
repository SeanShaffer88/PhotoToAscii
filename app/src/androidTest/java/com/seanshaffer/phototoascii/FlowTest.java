package com.seanshaffer.phototoascii;
import android.test.InstrumentationTestCase;
import android.app.Activity;
import android.content.*;
import android.view.*;
import android.widget.Button;
public class FlowTest extends InstrumentationTestCase {
    Button find(View v,String text){
        if(v instanceof Button && ((Button)v).getText().toString().equals(text))return (Button)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){Button b=find(((ViewGroup)v).getChildAt(i),text);if(b!=null)return b;}
        return null;
    }
    public void testCachedPhotoReplaySkipCopy() throws Exception {
        Context ctx=getInstrumentation().getTargetContext();
        Intent intent=new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity a=(MainActivity)getInstrumentation().startActivitySync(intent);
        try {
            Thread.sleep(1500); getInstrumentation().waitForIdleSync();
            assertNotNull("Pick a fixture through the system picker before running FlowTest",a.grid);
            getInstrumentation().runOnMainSync(()->{
                a.revealSeconds=6;a.finishReveal();find(a.root,"Replay").performClick();
                assertTrue(a.animator.isRunning());assertTrue(a.skip.isEnabled());
                find(a.root,"Skip").performClick();assertEquals(1f,a.terminal.progress);
                assertFalse(a.skip.isEnabled());assertTrue(a.replay.isEnabled());
                find(a.root,"Copy").performClick();
                ClipboardManager cb=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
                assertEquals(a.grid.text(),cb.getPrimaryClip().getItemAt(0).getText().toString());
            });
            getInstrumentation().runOnMainSync(()->find(a.root,"Replay").performClick());
            Thread.sleep(4500);
            getInstrumentation().runOnMainSync(()->{
                assertTrue("Reveal must still be in progress after the old four-second ending",a.animator.isRunning());
                assertTrue(a.terminal.progress<1);
            });
            Thread.sleep(1900);
            getInstrumentation().runOnMainSync(()->{
                assertEquals(1f,a.terminal.progress);assertEquals(a.ready(),a.status.getText().toString());
            });
        } finally { getInstrumentation().runOnMainSync(a::finish); }
    }
}
