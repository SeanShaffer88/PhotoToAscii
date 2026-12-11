package com.seanshaffer.phototoascii;

import android.graphics.Bitmap;

/** Final text is computed once; typing reveals it strictly in reading order. */
public final class AsciiEngine {
    public static final String RAMP=" .:-=+*#%@";
    public static final class Grid {
        public final int cols,rows;
        public final char[] cells;
        public final RenderSettings settings;
        public final String ramp;
        Grid(int cols,int rows,char[] cells,RenderSettings settings){
            this.cols=cols;this.rows=rows;this.cells=cells;this.settings=settings;ramp=settings.ramp();
        }
        public String text(){
            StringBuilder b=new StringBuilder((cols+1)*rows);
            for(int y=0;y<rows;y++){b.append(cells,y*cols,cols);if(y<rows-1)b.append('\n');}
            return b.toString();
        }
    }
    public static Grid convert(Bitmap source,boolean crop,float contrast){
        return convert(source,new RenderSettings(80,0,RAMP,0,contrast,1,crop,false));
    }
    public static Grid convert(Bitmap source,RenderSettings options){
        int w=source.getWidth(),h=source.getHeight(),side=Math.min(w,h);
        Bitmap region=options.crop?Bitmap.createBitmap(source,(w-side)/2,(h-side)/2,side,side):source;
        int cols=Math.max(1,Math.min(options.columns,Math.round(400f*region.getWidth()/region.getHeight())));
        int rows=Math.max(1,Math.min(200,Math.round(cols*(float)region.getHeight()/region.getWidth()/2f)));
        Bitmap small=Bitmap.createScaledBitmap(region,cols,rows,true);
        char[] out=new char[cols*rows];String ramp=options.ramp();
        float[] tones=new float[out.length],lifted=new float[out.length];
        for(int i=0;i<tones.length;i++){
            int rgb=small.getPixel(i%cols,i/cols);
            float v=(.2126f*((rgb>>16)&255)+.7152f*((rgb>>8)&255)+.0722f*(rgb&255))*((rgb>>>24)/255f)/255f;
            tones[i]=v;
            // Endpoints remain exact; the toe distributes more of the ramp to shadows.
            float shadow=(float)(Math.log1p(12*v)/Math.log(13));
            lifted[i]=v+options.detail*(shadow-v);
        }
        float[] currentError=new float[cols+2],nextError=new float[cols+2];
        int levels=ramp.length()-1;
        for(int y=0;y<rows;y++){
            for(int x=0;x<cols;x++){
                int i=y*cols+x;float v=lifted[i];
                if(options.detail>0&&tones[i]>0&&tones[i]<1){
                    // A bounded edge-aware neighbourhood reveals folds without crossing
                    // a dark-subject/bright-background boundary.
                    float sum=0,weight=0;
                    for(int yy=Math.max(0,y-2);yy<=Math.min(rows-1,y+2);yy++){
                        for(int xx=Math.max(0,x-2);xx<=Math.min(cols-1,x+2);xx++){
                            float neighbour=lifted[yy*cols+xx],delta=Math.abs(neighbour-v);
                            if(delta<.16f){float wgt=1-delta/.16f;sum+=neighbour*wgt;weight+=wgt;}
                        }
                    }
                    if(weight>0)v=clamp(v+options.detail*.6f*(v-sum/weight));
                }
                v=clamp((v-.5f)*options.contrast+.5f);
                v=clamp(v+options.brightness);
                v=(float)Math.pow(v,1f/options.gamma);if(options.invert)v=1-v;
                boolean endpoint=v<=0||v>=1;
                float target=clamp(v+(options.dither&&!endpoint?currentError[x+1]:0));
                int tone=Math.round(target*levels);out[i]=ramp.charAt(tone);
                if(options.dither&&!endpoint){
                    float error=target-tone/(float)levels;
                    currentError[x+2]+=error*7/16;
                    nextError[x]+=error*3/16;nextError[x+1]+=error*5/16;nextError[x+2]+=error/16;
                }
            }
            float[] swap=currentError;currentError=nextError;nextError=swap;java.util.Arrays.fill(nextError,0);
        }
        if(small!=region)small.recycle();if(region!=source)region.recycle();
        return new Grid(cols,rows,out,options);
    }
    private static float clamp(float v){return Math.max(0,Math.min(1,v));}
    public static int typedCount(Grid grid,float progress){
        if(Float.isNaN(progress)||progress<=0)return 0;
        if(progress>=1)return grid.cells.length;
        return (int)(progress*grid.cells.length);
    }
}
