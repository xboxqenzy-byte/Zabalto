package cz.nakupsi.zabalto;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.print.*;
import android.print.pdf.PrintedPdfDocument;
import android.provider.MediaStore;
import android.webkit.*;
import android.net.Uri;
import com.journeyapps.barcodescanner.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    WebView web;
    FrameLayout frame;
    BarcodeView camera;
    String pending;
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    public void onCreate(Bundle state){
        super.onCreate(state);
        frame=new FrameLayout(this);
        web=new WebView(this);
        web.setBackgroundColor(0xff101012);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                Uri uri=r.getUrl();
                if(!"zabalto.invalid".equals(uri.getHost()))return null;
                String path=uri.getPath();
                try {
                    if("/logo.png".equals(path))return new WebResourceResponse("image/png",null,getResources().openRawResource(R.drawable.logo));
                    if(Arrays.asList("/index.html","/app.js","/style.css").contains(path)){
                        String type=path.endsWith("html")?"text/html":path.endsWith("js")?"application/javascript":"text/css";
                        return new WebResourceResponse(type,"UTF-8",getAssets().open(path.substring(1)));
                    }
                }catch(Exception ignored){}
                return new WebResourceResponse("text/plain","UTF-8",null);
            }
        });
        web.addJavascriptInterface(new Bridge(),"Device");
        frame.addView(web);setContentView(frame);
        web.loadUrl("https://zabalto.invalid/index.html");
    }
    class Bridge {
        @JavascriptInterface public void scan(){runOnUiThread(()->permit("scan"));}
        @JavascriptInterface public void photo(){runOnUiThread(()->permit("photo"));}
        @JavascriptInterface public void labels(String raw){runOnUiThread(()->{
            try{JSONArray a=new JSONArray(raw);List<String> ids=new ArrayList<>();
                for(int i=0;i<a.length();i++)ids.add(a.getString(i));print(ids);
            }catch(Exception ex){toast("Štítky nelze vytisknout.");}
        });}
    }
    void permit(String action){
        if(camera!=null || pending!=null)return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            pending=action;requestPermissions(new String[]{android.Manifest.permission.CAMERA},43);return;
        }
        if("photo".equals(action)){
            try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),42);}catch(Exception e){toast("Fotoaparát není dostupný.");}
        }else openScanner();
    }
    public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r!=43)return;
        String action=pending;pending=null;
        if(action!=null && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED)permit(action);
        else toast("Pro skenování povol Zabalto přístup ke kameře.");
    }
    int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
    FrameLayout overlay;
    void openScanner(){
        overlay=new FrameLayout(this);overlay.setBackgroundColor(0xff101012);frame.addView(overlay);
        camera=new BarcodeView(this);overlay.addView(camera);
        View guide=new View(this){
            protected void onDraw(Canvas c){
                Paint p=new Paint(1);p.setColor(0xffef263e);p.setStrokeWidth(dp(4));
                float h=Math.min(getWidth(),getHeight())*.32f,x=getWidth()/2f,y=getHeight()/2f;
                for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
                    c.drawLine(x+i*h,y+j*h,x+i*(h-dp(22)),y+j*h,p);
                    c.drawLine(x+i*h,y+j*h,x+i*h,y+j*(h-dp(22)),p);
                }
            }
        };overlay.addView(guide);
        Button back=new Button(this);back.setText("‹  Zpět");back.setOnClickListener(v->closeScanner());
        overlay.addView(back,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
        TextView hint=new TextView(this);hint.setText("Naskenuj štítek\nNamiř kameru na QR nebo čárový kód");hint.setTextSize(20);hint.setPadding(dp(24),dp(20),dp(20),dp(28));hint.setTextColor(-1);hint.setBackgroundColor(0xdd141416);
        overlay.addView(hint,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        camera.addStateListener(new CameraPreview.StateListener(){
            public void previewSized(){} public void previewStarted(){} public void previewStopped(){} public void cameraClosed(){}
            public void cameraError(Exception error){closeScanner();toast("Kameru se nepodařilo otevřít. Zkus to znovu.");}
        });
        camera.decodeSingle(result->{String code=result.getText();closeScanner();invoke("scanned",code);});
        camera.resume();
    }
    void closeScanner(){if(camera==null)return;camera.pause();camera=null;frame.removeView(overlay);overlay=null;}
    void invoke(String method,String value){web.evaluateJavascript("window."+method+"("+JSONObject.quote(value)+")",null);}
    public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_VOLUME_UP){if(e.getRepeatCount()==0 && camera==null)web.evaluateJavascript("window.startScan && startScan()",null);return true;}return super.onKeyDown(k,e);}
    public void onBackPressed(){if(camera!=null)closeScanner();else web.evaluateJavascript("window.backPage && backPage()",null);}
    protected void onPause(){if(camera!=null)camera.pause();super.onPause();}
    protected void onResume(){super.onResume();if(camera!=null)camera.resume();}
    protected void onActivityResult(int r,int c,Intent data){super.onActivityResult(r,c,data);
        if(r==42 && c==RESULT_OK && data!=null && data.getExtras()!=null){
            Object image=data.getExtras().get("data");
            if(image instanceof Bitmap){ByteArrayOutputStream buf=new ByteArrayOutputStream();((Bitmap)image).compress(Bitmap.CompressFormat.JPEG,88,buf);
                invoke("photographed","data:image/jpeg;base64,"+android.util.Base64.encodeToString(buf.toByteArray(),android.util.Base64.NO_WRAP));}
        }
    }
 void print(java.util.List<String> ids) {
    if (ids.isEmpty()) {
        toast("Žádné štítky");
        return;
    }
    PrintManager printer = (PrintManager) getSystemService(PRINT_SERVICE);
    printer.print("Zabalto", new PrintDocumentAdapter() {
        PrintAttributes attributes;

        public void onLayout(PrintAttributes old, PrintAttributes current, CancellationSignal cancel,
                             LayoutResultCallback callback, Bundle extras) {
            attributes = current;
            if (cancel.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            callback.onLayoutFinished(new PrintDocumentInfo.Builder("stitky.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(ids.size()).build(), !current.equals(old));
        }

        public void onWrite(PageRange[] ranges, ParcelFileDescriptor destination,
                            CancellationSignal cancel, WriteResultCallback callback) {
            PrintedPdfDocument document = new PrintedPdfDocument(MainActivity.this, attributes);
            try (FileOutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(destination)) {
                for (int index = 0; index < ids.size(); index++) {
                    if (cancel.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    for (PageRange range : ranges) {
                        if (index >= range.getStart() && index <= range.getEnd()) {
                            drawLabel(document, index, ids.get(index));
                            break;
                        }
                    }
                }
                document.writeTo(output);
            } catch (Exception error) {
                callback.onWriteFailed(error.toString());
                return;
            } finally {
                document.close();
            }
            callback.onWriteFinished(ranges);
        }
    }, null);
 }

 void drawLabel(PrintedPdfDocument document, int index, String id) throws WriterException {
    BitMatrix qr = new MultiFormatWriter().encode(id, BarcodeFormat.QR_CODE, 180, 180);
    android.graphics.pdf.PdfDocument.Page page = document.startPage(index);
    try {
        Canvas canvas = page.getCanvas();
        float scale = Math.min(1f, Math.min(document.getPageContentRect().width() / 220f,
                document.getPageContentRect().height() / 260f));
        canvas.scale(scale, scale);
        Paint paint = new Paint();
        paint.setTextSize(18);
        canvas.drawText("NAKUPSI.CZ", 20, 25, paint);
        canvas.drawText(id, 20, 50, paint);
        for (int y = 0; y < qr.getHeight(); y++) {
            for (int x = 0; x < qr.getWidth(); x++) {
                if (qr.get(x, y)) canvas.drawRect(20 + x, 65 + y, 21 + x, 66 + y, paint);
            }
        }
    } finally {
        document.finishPage(page);
    }
 }
}

