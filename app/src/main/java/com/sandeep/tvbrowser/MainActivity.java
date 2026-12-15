package com.sandeep.tvbrowser;

import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import android.Manifest;
import android.util.Base64;
import android.graphics.drawable.BitmapDrawable;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import fi.iki.elonen.NanoHTTPD;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final int VOICE_REQUEST=41, AUDIO_PERMISSION=42;
    private LinearLayout root, content;
    private EditText address;
    private WebView web;
    private android.content.SharedPreferences prefs;
    private RemoteServer remoteServer;
    private String remoteToken;
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private android.graphics.drawable.GradientDrawable bg(int c,int r){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().getDecorView().setSystemUiVisibility(5894|1024|512);prefs=getSharedPreferences("browser",0);buildUi();createWeb();home();}
    private void buildUi(){
        root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(10),dp(20),dp(10));root.setBackgroundColor(0xFF202124);setContentView(root);
        root.addView(label("Sandeep TV Browser  •  Chromium-based",20,Color.WHITE),new LinearLayout.LayoutParams(-1,dp(38)));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);root.addView(bar,new LinearLayout.LayoutParams(-1,dp(54)));
        address=new EditText(this);address.setSingleLine(true);address.setTextColor(-1);address.setHintTextColor(0xFFBDC1C6);address.setHint("Search Google or type a website name");address.setTextSize(16);address.setPadding(dp(16),0,dp(16),0);address.setBackground(bg(0xFF303134,24));address.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEARCH||a==EditorInfo.IME_ACTION_GO||(e!=null&&e.getKeyCode()==KeyEvent.KEYCODE_ENTER)){go(address.getText().toString());((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);return true;}return false;});
        bar.addView(address,new LinearLayout.LayoutParams(0,dp(44),1));button(bar,"SEARCH",()->go(address.getText().toString()),78);button(bar,"🎙",this::voiceSearch,54);button(bar,"★",this::bookmark,54);
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);root.addView(actions,new LinearLayout.LayoutParams(-1,dp(44)));
        button(actions,"BACK",()->{if(web.canGoBack())web.goBack();else home();},76);button(actions,"FORWARD",()->{if(web.canGoForward())web.goForward();},90);button(actions,"RELOAD",()->web.reload(),80);button(actions,"HOME",this::home,68);button(actions,"BOOKMARKS",this::bookmarks,104);button(actions,"PHONE TYPE",this::showPhoneRemote,108);button(actions,"PRIVATE DNS",this::dns,108);
        content=new LinearLayout(this);content.setBackground(bg(0xFF303134,14));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void voiceSearch(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},AUDIO_PERMISSION);return;}
        startVoiceIntent();
    }
    private void startVoiceIntent(){try{Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak your search");startActivityForResult(i,VOICE_REQUEST);}catch(Exception e){toast("Voice search is not available on this TV");}}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==AUDIO_PERMISSION&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startVoiceIntent();else if(r==AUDIO_PERMISSION)toast("Microphone permission is needed for voice search");}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==VOICE_REQUEST&&c==RESULT_OK&&d!=null){java.util.ArrayList<String> a=d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){address.setText(a.get(0));go(a.get(0));}}}
    private void showPhoneRemote(){
        try{
            if(remoteServer==null||!remoteServer.isAlive()){remoteToken=UUID.randomUUID().toString().replace("-","");remoteServer=new RemoteServer();remoteServer.start(NanoHTTPD.SOCKET_READ_TIMEOUT,false);}
            String ip=localIp();if(ip==null){toast("Connect the TV to Wi-Fi first");return;}
            String url="http://"+ip+":8765/?t="+remoteToken;
            BitMatrix matrix=new MultiFormatWriter().encode(url,BarcodeFormat.QR_CODE,dp(260),dp(260));
            Bitmap bmp=Bitmap.createBitmap(matrix.getWidth(),matrix.getHeight(),Bitmap.Config.RGB_565);
            for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++)bmp.setPixel(x,y,matrix.get(x,y)?Color.BLACK:Color.WHITE);
            ImageView qr=new ImageView(this);qr.setImageBitmap(bmp);qr.setAdjustViewBounds(true);qr.setPadding(dp(12),dp(12),dp(12),dp(12));
            LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setGravity(Gravity.CENTER);box.setPadding(dp(16),dp(8),dp(16),dp(8));
            box.addView(label("Scan with your phone camera",18,Color.WHITE));box.addView(qr,new LinearLayout.LayoutParams(dp(290),dp(290)));
            box.addView(label("Connect your phone and TV to the same Wi-Fi. Open the link, type, then tap Send to TV.",14,0xFF333333));
            new AlertDialog.Builder(this).setTitle("Type on TV from your phone").setView(box).setPositiveButton("Done",null).show();
        }catch(Exception e){toast("Could not create phone connection: "+e.getMessage());}
    }
    private String localIp(){try{WifiManager w=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);int n=w.getConnectionInfo().getIpAddress();if(n!=0)return (n&255)+"."+((n>>8)&255)+"."+((n>>16)&255)+"."+((n>>24)&255);}catch(Exception ignored){}return null;}
    private class RemoteServer extends NanoHTTPD{
        RemoteServer() {super(8765);}
        @Override public Response serve(IHTTPSession s){
            String token=s.getParms().get("t");if(token==null)token=s.getParms().get("token");
            if(s.getMethod()==Method.GET){
                if(!remoteToken.equals(token))return newFixedLengthResponse(Response.Status.FORBIDDEN,"text/plain","Invalid pairing code");
                String page="<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><title>TV Remote Keyboard</title><style>body{font:18px Arial;background:#202124;color:white;padding:22px}input{box-sizing:border-box;width:100%;font-size:20px;padding:15px;border-radius:10px;border:0}button{font-size:18px;padding:14px;margin-top:12px;border:0;border-radius:10px;background:#8ab4f8;width:100%}</style><h2>Sandeep TV Browser</h2><p>Type on your phone to send text to your TV.</p><form id=f><input id=q autofocus placeholder='Type search or website' autocomplete=off><button>Send to TV</button><button type=button onclick='send(true)'>Search Google on TV</button></form><p id=s></p><script>const t=new URLSearchParams(location.search).get('t');async function send(search=false){let v=document.getElementById('q').value;if(!v.trim())return;let r=await fetch('/type?t='+t,{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:'text='+encodeURIComponent(v)+'&search='+search});document.getElementById('s').textContent=r.ok?'Sent to TV':'Connection failed'}document.getElementById('f').onsubmit=e=>{e.preventDefault();send(false)};</script>";
                return newFixedLengthResponse(page);
            }
            if(s.getMethod()==Method.POST&&s.getUri().equals("/type")){
                if(!remoteToken.equals(token))return newFixedLengthResponse(Response.Status.FORBIDDEN,"text/plain","Invalid pairing code");
                try{java.util.Map<String,String> files=new java.util.HashMap<>();s.parseBody(files);String body=files.get("postData");java.util.Map<String,String> values=new java.util.HashMap<>();if(body!=null)for(String part:body.split("&")){String[] kv=part.split("=",2);if(kv.length==2)values.put(URLDecoder.decode(kv[0],"UTF-8"),URLDecoder.decode(kv[1],"UTF-8"));}final String text=values.getOrDefault("text","");final boolean search="true".equals(values.get("search"));runOnUiThread(()->{address.setText(text);address.setSelection(address.length());if(search)go(text);else address.requestFocus();});return newFixedLengthResponse("OK");}catch(Exception e){return newFixedLengthResponse(Response.Status.INTERNAL_ERROR,"text/plain","Could not receive text");}
            }
            return newFixedLengthResponse(Response.Status.NOT_FOUND,"text/plain","Not found");
        }
    }
    private void button(LinearLayout row,String s,Runnable r,int w){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(12);b.setTextColor(-1);b.setBackground(bg(0xFF3C4043,10));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(w),dp(38));p.setMargins(dp(4),0,dp(4),0);row.addView(b,p);b.setOnClickListener(v->r.run());b.setOnFocusChangeListener((v,f)->b.setBackground(bg(f?0xFF174EA6:0xFF3C4043,10)));}
    private void createWeb(){
        web=new WebView(this);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);if(android.os.Build.VERSION.SDK_INT>=26)s.setSafeBrowsingEnabled(true);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){String p=r.getUrl().getScheme();return p==null||(!p.equals("http")&&!p.equals("https"));}@Override public void onPageFinished(WebView v,String u){if(address!=null&&u!=null&&!u.startsWith("file:"))address.setText(u);}});
        web.setWebChromeClient(new WebChromeClient());
        web.setDownloadListener((u,ua,cd,mime,len)->{try{DownloadManager.Request r=new DownloadManager.Request(Uri.parse(u));r.setTitle("Browser download");r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"download-"+System.currentTimeMillis());if(ua!=null)r.addRequestHeader("User-Agent",ua);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);toast("Download started");}catch(Exception e){toast("Download failed");}});
        show(web);
    }
    private void show(View v){if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);content.removeAllViews();content.addView(v,new LinearLayout.LayoutParams(-1,-1));}
    private void home(){if(web==null)return;String h="<!doctype html><html><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{background:#202124;color:#eee;font:20px Arial;padding:5vw}h1{color:#8ab4f8}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:18px}a{background:#303134;color:white;padding:28px;border-radius:18px;text-decoration:none}a:focus{outline:3px solid #8ab4f8}</style><h1>Sandeep TV Browser</h1><p>Search the web with your TV remote or phone.</p><div class='grid'><a href='https://www.google.com'>Google Search</a><a href='https://www.youtube.com/tv'>YouTube</a><a href='https://www.wikipedia.org'>Wikipedia</a><a href='https://www.gmail.com'>Gmail</a><a href='https://www.google.com/maps'>Maps</a><a href='https://www.google.com/chrome/'>Chrome information</a></div></html>";web.loadDataWithBaseURL("https://sandeep.tv/",h,"text/html","UTF-8",null);show(web);address.setText("");}
    private void go(String q){if(q==null||q.trim().isEmpty())return;String v=q.trim(),u;if(v.matches("(?i)^https?://.*"))u=v;else if(v.matches("(?i)^[a-z0-9.-]+\\.[a-z]{2,}(:[0-9]+)?(/.*)?$"))u="https://"+v;else{try{u="https://www.google.com/search?q="+URLEncoder.encode(v,"UTF-8");}catch(Exception e){u="https://www.google.com";}}web.loadUrl(u);show(web);}
    private void bookmark(){String u=web.getUrl();if(u==null||u.startsWith("file:")){toast("Open a website first");return;}String old=prefs.getString("bookmarks","");if(!old.contains(u+"\n"))prefs.edit().putString("bookmarks",old+u+"\n").apply();toast("Bookmark saved");}
    private void bookmarks(){LinearLayout list=new LinearLayout(this);list.setOrientation(1);list.setPadding(dp(20),dp(20),dp(20),dp(20));list.addView(label("BOOKMARKS",22,0xFF8AB4F8));for(String u:prefs.getString("bookmarks","").split("\n"))if(!u.isEmpty()){Button b=new Button(this);b.setText(u);b.setAllCaps(false);list.addView(b);b.setOnClickListener(v->go(u));}ScrollView sc=new ScrollView(this);sc.addView(list);show(sc);}
    private void dns(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),dp(20),dp(20),dp(20));box.addView(label("AdGuard Private DNS: dns.adguard-dns.com",20,-1));Button b=new Button(this);b.setText("Open Android Private DNS settings");box.addView(b);b.setOnClickListener(v->{try{startActivity(new Intent("android.settings.PRIVATE_DNS_SETTINGS"));}catch(Exception e){try{startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}catch(Exception x){toast("Open network settings on your TV");}}});Button c=new Button(this);c.setText("Copy DNS hostname");box.addView(c);c.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("DNS","dns.adguard-dns.com"));toast("Copied");});show(box);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_BACK){if(web!=null&&web.canGoBack())web.goBack();else home();return true;}return super.onKeyDown(k,e);}
    @Override protected void onDestroy(){if(remoteServer!=null)remoteServer.stop();if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}