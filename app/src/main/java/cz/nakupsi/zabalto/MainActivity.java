package cz.nakupsi.zabalto;
import android.app.*;import android.os.*;import android.content.*;import android.graphics.*;import android.view.*;import android.widget.*;import android.print.*;import android.print.pdf.PrintedPdfDocument;import android.provider.MediaStore;import com.google.zxing.integration.android.*;import com.google.zxing.*;import com.google.zxing.common.BitMatrix;import org.json.*;import java.io.*;
public class MainActivity extends Activity {
 JSONObject db; LinearLayout root; String active; boolean scanning=false;
 public void onCreate(Bundle b){super.onCreate(b);try{db=new JSONObject(getPreferences(0).getString("db","{}"));}catch(Exception e){db=new JSONObject();} if(b!=null&&db.has(b.getString("active","")))detail(b.getString("active"));else home();}
 protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("active",active);}
 void save(){getPreferences(0).edit().putString("db",db.toString()).apply();} void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(Exception e){throw new RuntimeException(e);}}
 void page(String title){ScrollView s=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(28,28,28,28);s.addView(root);setContentView(s);text(title,30);}
 void text(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,12,0,12);root.addView(v);} void button(String t,Runnable r){Button b=new Button(this);b.setText(t);root.addView(b);b.setOnClickListener(v->r.run());}
 void home(){active=null;page("zabalto.\nNakupsi.cz");button("Čtečka • hlasitost +",()->scan());button("Vygenerovat 20 volných štítků",()->{for(int i=0;i<20;i++){String id="NK-"+java.util.UUID.randomUUID().toString().substring(0,12);JSONObject o=new JSONObject();put(o,"stav","Volné");put(db,id,o);}save();home();});button("Tisk volných štítků",()->{java.util.ArrayList<String> ids=new java.util.ArrayList<>();db.keys().forEachRemaining(k->{if(db.optJSONObject(k).optString("stav").equals("Volné"))ids.add(k);});print(ids);});db.keys().forEachRemaining(k->button(k+" • "+db.optJSONObject(k).optString("stav"),()->detail(k)));}
 void edit(JSONObject o,String k,String label){EditText e=new EditText(this);e.setHint(label);e.setText(o.optString(k));root.addView(e);e.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){put(o,k,s.toString());save();}public void afterTextChanged(android.text.Editable e){}});}
 void detail(String id){active=id;JSONObject o=db.optJSONObject(id);page(id);button("Zpět",()->home());text(o.optString("stav"),20);edit(o,"zakaznik","Zákazník");edit(o,"adresa","Adresa");edit(o,"zbozi","Cena zboží Kč");edit(o,"doprava","Cena dopravy Kč");edit(o,"platba","Zaplaceno Kč");edit(o,"pozice","Skladová pozice");text("Produkty: "+o.optString("produkty"),16);button("Pípnout produkt / pozici",()->scan());button("Vyfotit obsah",()->{try{if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},43);return;}startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),42);}catch(Exception e){toast("Fotoaparát není dostupný");}});String photo=o.optString("foto");if(!photo.isEmpty()){ImageView im=new ImageView(this);im.setImageBitmap(BitmapFactory.decodeFile(photo));im.setAdjustViewBounds(true);root.addView(im);}button("Tisk QR štítku",()->print(java.util.Collections.singletonList(id)));button("Přiřadit objednávku",()->{put(o,"stav","Přiřazeno");save();detail(id);});button("Zabaleno",()->{if(o.optString("foto").isEmpty()){toast("Nejdřív vyfoť obsah");return;}put(o,"stav","Zabaleno");save();detail(id);});button("Expedováno",()->{if(!o.optString("stav").equals("Zabaleno")){toast("Nejdřív dokonči balení");return;}put(o,"stav","Expedováno");save();detail(id);});}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();} void scan(){if(scanning)return;scanning=true;new IntentIntegrator(this).setPrompt("Naskenuj QR nebo čárový kód").setBeepEnabled(true).setOrientationLocked(false).initiateScan();} public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_VOLUME_UP){if(e.getRepeatCount()==0)scan();return true;}return super.onKeyDown(k,e);}
 protected void onActivityResult(int r,int c,Intent data){super.onActivityResult(r,c,data);if(r==42){if(c==RESULT_OK&&data!=null&&active!=null){try{Bitmap b=(Bitmap)data.getExtras().get("data");File f=new File(getFilesDir(),active+".jpg");try(FileOutputStream out=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.JPEG,95,out);}put(db.optJSONObject(active),"foto",f.getAbsolutePath());save();detail(active);}catch(Exception e){toast("Fotografii nelze uložit");}}return;}IntentResult result=IntentIntegrator.parseActivityResult(r,c,data);if(result==null)return;scanning=false;String code=result.getContents();if(code==null)return;((Vibrator)getSystemService(VIBRATOR_SERVICE)).vibrate(80);if(db.has(code)){detail(code);return;}if(active!=null){JSONObject o=db.optJSONObject(active);if(code.startsWith("LOC:"))put(o,"pozice",code.substring(4));else put(o,"produkty",o.optString("produkty")+"\n"+code);save();detail(active);}else toast("Neznámý kód: "+code);}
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
