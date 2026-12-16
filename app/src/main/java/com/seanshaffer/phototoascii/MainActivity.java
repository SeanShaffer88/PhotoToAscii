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
    int lastStatusLine=-1,lastStatusPercent=-1;
    boolean revealAnnounced;
    volatile int generation;
    boolean loading,rendering,exportBusy,binding,compareOriginal,touchClick;
    Future<?> renderTask;
    final AsciiEngine.ToneCache toneCache=new AsciiEngine.ToneCache();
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
        root.addView(label(getString(R.string.title_header),20,ACCENT));
        hint=label(getString(R.string.hint_default),12,MUTED);root.addView(hint);
        LinearLayout top=row();root.addView(top);
        pickButton=button(getString(R.string.action_choose_photo),this::pick);top.addView(pickButton,new LinearLayout.LayoutParams(0,-2,1));
        replay=button(getString(R.string.action_replay),this::animate);top.addView(replay,new LinearLayout.LayoutParams(-2,-2));
        skip=button(getString(R.string.action_skip),this::skipReveal);top.addView(skip,new LinearLayout.LayoutParams(-2,-2));
        terminal=new Terminal();root.addView(terminal,new LinearLayout.LayoutParams(-1,0,1));
        status=label(getString(R.string.status_ready_initial),11,MUTED);status.setPadding(0,dp(6),0,dp(6));
        root.addView(status,new LinearLayout.LayoutParams(-1,-2));
        buildEditor();
        controls=row();root.addView(controls);
        preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        preview.setContentDescription(getString(R.string.desc_thumbnail));controls.addView(preview,new LinearLayout.LayoutParams(dp(42),dp(44)));
        adjust=button(getString(R.string.action_adjust),this::toggleEditor);controls.addView(adjust,new LinearLayout.LayoutParams(0,-2,1));
        compare=button(getString(R.string.action_hold_original),()->{if(!touchClick)setComparison(!compareOriginal);});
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
        compare.setContentDescription(getString(R.string.desc_compare));
        updateCompareStateDescription(false);
        controls.addView(compare,new LinearLayout.LayoutParams(0,-2,1.4f));
        pace=button(getString(R.string.action_pace,revealSeconds),this::choosePace);controls.addView(pace,new LinearLayout.LayoutParams(0,-2,1));
        exports=row();root.addView(exports);
        exports.addView(button(getString(R.string.action_copy),this::copyText),new LinearLayout.LayoutParams(0,-2,1));
        exports.addView(button(getString(R.string.action_save),()->chooseExport(false)),new LinearLayout.LayoutParams(0,-2,1));
        exports.addView(button(getString(R.string.action_share),()->chooseExport(true)),new LinearLayout.LayoutParams(0,-2,1));
        bindEditor();
        editorScroll.setVisibility(state!=null&&state.getBoolean("editor")?View.VISIBLE:View.GONE);
        adjust.setText(editorScroll.getVisibility()==View.VISIBLE?R.string.action_done:R.string.action_adjust);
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
        b.setBackgroundTintList(ColorStateList.valueOf(0xff273024));
        b.setMinWidth(dp(48));b.setMinimumWidth(dp(48));
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setPadding(dp(7),dp(4),dp(7),dp(4));b.setOnClickListener(v->action.run());return b;
    }
    SeekBar slider(String description,int max){
        SeekBar b=new SeekBar(this);b.setId(View.generateViewId());b.setMax(max);b.setContentDescription(description);
        b.setMinimumHeight(dp(48));
        b.setProgressTintList(ColorStateList.valueOf(ACCENT));b.setThumbTintList(ColorStateList.valueOf(ACCENT));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user)editorChanged();}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){editorChanged();}
        });
        editor.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    Switch toggle(String text){
        Switch s=new Switch(this);s.setText(text);s.setTextColor(INK);
        s.setMinHeight(dp(48));s.setMinimumHeight(dp(48));
        s.setPadding(0,dp(4),0,dp(4));
        editor.addView(s,new LinearLayout.LayoutParams(-1,-2));
        return s;
    }
    void buildEditor(){
        editorScroll=new ScrollView(this);editor=column();editor.setPadding(dp(10),dp(4),dp(10),dp(4));editor.setBackgroundColor(PANEL);
        editorScroll.addView(editor);root.addView(editorScroll,new LinearLayout.LayoutParams(-1,
            Math.min(dp(250),getResources().getDisplayMetrics().heightPixels/3)));
        editor.addView(label(getString(R.string.editor_heading),12,ACCENT));
        LinearLayout headingActions=row();
        headingActions.addView(button(getString(R.string.action_recover_detail),this::recoverDetail),new LinearLayout.LayoutParams(0,-2,1));
        headingActions.addView(button(getString(R.string.action_reset),()->{settings=RenderSettings.defaults();settings.save(getPreferences(0));bindEditor();convert(false);}),new LinearLayout.LayoutParams(0,-2,1));
        editor.addView(headingActions);
        densityLabel=label("",12,INK);editor.addView(densityLabel);densityBar=slider(getString(R.string.desc_density),180);
        densityLabel.setLabelFor(densityBar.getId());
        TextView styleLabel=label(getString(R.string.label_character_set),12,INK);editor.addView(styleLabel);
        styleSpinner=new Spinner(this);styleSpinner.setId(View.generateViewId());
        styleSpinner.setContentDescription(getString(R.string.label_character_set));
        styleSpinner.setMinimumHeight(dp(48));
        styleLabel.setLabelFor(styleSpinner.getId());
        styleSpinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,RenderSettings.NAMES));
        editor.addView(styleSpinner,new LinearLayout.LayoutParams(-1,-2));
        styleSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){if(!binding&&pos!=settings.style)editorChanged();}
            public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
        customRamp=new EditText(this);customRamp.setSingleLine(true);customRamp.setTextColor(INK);customRamp.setTypeface(Typeface.MONOSPACE);
        customRamp.setTextSize(14);customRamp.setHint(R.string.hint_custom_ramp);customRamp.setHintTextColor(MUTED);
        customRamp.setContentDescription(getString(R.string.desc_custom_ramp));customRamp.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        customRamp.setMinHeight(dp(48));customRamp.setMinimumHeight(dp(48));
        customRamp.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.addView(customRamp,new LinearLayout.LayoutParams(-1,-2));
        customRamp.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(!binding&&styleSpinner.getSelectedItemPosition()==5)editorChanged();}
            public void afterTextChanged(Editable e){}
        });
        detailLabel=label("",12,INK);editor.addView(detailLabel);detailBar=slider(getString(R.string.desc_shadow_detail),100);
        detailLabel.setLabelFor(detailBar.getId());
        ditherSwitch=toggle(getString(R.string.label_smooth_shading));
        ditherSwitch.setOnCheckedChangeListener((b,c)->{if(!binding)editorChanged();});
        brightnessLabel=label("",12,INK);editor.addView(brightnessLabel);brightnessBar=slider(getString(R.string.desc_brightness),100);
        brightnessLabel.setLabelFor(brightnessBar.getId());
        contrastLabel=label("",12,INK);editor.addView(contrastLabel);contrastBar=slider(getString(R.string.desc_contrast),150);
        contrastLabel.setLabelFor(contrastBar.getId());
        gammaLabel=label("",12,INK);editor.addView(gammaLabel);gammaBar=slider(getString(R.string.desc_gamma),150);
        gammaLabel.setLabelFor(gammaBar.getId());
        cropSwitch=toggle(getString(R.string.label_crop));
        invertSwitch=toggle(getString(R.string.label_invert));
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
        detailLabel.setText(getString(R.string.label_shadow_detail,detailBar.getProgress()));
        densityLabel.setText(getString(R.string.label_density,densityBar.getProgress()+20));
        brightnessLabel.setText(getString(R.string.label_brightness,brightnessBar.getProgress()-50));
        contrastLabel.setText(getString(R.string.label_contrast,.5f+contrastBar.getProgress()/100f));
        gammaLabel.setText(getString(R.string.label_gamma,.5f+gammaBar.getProgress()/100f));
    }
    void editorChanged(){
        if(binding||photo==null||loading)return;
        int style=styleSpinner.getSelectedItemPosition();
        customRamp.setVisibility(style==5?View.VISIBLE:View.GONE);
        String ramp=customRamp.getText().toString();
        if(style==5&&!RenderSettings.validRamp(ramp)){
            customRamp.setError(getString(R.string.error_invalid_ramp));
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
        toast(getString(R.string.toast_detail_restored));
    }
    void toggleEditor(){
        editorScroll.setVisibility(editorScroll.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
        adjust.setText(editorScroll.getVisibility()==View.VISIBLE?R.string.action_done:R.string.action_adjust);
        if(editorScroll.getVisibility()==View.GONE){
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(customRamp.getWindowToken(),0);
        }
    }
    void updateCompareStateDescription(boolean originalShown){
        if(compare!=null&&Build.VERSION.SDK_INT>=Build.VERSION_CODES.R){
            compare.setStateDescription(getString(originalShown?R.string.a11y_showing_original:R.string.a11y_showing_ascii));
        }
    }
    void setComparison(boolean value){
        boolean changed=compareOriginal!=value;
        compareOriginal=value;
        compare.setText(value?R.string.action_show_ascii:R.string.action_hold_original);
        updateCompareStateDescription(value);
        if(changed){
            compare.announceForAccessibility(getString(value?R.string.a11y_showing_original:R.string.a11y_showing_ascii));
        }
        terminal.invalidate();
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
        loading=true;generation++;main.removeCallbacks(previewChange);finishReveal();compareOriginal=false;
        if(compare!=null){compare.setText(R.string.action_hold_original);updateCompareStateDescription(false);}
        updateActions();status.setText(R.string.status_reading_photo);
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
                toneCache.clear();
                post(()->{loading=false;photo=b;preview.setImageBitmap(b);grid=null;terminal.setGrid(null);convert(true);});
            }catch(Exception|OutOfMemoryError e){post(()->{loading=false;updateActions();status.setText(R.string.status_read_failed);});}
        });
    }
    void convert(boolean animateResult){
        if(photo==null||loading)return;
        main.removeCallbacks(previewChange);finishReveal();compareOriginal=false;
        compare.setText(R.string.action_hold_original);updateCompareStateDescription(false);
        rendering=true;updateActions();status.setText(R.string.status_sampling_tones);
        final int id=++generation;final Bitmap b=photo;final RenderSettings options=settings;
        if(renderTask!=null)renderTask.cancel(false);
        renderTask=worker.submit(()->{
            if(id!=generation)return;
            try{
                AsciiEngine.Grid g=AsciiEngine.convert(b,options,toneCache);
                post(()->{
                    if(id!=generation)return;
                    grid=g;rendering=false;terminal.setGrid(g);
                    hint.setText(getString(R.string.hint_rendered,g.cols,RenderSettings.NAMES[g.settings.style]));
                    updateActions();if(animateResult)animate();else finishReveal();
                });
            }catch(Exception|OutOfMemoryError e){post(()->{if(id==generation){rendering=false;updateActions();status.setText(R.string.status_conversion_failed);}});}
        });
    }
    void animate(){
        if(grid==null||rendering||loading)return;
        if(animator!=null)animator.cancel();setComparison(false);
        skip.setEnabled(true);replay.setEnabled(false);
        lastStatusLine=-1;lastStatusPercent=-1;revealAnnounced=false;
        terminal.announceForAccessibility(getString(R.string.a11y_reveal_started,revealSeconds));
        float scale=1;try{scale=android.provider.Settings.Global.getFloat(getContentResolver(),android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f);}catch(SecurityException ignored){}
        long duration=scale>0?Math.max(1,Math.round(revealSeconds*1000d/scale)):0;
        animator=ValueAnimator.ofFloat(0,1);animator.setDuration(duration);animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{
            float p=(float)a.getAnimatedValue();terminal.progress=p;terminal.invalidate();
            if(p<1f){
                int count=AsciiEngine.typedCount(grid,p);
                int line=Math.min(count/grid.cols,grid.rows-1)+1;
                int percent=Math.round(p*100f);
                if(line!=lastStatusLine||percent!=lastStatusPercent){
                    lastStatusLine=line;lastStatusPercent=percent;
                    status.setText(getString(R.string.status_typing,line,grid.rows,percent));
                }
            }else{
                lastStatusLine=-1;lastStatusPercent=-1;
                status.setText(ready());
                skip.setEnabled(false);replay.setEnabled(true);
                if(!revealAnnounced){
                    revealAnnounced=true;
                    terminal.announceForAccessibility(getString(R.string.a11y_reveal_complete));
                }
            }
        });animator.start();
    }
    void skipReveal(){
        boolean wasRunning=animator!=null&&animator.isRunning();
        finishReveal();
        if(wasRunning)terminal.announceForAccessibility(getString(R.string.a11y_reveal_skipped));
    }
    void choosePace(){
        int[] values={6,10,16};
        String[] labels={getString(R.string.pace_6s),getString(R.string.pace_10s),getString(R.string.pace_16s)};
        new AlertDialog.Builder(this).setTitle(R.string.dialog_pace_title).setSingleChoiceItems(labels,revealSeconds==6?0:revealSeconds==10?1:2,(d,which)->{
            revealSeconds=values[which];pace.setText(getString(R.string.action_pace,revealSeconds));getPreferences(0).edit().putInt("pace",revealSeconds).apply();
            d.dismiss();if(animator!=null&&animator.isRunning())animate();
        }).setNegativeButton(R.string.action_cancel,null).show();
    }
    String ready(){return getString(R.string.status_ready_grid,grid.cols,grid.rows,grid.ramp.length());}
    void finishReveal(){
        if(grid==null)return;
        if(animator!=null)animator.cancel();
        lastStatusLine=-1;lastStatusPercent=-1;
        terminal.progress=1;terminal.invalidate();status.setText(ready());skip.setEnabled(false);replay.setEnabled(!rendering&&!loading);
    }
    void copyText(){
        ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(getString(R.string.clip_label),grid.text()));
        toast(getString(R.string.toast_copied));
    }
    void chooseExport(boolean share){
        new AlertDialog.Builder(this).setTitle(share?R.string.dialog_share_title:R.string.dialog_save_title)
            .setItems(new String[]{getString(R.string.export_format_text),getString(R.string.export_format_png)},(d,which)->{
                if(grid==null)return;finishReveal();
                if(share&&which==0){startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,grid.text()),getString(R.string.chooser_share_text)));return;}
                prepareExport(grid,which==1,share);
            }).show();
    }
    void prepareExport(AsciiEngine.Grid snapshot,boolean png,boolean share){
        exportBusy=true;updateActions();status.setText(png?R.string.status_preparing_png:R.string.status_preparing_text);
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
                        intent.setClipData(ClipData.newRawUri(getString(R.string.clip_label),uri));
                        startActivity(Intent.createChooser(intent,getString(R.string.chooser_share_image)));
                    }else{
                        getPreferences(0).edit().putString("pendingExport",file.getName()).apply();
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(png?"image/png":"text/plain")
                            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,png?"photo-ascii.png":"photo-ascii.txt"),SAVE);
                    }
                });
            }catch(Exception|OutOfMemoryError e){post(()->{exportBusy=false;updateActions();toast(getString(R.string.toast_export_failed));if(grid!=null)status.setText(ready());});}
        });
    }
    void writePickedExport(Uri uri){
        String name=getPreferences(0).getString("pendingExport","");
        if(!name.equals("pending.png")&&!name.equals("pending.txt")){toast(getString(R.string.toast_export_expired));return;}
        exportBusy=true;updateActions();
        worker.execute(()->{
            try(InputStream in=new FileInputStream(new File(getCacheDir(),name));OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();byte[] buffer=new byte[16384];int count;
                while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
                post(()->toast(getString(R.string.toast_saved)));
            }catch(Exception e){post(()->toast(getString(R.string.toast_save_failed)));}
            finally{post(()->{exportBusy=false;updateActions();});}
        });
    }
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override protected void onPause(){
        super.onPause();finishReveal();compareOriginal=false;
        if(compare!=null){compare.setText(R.string.action_hold_original);updateCompareStateDescription(false);}
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("editor",editorScroll.getVisibility()==View.VISIBLE);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){generation++;main.removeCallbacksAndMessages(null);if(animator!=null)animator.cancel();worker.shutdownNow();toneCache.clear();super.onDestroy();}

    class Terminal extends View {
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        AsciiEngine.Grid g;float progress=1;
        GridDrawing.Layout layout;
        final TypingDrawing typing=new TypingDrawing();
        Terminal(){super(MainActivity.this);setContentDescription(getString(R.string.desc_terminal));}
        void setGrid(AsciiEngine.Grid value){g=value;layout=null;invalidate();}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){layout=null;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);c.drawColor(PANEL);
            if(g==null){paint.setTypeface(Typeface.MONOSPACE);paint.setTextSize(dp(13));paint.setColor(MUTED);c.drawText(getString(R.string.terminal_empty_prompt),dp(12),getHeight()/2f,paint);return;}
            if(layout==null)layout=GridDrawing.layout(g,getWidth(),getHeight(),dp(8),paint);
            if(compareOriginal&&photo!=null){typing.original(c,photo,g,layout,paint);return;}
            typing.draw(c,photo,g,layout,paint,AsciiEngine.typedCount(g,progress),progress<1);
            if(progress<1){paint.setColor(ACCENT);c.drawRect(0,getHeight()-dp(2),getWidth()*progress,getHeight(),paint);}
        }
    }
}
