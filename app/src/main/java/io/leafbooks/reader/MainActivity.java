package io.leafbooks.reader;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private static final int IMPORT=100, PAPER=0xfffaf9f6, INK=0xff27231f, ACCENT=0xffa56a35;
    private static final int[] COVERS={0xff775046,0xff345c59,0xff354a68,0xff876a39,0xff65516f};
    private final ArrayList<Book> books=new ArrayList<>();
    private LinearLayout root, shelf; private ScrollView readerScroll;
    private Book active; private Epub epub; private PdfRenderer pdf;
    private ParcelFileDescriptor pdfFd; private Bitmap pageBitmap;
    private boolean recent=false; private int font=19, theme=0;
    private String query="";
    private static class Book {
        String id,title,author,type;
        int page=0,offset=0; long opened=0;
        Book(JSONObject j){id=j.optString("id");title=j.optString("title");author=j.optString("author");type=j.optString("type");page=j.optInt("page");offset=j.optInt("offset");opened=j.optLong("opened");}
        JSONObject json() throws JSONException{return new JSONObject().put("id",id).put("title",title).put("author",author).put("type",type).put("page",page).put("offset",offset).put("opened",opened);}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);load();home();}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private void load(){
        try{JSONArray a=new JSONArray(getPreferences(0).getString("books","[]"));for(int i=0;i<a.length();i++){Book b=new Book(a.getJSONObject(i));if(file(b).exists())books.add(b);}}catch(Exception ignored){}
        font=getPreferences(0).getInt("font",19);theme=getPreferences(0).getInt("theme",0);
    }
    private void save(){try{JSONArray a=new JSONArray();for(Book b:books)a.put(b.json());getPreferences(0).edit().putString("books",a.toString()).putInt("font",font).putInt("theme",theme).apply();}catch(Exception ignored){}}
    private File file(Book b){return new File(getFilesDir(),b.id+"."+b.type);}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private TextView button(String s,Runnable action){TextView t=text(s,16,ACCENT);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(12),dp(12),dp(12));t.setOnClickListener(v->action.run());return t;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private void screen(int color){
        root=vertical();root.setBackgroundColor(color);setContentView(root);
        getWindow().setStatusBarColor(color);getWindow().setNavigationBarColor(color);
        getWindow().getDecorView().setSystemUiVisibility(color==0xff171717?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private void home(){
        remember();closePdf();active=null;epub=null;readerScroll=null;screen(PAPER);
        LinearLayout top=horizontal();top.setPadding(dp(22),dp(16),dp(10),0);
        TextView name=text(recent?"Reading now":"Library",32,INK);name.setTypeface(null,Typeface.BOLD);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));top.addView(button("＋ Import",this::pick));root.addView(top);
        TextView sub=text("LEAFBOOKS  /  YOUR PERSONAL LIBRARY",11,0xff81786e);sub.setPadding(dp(24),dp(4),dp(20),dp(16));root.addView(sub);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setHint("Search books");search.setText(query);search.setPadding(dp(14),0,dp(14),0);search.setBackground(bg(0xffeeece7,12));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(46));sp.setMargins(dp(22),0,dp(22),dp(10));root.addView(search,sp);
        ScrollView sc=new ScrollView(this);shelf=vertical();shelf.setPadding(dp(14),dp(10),dp(14),dp(16));sc.addView(shelf);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=horizontal();nav.setBackgroundColor(0xfff2eee7);
        nav.addView(button("◷  Reading now",()->{recent=true;home();}),new LinearLayout.LayoutParams(0,dp(56),1));
        nav.addView(button("▤  Library",()->{recent=false;home();}),new LinearLayout.LayoutParams(0,dp(56),1));root.addView(nav);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){query=s.toString();drawShelf();}public void afterTextChanged(Editable e){}});
        root.setFocusableInTouchMode(true);root.requestFocus();drawShelf();
    }
    private void drawShelf(){
        shelf.removeAllViews();ArrayList<Book> list=new ArrayList<>();
        for(Book b:books)if((!recent||b.opened>0)&&(b.title+" "+b.author).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))list.add(b);
        if(recent)list.sort((a,b)->Long.compare(b.opened,a.opened));
        if(list.isEmpty()){TextView empty=text(books.isEmpty()?"Your next story starts here.\n\nImport an EPUB, PDF or TXT file.":"No matching books",18,0xff81786e);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(60),dp(16),dp(60));shelf.addView(empty);return;}
        TextView count=text(list.size()+" books",13,0xff81786e);count.setPadding(dp(8),0,0,dp(12));shelf.addView(count);
        int cols=getResources().getConfiguration().screenWidthDp>=600?4:2;
        for(int i=0;i<list.size();i+=cols){
            LinearLayout row=horizontal();row.setGravity(Gravity.TOP);
            for(int j=0;j<cols;j++){
                LinearLayout cell=vertical();cell.setPadding(dp(8),0,dp(8),dp(22));row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
                if(i+j>=list.size())continue;Book b=list.get(i+j);
                LinearLayout cover=vertical();cover.setBackground(bg(COVERS[Math.floorMod(b.id.hashCode(),COVERS.length)],6));cover.setPadding(dp(14),dp(16),dp(12),dp(16));cover.setGravity(Gravity.CENTER_VERTICAL);
                TextView kind=text(b.type.toUpperCase(Locale.ROOT),11,0xffeee3d2);cover.addView(kind);
                TextView title=text(b.title,21,Color.WHITE);title.setTypeface(Typeface.SERIF,Typeface.BOLD);title.setMaxLines(5);cover.addView(title,new LinearLayout.LayoutParams(-1,0,1));
                TextView author=text(b.author.isEmpty()?"LEAFBOOKS":b.author,12,0xffeee3d2);author.setMaxLines(2);cover.addView(author);cell.addView(cover,new LinearLayout.LayoutParams(-1,dp(190)));cover.setElevation(dp(3));
                TextView label=text(b.title,15,INK);label.setMaxLines(2);label.setPadding(0,dp(8),0,0);cell.addView(label);
                cell.addView(text(b.opened==0?"Not started":(b.type.equals("txt")?"Continue reading":"Page / chapter "+(b.page+1)),12,0xff81786e));
                cell.setOnClickListener(v->open(b));cell.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(b.title).setItems(new String[]{"Delete book"},(d,w)->new AlertDialog.Builder(this).setMessage("Remove the local copy?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->{file(b).delete();books.remove(b);save();drawShelf();}).show()).show();return true;});
            }shelf.addView(row);
        }
    }
    private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==IMPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null)importBook(data.getData());}
    private void importBook(Uri uri){
        String name="book";
        try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}catch(Exception ignored){}
        if(name==null)name="book";final String original=name;
        int dot=name.lastIndexOf('.');String type=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
        if(!Arrays.asList("epub","pdf","txt").contains(type)){toast("Choose EPUB, PDF or TXT");return;}
        final String title=name.substring(0,dot);
        ProgressDialog dialog=new ProgressDialog(this);dialog.setMessage("Importing book…");dialog.setCancelable(false);dialog.show();
        new Thread(()->{
            Book b=null;
            try{
                b=new Book(new JSONObject().put("id",UUID.randomUUID().toString()).put("title",title).put("type",type));
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file(b))){
                    if(in==null)throw new IOException("Cannot open file");byte[] buf=new byte[32768];int n;long total=0;
                    while((n=in.read(buf))!=-1){total+=n;if(total>128L*1024*1024)throw new IOException("Book exceeds 128 MB");out.write(buf,0,n);}
                }
                if(type.equals("epub")){Epub e=Epub.read(file(b));if(!e.title.isEmpty())b.title=e.title;b.author=e.author;}
                if(type.equals("pdf")){try(ParcelFileDescriptor p=ParcelFileDescriptor.open(file(b),ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer r=new PdfRenderer(p)){if(r.getPageCount()<1)throw new IOException("Empty PDF");}}
                if(type.equals("txt")&&file(b).length()>8L*1024*1024)throw new IOException("TXT exceeds 8 MB");
                Book done=b;runOnUiThread(()->{dialog.dismiss();books.add(done);save();query="";recent=false;home();});
            }catch(Exception e){if(b!=null)file(b).delete();runOnUiThread(()->{dialog.dismiss();toast("Cannot import "+original+": "+e.getMessage());});}
        }).start();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void open(Book b){
        active=b;active.opened=System.currentTimeMillis();save();
        try{
            if(b.type.equals("epub"))epub=Epub.read(file(b));
            else if(b.type.equals("pdf")){pdfFd=ParcelFileDescriptor.open(file(b),ParcelFileDescriptor.MODE_READ_ONLY);pdf=new PdfRenderer(pdfFd);}
            render();
        }catch(Exception e){toast("Cannot open book: "+e.getMessage());home();}
    }
    private int total(){return epub!=null?epub.chapters.size():pdf!=null?pdf.getPageCount():1;}
    private int paper(){return theme==2?0xff171717:theme==1?0xfff3e6ca:PAPER;}
    private int ink(){return theme==2?0xffe5dfd4:INK;}
    private void remember(){if(active!=null){if(readerScroll!=null)active.offset=readerScroll.getScrollY();save();}}
    private void closePdf(){if(pdf!=null){try{pdf.close();}catch(Exception ignored){}pdf=null;}if(pdfFd!=null){try{pdfFd.close();}catch(Exception ignored){}pdfFd=null;}if(pageBitmap!=null){pageBitmap.recycle();pageBitmap=null;}}
    private void render()throws Exception{
        active.page=Math.max(0,Math.min(total()-1,active.page));screen(paper());
        if(pageBitmap!=null){pageBitmap.recycle();pageBitmap=null;}
        LinearLayout bar=horizontal();bar.addView(button("‹ Library",this::home));
        TextView title=text(active.title,15,ink());title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(button("Aa",this::settings));root.addView(bar);
        readerScroll=new ScrollView(this);readerScroll.setFillViewport(true);root.addView(readerScroll,new LinearLayout.LayoutParams(-1,0,1));
        if(pdf!=null){
            try(PdfRenderer.Page p=pdf.openPage(active.page)){
                float scale=Math.min(2f,Math.min(1800f/p.getWidth(),2400f/p.getHeight()));
                pageBitmap=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*scale)),Math.max(1,Math.round(p.getHeight()*scale)),Bitmap.Config.ARGB_8888);pageBitmap.eraseColor(Color.WHITE);p.render(pageBitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            }
            ImageView im=new ImageView(this);im.setAdjustViewBounds(true);im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setImageBitmap(pageBitmap);readerScroll.addView(im,new ScrollView.LayoutParams(-1,-2));
        }else{
            CharSequence content;
            if(epub!=null)content=Epub.chapter(file(active),epub.chapters.get(active.page));
            else {try(InputStream in=new FileInputStream(file(active));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("TXT too large");out.write(buffer,0,n);}content=new String(out.toByteArray(),StandardCharsets.UTF_8);}}
            TextView body=text(content.toString(),font,ink());body.setTypeface(Typeface.SERIF);body.setLineSpacing(dp(5),1.15f);body.setTextIsSelectable(true);body.setPadding(dp(24),dp(20),dp(24),dp(36));readerScroll.addView(body);
        }
        LinearLayout bottom=horizontal();bottom.addView(button("‹",()->move(-1)),new LinearLayout.LayoutParams(0,dp(50),1));bottom.addView(button((active.page+1)+" / "+total(),this::contents),new LinearLayout.LayoutParams(0,dp(50),2));bottom.addView(button("›",()->move(1)),new LinearLayout.LayoutParams(0,dp(50),1));root.addView(bottom);
        int offset=active.offset;ScrollView target=readerScroll;target.post(()->target.scrollTo(0,offset));
    }
    private void move(int delta){if(active==null)return;int next=active.page+delta;if(next<0||next>=total())return;active.page=next;active.offset=0;save();refresh();}
    private void refresh(){try{render();}catch(Exception e){toast(e.getMessage());home();}}
    private void contents(){
        if(total()==1)return;EditText input=new EditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setHint("1 – "+total());
        new AlertDialog.Builder(this).setTitle(pdf!=null?"Go to page":"Go to chapter").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Go",(d,w)->{try{int n=Integer.parseInt(input.getText().toString());if(n<1||n>total())throw new Exception();active.page=n-1;active.offset=0;save();refresh();}catch(Exception e){toast("Invalid number");}}).show();
    }
    private void settings(){
        LinearLayout pane=vertical();pane.setPadding(dp(18),dp(12),dp(18),dp(12));TextView size=text("Text size: "+font,16,INK);pane.addView(size);
        SeekBar slider=new SeekBar(this);slider.setMax(20);slider.setProgress(font-12);pane.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean u){size.setText("Text size: "+(p+12));}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        RadioGroup themes=new RadioGroup(this);String[] names={"Light","Sepia","Dark"};for(int i=0;i<names.length;i++){RadioButton r=new RadioButton(this);r.setId(1000+i);r.setText(names[i]);themes.addView(r);}themes.check(1000+theme);pane.addView(themes);
        new AlertDialog.Builder(this).setTitle("Reading appearance").setView(pane).setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,w)->{remember();font=slider.getProgress()+12;theme=themes.getCheckedRadioButtonId()-1000;save();refresh();}).show();
    }
    @Override public void onBackPressed(){if(active!=null)home();else super.onBackPressed();}
    @Override protected void onPause(){remember();super.onPause();}
    @Override protected void onDestroy(){closePdf();super.onDestroy();}
}
