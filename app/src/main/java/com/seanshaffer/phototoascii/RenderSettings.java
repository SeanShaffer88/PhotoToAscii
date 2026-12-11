package com.seanshaffer.phototoascii;

import android.content.SharedPreferences;

/** Immutable conversion settings; custom ramps are single-cell printable ASCII. */
public final class RenderSettings {
    public static final String[] NAMES={"Classic","Fine","Minimal","Binary","Dots","Custom"};
    public static final String[] RAMPS={AsciiEngine.RAMP," .,:;irsXA253hMHGS#9B&@"," .oO@"," 01"," .:*#@"};
    public final int columns,style;
    public final float brightness,contrast,gamma,detail;
    public final boolean crop,invert,dither;
    public final String custom;
    public RenderSettings(int columns,int style,String custom,float brightness,float contrast,float gamma,boolean crop,boolean invert){
        this(columns,style,custom,brightness,contrast,gamma,crop,invert,.7f,true);
    }
    public RenderSettings(int columns,int style,String custom,float brightness,float contrast,float gamma,boolean crop,boolean invert,float detail,boolean dither){
        this.columns=Math.max(20,Math.min(200,columns));
        this.style=Math.max(0,Math.min(5,style));
        this.custom=validRamp(custom)?custom:AsciiEngine.RAMP;
        this.brightness=clamp(brightness,-.5f,.5f);
        this.contrast=clamp(contrast,.5f,2f);
        this.gamma=clamp(gamma,.5f,2f);
        this.crop=crop;this.invert=invert;this.detail=clamp(detail,0,1);this.dither=dither;
    }
    static float clamp(float value,float low,float high){return Float.isFinite(value)?Math.max(low,Math.min(high,value)):low;}
    public static RenderSettings defaults(){return new RenderSettings(80,0,AsciiEngine.RAMP,0,1,1,false,false);}
    public String ramp(){return style==5?custom:RAMPS[style];}
    public static boolean validRamp(String s){
        if(s==null||s.length()<2||s.length()>48)return false;
        boolean different=false;
        for(int i=0;i<s.length();i++){if(s.charAt(i)<32||s.charAt(i)>126)return false;if(s.charAt(i)!=s.charAt(0))different=true;}
        return different;
    }
    public static RenderSettings load(SharedPreferences p){
        return new RenderSettings(p.getInt("columns",80),p.getInt("style",0),p.getString("custom",AsciiEngine.RAMP),
            p.getFloat("brightness",0),p.getFloat("contrast",1),p.getFloat("gamma",1),p.getBoolean("square",false),p.getBoolean("invert",false),p.getFloat("detail",.7f),p.getBoolean("dither",true));
    }
    public void save(SharedPreferences p){
        p.edit().putInt("columns",columns).putInt("style",style).putString("custom",custom)
            .putFloat("brightness",brightness).putFloat("contrast",contrast).putFloat("gamma",gamma)
            .putBoolean("square",crop).putBoolean("invert",invert).putFloat("detail",detail).putBoolean("dither",dither).apply();
    }
}
