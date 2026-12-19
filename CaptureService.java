package com.wingman.assistant;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import org.json.*;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.*;

public class CaptureService extends Service {
    static volatile boolean active=false;
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread frameThread;private Handler frameHandler;
    private MediaProjection projection;private VirtualDisplay display;private ImageReader reader;
    private WindowManager wm;private View overlay;private WindowManager.LayoutParams params;
    private TextRecognizer recognizer;private ExecutorService worker;
    private volatile boolean wantFrame=false;private boolean busy=false,closed=false;
    private volatile int generation=0;private Bitmap snapshot,candidate;private volatile boolean frameReady=false;
    private SharedPreferences prefs;
    private String mode="profile";
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();wm=getSystemService(WindowManager.class);prefs=getSharedPreferences(MainActivity.PREFS,MODE_PRIVATE);frameThread=new HandlerThread("wingman-frames");frameThread.start();frameHandler=new Handler(frameThread.getLooper());worker=Executors.newSingleThreadExecutor();recognizer=TextRecognition.getClient(new DevanagariTextRecognizerOptions.Builder().build());}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null||"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(active)return START_NOT_STICKY;
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("capture","Screen assistant",NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,CaptureService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,"capture").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Wingman screen sharing").setContentText("Tap Stop when finished. Analysis only on request.").setOngoing(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build()).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(1,n);
            Intent data=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra("data",Intent.class):intent.getParcelableExtra("data");if(data==null)throw new IllegalArgumentException("No capture grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(intent.getIntExtra("result",0),data);if(projection==null)throw new IllegalStateException("Screen sharing unavailable");
            projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}@Override public void onCapturedContentResize(int w,int h){if(w>0&&h>0&&display!=null)resize(w,h);}},main);
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);int w=dm.widthPixels,h=dm.heightPixels;
            if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getMaximumWindowMetrics().getBounds();w=r.width();h=r.height();}
            reader=newReader(w,h);display=projection.createVirtualDisplay("Wingman",reader.getWidth(),reader.getHeight(),getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,main);
            if(display==null)throw new IllegalStateException("Display unavailable");active=true;showBubble();
        }catch(Exception e){toast("Could not start screen assistant. Grant permissions again.");stopSelf();}
        return START_NOT_STICKY;
    }
    private ImageReader newReader(int w,int h){double factor=Math.min(1.0,1600.0/Math.max(w,h));ImageReader r=ImageReader.newInstance(Math.max(1,(int)(w*factor)),Math.max(1,(int)(h*factor)),PixelFormat.RGBA_8888,3);r.setOnImageAvailableListener(this::onFrame,frameHandler);return r;}
    private void resize(int w,int h){if(closed)return;ImageReader old=reader;ImageReader next=newReader(w,h);try{display.resize(next.getWidth(),next.getHeight(),getResources().getDisplayMetrics().densityDpi);display.setSurface(next.getSurface());reader=next;if(old!=null)old.close();}catch(Exception e){next.close();stopSelf();}}
    private void onFrame(ImageReader r){
        try(Image img=r.acquireLatestImage()){
            if(img==null||!wantFrame||!frameReady)return;
            int job=generation;Image.Plane plane=img.getPlanes()[0];int w=img.getWidth(),h=img.getHeight();
            if(plane.getPixelStride()!=4)throw new IllegalStateException("Unexpected pixel stride");
            java.nio.ByteBuffer src=plane.getBuffer(),packed=java.nio.ByteBuffer.allocate(w*h*4);byte[] row=new byte[w*4];
            for(int y=0;y<h;y++){src.position(y*plane.getRowStride());src.get(row);packed.put(row);}packed.rewind();
            Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.copyPixelsFromBuffer(packed);
            main.post(()->{if(closed||!wantFrame||!frameReady||generation!=job){b.recycle();return;}if(candidate!=null)candidate.recycle();candidate=b;if(frameReady)consumeFrame();});
        }catch(Exception e){/* A resized or closed reader may fail; the request timeout handles it. */}
    }
    private void consumeFrame(){if(candidate==null||!wantFrame)return;wantFrame=false;Bitmap b=candidate;candidate=null;readText(b);}
    private void readText(Bitmap b){if(closed||!busy){b.recycle();return;}snapshot=b;recognizer.process(InputImage.fromBitmap(b,0)).addOnSuccessListener(t->{if(!closed&&busy){busy=false;review(t.getText());}}).addOnFailureListener(e->{if(!closed&&busy){busy=false;review("");toast("OCR failed. Enter visible text manually.");}});}
    private void capture(String m){if(busy)return;mode=m;busy=true;int request=++generation;clearSnapshot();frameReady=false;removeOverlay();wantFrame=true;main.postDelayed(()->{if(!closed&&busy&&generation==request){frameReady=true;}},350);main.postDelayed(()->{if(!closed&&busy&&generation==request&&wantFrame)failCapture("No new frame. Try scrolling slightly and scan again.");},5000);}
    private void failCapture(String msg){wantFrame=false;busy=false;if(candidate!=null){candidate.recycle();candidate=null;}toast(msg+" You can enter the context manually.");review("");}
    private void clearSnapshot(){if(snapshot!=null){snapshot.recycle();snapshot=null;}}
    private int dp(int n){return MainActivity.dp(this,n);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(0xff262038);t.setPadding(dp(4),dp(5),dp(4),dp(5));return t;}
    private Button button(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(l);return b;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(15),dp(10),dp(15),dp(10));l.setBackground(rounded(0xfff7f3fc,20));return l;}
    private void removeOverlay(){if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;}}
    private void mount(View v,boolean focus){removeOverlay();int width=focus?Math.min(dp(370),getResources().getDisplayMetrics().widthPixels-dp(24)):WindowManager.LayoutParams.WRAP_CONTENT;params=new WindowManager.LayoutParams(width,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,focus?WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL:WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);params.gravity=focus?Gravity.CENTER:Gravity.TOP|Gravity.END;params.y=focus?0:dp(120);params.x=focus?0:dp(10);params.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;overlay=v;try{wm.addView(v,params);}catch(Exception e){overlay=null;toast("Floating overlay permission missing.");stopSelf();}}
    private void panel(LinearLayout l){ScrollView sc=new ScrollView(this){@Override protected void onMeasure(int w,int h){super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.min(dp(540),(int)(getResources().getDisplayMetrics().heightPixels*0.72)),MeasureSpec.AT_MOST));}};sc.addView(l);mount(sc,true);}
    private void showBubble(){if(closed)return;clearSnapshot();Button b=button("✦ Wingman",v->menu());b.setTextColor(Color.WHITE);b.setBackground(rounded(0xff6543a3,28));b.setPadding(dp(13),dp(3),dp(13),dp(3));mount(b,false);}
    private void menu(){LinearLayout l=column();l.addView(text("What are you looking at?",19));l.addView(button("Profile · suggest openers",v->capture("profile")));l.addView(button("Chat · suggest replies",v->capture("chat")));l.addView(button("Enter profile text manually",v->{mode="profile";clearSnapshot();review("");}));l.addView(button("Enter chat text manually",v->{mode="chat";clearSnapshot();review("");}));l.addView(button("Close",v->showBubble()));l.addView(button("Stop screen sharing",v->stopSelf()));panel(l);}
    private Spinner choices(String[] list,String selected){Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,list));s.setSelection(Math.max(0,java.util.Arrays.asList(list).indexOf(selected)));return s;}
    private void review(String detected){if(closed)return;LinearLayout l=column();l.addView(text(mode.equals("profile")?"Review profile":"Review conversation",21));l.addView(text("Check OCR. Remove names or details you do not want to share. For chats, label the latest incoming message if needed.",13));EditText edit=new EditText(this);edit.setText(detected);edit.setHint("Paste or type visible text");edit.setMinLines(3);edit.setMaxLines(6);l.addView(edit);Spinner tone=choices(MainActivity.TONES,prefs.getString("tone","Playful")),lang=choices(MainActivity.LANGS,prefs.getString("language","English"));l.addView(text("Tone",13));l.addView(tone);l.addView(text("Language",13));l.addView(lang);CheckBox image=new CheckBox(this);image.setText("Also send screenshot to AI provider (optional; only if it is appropriate to share)");image.setChecked(false);image.setEnabled(snapshot!=null);l.addView(image);l.addView(button("Generate suggestions",v->{String t=edit.getText().toString().trim();if(t.isEmpty()&&!image.isChecked()){edit.setError("Add context first");return;}if(t.length()>10000){edit.setError("Limit text to 10,000 characters");return;}generate(t,tone.getSelectedItem().toString(),lang.getSelectedItem().toString(),image.isChecked());}));l.addView(button("Cancel",v->showBubble()));panel(l);}
    private void generate(String txt,String tone,String lang,boolean include){if(busy||closed)return;busy=true;int job=++generation;String requestMode=mode;Bitmap sendImage=include?snapshot:null;String url=prefs.getString("url","http://127.0.0.1:8000"), token=prefs.getString("token","");LinearLayout waiting=column();waiting.addView(text("Generating suggestions…",20));waiting.addView(button("Cancel",v->{generation++;busy=false;showBubble();}));
        // Encode now before cancellation can recycle the source bitmap.
        String encoded=null;try{if(sendImage!=null){ByteArrayOutputStream out=new ByteArrayOutputStream();sendImage.compress(Bitmap.CompressFormat.JPEG,75,out);if(out.size()>2000000)throw new IllegalStateException("Screenshot too large; try text only.");encoded=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}}catch(Exception e){busy=false;toast(e.getMessage());review(txt);return;}clearSnapshot();panel(waiting);final String jpg=encoded;
        worker.execute(()->{try{JSONObject req=new JSONObject().put("mode",requestMode).put("tone",tone).put("language",lang).put("text",txt);if(jpg!=null)req.put("image_base64",jpg);JSONObject res=ApiClient.suggest(url,token,req);main.post(()->{if(!closed&&generation==job){busy=false;results(res,txt);}});}catch(Exception e){main.post(()->{if(!closed&&generation==job){busy=false;toast("Request failed: "+e.getMessage());review(txt);}});}});
    }
    private void results(JSONObject r,String txt){LinearLayout l=column();l.addView(text(r.optString("source").equals("demo")?"Demo suggestions · no AI key":"Your suggested messages",21));addSuggestion(l,"BEST",r.optString("best"));JSONArray a=r.optJSONArray("alternatives");if(a!=null)for(int i=0;i<a.length();i++)addSuggestion(l,"OPTION "+(i+2),a.optString(i));l.addView(text(r.optString("tip"),14));l.addView(button("Edit context / regenerate",v->review(txt)));l.addView(button("Close",v->showBubble()));panel(l);}
    private void addSuggestion(LinearLayout l,String title,String value){l.addView(text(title,12));l.addView(text(value,17));l.addView(button("Copy",v->{android.content.ClipboardManager c=getSystemService(android.content.ClipboardManager.class);c.setPrimaryClip(ClipData.newPlainText("Wingman suggestion",value));toast("Copied. Paste into Hinge yourself.");showBubble();}));}
    @Override public void onDestroy(){closed=true;active=false;wantFrame=false;main.removeCallbacksAndMessages(null);removeOverlay();if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(recognizer!=null)recognizer.close();if(worker!=null)worker.shutdownNow();if(frameThread!=null)frameThread.quitSafely();/* OCR may still reference snapshot; avoid recycling during service teardown. */snapshot=null;if(candidate!=null){candidate.recycle();candidate=null;}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
