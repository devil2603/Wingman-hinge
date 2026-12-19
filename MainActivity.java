package com.wingman.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import android.view.View;
import android.graphics.Color;
import android.view.WindowInsets;

public class MainActivity extends Activity {
    private static final int CAPTURE=101;
    static final String PREFS="wingman";
    static final String[] TONES={"Playful","Flirty","Confident","Casual","Romantic"};
    static final String[] LANGS={"English","Hinglish","Marathi","Hindi"};
    private EditText url,token;
    private Spinner tone,language;
    private TextView status;
    private SharedPreferences prefs;
    static int dp(android.content.Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this); LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL); int p=dp(this,24); body.setPadding(p,p,p,p); body.setBackgroundColor(Color.rgb(247,243,252));
        if(Build.VERSION.SDK_INT>=30) body.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(p,p+i.top,p,p+i.bottom);return insets;});
        scroll.addView(body);setContentView(scroll);
        TextView title=new TextView(this);title.setText("Wingman AI");title.setTextSize(32);title.setTextColor(0xff34205c);body.addView(title);
        TextView sub=new TextView(this);sub.setText("YOUR DATING COPILOT  •  V0.1.1\nPersonalized openers and replies, while you stay in control.");sub.setTextSize(16);body.addView(sub);
        label(body,"Backend URL");url=new EditText(this);url.setSingleLine(true);url.setInputType(17);url.setText(prefs.getString("url","http://127.0.0.1:8000"));body.addView(url);
        label(body,"App token (optional for local server)");token=new EditText(this);token.setSingleLine(true);token.setInputType(129);token.setText(prefs.getString("token",""));body.addView(token);
        label(body,"Default tone");tone=spinner(TONES,prefs.getString("tone","Playful"));body.addView(tone);
        label(body,"Reply language");language=spinner(LANGS,prefs.getString("language","English"));body.addView(language);
        addButton(body,"Save settings",v->{if(save())Toast.makeText(this,"Saved",Toast.LENGTH_SHORT).show();});
        status=new TextView(this);body.addView(status);
        addButton(body,"1. Allow floating bubble",v->{if(!Settings.canDrawOverlays(this))startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));else Toast.makeText(this,"Overlay already allowed",Toast.LENGTH_SHORT).show();});
        addButton(body,"2. Start screen assistant",v->{if(!save())return;if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"Allow floating bubble first",Toast.LENGTH_LONG).show();return;}if(CaptureService.active){Toast.makeText(this,"Assistant is already running",Toast.LENGTH_SHORT).show();return;}MediaProjectionManager m=getSystemService(MediaProjectionManager.class);startActivityForResult(m.createScreenCaptureIntent(),CAPTURE);});
        addButton(body,"Stop assistant",v->{stopService(new Intent(this,CaptureService.class));status.setText("Assistant stopping");});
        TextView notice=new TextView(this);notice.setText("HOW TO USE\nOpen Hinge, tap the Wingman bubble, choose Profile or Chat, review the detected text and tap Generate. Copy a suggestion and send it yourself.\n\nPRIVACY\nScreen sharing requires Android permission. Select only Hinge when possible. Images are optional and off by default. The assistant sends only the text you approve (and a screenshot if explicitly selected). No chat history is stored by the app. Stop sharing after use.");notice.setTextSize(14);body.addView(notice);
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},102);
    }
    private void label(LinearLayout b,String s){TextView t=new TextView(this);t.setText(s);t.setPadding(0,dp(this,14),0,0);b.addView(t);}
    private Spinner spinner(String[] items,String selected){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,items);s.setAdapter(a);s.setSelection(Math.max(0,java.util.Arrays.asList(items).indexOf(selected)));return s;}
    private void addButton(LinearLayout b,String text,View.OnClickListener l){Button x=new Button(this);x.setText(text);x.setAllCaps(false);x.setOnClickListener(l);b.addView(x);}
    private boolean save(){String base=url.getText().toString().trim().replaceAll("/+$", "");try{java.net.URI u=java.net.URI.create(base);String h=u.getHost();boolean local="127.0.0.1".equals(h)||"localhost".equals(h)||"10.0.2.2".equals(h);if(h==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||!("https".equalsIgnoreCase(u.getScheme())||local&&"http".equalsIgnoreCase(u.getScheme())))throw new IllegalArgumentException();}catch(Exception e){url.setError("Use HTTPS or a local USB/emulator HTTP URL");return false;}prefs.edit().putString("url",base).putString("token",token.getText().toString().trim()).putString("tone",tone.getSelectedItem().toString()).putString("language",language.getSelectedItem().toString()).apply();return true;}
    @Override protected void onResume(){super.onResume();if(status!=null)status.setText((Settings.canDrawOverlays(this)?"Overlay allowed":"Overlay permission needed")+" • "+(CaptureService.active?"Assistant running":"Assistant stopped"));}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==CAPTURE&&result==RESULT_OK&&data!=null){Intent i=new Intent(this,CaptureService.class);i.putExtra("result",result);i.putExtra("data",data);startForegroundService(i);finish();}else if(req==CAPTURE)Toast.makeText(this,"Screen sharing canceled",Toast.LENGTH_SHORT).show();}
}
