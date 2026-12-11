package com.seanshaffer.phototoascii;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import android.animation.ValueAnimator;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int PICK=10,SAVE=11;
    static final int BG=0xff101410,PANEL=GridDrawing.BACKGROUND,INK=GridDrawing.FOREGROUND,MUTED=0xff92a28b,ACCENT=0xffb5dd84;
    LinearLayout root,controls,exports,editor;
    ScrollView editorScroll;
    TextView status,hint,densityLabel,brightnessLabel,contrastLabel,gammaLabel,detailLabel;
    Button pickButton,replay,skip,adjust,compare,pace;
    ImageView preview;
    SeekBar densityBar,brightnessBar,contrastBar,gammaBar,detailBar;
    Spinner styleSpinner;
    EditText customRamp;
    Switch cropSwitch,invertSwitch,ditherSwitch;
    Terminal terminal;
    Bitmap photo;
    AsciiEngine.Grid grid;
    RenderSettings settings;
    ValueAnimator animator;
    int revealSeconds=6;
    volatile int generation;
    boolean loading,rendering,exportBusy,binding,compareOriginal,touchClick;
    Future<?> renderTask;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Handler main=new Handler(Looper.getMainLooper());
    final Runnable previewChange=()->convert(false);

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        settings=RenderSettings.load(getPreferences(0));
        if(!getPreferences(0).getBoolean("typingPaceInitialized",false)){
            int old=getPreferences(0).getInt("pace",6);
            getPreferences(0).edit().putInt("pace",old==10?6:old).putBoolean("typingPaceInitialized",true).apply();
        }
        revealSeconds=getPreferences(0).getInt("pace",6);
        if(revealSeconds!=6&&revealSeconds!=10&&revealSeconds!=16)revealSeconds=6;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,in)->{
            root.setPadding(dp(14),in.getSystemWindowInsetTop()+dp(8),dp(14),in.getSystemWindowInsetBottom()+dp(8));return in;
        });
        setContentView(root);
        root.addView(label("PHOTO / ASCII",20,ACCENT));
        hint=label("One photo. A few thousand characters.",12,MUTED);root.addView(hint);
        LinearLayout top=row();root.addView(top);
        pickButton=button("Choose photo",this::pick);top.addView(pickButton,new LinearLayout.LayoutParams(0,dp(48),1));
        replay=button("Replay",this::animate);top.addView(replay);
        skip=button("Skip",this::finishReveal);top.addView(skip);
        terminal=new Terminal();root.addView(terminal,new LinearLayout.LayoutParams(-1,0,1));
        status=label("READY / LOCAL ONLY",11,MUTED);status.setPadding(0,dp(6),0,dp(6));root.addView(status);
        buildEditor();
        controls=row();root.addView(controls);
        preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        preview.setContentDescription("Original photo thumbnail");controls.addView(preview,new LinearLayout.LayoutParams(dp(42),dp(44)));
        adjust=button("Adjust",this::toggleEditor);controls.addView(adjust,new LinearLayout.LayoutParams(0,dp(48),1));
        compare=button("Hold original",()->{if(!touchClick)setComparison(!compareOriginal);});
        compare.setOnTouchListener((v,event)->{
            if(!compare.isEnabled())return false;
            switch(event.getActionMasked()){
                case android.view.MotionEvent.ACTION_DOWN: finishReveal();setComparison(true);v.setPressed(true);return true;
                case android.view.MotionEvent.ACTION_UP:
                    setComparison(false);v.setPressed(false);touchClick=true;v.performClick();touchClick=false;return true;
                case android.view.MotionEvent.ACTION_CANCEL:setComparison(false);v.setPressed(false);return true;
                default:return true;
            }
        });
        compare.setContentDescription("Hold to compare the original photo. Accessibility click toggles comparison.");
        controls.addView(compare,new LinearLayout.LayoutParams(0,dp(48),1.4f));
        pace=button("Pace: "+revealSeconds+"s",this::choosePace);controls.addView(pace,new LinearLayout.LayoutParams(0,dp(48),1));
        exports=row();root.addView(exports);
        exports.addView(button("Copy",this::copyText),new LinearLayout.LayoutParams(0,dp(48),1));
        exports.addView(button("Save",()->chooseExport(false)),new LinearLayout.LayoutParams(0,dp(48),1));
        exports.addView(button("Share",()->chooseExport(true)),new LinearLayout.LayoutParams(0,dp(48),1));
        bindEditor();
        editorScroll.setVisibility(state!=null&&state.getBoolean("editor")?View.VISIBLE:View.GONE);
        adjust.setText(editorScroll.getVisibility()==View.VISIBLE?"Done":"Adjust");
        updateActions();
        File cached=new File(getFilesDir(),"source.png");
        if(cached.exists()){
            loading=true;updateActions();
            worker.execute(()->{
                Bitmap b=BitmapFactory.decodeFile(cached.getPath());
                post(()->{loading=false;if(b!=null){photo=b;preview.setImageBitmap(b);convert(false);}else updateActions();});
            });
        }
    }
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String text,int size,int color){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);v.setTypeface(Typeface.MONOSPACE);return v;}
    Button button(String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setTextSize(12);b.setAllCaps(false);b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{INK,0xff63715e}));
        b.setBackgroundTintList(ColorStateList.valueOf(0xff273024));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(7),0,dp(7),0);b.setOnClickListener(v->action.run());return b;
    }
    SeekBar slider(String description,int max){
        SeekBar b=new SeekBar(this);b.setMax(max);b.setContentDescription(description);
        b.setProgressTintList(ColorStateList.valueOf(ACCENT));b.setThumbTintList(ColorStateList.valueOf(ACCENT));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user)editorChanged();}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){editorChanged();}
        });
        editor.addView(b,new LinearLayout.LayoutParams(-1,dp(40)));return b;
    }
    void buildEditor(){
        editorScroll=new ScrollView(this);editor=column();editor.setPadding(dp(10),dp(4),dp(10),dp(4));editor.setBackgroundColor(PANEL);
        editorScroll.addView(editor);root.addView(editorScroll,new LinearLayout.LayoutParams(-1,
            Math.min(dp(250),getResources().getDisplayMetrics().heightPixels/3)));
        LinearLayout heading=row();heading.addView(label("RENDER SETTINGS",12,ACCENT),new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(button("Recover detail",this::recoverDetail));
        heading.addView(button("Reset",()->{settings=RenderSettings.defaults();settings.save(getPreferences(0));bindEditor();convert(false);}));
        editor.addView(heading);
        densityLabel=label("",12,INK);editor.addView(densityLabel);densityBar=slider("Column density",180);
        editor.addView(label("Character set",12,INK));styleSpinner=new Spinner(this);
        styleSpinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,RenderSettings.NAMES));
        editor.addView(styleSpinner,new LinearLayout.LayoutParams(-1,dp(48)));
        styleSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){if(!binding&&pos!=settings.style)editorChanged();}
            public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
        customRamp=new EditText(this);customRamp.setSingleLine(true);customRamp.setTextColor(INK);customRamp.setTypeface(Typeface.MONOSPACE);
        customRamp.setTextSize(14);customRamp.setHint("Dark to light; leading space is kept");customRamp.setHintTextColor(MUTED);
        customRamp.setContentDescription("Custom ramp, dark to light");customRamp.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        customRamp.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.addView(customRamp,new LinearLayout.LayoutParams(-1,dp(48)));
        customRamp.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(!binding&&styleSpinner.getSelectedItemPosition()==5)editorChanged();}
            public void afterTextChanged(Editable e){}
        });
        detailLabel=label("",12,INK);editor.addView(detailLabel);detailBar=slider("Shadow detail",100);
        ditherSwitch=new Switch(this);ditherSwitch.setText("Smooth shading");ditherSwitch.setTextColor(INK);
        editor.addView(ditherSwitch,new LinearLayout.LayoutParams(-1,dp(48)));
        ditherSwitch.setOnCheckedChangeListener((b,c)->{if(!binding)editorChanged();});
        brightnessLabel=label("",12,INK);editor.addView(brightnessLabel);brightnessBar=slider("Brightness",100);
        contrastLabel=label("",12,INK);editor.addView(contrastLabel);contrastBar=slider("Contrast",150);
        gammaLabel=label("",12,INK);editor.addView(gammaLabel);gammaBar=slider("Gamma",150);
        cropSwitch=new Switch(this);cropSwitch.setText("Center-square crop");cropSwitch.setTextColor(INK);editor.addView(cropSwitch,new LinearLayout.LayoutParams(-1,dp(48)));
        invertSwitch=new Switch(this);invertSwitch.setText("Invert tones");invertSwitch.setTextColor(INK);editor.addView(invertSwitch,new LinearLayout.LayoutParams(-1,dp(48)));
        cropSwitch.setOnCheckedChangeListener((b,c)->{if(!binding)editorChanged();});
        invertSwitch.setOnCheckedChangeListener((b,c)->{if(!binding)editorChanged();});
    }
    void bindEditor(){
        binding=true;
        densityBar.setProgress(settings.columns-20);styleSpinner.setSelection(settings.style);
        customRamp.setText(settings.custom);customRamp.setVisibility(settings.style==5?View.VISIBLE:View.GONE);customRamp.setError(null);
        brightnessBar.setProgress(Math.round(settings.brightness*100)+50);
        contrastBar.setProgress(Math.round((settings.contrast-.5f)*100));
        gammaBar.setProgress(Math.round((settings.gamma-.5f)*100));
        detailBar.setProgress(Math.round(settings.detail*100));ditherSwitch.setChecked(settings.dither);
        cropSwitch.setChecked(settings.crop);invertSwitch.setChecked(settings.invert);
        updateEditorLabels();binding=false;
    }
    void updateEditorLabels(){
        detailLabel.setText("Shadow detail / "+detailBar.getProgress()+"%");
        densityLabel.setText("Density / "+(densityBar.getProgress()+20)+" columns");
        brightnessLabel.setText("Brightness / "+(brightnessBar.getProgress()-50));
        contrastLabel.setText(String.format(Locale.ROOT,"Contrast / %.2f",.5f+contrastBar.getProgress()/100f));
        gammaLabel.setText(String.format(Locale.ROOT,"Gamma / %.2f",.5f+gammaBar.getProgress()/100f));
    }
    void editorChanged(){
        if(binding||photo==null||loading)return;
        int style=styleSpinner.getSelectedItemPosition();
        customRamp.setVisibility(style==5?View.VISIBLE:View.GONE);
        String ramp=customRamp.getText().toString();
        if(style==5&&!RenderSettings.validRamp(ramp)){
            customRamp.setError("Use 2-48 printable ASCII characters, including at least two different characters.");
            return;
        }
        customRamp.setError(null);updateEditorLabels();
        settings=new RenderSettings(densityBar.getProgress()+20,style,ramp,(brightnessBar.getProgress()-50)/100f,
            .5f+contrastBar.getProgress()/100f,.5f+gammaBar.getProgress()/100f,cropSwitch.isChecked(),invertSwitch.isChecked(),detailBar.getProgress()/100f,ditherSwitch.isChecked());
        settings.save(getPreferences(0));generation++;finishReveal();rendering=true;updateActions();
        main.removeCallbacks(previewChange);main.postDelayed(previewChange,150);
    }
    void recoverDetail(){
        settings=new RenderSettings(settings.columns,1,settings.custom,0,1,1,settings.crop,settings.invert,.85f,true);
        settings.save(getPreferences(0));bindEditor();convert(false);
        toast("Fine characters and shadow detail restored");
    }
    void toggleEditor(){
        editorScroll.setVisibility(editorScroll.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
        adjust.setText(editorScroll.getVisibility()==View.VISIBLE?"Done":"Adjust");
        if(editorScroll.getVisibility()==View.GONE){
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(customRamp.getWindowToken(),0);
        }
    }
    void setComparison(boolean value){
        compareOriginal=value;compare.setText(value?"Show ASCII":"Hold original");terminal.invalidate();
    }
    void updateActions(){
        if(replay==null||exports==null)return;
        boolean ready=grid!=null&&!loading&&!rendering;
        pickButton.setEnabled(!loading&&!exportBusy);replay.setEnabled(ready);skip.setEnabled(ready&&animator!=null&&animator.isRunning());
        controls.setVisibility(photo==null?View.GONE:View.VISIBLE);
        compare.setEnabled(ready);adjust.setEnabled(photo!=null&&!loading);
        for(int i=0;i<exports.getChildCount();i++)exports.getChildAt(i).setEnabled(ready&&!exportBusy);
    }
    void post(Runnable r){main.post(()->{if(!isDestroyed())r.run();});}
    void pick(){main.removeCallbacks(previewChange);finishReveal();startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);}
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==SAVE){if(result==RESULT_OK&&data!=null&&data.getData()!=null)writePickedExport(data.getData());return;}
        if(req!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        loading=true;generation++;main.removeCallbacks(previewChange);finishReveal();compareOriginal=false;updateActions();status.setText("READING PHOTO...");
        Uri uri=data.getData();
        worker.execute(()->{
            try{
                Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,s)->{
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1,1600f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                });
                File temp=new File(getFilesDir(),"source.tmp");
                try(OutputStream out=new FileOutputStream(temp)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}
                if(!temp.renameTo(new File(getFilesDir(),"source.png")))throw new IOException();
                post(()->{loading=false;photo=b;preview.setImageBitmap(b);grid=null;terminal.setGrid(null);convert(true);});
            }catch(Exception|OutOfMemoryError e){post(()->{loading=false;updateActions();status.setText("COULD NOT READ PHOTO / choose another");});}
        });
    }
    void convert(boolean animateResult){
        if(photo==null||loading)return;
        main.removeCallbacks(previewChange);finishReveal();compareOriginal=false;compare.setText("Hold original");
        rendering=true;updateActions();status.setText("SAMPLING TONES...");
        final int id=++generation;final Bitmap b=photo;final RenderSettings options=settings;
        if(renderTask!=null)renderTask.cancel(false);
        renderTask=worker.submit(()->{
            if(id!=generation)return;
            try{
                AsciiEngine.Grid g=AsciiEngine.convert(b,options);
                post(()->{
                    if(id!=generation)return;
                    grid=g;rendering=false;terminal.setGrid(g);hint.setText("On-device / "+g.cols+" columns / "+RenderSettings.NAMES[g.settings.style]);
                    updateActions();if(animateResult)animate();else finishReveal();
                });
            }catch(Exception|OutOfMemoryError e){post(()->{if(id==generation){rendering=false;updateActions();status.setText("CONVERSION FAILED / try lower density");}});}
        });
    }
    void animate(){
        if(grid==null||rendering||loading)return;
        if(animator!=null)animator.cancel();setComparison(false);
        skip.setEnabled(true);replay.setEnabled(false);
        float scale=1;try{scale=android.provider.Settings.Global.getFloat(getContentResolver(),android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f);}catch(SecurityException ignored){}
        long duration=scale>0?Math.max(1,Math.round(revealSeconds*1000d/scale)):0;
        animator=ValueAnimator.ofFloat(0,1);animator.setDuration(duration);animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{
            float p=(float)a.getAnimatedValue();terminal.progress=p;terminal.invalidate();
            int count=AsciiEngine.typedCount(grid,p);
            status.setText(p<1?"TYPING / LINE "+(Math.min(count/grid.cols,grid.rows-1)+1)+" OF "+grid.rows+" / "+Math.round(p*100)+"%":ready());
            if(p>=1){skip.setEnabled(false);replay.setEnabled(true);}
        });animator.start();
    }
    void choosePace(){
        int[] values={6,10,16};String[] labels={"6 seconds / brisk","10 seconds / deliberate","16 seconds / unhurried"};
        new AlertDialog.Builder(this).setTitle("Reveal pace").setSingleChoiceItems(labels,revealSeconds==6?0:revealSeconds==10?1:2,(d,which)->{
            revealSeconds=values[which];pace.setText("Pace: "+revealSeconds+"s");getPreferences(0).edit().putInt("pace",revealSeconds).apply();
            d.dismiss();if(animator!=null&&animator.isRunning())animate();
        }).setNegativeButton("Cancel",null).show();
    }
    String ready(){return "READY / "+grid.cols+" x "+grid.rows+" / "+grid.ramp.length()+" TONES";}
    void finishReveal(){
        if(grid==null)return;if(animator!=null)animator.cancel();terminal.progress=1;terminal.invalidate();status.setText(ready());skip.setEnabled(false);replay.setEnabled(!rendering&&!loading);
    }
    void copyText(){
        ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ASCII image",grid.text()));toast("ASCII text copied");
    }
    void chooseExport(boolean share){
        new AlertDialog.Builder(this).setTitle(share?"Share result":"Save result").setItems(new String[]{"Text (.txt)","Image (.png)"},(d,which)->{
            if(grid==null)return;finishReveal();
            if(share&&which==0){startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,grid.text()),"Share ASCII text"));return;}
            prepareExport(grid,which==1,share);
        }).show();
    }
    void prepareExport(AsciiEngine.Grid snapshot,boolean png,boolean share){
        exportBusy=true;updateActions();status.setText("PREPARING "+(png?"PNG":"TEXT")+"...");
        worker.execute(()->{
            try{
                File file;
                if(share){
                    File folder=new File(getCacheDir(),"exports");if(!folder.exists()&&!folder.mkdirs())throw new IOException();
                    File[] old=folder.listFiles(f->f.getName().matches("[0-9a-f-]{36}\\.png"));
                    if(old!=null){Arrays.sort(old,(a,b)->Long.compare(b.lastModified(),a.lastModified()));for(int i=7;i<old.length;i++)old[i].delete();}
                    file=new File(folder,UUID.randomUUID()+".png");
                }else file=new File(getCacheDir(),png?"pending.png":"pending.txt");
                try(OutputStream out=new FileOutputStream(file)){
                    if(png){Bitmap bitmap=GridDrawing.png(snapshot);try{if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}finally{bitmap.recycle();}}
                    else out.write(snapshot.text().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                post(()->{
                    exportBusy=false;updateActions();if(grid!=null)status.setText(ready());
                    if(share){
                        Uri uri=new Uri.Builder().scheme("content").authority(getPackageName()+".exports").appendPath(file.getName()).build();
                        Intent intent=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
                             .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        intent.setClipData(ClipData.newRawUri("ASCII image",uri));
                        startActivity(Intent.createChooser(intent,"Share ASCII image"));
                    }else{
                        getPreferences(0).edit().putString("pendingExport",file.getName()).apply();
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(png?"image/png":"text/plain")
                            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,png?"photo-ascii.png":"photo-ascii.txt"),SAVE);
                    }
                });
            }catch(Exception|OutOfMemoryError e){post(()->{exportBusy=false;updateActions();toast("Could not prepare export. Try a lower density.");if(grid!=null)status.setText(ready());});}
        });
    }
    void writePickedExport(Uri uri){
        String name=getPreferences(0).getString("pendingExport","");
        if(!name.equals("pending.png")&&!name.equals("pending.txt")){toast("Export expired. Save again.");return;}
        exportBusy=true;updateActions();
        worker.execute(()->{
            try(InputStream in=new FileInputStream(new File(getCacheDir(),name));OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();byte[] buffer=new byte[16384];int count;
                while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
                post(()->toast("Result saved"));
            }catch(Exception e){post(()->toast("Could not save. Choose another location."));}
            finally{post(()->{exportBusy=false;updateActions();});}
        });
    }
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override protected void onPause(){super.onPause();finishReveal();compareOriginal=false;if(compare!=null)compare.setText("Hold original");}
    @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("editor",editorScroll.getVisibility()==View.VISIBLE);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){generation++;main.removeCallbacksAndMessages(null);if(animator!=null)animator.cancel();worker.shutdownNow();super.onDestroy();}

    class Terminal extends View {
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        AsciiEngine.Grid g;float progress=1;
        GridDrawing.Layout layout;
        final TypingDrawing typing=new TypingDrawing();
        Terminal(){super(MainActivity.this);setContentDescription("ASCII image terminal");}
        void setGrid(AsciiEngine.Grid value){g=value;layout=null;invalidate();}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){layout=null;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);c.drawColor(PANEL);
            if(g==null){paint.setTypeface(Typeface.MONOSPACE);paint.setTextSize(dp(13));paint.setColor(MUTED);c.drawText("> choose a photo to begin",dp(12),getHeight()/2f,paint);return;}
            if(layout==null)layout=GridDrawing.layout(g,getWidth(),getHeight(),dp(8),paint);
            if(compareOriginal&&photo!=null){typing.original(c,photo,g,layout,paint);return;}
            typing.draw(c,photo,g,layout,paint,AsciiEngine.typedCount(g,progress),progress<1);
            if(progress<1){paint.setColor(ACCENT);c.drawRect(0,getHeight()-dp(2),getWidth()*progress,getHeight(),paint);}
        }
    }
}
