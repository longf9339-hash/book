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
import android.webkit.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private static final int IMPORT=100, PAPER=0xfffaf9f6, INK=0xff242421, ACCENT=0xff896747;
    private static final int[] COVERS={0xff775046,0xff345c59,0xff354a68,0xff876a39,0xff65516f};
    private final ArrayList<Book> books=new ArrayList<>();
    private LinearLayout root, shelf; private LinearLayout tabletDetail; private int readerAccent=ACCENT; private ScrollView readerScroll;
    private WebView richView; private String pendingEpubFragment=""; private Book active; private Epub epub; private PdfRenderer pdf;
    private ArrayList<String> comicPages; private LinearLayout readerBar; private boolean controls=false; private WebView browser; private boolean sourcesOpen=false; private boolean downloading=false;
    private static final String[] SOURCE_NAMES={"Project Gutenberg","Standard Ebooks","青空文庫","DOAB","OpenStax","Wikisource"};
    private static final String[] SOURCE_URLS={"https://www.gutenberg.org/","https://standardebooks.org/ebooks","https://www.aozora.gr.jp/","https://doabooks.org/","https://openstax.org/subjects","https://wikisource.org/"};
    private ParcelFileDescriptor pdfFd; private Bitmap pageBitmap;
    private boolean recent=false; private int font=19, theme=0;
    private String query=""; private Book coverTarget; private float brightnessStart; private long readingStarted; private final ArrayDeque<Uri> importQueue=new ArrayDeque<>(); private final ArrayDeque<String[]> downloadQueue=new ArrayDeque<>(); private android.speech.tts.TextToSpeech speech; private boolean speechReady=false, autoScroll=false; private final Handler readerHandler=new Handler(Looper.getMainLooper()); private int lineGap=5, marginExtra=0, letterGap=0;
    private int lang=0, gestures=3; private boolean reverse=false; private float downX,downY; private long downTime; private boolean tracking=false;
    private String tr(String zh,String ja,String en){return lang==1?ja:lang==2?en:zh;}
    private int widthDp(){return getResources().getConfiguration().screenWidthDp;}
    private boolean landscape(){return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;}
    private boolean compact(){return getResources().getConfiguration().screenHeightDp<480;}
    private int readingAnchor(){if(pageIndex!=null&&!continuous())return pageStart;TextView body=readingBody();if(body==null||body.getLayout()==null)return -1;int y=Math.max(0,readerScroll.getScrollY()-body.getPaddingTop());return pageStart+body.getLayout().getLineStart(body.getLayout().getLineForVertical(y));}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        remember();super.onConfigurationChanged(config);
        if(browser!=null){browser.requestLayout();return;}
        if(active!=null){refresh();return;}
        if(sourcesOpen){sources();return;}
        int y=shelf!=null&&shelf.getParent() instanceof ScrollView?((ScrollView)shelf.getParent()).getScrollY():0;home();if(shelf.getParent() instanceof ScrollView){ScrollView target=(ScrollView)shelf.getParent();target.post(()->target.scrollTo(0,y));}
    }
    private static class Book {
        String id,title,author,type;
        int page=0,offset=0,anchor=-1; long opened=0;
        Book(JSONObject j){id=j.optString("id");title=j.optString("title");author=j.optString("author");type=j.optString("type");page=j.optInt("page");offset=j.optInt("offset");anchor=j.optInt("anchor",-1);opened=j.optLong("opened");}
        JSONObject json() throws JSONException{return new JSONObject().put("id",id).put("title",title).put("author",author).put("type",type).put("page",page).put("offset",offset).put("anchor",anchor).put("opened",opened);}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);speech=new android.speech.tts.TextToSpeech(this,status->speechReady=status==android.speech.tts.TextToSpeech.SUCCESS);load();home();if(b!=null){recent=b.getBoolean("recent",false);String id=b.getString("active");if(id!=null){for(Book book:books)if(book.id.equals(id)){open(book);return;}}home();}}
    @Override protected void onSaveInstanceState(Bundle b){remember();b.putBoolean("recent",recent);if(active!=null)b.putString("active",active.id);super.onSaveInstanceState(b);}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private void load(){
        try{JSONArray a=new JSONArray(getPreferences(0).getString("books","[]"));for(int i=0;i<a.length();i++){Book b=new Book(a.getJSONObject(i));if(file(b).exists())books.add(b);}}catch(Exception ignored){}
        lineGap=getPreferences(0).getInt("lineGap",5);marginExtra=getPreferences(0).getInt("marginExtra",0);letterGap=getPreferences(0).getInt("letterGap",0);font=getPreferences(0).getInt("font",19);theme=getPreferences(0).getInt("theme",0);lang=getPreferences(0).getInt("lang",0);gestures=getPreferences(0).getInt("gestures",3);reverse=getPreferences(0).getBoolean("reverse",false);
    }
    private void save(){try{JSONArray a=new JSONArray();for(Book b:books)a.put(b.json());getPreferences(0).edit().putString("books",a.toString()).putInt("lineGap",lineGap).putInt("marginExtra",marginExtra).putInt("letterGap",letterGap).putInt("font",font).putInt("theme",theme).putInt("lang",lang).putInt("gestures",gestures).putBoolean("reverse",reverse).apply();}catch(Exception ignored){}}
    private File file(Book b){return new File(getFilesDir(),b.id+"."+b.type);}
    private File coverFile(Book b){return new File(getFilesDir(),b.id+".cover.jpg");}
    private void extractCover(Book b){File target=coverFile(b);if(target.exists())return;try{Bitmap image=BookFormats.cover(file(b),b.type);if(image!=null){try(FileOutputStream out=new FileOutputStream(target)){image.compress(Bitmap.CompressFormat.JPEG,90,out);}finally{image.recycle();}}}catch(Exception ignored){target.delete();}}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private TextView button(String s,Runnable action){TextView t=text(s,16,active!=null?readerAccent:ACCENT);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(40));t.setPadding(dp(12),dp(compact()?7:12),dp(12),dp(compact()?7:12));t.setOnClickListener(v->action.run());return t;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private void screen(int color){
        root=vertical();root.setBackgroundColor(color);setContentView(root);
        getWindow().setStatusBarColor(color);getWindow().setNavigationBarColor(color);
        getWindow().getDecorView().setSystemUiVisibility(color==0xff171717?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private void home(){
        remember();loadGeneration++;cancelPages();textLoading=false;cachedText=null;cachedChapters=null;cachedTextBook=null;pendingEpubFragment="";closeRich();tabletDetail=null;autoScroll=false;if(speech!=null)speech.stop();closeBrowser();sourcesOpen=false;closePdf();active=null;epub=null;comicPages=null;readerScroll=null;controls=false;screen(PAPER);
        LinearLayout top=horizontal();top.setPadding(dp(22),dp(compact()?2:18),dp(14),dp(4));
        TextView name=text(recent?tr("最近阅读","最近読んだ本","Recently read"):tr("书库","本棚","Library"),compact()?23:32,INK);name.setTypeface(null,Typeface.BOLD);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));TextView add=button("＋",this::pick);add.setContentDescription(tr("导入图书","本を追加","Import book"));add.setBackground(bg(0xffeee8df,24));top.addView(add,new LinearLayout.LayoutParams(dp(44),dp(44)));top.addView(button("⚙",this::libraryTools));root.addView(top);
        TextView sub=text(tr("LEAFBOOKS · 私人书库","LEAFBOOKS · マイライブラリ","LEAFBOOKS · YOUR LIBRARY"),11,0xff81786e);sub.setPadding(dp(24),dp(4),dp(20),dp(16));
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setHint(tr("搜索书籍","本を検索","Search books"));search.setText(query);search.setPadding(dp(14),0,dp(14),0);search.setBackground(bg(0xffefede8,18));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(compact()?36:46));sp.setMargins(dp(22),0,dp(22),dp(compact()?2:10));if(!compact())root.addView(search,sp);
        if(compact())root.addView(search,sp);
        ScrollView sc=new ScrollView(this);shelf=vertical();shelf.setPadding(dp(14),dp(10),dp(14),dp(16));sc.addView(shelf);if(widthDp()>=840){LinearLayout split=horizontal();split.setGravity(Gravity.TOP);split.addView(sc,new LinearLayout.LayoutParams(0,-1,3));tabletDetail=vertical();tabletDetail.setPadding(dp(22),dp(20),dp(22),dp(20));tabletDetail.setBackground(bg(0xfff0ede7,16));LinearLayout.LayoutParams detail=new LinearLayout.LayoutParams(0,-1,2);detail.setMargins(dp(4),dp(8),dp(16),dp(8));split.addView(tabletDetail,detail);root.addView(split,new LinearLayout.LayoutParams(-1,0,1));tabletDetail.addView(text(tr("选择一本书","本を選択","Select a book"),22,INK));}else root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=horizontal();nav.setBackgroundColor(0xfff5f2ed);
        nav.addView(button(tr("▤  书库","▤  本棚","▤  Library"),()->{recent=false;query="";home();}),new LinearLayout.LayoutParams(0,dp(compact()?42:56),1));
        nav.addView(button(tr("◷  最近阅读","◷  最近読んだ本","◷  Recent"),()->{recent=true;query="";home();}),new LinearLayout.LayoutParams(0,dp(compact()?42:56),1));
        nav.addView(button(tr("◎  书源","◎  書籍サイト","◎  Sources"),this::sources),new LinearLayout.LayoutParams(0,dp(compact()?42:56),1));root.addView(nav);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){query=s.toString();drawShelf();}public void afterTextChanged(Editable e){}});
        root.setFocusableInTouchMode(true);root.requestFocus();drawShelf();migrateCovers();
    }
    private boolean coverMigrationRunning=false;
    private void migrateCovers(){
        if(coverMigrationRunning)return;ArrayList<Book> pending=new ArrayList<>();
        for(Book b:books)if(!coverFile(b).exists()&&!getPreferences(0).getBoolean("cover_attempt_"+b.id,false))pending.add(b);
        if(pending.isEmpty())return;coverMigrationRunning=true;
        new Thread(()->{for(Book b:pending){extractCover(b);getPreferences(0).edit().putBoolean("cover_attempt_"+b.id,true).apply();}runOnUiThread(()->{coverMigrationRunning=false;if(active==null&&!sourcesOpen&&shelf!=null&&!isFinishing())drawShelf();});}).start();
    }
    private void drawShelf(){
        shelf.removeAllViews();ArrayList<Book> list=new ArrayList<>();
        for(Book b:books)if((!recent||b.opened>0)&&(b.title+" "+b.author+" "+getPreferences(0).getString("category_"+b.id,"")).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))list.add(b);
        if(recent)list.sort((a,b)->Long.compare(b.opened,a.opened));
        if(list.isEmpty()){TextView empty=text(books.isEmpty()?tr("从这里开启下一段故事。\n\n导入 EPUB、PDF 或 TXT 文件。","次の物語をここから。\n\nEPUB、PDF、TXT を追加してください。","Your next story starts here.\n\nImport an EPUB, PDF or TXT file."):tr("没有匹配的书籍","該当する本がありません","No matching books"),18,0xff81786e);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(compact()?16:60),dp(16),dp(compact()?16:60));shelf.addView(empty);return;}
        TextView count=text(tr("共 "+list.size()+" 本书",list.size()+" 冊",list.size()+" books"),13,0xff81786e);count.setPadding(dp(8),0,0,dp(12));shelf.addView(count);
        int cols=Math.max(1,Math.min(8,((tabletDetail==null?widthDp():widthDp()*3/5)-28)/(compact()?128:154)));
        int coverHeight=Math.max(90,Math.min(compact()?155:280,Math.round((((tabletDetail==null?widthDp():widthDp()*3/5)-28f)/cols-16)*1.43f)));
        for(int i=0;i<list.size();i+=cols){
            LinearLayout row=horizontal();row.setGravity(Gravity.TOP);
            for(int j=0;j<cols;j++){
                LinearLayout cell=vertical();cell.setPadding(dp(10),0,dp(10),dp(24));row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
                if(i+j>=list.size())continue;Book b=list.get(i+j);
                LinearLayout cover=vertical();cover.setBackground(bg(COVERS[Math.floorMod(b.id.hashCode(),COVERS.length)],6));cover.setPadding(dp(14),dp(16),dp(12),dp(16));cover.setGravity(Gravity.CENTER_VERTICAL);
                TextView kind=text(b.type.toUpperCase(Locale.ROOT),11,0xffeee3d2);cover.addView(kind);
                TextView title=text(b.title,21,Color.WHITE);title.setTypeface(Typeface.SERIF,Typeface.BOLD);title.setMaxLines(5);cover.addView(title,new LinearLayout.LayoutParams(-1,0,1));
                TextView author=text(b.author.isEmpty()?"LEAFBOOKS":b.author,12,0xffeee3d2);author.setMaxLines(2);cover.addView(author);BitmapFactory.Options coverOptions=new BitmapFactory.Options();coverOptions.inSampleSize=2;Bitmap originalCover=BitmapFactory.decodeFile(coverFile(b).getAbsolutePath(),coverOptions);if(originalCover!=null){ImageView image=new ImageView(this);image.setImageBitmap(originalCover);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setBackground(bg(0xffeeeae2,6));image.setClipToOutline(true);cell.addView(image,new LinearLayout.LayoutParams(-1,dp(coverHeight)));image.setElevation(dp(1));}else{cell.addView(cover,new LinearLayout.LayoutParams(-1,dp(coverHeight)));cover.setElevation(dp(1));}
                TextView label=text(b.title,14,INK);label.setTypeface(null,Typeface.BOLD);label.setMaxLines(2);label.setPadding(0,dp(8),0,0);cell.addView(label);
                cell.addView(text(b.opened==0?tr("尚未阅读","未読","Not started"):(b.type.equals("txt")?tr("继续阅读","続きを読む","Continue reading"):tr("第 "+(b.page+1)+" 页／章",(b.page+1)+" ページ／章","Page / chapter "+(b.page+1))),12,0xff81786e));
                cell.addView(text(getPreferences(0).getInt("progress_"+b.id,0)+"% · "+getPreferences(0).getString("category_"+b.id,""),11,0xff81786e));cell.setOnClickListener(v->{if(tabletDetail!=null)showTabletBook(b);else open(b);});cell.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(b.title).setItems(new String[]{tr("删除书籍","本を削除","Delete book"),tr("更换封面","表紙を変更","Change cover"),tr("编辑分类","分類を編集","Edit category")},(d,w)->{if(w==1){coverTarget=b;Intent coverIntent=new Intent(Intent.ACTION_OPEN_DOCUMENT);coverIntent.setType("image/*");coverIntent.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(coverIntent,101);return;}if(w==2){EditText field=new EditText(this);field.setText(getPreferences(0).getString("category_"+b.id,""));new AlertDialog.Builder(this).setView(field).setPositiveButton("OK",(a,z)->{getPreferences(0).edit().putString("category_"+b.id,field.getText().toString()).apply();drawShelf();}).show();return;}new AlertDialog.Builder(this).setMessage(tr("删除本地书籍副本？","本のローカルコピーを削除しますか？","Remove the local copy?")).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("删除","削除","Delete"),(x,y)->{file(b).delete();coverFile(b).delete();books.remove(b);save();drawShelf();}).show();}).show();return true;});
            }shelf.addView(row);
        }
        
    }
    private void showTabletBook(Book b){if(tabletDetail==null)return;tabletDetail.removeAllViews();BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;Bitmap cover=BitmapFactory.decodeFile(coverFile(b).getAbsolutePath(),options);if(cover!=null){ImageView image=new ImageView(this);image.setImageBitmap(cover);image.setScaleType(ImageView.ScaleType.FIT_CENTER);tabletDetail.addView(image,new LinearLayout.LayoutParams(-1,dp(compact()?100:200)));}TextView title=text(b.title,24,INK);title.setTypeface(null,Typeface.BOLD);tabletDetail.addView(title);tabletDetail.addView(text(b.author,15,INK));tabletDetail.addView(text(getPreferences(0).getInt("progress_"+b.id,0)+"%",15,INK));tabletDetail.addView(button(tr("开始／继续阅读","読む","Read"),()->open(b)));}
    private int coverAccent(Book b){BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;Bitmap cover=BitmapFactory.decodeFile(coverFile(b).getAbsolutePath(),o);if(cover==null)return ACCENT;try{long rr=0,gg=0,bb=0,n=0;for(int y=0;y<cover.getHeight();y++)for(int x=0;x<cover.getWidth();x++){int c=cover.getPixel(x,y);float[] hsv=new float[3];Color.colorToHSV(c,hsv);if(hsv[1]>.2f&&hsv[2]>.2f){rr+=Color.red(c);gg+=Color.green(c);bb+=Color.blue(c);n++;}}if(n==0)return ACCENT;float[] hsv=new float[3];Color.colorToHSV(Color.rgb((int)(rr/n),(int)(gg/n),(int)(bb/n)),hsv);hsv[1]=Math.min(.55f,hsv[1]);hsv[2]=dark()?.83f:.48f;return Color.HSVToColor(hsv);}finally{cover.recycle();}}
    private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,IMPORT);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;if((req==102||req==103)&&data.getData()!=null){backup(data.getData(),req==102);return;}if(req==101&&coverTarget!=null&&data.getData()!=null){try(InputStream in=getContentResolver().openInputStream(data.getData())){Bitmap b=BookFormats.bitmap(BookFormats.read(in,32*1024*1024),600);if(b!=null){try(FileOutputStream out=new FileOutputStream(coverFile(coverTarget))){b.compress(Bitmap.CompressFormat.JPEG,90,out);}b.recycle();drawShelf();}}catch(Exception e){toast("Cover unavailable");}coverTarget=null;}else if(req==IMPORT){if(data.getClipData()!=null){for(int j=0;j<data.getClipData().getItemCount();j++)importQueue.add(data.getClipData().getItemAt(j).getUri());}else if(data.getData()!=null)importQueue.add(data.getData());nextImport();}}
    private void libraryTools(){new AlertDialog.Builder(this).setItems(new String[]{tr("软件设置","設定","Settings"),tr("批量删除","一括削除","Batch delete"),tr("阅读统计","読書統計","Reading statistics"),tr("导出备份","バックアップ","Export backup"),tr("恢复备份","復元","Restore backup"),Disclaimer.title(lang)},(d,w)->{if(w==0)appSettings();else if(w==1){ArrayList<Book> list=new ArrayList<>(books);boolean[] selected=new boolean[list.size()];String[] labels=new String[list.size()];for(int i=0;i<labels.length;i++)labels[i]=list.get(i).title;new AlertDialog.Builder(this).setMultiChoiceItems(labels,selected,(a,i,on)->selected[i]=on).setPositiveButton(tr("删除","削除","Delete"),(a,i)->{for(int j=0;j<selected.length;j++)if(selected[j]){Book b=list.get(j);file(b).delete();coverFile(b).delete();books.remove(b);}save();drawShelf();}).setNegativeButton("Cancel",null).show();}else if(w==2){StringBuilder out=new StringBuilder();for(Book b:books)out.append(b.title).append(" · ").append(getPreferences(0).getLong("reading_ms_"+b.id,0)/60000).append(" min\n");new AlertDialog.Builder(this).setMessage(out.toString()).setPositiveButton("OK",null).show();}else if(w==5){showDisclaimer();}else{Intent i=new Intent(w==3?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);i.setType("application/zip");i.addCategory(Intent.CATEGORY_OPENABLE);if(w==3)i.putExtra(Intent.EXTRA_TITLE,"LeafBooks-backup.zip");startActivityForResult(i,w==3?102:103);}}).show();}
    private void nextImport(){if(!importQueue.isEmpty())importBook(importQueue.removeFirst());else drainDownloads();} private void importBook(Uri uri){
        String name="file".equals(uri.getScheme())?new File(uri.getPath()).getName().replaceFirst("^[0-9a-f-]{36}-",""):"book";
        try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}catch(Exception ignored){}
        if(name==null)name="book";final String original=name;
        int dot=name.lastIndexOf('.');String type=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
        if(!BookFormats.TYPES.contains(type)){toast(tr("暂不支持此格式，请转换为 EPUB 或 PDF","未対応形式です。EPUB または PDF に変換してください","Unsupported format. Convert to EPUB or PDF."));nextImport();return;}
        final String title=name.substring(0,dot);
        ProgressDialog dialog=new ProgressDialog(this);dialog.setMessage(tr("正在导入书籍…","本を追加中…","Importing book…"));dialog.setCancelable(false);dialog.show();
        new Thread(()->{
            Book b=null;
            try{
                b=new Book(new JSONObject().put("id",UUID.randomUUID().toString()).put("title",title).put("type",type));
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file(b))){
                    if(in==null)throw new IOException("Cannot open file");byte[] buf=new byte[32768];int n;long total=0;
                    while((n=in.read(buf))!=-1){total+=n;if(total>128L*1024*1024)throw new IOException("Book exceeds 128 MB");out.write(buf,0,n);}
                }
                String digest=digest(file(b));for(Book existing:books){if(digest.equals(digest(file(existing))))throw new IOException("Duplicate book");}if(type.equals("epub")){Epub e=Epub.read(file(b));if(!e.title.isEmpty())b.title=e.title;b.author=e.author;}
                if(type.equals("pdf")){try(ParcelFileDescriptor p=ParcelFileDescriptor.open(file(b),ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer r=new PdfRenderer(p)){if(r.getPageCount()<1)throw new IOException("Empty PDF");}}
                if(type.equals("cbz"))BookFormats.comic(file(b));
                else if(!type.equals("epub")&&!type.equals("pdf")&&!BookFormats.image("x."+type))BookFormats.text(file(b),type);
                extractCover(b);getPreferences(0).edit().putBoolean("cover_attempt_"+b.id,true).apply();
                Book done=b;runOnUiThread(()->{if("file".equals(uri.getScheme()))new File(uri.getPath()).delete();dialog.dismiss();books.add(done);save();query="";recent=false;home();nextImport();});
            }catch(Exception e){if(b!=null){file(b).delete();coverFile(b).delete();}runOnUiThread(()->{if("file".equals(uri.getScheme()))new File(uri.getPath()).delete();dialog.dismiss();toast(tr("无法导入：","追加できません：","Cannot import: ")+original);nextImport();});}
        }).start();
    }
    private SeekBar settingSlider(LinearLayout pane,String label,int max,int value){pane.addView(text(label,14,INK));SeekBar bar=new SeekBar(this);bar.setMax(max);bar.setProgress(value);pane.addView(bar);return bar;}
    @Override public boolean onKeyDown(int key,KeyEvent event){if(active!=null&&(key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN)){turn(key==KeyEvent.KEYCODE_VOLUME_DOWN?1:-1);return true;}return super.onKeyDown(key,event);}
    private void showTranslation(String selected,String target){new AlertDialog.Builder(this).setTitle(tr("在线翻译","オンライン翻訳","Online translation")).setMessage(tr("所选文字将发送到 Google 翻译。","選択した文をGoogle翻訳に送信します。","Selected text will be sent to Google Translate.")).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("翻译","翻訳","Translate"),(d,w)->{WebView translation=new WebView(this);translation.getSettings().setJavaScriptEnabled(true);translation.getSettings().setDomStorageEnabled(true);translation.getSettings().setAllowFileAccess(false);translation.getSettings().setAllowContentAccess(false);translation.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);translation.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return !https(request.getUrl().toString());}});AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr("翻译结果","翻訳結果","Translation")).setView(translation).setPositiveButton("OK",null).create();dialog.setOnDismissListener(x->{translation.stopLoading();translation.destroy();});dialog.show();translation.loadUrl("https://translate.google.com/?sl=auto&tl="+target+"&text="+Uri.encode(selected)+"&op=translate");}).show();}
    private void applyHighlights(TextView body){String marks=getPreferences(0).getString("highlight_"+active.id+"_"+active.page,"");if(marks.isEmpty())return;android.text.SpannableString value=new android.text.SpannableString(body.getText());for(String mark:marks.split(";")){try{String[] p=mark.split(",");int a=Integer.parseInt(p[0]),b=Integer.parseInt(p[1]),c=Integer.parseInt(p[2]);a=Math.max(0,a-pageStart);b=Math.min(value.length(),b-pageStart);if(b>a&&a<value.length())value.setSpan(new android.text.style.BackgroundColorSpan(c),a,b,33);}catch(Exception ignored){}}body.setText(value,TextView.BufferType.SPANNABLE);}
    private TextView readingBody(){return readerScroll!=null&&readerScroll.getChildAt(0) instanceof TextView?(TextView)readerScroll.getChildAt(0):null;}
    private void readerTools(){String[] options={tr("全文搜索","全文検索","Search text"),tr("朗读","読み上げ","Read aloud"),tr("停止朗读","読み上げ停止","Stop speech"),tr("自动滚动","自動スクロール","Auto scroll"),tr("书签与笔记","しおりとメモ","Bookmarks and notes"),tr("软件设置","設定","Settings"),tr("剩余阅读时间","残り時間","Estimated time")};new AlertDialog.Builder(this).setItems(options,(d,w)->{switch(w){case 0:searchText();break;case 1:readAloud();break;case 2:if(speech!=null)speech.stop();break;case 3:if(pdf!=null||comicPages!=null||BookFormats.image("x."+active.type)){toast(tr("固定页格式不支持自动滚动","固定ページは自動スクロール非対応","Auto scroll is for text books"));break;}remember();autoScroll=!autoScroll;if(autoScroll&&!continuous()){getPreferences(0).edit().putBoolean("continuous_text",true).apply();refresh();}if(autoScroll){readerHandler.removeCallbacks(scrollRunnable);readerHandler.postDelayed(scrollRunnable,100);}break;case 4:notes();break;case 5:appSettings();break;case 6:estimateRemaining();break;}}).show();}
    private void estimateRemaining(){try{if(pdf!=null||comicPages!=null){toast("约 "+Math.max(0,total()-active.page-1)+" 分钟（按每页1分钟估算）");return;}long chars=0;for(int i=active.page;i<total();i++){String t=(epub!=null?Epub.chapter(file(active),epub.chapters.get(i)):BookFormats.text(file(active),active.type)).toString();chars+=i==active.page?Math.max(0,t.length()-Math.max(0,readingAnchor())):t.length();}toast("约 "+Math.max(1,(chars+399)/400)+" 分钟（每分钟400字符）");}catch(Exception e){toast("Estimate unavailable");}}
    private final Runnable scrollRunnable=this::scrollTick;
    private void scrollTick(){if(!autoScroll||active==null||readerScroll==null)return;if(pageBusy){readerHandler.postDelayed(scrollRunnable,100);return;}int y=readerScroll.getScrollY();readerScroll.scrollBy(0,dp(1));if(y==readerScroll.getScrollY()){if(pageIndex!=null&&pageEnd<pageIndex.text.length())turn(1);else if(epub!=null&&active.page+1<total())move(1);else{autoScroll=false;return;}}readerHandler.postDelayed(scrollRunnable,35);}
    private void readAloud(){TextView body=readingBody();if(!speechReady||body==null||pageIndex==null){toast(tr("朗读不可用","読み上げ不可","Speech unavailable"));return;}new AlertDialog.Builder(this).setItems(new String[]{"中文","日本語","English"},(d,w)->{Locale locale=w==0?Locale.CHINESE:w==1?Locale.JAPANESE:Locale.ENGLISH;if(speech.setLanguage(locale)<0){toast(tr("请安装系统语音","音声をインストールしてください","Install system voice"));return;}if(pageIndex==null)return;String content=pageIndex.text;int start=Math.max(0,readingAnchor());speech.stop();final Book spokenBook=active;textWorker.execute(()->{for(int i=start;i<content.length()&&active==spokenBook&&!Thread.currentThread().isInterrupted();){int end=Math.min(i+3000,content.length());if(end<content.length()&&Character.isHighSurrogate(content.charAt(end-1)))end--;speech.speak(content.substring(i,end),TextToSpeechQueue(),null,"leaf-"+i);i=end;}});}).show();}
    private int TextToSpeechQueue(){return android.speech.tts.TextToSpeech.QUEUE_ADD;}
    private void searchText(){EditText input=new EditText(this);new AlertDialog.Builder(this).setTitle(tr("搜索文字","文字検索","Search text")).setView(input).setPositiveButton(tr("搜索","検索","Search"),(d,w)->{
        final String q=input.getText().toString();final Book book=active;final Epub chapters=epub;final String current=cachedTextBook==book?cachedText:null;if(q.isEmpty()||book==null||pdf!=null||comicPages!=null)return;
        textWorker.execute(()->{try{ArrayList<String> hits=new ArrayList<>();ArrayList<Integer> pages=new ArrayList<>(),positions=new ArrayList<>();
            for(int p=0;p<(chapters==null?1:chapters.chapters.size())&&hits.size()<100;p++){String content=chapters==null?(current!=null?current:BookFormats.text(file(book),book.type).toString()):Epub.chapter(file(book),chapters.chapters.get(p)).toString();for(int i=0;i+q.length()<=content.length()&&hits.size()<100;i++){if(content.regionMatches(true,i,q,0,q.length())){pages.add(p);positions.add(i);hits.add((p+1)+" · "+content.substring(Math.max(0,i-15),Math.min(content.length(),i+q.length()+30)));i+=q.length()-1;}}}
            runOnUiThread(()->{if(active!=book||isDestroyed())return;if(hits.isEmpty()){toast(tr("没有结果","結果なし","No results"));return;}new AlertDialog.Builder(this).setItems(hits.toArray(new String[0]),(a,b)->{if(active!=book)return;active.page=pages.get(b);active.offset=0;active.anchor=positions.get(b);if(chapters!=null)getPreferences(0).edit().putBoolean("rich_epub",false).apply();refresh();}).show();});
        }catch(Exception e){runOnUiThread(()->toast("Search unavailable"));}});
    }).setNegativeButton(tr("取消","キャンセル","Cancel"),null).show();}
    private void notes(){if(active==null)return;remember();String key="notes_"+active.id;JSONArray a;try{a=new JSONArray(getPreferences(0).getString(key,"[]"));}catch(Exception e){a=new JSONArray();}final JSONArray entries=a;String[] labels=new String[a.length()];for(int i=0;i<labels.length;i++){JSONObject n=a.optJSONObject(i);labels[i]=(n.optInt("page")+1)+" · "+n.optString("text");}new AlertDialog.Builder(this).setTitle(tr("书签与笔记","しおりとメモ","Bookmarks and notes")).setItems(labels,(d,w)->{JSONObject n=entries.optJSONObject(w);active.page=n.optInt("page");active.offset=n.optInt("offset");active.anchor=n.optInt("anchor",-1);refresh();}).setPositiveButton(tr("添加","追加","Add"),(d,w)->{EditText input=new EditText(this);new AlertDialog.Builder(this).setView(input).setPositiveButton(tr("保存","保存","Save"),(x,y)->{try{entries.put(new JSONObject().put("page",active.page).put("offset",active.offset).put("anchor",active.anchor).put("text",input.getText().toString()));getPreferences(0).edit().putString(key,entries.toString()).apply();}catch(Exception ignored){}}).show();}).show();}
    private void backup(Uri uri,boolean export){if(export)save();new Thread(()->{try{if(export){try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(getContentResolver().openOutputStream(uri))){JSONObject meta=new JSONObject(getPreferences(0).getAll());z.putNextEntry(new java.util.zip.ZipEntry("preferences.json"));z.write(meta.toString().getBytes(StandardCharsets.UTF_8));z.closeEntry();for(File f:getFilesDir().listFiles()){if(!f.isFile()||!f.getName().matches("[a-f0-9-]{36}\\.[a-z0-9.]+"))continue;z.putNextEntry(new java.util.zip.ZipEntry(f.getName()));try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)z.write(buf,0,n);}z.closeEntry();}}}else{File stage=new File(getCacheDir(),"restore-"+UUID.randomUUID());stage.mkdirs();JSONObject meta=null;long total=0;try(java.util.zip.ZipInputStream z=new java.util.zip.ZipInputStream(getContentResolver().openInputStream(uri))){java.util.zip.ZipEntry e;while((e=z.getNextEntry())!=null){String name=e.getName();if(name.equals("preferences.json")){meta=new JSONObject(new String(BookFormats.read(z,8*1024*1024),StandardCharsets.UTF_8));continue;}if(!name.matches("[a-f0-9-]{36}\\.[a-z0-9.]+"))continue;try(OutputStream out=new FileOutputStream(new File(stage,name))){byte[] buf=new byte[32768];int n;long size=0;while((n=z.read(buf))!=-1){size+=n;total+=n;if(size>128L*1024*1024||total>1024L*1024*1024)throw new IOException("Backup too large");out.write(buf,0,n);}}}}if(meta==null)throw new IOException("Missing metadata");JSONArray imported=new JSONArray(meta.optString("books","[]"));final JSONObject restored=meta;runOnUiThread(()->{try{for(int j=0;j<imported.length();j++){Book b=new Book(imported.getJSONObject(j));if(!b.id.matches("[a-f0-9-]{36}")||!BookFormats.TYPES.contains(b.type))continue;boolean exists=false;for(Book old:books)if(old.id.equals(b.id))exists=true;if(exists)continue;File src=new File(stage,b.id+"."+b.type);if(!src.exists()||!src.renameTo(file(b)))continue;new File(stage,b.id+".cover.jpg").renameTo(coverFile(b));books.add(b);for(String prefix:new String[]{"notes_","category_","progress_","reading_ms_"}){String k=prefix+b.id;if(restored.has(k)){Object val=restored.opt(k);SharedPreferences.Editor ed=getPreferences(0).edit();if(val instanceof Number){if(prefix.equals("progress_"))ed.putInt(k,((Number)val).intValue());else ed.putLong(k,((Number)val).longValue());}else ed.putString(k,String.valueOf(val));ed.apply();}}}save();home();toast("Backup restored");}catch(Exception e){toast("Restore failed");}finally{for(File f:stage.listFiles())f.delete();stage.delete();}});return;}runOnUiThread(()->toast("Backup exported"));}catch(Exception e){runOnUiThread(()->toast("Backup failed"));}}).start();}
    private String digest(File f)throws Exception{java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)md.update(buf,0,n);}return android.util.Base64.encodeToString(md.digest(),android.util.Base64.NO_WRAP);} private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private String cachedText; private TxtChapters cachedChapters; private Book cachedTextBook; private int loadGeneration; private boolean textLoading; private final java.util.concurrent.ExecutorService textWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private void open(Book b){
        active=b;readerAccent=coverAccent(b);readingStarted=SystemClock.elapsedRealtime();controls=false;active.opened=System.currentTimeMillis();save();
        try{
            if(b.type.equals("epub"))epub=Epub.read(file(b));
            else if(b.type.equals("pdf")){pdfFd=ParcelFileDescriptor.open(file(b),ParcelFileDescriptor.MODE_READ_ONLY);pdf=new PdfRenderer(pdfFd);}
            else if(b.type.equals("cbz"))comicPages=BookFormats.comic(file(b));
            if(epub==null&&pdf==null&&comicPages==null&&!BookFormats.image("x."+b.type)){loadPlain(b);return;}
            render();
        }catch(Exception e){toast(tr("无法打开书籍","本を開けません","Cannot open book"));home();}
    }
    private void loadPlain(Book b){
        final int generation=++loadGeneration;textLoading=true;readerScroll=null;screen(paper());
        root.addView(button(tr("‹ 书库","‹ 本棚","‹ Library"),this::home));
        ProgressBar loading=new ProgressBar(this);root.addView(loading,new LinearLayout.LayoutParams(-1,dp(48)));
        root.addView(text(tr("正在加载书籍…","読み込み中…","Loading book…"),16,ink()));
        textWorker.execute(()->{try{String value=BookFormats.text(file(b),b.type).toString();TxtChapters detected="txt".equalsIgnoreCase(b.type)?TxtChapters.detect(value):null;runOnUiThread(()->{if(generation!=loadGeneration||active!=b||isFinishing()||isDestroyed())return;cachedText=value;cachedChapters=detected;cachedTextBook=b;textLoading=false;refresh();});}catch(Exception e){runOnUiThread(()->{if(generation==loadGeneration&&active==b&&!isDestroyed()){textLoading=false;toast(tr("无法打开书籍","本を開けません","Cannot open book"));home();}});}});
    }
    private int total(){return epub!=null?epub.chapters.size():pdf!=null?pdf.getPageCount():comicPages!=null?comicPages.size():1;}
    private boolean dark(){return theme==2||theme==3||(theme==4&&(getResources().getConfiguration().uiMode&48)==32);} private int paper(){return theme==3?Color.BLACK:dark()?0xff171717:theme==1?0xfff3e6ca:PAPER;}
    private int ink(){return dark()?0xffe5dfd4:INK;}
    private void remember(){if(active!=null){if(readingStarted>0){long now=SystemClock.elapsedRealtime();String key="reading_ms_"+active.id;getPreferences(0).edit().putLong(key,getPreferences(0).getLong(key,0)+Math.max(0,now-readingStarted)).apply();readingStarted=now;}if(readerScroll!=null&&pageIndex!=null){if(!pageBusy){int anchor=readingAnchor();if(anchor>=0)active.anchor=anchor;active.offset=0;float progress=active.anchor/(float)Math.max(1,pageIndex.text.length());getPreferences(0).edit().putInt("progress_"+active.id,Math.min(100,(int)(100*(active.page+progress)/Math.max(1,total())))).apply();}}else if(readerScroll!=null&&!pageBusy&&(!(richView instanceof ReaderWebView)||((ReaderWebView)richView).ready)){if(richView!=null)active.anchor=-1;active.offset=richView!=null?(getPreferences(0).getBoolean("vertical_epub",false)?richView.getScrollX():-1-(richView instanceof ReaderWebView?((ReaderWebView)richView).logicalPage:Math.max(0,Math.round(richView.getScrollX()/(float)Math.max(1,richView.getWidth()))))):readerScroll.getScrollY();View child=readerScroll.getChildAt(0);float fraction=richView!=null?0:child==null?0:Math.max(0,Math.min(1f,active.offset/(float)Math.max(1,child.getHeight()-readerScroll.getHeight())));getPreferences(0).edit().putInt("progress_"+active.id,Math.min(100,(int)(100*(active.page+fraction)/Math.max(1,total())))).apply();}save();}}
    private void closePdf(){if(pdf!=null){try{pdf.close();}catch(Exception ignored){}pdf=null;}if(pdfFd!=null){try{pdfFd.close();}catch(Exception ignored){}pdfFd=null;}if(pageBitmap!=null){pageBitmap.recycle();pageBitmap=null;}}
    private void closeRich(){if(richView!=null){richView.stopLoading();if(richView.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)richView.getParent()).removeView(richView);richView.destroy();richView=null;}}
    private void render()throws Exception{cancelPages();closeRich();
        active.page=Math.max(0,Math.min(total()-1,active.page));readerAccent=coverAccent(active);screen(paper());
        if(pageBitmap!=null){pageBitmap.recycle();pageBitmap=null;}
        LinearLayout bar=horizontal();bar.addView(button(tr("‹ 书库","‹ 本棚","‹ Library"),this::home));
        TextView title=text(epub==null?active.title:epub.chapters.get(active.page).name,15,ink());readerTitle=title;title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(button("≡",this::contents));bar.addView(button("Aa",this::settings));bar.addView(button("⋯",this::readerTools));FrameLayout readerStage=new FrameLayout(this);root.addView(readerStage,new LinearLayout.LayoutParams(-1,0,1));readerBar=bar;bar.setBackgroundColor(paper());bar.setElevation(dp(5));applyControls();
        readerScroll=new ScrollView(this){@Override public boolean onInterceptTouchEvent(MotionEvent e){if(!continuous()&&getChildAt(0) instanceof TextView)return false;return super.onInterceptTouchEvent(e);}@Override public boolean onTouchEvent(MotionEvent e){if(!continuous()&&getChildAt(0) instanceof TextView)return true;return super.onTouchEvent(e);}};readerScroll.setFillViewport(true);readerStage.addView(readerScroll,new FrameLayout.LayoutParams(-1,-1));readerStage.addView(bar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        if(epub!=null&&!continuous()&&getPreferences(0).getBoolean("rich_epub",true)){renderRich();return;}if(pdf!=null){
            try(PdfRenderer.Page p=pdf.openPage(active.page)){
                float scale=Math.min(2f,Math.min(1800f/p.getWidth(),2400f/p.getHeight()));
                pageBitmap=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*scale)),Math.max(1,Math.round(p.getHeight()*scale)),Bitmap.Config.ARGB_8888);pageBitmap.eraseColor(Color.WHITE);p.render(pageBitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            }
            if(getPreferences(0).getBoolean("pdf_crop",false))pageBitmap=cropWhite(pageBitmap);ImageView im=new ImageView(this);im.setAdjustViewBounds(false);im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setImageBitmap(pageBitmap);readerScroll.addView(im,new ScrollView.LayoutParams(-1,-1));attachZoom(im);{ScrollView viewport=readerScroll;viewport.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,orr,ob)->{int h=bottom-top;if(h>0&&im.getLayoutParams().height!=h){im.getLayoutParams().height=h;im.requestLayout();}});}
        }else if(comicPages!=null||BookFormats.image("x."+active.type)){
            if(comicPages!=null)pageBitmap=BookFormats.comicPage(file(active),comicPages.get(active.page),1800);else try(InputStream in=new FileInputStream(file(active))){pageBitmap=BookFormats.bitmap(BookFormats.read(in,32*1024*1024),1800);}
            if(pageBitmap==null)throw new IOException("Invalid image");ImageView im=new ImageView(this);im.setAdjustViewBounds(false);im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setImageBitmap(pageBitmap);readerScroll.addView(im,new ScrollView.LayoutParams(-1,-1));{ScrollView viewport=readerScroll;viewport.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,orr,ob)->{int h=bottom-top;if(h>0&&im.getLayoutParams().height!=h){im.getLayoutParams().height=h;im.requestLayout();}});}
        }else{
            TextView body=text("",font,ink());body.setTypeface(Typeface.SERIF);body.setGravity(Gravity.TOP|Gravity.START);body.setIncludeFontPadding(false);if(Build.VERSION.SDK_INT>=28)body.setFallbackLineSpacing(false);body.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);body.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);body.setLineSpacing(dp(lineGap),1.15f);body.setLetterSpacing(letterGap/100f);body.setTextIsSelectable(true);body.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback(){public boolean onCreateActionMode(android.view.ActionMode m,Menu menu){menu.add(0,901,0,tr("标记","マーカー","Highlight"));menu.add(0,902,1,tr("查询","検索","Lookup"));menu.add(0,903,2,tr("翻译","翻訳","Translate"));return true;}public boolean onPrepareActionMode(android.view.ActionMode m,Menu menu){return false;}public boolean onActionItemClicked(android.view.ActionMode m,MenuItem item){int a=body.getSelectionStart(),b=body.getSelectionEnd();if(a<0||b<=a)return false;if(item.getItemId()==901){final int start=pageStart+a,end=pageStart+b;final Book markedBook=active;final int chapter=active.page;new AlertDialog.Builder(MainActivity.this).setItems(new String[]{"黄色","绿色","蓝色"},(d,w)->{int[] colors={0xffffdf80,0xffa9d9a1,0xffa5c8f4};String key="highlight_"+markedBook.id+"_"+chapter;String old=getPreferences(0).getString(key,"");getPreferences(0).edit().putString(key,old+start+","+end+","+colors[w]+";").apply();if(active==markedBook&&active.page==chapter&&readingBody()==body)applyHighlights(body);}).show();m.finish();return true;}if(item.getItemId()==903){String q=body.getText().subSequence(a,b).toString();new AlertDialog.Builder(MainActivity.this).setItems(new String[]{"中文","日本語","English"},(d,w)->{String target=w==0?"zh-CN":w==1?"ja":"en";try{showTranslation(q,target);}catch(Exception e){toast("No browser");}}).show();m.finish();return true;}if(item.getItemId()==902){String q=body.getText().subSequence(a,b).toString();try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/search?q="+Uri.encode(q+" meaning"))));}catch(Exception e){toast("No browser");}m.finish();return true;}return false;}public void onDestroyActionMode(android.view.ActionMode m){}});
            int margin=Math.max(16,(widthDp()-(landscape()?780:720))/2+20)+marginExtra;
            body.setPadding(dp(margin),dp(compact()?12:20),dp(margin),dp(compact()?16:36));readerScroll.setFillViewport(false);readerScroll.addView(body,new ScrollView.LayoutParams(-1,-2));
            final ScrollView viewport=readerScroll;
            viewport.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{if(viewport==readerScroll&&r-l>0&&b-t>0&&(r-l!=orr-ol||b-t!=ob-ot)){if(pageIndex!=null&&!pageBusy)remember();requestPage(body,viewport,pageBusy&&pendingAnchor>=0?pendingAnchor:active.anchor,active.offset);}});
            pageBusy=true;return;
        }
        int offset=active.offset;ScrollView target=readerScroll;target.post(()->target.scrollTo(0,offset));
    }
    private PagedText pageIndex; private TextView readerTitle; private int pageStart,pageEnd,pageGeneration,pendingAnchor=-1; private boolean pageBusy; private java.util.concurrent.Future<?> pageTask;
    private boolean continuous(){return active!=null&&pdf==null&&comicPages==null&&!BookFormats.image("x."+active.type)&&getPreferences(0).getBoolean("continuous_text",false);}
    private void cancelPages(){pageGeneration++;if(pageTask!=null)pageTask.cancel(true);pageTask=null;pageIndex=null;pageBusy=false;pageStart=pageEnd=0;pendingAnchor=-1;}
    private void requestPage(TextView body,ScrollView viewport,int anchor,int legacyPixels){
        if(body==null||active==null)return;
        int width=viewport.getWidth()-body.getPaddingLeft()-body.getPaddingRight();
        int height=viewport.getHeight()-body.getPaddingTop()-body.getPaddingBottom()-dp(4);
        if(width<=0||height<=0)return;
        final Book book=active;final int chapter=book.page;final Epub chapters=epub;final String cached=cachedTextBook==book?cachedText:null;
        final TextPaint paint=new TextPaint(body.getPaint());final float spacing=body.getLineSpacingExtra(),multiplier=body.getLineSpacingMultiplier();
        final String plainFragment=pendingEpubFragment;pendingEpubFragment="";final PagedText existing=pageIndex;final TxtChapters detected=cachedTextBook==book?cachedChapters:null;final boolean chapterBreaks=getPreferences(0).getBoolean("txt_chapter_breaks",false);final boolean scrolling=continuous();final int generation=++pageGeneration;
        if(pageTask!=null)pageTask.cancel(true);pageBusy=true;pendingAnchor=anchor;
        pageTask=textWorker.submit(()->{try{
            String content=existing!=null?existing.text:chapters!=null?Epub.chapter(file(book),chapters.chapters.get(chapter)).toString():cached!=null?cached:BookFormats.text(file(book),book.type).toString();
            int effectiveAnchor=chapters!=null&&!plainFragment.isEmpty()?Epub.fragmentOffset(file(book),chapters.chapters.get(chapter),plainFragment,content):anchor;
            PagedText index=existing!=null&&existing.width==width&&existing.height==height?existing:new PagedText(content,paint,width,height,spacing,multiplier,detected!=null&&chapterBreaks?detected.offsets():new int[0],effectiveAnchor);
            int page=effectiveAnchor>=0?index.pageFor(effectiveAnchor):index.pageForLegacyPixels(legacyPixels<0?(legacyPixels==Integer.MIN_VALUE?Integer.MAX_VALUE:(int)Math.min(Integer.MAX_VALUE,(-1L-legacyPixels)*height)):legacyPixels);
            int start=page,end=index.end(page);
            if(scrolling){for(int n=1;n<6&&end<content.length();n++){if(chapterBreaks&&detected!=null&&detected.indexAt(end)!=detected.indexAt(start))break;end=index.end(end);}}
            final int last=end;final String visible=content.substring(start,index.displayEnd(start,last));
            runOnUiThread(()->{if(generation!=pageGeneration||viewport!=readerScroll||active!=book||book.page!=chapter||isDestroyed())return;
                pageIndex=index;pageStart=start;pageEnd=last;body.setText(visible);applyHighlights(body);body.scrollTo(0,0);viewport.scrollTo(0,0);if(detected!=null&&readerTitle!=null){int i=detected.indexAt(start);if(i>=0){String label=detected.entries.get(i).title;readerTitle.setText(label.isEmpty()?book.title:label);}}pageBusy=false;pendingAnchor=-1;book.anchor=start;book.offset=0;getPreferences(0).edit().putInt("progress_"+book.id,Math.min(100,(int)(100*(chapter+(last==content.length()?1f:start/(float)Math.max(1,content.length())))/Math.max(1,total())))).apply();save();
                if(scrolling&&anchor>start&&anchor<last)body.post(()->{if(viewport==readerScroll&&generation==pageGeneration&&body.getLayout()!=null)viewport.scrollTo(0,body.getLayout().getLineTop(body.getLayout().getLineForOffset(Math.min(body.length(),anchor-start)))+body.getPaddingTop());});
            });
            if(last<content.length()&&!Thread.currentThread().isInterrupted())index.end(last);
        }catch(java.util.concurrent.CancellationException ignored){}catch(Exception error){runOnUiThread(()->{if(generation==pageGeneration&&viewport==readerScroll){pageBusy=false;toast(tr("分页失败","ページ分割に失敗","Pagination failed"));}});}});
    }
    private static final class ReaderWebView extends WebView {
        boolean ready=false,turning=false;int logicalPage=0,lastPage=0;double stride=0,cssX=0;
        ReaderWebView(Context context){super(context);}
    }
    // Measure the actual CSS viewport, then snap to absolute column coordinates.
    // EPUB authored JavaScript is blocked by a response CSP; only this app-owned script runs.
    private void snapRich(ReaderWebView web,int requested,String fragment,boolean initial){
        if(richView!=web||web.turning)return;
        web.turning=true;
        String target=org.json.JSONObject.quote(fragment==null?"":fragment);
        String script="(function(){var b=document.body,d=document.scrollingElement||document.documentElement;if(!b)return null;"
            +"var pitch=b.getBoundingClientRect().width;if(!(pitch>0))return null;"
            +"var tail=window.__leafbooksTail;if(tail&&tail.parentNode)tail.remove();"
            +"var max=Math.max(0,d.scrollWidth-d.clientWidth),last=Math.max(0,Math.round(max/pitch));"
            +"var wanted="+requested+",frag="+target+";"
            +"if(frag){var el=document.getElementById(frag)||document.getElementsByName(frag)[0];if(el){var left=el.getBoundingClientRect().left+window.scrollX;wanted=Math.floor((left+2)/pitch);}else wanted=0;}"
            +"wanted=Math.max(0,Math.min(last,wanted));"
            +"if(last>0&&max<last*pitch){tail=document.createElement('span');window.__leafbooksTail=tail;tail.style.cssText='position:absolute!important;display:block!important;visibility:hidden!important;pointer-events:none!important;top:0!important;height:1px!important;width:1px!important;left:'+((last+1)*pitch-1)+'px!important';b.appendChild(tail);}"
            +"window.scrollTo(wanted*pitch,0);return [wanted,last,pitch,window.scrollX];})()";
        web.evaluateJavascript(script,value->{if(richView!=web)return;web.turning=false;
            try{JSONArray data=new JSONArray(value);web.logicalPage=data.getInt(0);web.lastPage=data.getInt(1);web.stride=data.getDouble(2);web.cssX=data.getDouble(3);web.ready=true;remember();}
            catch(Exception error){if(initial)web.postDelayed(()->{if(richView==web&&!web.ready)snapRich(web,requested,fragment,false);},180);}
        });
    }
    private void gotoEpub(Epub.TocEntry entry){
        if(active==null||epub==null)return;active.page=entry.chapter;active.offset=0;active.anchor=-1;
        pendingEpubFragment=entry.fragment;save();refresh();
    }
    private void renderRich(){
        final File book=file(active);final String chapter=epub.chapters.get(active.page).path;final int offset=active.offset;
        final String fragment=pendingEpubFragment;pendingEpubFragment="";
        boolean vertical=getPreferences(0).getBoolean("vertical_epub",false),spread=landscape()&&getPreferences(0).getBoolean("spread_epub",false);int margin=16+marginExtra;
        String css="html{background:#"+String.format(Locale.ROOT,"%06x",paper()&0xffffff)+";color:#"+String.format(Locale.ROOT,"%06x",ink()&0xffffff)+";}body{font-size:"+font+"px;line-height:"+(1.2+lineGap/20.0)+";letter-spacing:"+letterGap/100.0+"em;}img,svg{max-width:100%;height:auto;}"
            +(vertical?"html{writing-mode:vertical-rl;}body{height:90vh;margin:"+margin+"px;}":
              "html{margin:0!important;padding:0!important;width:100%!important;height:100%!important;overflow-x:auto!important;overflow-y:hidden!important;scroll-behavior:auto!important;scrollbar-width:none!important;}"+
              "body{position:relative!important;margin:0!important;padding:"+margin+"px!important;box-sizing:border-box!important;width:100vw!important;height:100vh!important;min-width:0!important;min-height:0!important;max-width:none!important;max-height:none!important;column-fill:auto!important;column-width:auto!important;column-count:"+(spread?2:1)+"!important;column-gap:"+(2*margin)+"px!important;overflow:visible!important;overflow-wrap:anywhere;orphans:1!important;widows:1!important;}"+
              "body *{max-width:100%!important;box-sizing:border-box;}p,li,blockquote{orphans:1!important;widows:1!important;}img,svg,video,object{max-width:100%!important;max-height:calc(100vh - "+(2*margin)+"px)!important;object-fit:contain;break-inside:avoid;}pre{white-space:pre-wrap;}table{max-width:100%;}");
        ReaderWebView w=new ReaderWebView(this);richView=w;w.setBackgroundColor(paper());w.setHorizontalScrollBarEnabled(false);w.setVerticalScrollBarEnabled(false);w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings ws=w.getSettings();ws.setJavaScriptEnabled(!vertical);ws.setJavaScriptCanOpenWindowsAutomatically(false);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setBlockNetworkLoads(true);ws.setDomStorageEnabled(false);ws.setSupportMultipleWindows(false);ws.setUseWideViewPort(true);ws.setLoadWithOverviewMode(false);ws.setTextZoom(100);
        w.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){return RichBook.response(book,request.getUrl().toString(),chapter,css);}
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                Uri uri=request.getUrl();String p=uri.getPath();if(!"https".equals(uri.getScheme())||!"leafbooks.invalid".equals(uri.getHost())||p==null)return true;
                int index=epub.chapterIndex(p.startsWith("/")?p.substring(1):p);if(index<0)return true;
                String f=uri.getFragment();if(index==active.page&&vertical)return false;
                if(index==active.page&&f!=null&&!f.isEmpty()){snapRich(w,w.logicalPage,f,false);return true;}
                if(index!=active.page){gotoEpub(new Epub.TocEntry("",index,f==null?"":f,0));return true;}return true;
            }
            @Override public void onPageFinished(WebView view,String url){view.postDelayed(()->{if(richView!=view||w.ready)return;
                if(vertical){if(fragment.isEmpty())view.scrollTo(offset,0);w.ready=true;return;}
                int page=offset==Integer.MIN_VALUE?Integer.MAX_VALUE:offset<0?-1-offset:offset/Math.max(1,view.getHeight());snapRich(w,page,fragment,true);
            },300);}
        });
        readerScroll.setFillViewport(true);readerScroll.addView(w,new ScrollView.LayoutParams(-1,-1));
        readerScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{int h=b-t;if(h>0&&w.getLayoutParams().height!=h){w.getLayoutParams().height=h;w.requestLayout();}});
        w.loadUrl(RichBook.url(chapter)+(vertical&&!fragment.isEmpty()?"#"+Uri.encode(fragment):""));
    }
    private Bitmap cropWhite(Bitmap b){int w=b.getWidth(),h=b.getHeight(),left=w,top=h,right=0,bottom=0;for(int y=0;y<h;y+=4)for(int x=0;x<w;x+=4){int c=b.getPixel(x,y);if(Color.red(c)<235||Color.green(c)<235||Color.blue(c)<235){left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);}}if(right<=left||bottom<=top)return b;left=Math.max(0,left-12);top=Math.max(0,top-12);right=Math.min(w,right+13);bottom=Math.min(h,bottom+13);Bitmap result=Bitmap.createBitmap(b,left,top,right-left,bottom-top);if(result!=b)b.recycle();return result;}
    private void attachZoom(ImageView image){final float[] zoom={1f};ScaleGestureDetector detector=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){zoom[0]=Math.max(1f,Math.min(4f,zoom[0]*d.getScaleFactor()));image.setScaleX(zoom[0]);image.setScaleY(zoom[0]);return true;}});image.setOnTouchListener((v,e)->{detector.onTouchEvent(e);return detector.isInProgress()||e.getPointerCount()>1;});}
    private void applyControls(){
        if(readerBar!=null)readerBar.setVisibility(controls?View.VISIBLE:View.GONE);
        int flags=dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        flags|=View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if(getWindow().getDecorView().getSystemUiVisibility()!=flags)getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&active!=null)applyControls();}
    private boolean verticalPaging(){return getPreferences(0).getBoolean("vertical_paging",false);}
    private void turn(int delta){
        if(active==null||readerScroll==null)return;
        if(richView!=null){boolean vertical=getPreferences(0).getBoolean("vertical_epub",false);
            if(!vertical&&richView instanceof ReaderWebView){
                ReaderWebView web=(ReaderWebView)richView;if(!web.ready||web.turning)return;
                int next=web.logicalPage+delta;
                if(next>=0&&next<=web.lastPage){snapRich(web,next,"",false);return;}
                if(delta<0&&active.page>0){active.page--;active.offset=Integer.MIN_VALUE;active.anchor=-1;save();refresh();return;}if(delta>0)move(1);return;
            }
            int direction=vertical?-delta:delta;if(richView.canScrollHorizontally(direction)){richView.scrollBy(direction*Math.max(1,richView.getWidth()),0);return;}if(vertical&&richView.canScrollVertically(delta)){richView.scrollBy(0,delta*Math.max(1,richView.getHeight()-dp(24)));return;}if(!vertical&&delta<0&&active.page>0){active.page--;active.offset=Integer.MIN_VALUE;active.anchor=-1;save();refresh();return;}move(delta);return;}if(pdf!=null||comicPages!=null){move(delta);return;}
        if(pageBusy||pageIndex==null)return;
        if(delta>0&&pageEnd>=pageIndex.text.length()){move(1);return;}
        if(delta<0&&pageStart==0){if(active.page>0){active.page--;active.offset=0;active.anchor=Integer.MAX_VALUE;save();refresh();}return;}
        int target=delta>0?pageEnd:Math.max(0,pageStart-1);if(continuous()&&delta<0)target=Math.max(0,pageStart-(pageEnd-pageStart));
        requestPage(readingBody(),readerScroll,target,0);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(active==null||readerScroll==null)return super.dispatchTouchEvent(e);
        int action=e.getActionMasked();float x=e.getRawX(),y=e.getRawY();
        if(action==MotionEvent.ACTION_DOWN){if(controls&&readerBar!=null){int[] toolbar=new int[2];readerBar.getLocationOnScreen(toolbar);if(x>=toolbar[0]&&x<toolbar[0]+readerBar.getWidth()&&y>=toolbar[1]&&y<toolbar[1]+readerBar.getHeight()){tracking=false;return super.dispatchTouchEvent(e);}}int[] pos=new int[2];readerScroll.getLocationOnScreen(pos);tracking=y>=pos[1]&&y<pos[1]+readerScroll.getHeight()&&x>=pos[0]&&x<pos[0]+readerScroll.getWidth();downX=x;downY=y;downTime=e.getEventTime();brightnessStart=getWindow().getAttributes().screenBrightness;if(brightnessStart<0)brightnessStart=.5f;}
        if(action==MotionEvent.ACTION_MOVE&&tracking&&!verticalPaging()&&!continuous()&&downX<dp(24)&&Math.abs(y-downY)>dp(25)){WindowManager.LayoutParams a=getWindow().getAttributes();a.screenBrightness=Math.max(.05f,Math.min(1f,brightnessStart+(downY-y)/Math.max(1,readerScroll.getHeight())));getWindow().setAttributes(a);return true;}if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL)tracking=false; if(action==MotionEvent.ACTION_MOVE&&tracking&&(!autoScroll&&!continuous()&&e.getPointerCount()==1&&e.getEventTime()-downTime<600)&&Math.max(Math.abs(x-downX),Math.abs(y-downY))>dp(12)){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();return true;}
        if(action==MotionEvent.ACTION_UP&&tracking){tracking=false;float dx=x-downX,dy=y-downY;if(continuous()&&Math.abs(dy)>dp(48)&&Math.abs(dy)>Math.abs(dx)&&pageIndex!=null&&!pageBusy){if(dy<0&&!readerScroll.canScrollVertically(1)){turn(1);return true;}if(dy>0&&!readerScroll.canScrollVertically(-1)){turn(-1);return true;}}long elapsed=e.getEventTime()-downTime;int delta=0;
            if((gestures&1)!=0&&elapsed<1500&&(!continuous()||Math.abs(dx)>Math.abs(dy))){float primary=verticalPaging()?dy:dx,secondary=verticalPaging()?dx:dy;if(Math.abs(primary)>dp(48)&&Math.abs(primary)>Math.abs(secondary)*1.3f)delta=primary<0?1:-1;}
            if(delta==0&&Math.abs(dx)<dp(10)&&Math.abs(dy)<dp(10)&&elapsed<250){int[] pos=new int[2];readerScroll.getLocationOnScreen(pos);float fraction=verticalPaging()?(y-pos[1])/Math.max(1,readerScroll.getHeight()):(x-pos[0])/Math.max(1,readerScroll.getWidth());if(fraction>=.22f&&fraction<=.78f){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();controls=!controls;applyControls();return true;}if((gestures&2)!=0){if(fraction<.22f)delta=-1;else if(fraction>.78f)delta=1;}}
            if(delta!=0){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();turn((reverse^(comicPages!=null&&getPreferences(0).getBoolean("comic_rtl",false)))?-delta:delta);return true;}
        }
        return super.dispatchTouchEvent(e);
    }

    private void closeBrowser(){if(browser!=null){CookieManager.getInstance().flush();browser.stopLoading();browser.destroy();browser=null;}}
    private boolean https(String url){try{Uri u=Uri.parse(url);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}catch(Exception e){return false;}}
    private void sources(){
        closeBrowser();sourcesOpen=true;screen(PAPER);
        LinearLayout bar=horizontal();bar.addView(button(tr("‹ 书库","‹ 本棚","‹ Library"),this::home));TextView heading=text(tr("在线书源","オンライン書籍","Book sources"),25,INK);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
        ScrollView sc=new ScrollView(this);LinearLayout list=vertical();list.setPadding(dp(18),dp(12),dp(18),dp(20));sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<SOURCE_NAMES.length;i++){final String url=SOURCE_URLS[i];LinearLayout row=horizontal();TextView source=button(SOURCE_NAMES[i]+"  ›",()->openWeb(url));source.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);source.setTextColor(INK);row.setBackground(bg(0xfff0ede7,14));row.addView(source,new LinearLayout.LayoutParams(0,dp(56),1));LinearLayout.LayoutParams sourceRow=new LinearLayout.LayoutParams(-1,-2);sourceRow.bottomMargin=dp(8);list.addView(row,sourceRow);}
        list.addView(button("OPDS  ›",this::opdsPrompt));list.addView(button(tr("下载记录","ダウンロード履歴","Download history"),this::downloadHistory));TextView help=text(tr("使用获授权的书源。站点登录状态由网站管理。下载支持格式后自动导入。","正規の配信元をご利用ください。ログイン状態はサイトに依存します。対応ファイルは自動追加されます。","Use authorized sources. Sign-in lifetime depends on the site. Supported downloads are imported."),14,INK);list.addView(help);
        String custom=getPreferences(0).getString("custom_source","");
        if(!custom.isEmpty()&&https(custom))list.addView(button(tr("我的授权书源","マイ書籍サイト","My authorized source")+"\n"+Uri.parse(custom).getHost(),()->openWeb(custom)));
        list.addView(button(tr("添加／修改授权书源","書籍サイトを追加・編集","Add/edit authorized source"),()->{EditText field=new EditText(this);field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);field.setText(custom);new AlertDialog.Builder(this).setTitle(tr("HTTPS 书源地址","HTTPS サイト URL","HTTPS source URL")).setView(field).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("保存","保存","Save"),(d,w)->{String u=field.getText().toString().trim();if(u.isEmpty()||https(u)){getPreferences(0).edit().putString("custom_source",u).apply();sources();}else toast(tr("请输入有效 HTTPS 地址","有効な HTTPS URL を入力してください","Enter a valid HTTPS URL"));}).show();}));
    }
    private void opdsPrompt(){EditText input=new EditText(this);input.setSingleLine(true);input.setText(getPreferences(0).getString("opds_url","https://standardebooks.org/opds/all"));new AlertDialog.Builder(this).setTitle("OPDS").setView(input).setPositiveButton(tr("打开","開く","Open"),(d,w)->{String url=input.getText().toString().trim();if(https(url)){getPreferences(0).edit().putString("opds_url",url).apply();loadOpds(url);}else toast("HTTPS required");}).setNegativeButton("Cancel",null).show();}
    private void loadOpds(String address){ProgressDialog progress=ProgressDialog.show(this,"OPDS",tr("读取目录…","読み込み中…","Loading…"),true,false);new Thread(()->{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(address).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestProperty("Accept","application/atom+xml, application/xml");byte[] bytes;try(InputStream in=c.getInputStream()){bytes=BookFormats.read(in,4*1024*1024);}org.w3c.dom.Document doc=BookFormats.xml(bytes);org.w3c.dom.NodeList entries=doc.getElementsByTagNameNS("*","entry");ArrayList<String> names=new ArrayList<>(),links=new ArrayList<>(),types=new ArrayList<>();for(int i=0;i<entries.getLength()&&names.size()<500;i++){org.w3c.dom.Element e=(org.w3c.dom.Element)entries.item(i);org.w3c.dom.NodeList titles=e.getElementsByTagNameNS("*","title"),ls=e.getElementsByTagNameNS("*","link");String title=titles.getLength()>0?titles.item(0).getTextContent():"Book";for(int j=0;j<ls.getLength();j++){org.w3c.dom.Element link=(org.w3c.dom.Element)ls.item(j);String rel=link.getAttribute("rel"),mime=link.getAttribute("type");boolean acquisition=rel.startsWith("http://opds-spec.org/acquisition")&&(mime.contains("epub")||mime.contains("pdf")||mime.contains("text/plain"));if(!acquisition&&!mime.contains("atom+xml"))continue;String dest=new URL(new URL(address),link.getAttribute("href")).toString();if(!https(dest))continue;names.add(title+(acquisition?" ↓":" ›"));links.add(dest);types.add(acquisition?mime:"");break;}}
        org.w3c.dom.NodeList all=doc.getElementsByTagNameNS("*","link");for(int j=0;j<all.getLength();j++){org.w3c.dom.Element e=(org.w3c.dom.Element)all.item(j);if("next".equals(e.getAttribute("rel"))){String next=new URL(new URL(address),e.getAttribute("href")).toString();if(https(next)){names.add("下一页 / Next ›");links.add(next);types.add("");}break;}}
        runOnUiThread(()->{progress.dismiss();if(names.isEmpty()){toast("No OPDS entries");return;}new AlertDialog.Builder(this).setTitle("OPDS").setItems(names.toArray(new String[0]),(d,i)->{String mime=types.get(i);if(mime.isEmpty())loadOpds(links.get(i));else{String ext=mime.contains("epub")?"epub":mime.contains("pdf")?"pdf":"txt";downloadBook(links.get(i),names.get(i).replace(" ↓","")+"."+ext,null,address);}}).setNegativeButton("Close",null).setNeutralButton(tr("批量下载","一括ダウンロード","Batch download"),(d,w)->{ArrayList<Integer> picks=new ArrayList<>();ArrayList<String> titles=new ArrayList<>();for(int k=0;k<types.size();k++)if(!types.get(k).isEmpty()){picks.add(k);titles.add(names.get(k));}boolean[] selected=new boolean[picks.size()];new AlertDialog.Builder(this).setMultiChoiceItems(titles.toArray(new String[0]),selected,(a,i,on)->selected[i]=on).setPositiveButton(tr("下载","ダウンロード","Download"),(a,i)->{for(int k=0;k<selected.length;k++)if(selected[k]){int index=picks.get(k);String mime=types.get(index),ext=mime.contains("epub")?"epub":mime.contains("pdf")?"pdf":"txt";downloadQueue.add(new String[]{links.get(index),names.get(index).replace(" ↓","")+"."+ext,null,address});}drainDownloads();}).setNegativeButton("Cancel",null).show();}).show();});
        }catch(Exception e){runOnUiThread(()->{progress.dismiss();toast("OPDS unavailable");});}finally{if(c!=null)c.disconnect();}}).start();}
    private void logDownload(String filename,String state){String key="download_history";try{JSONArray old=new JSONArray(getPreferences(0).getString(key,"[]")),updated=new JSONArray();updated.put(filename+" · "+state);for(int i=0;i<Math.min(49,old.length());i++)updated.put(old.getString(i));getPreferences(0).edit().putString(key,updated.toString()).apply();}catch(Exception ignored){}}
    private void downloadHistory(){try{JSONArray a=new JSONArray(getPreferences(0).getString("download_history","[]"));ArrayList<String> rowsList=new ArrayList<>();for(String[] task:downloadQueue)rowsList.add(task[1]+" · Queued");for(int i=0;i<a.length();i++)rowsList.add(a.getString(i));String[] rows=rowsList.toArray(new String[0]);new AlertDialog.Builder(this).setTitle(tr("下载记录","ダウンロード履歴","Downloads")).setItems(rows,null).setPositiveButton("OK",null).setNeutralButton(tr("清空","消去","Clear"),(d,w)->{downloadQueue.clear();getPreferences(0).edit().remove("download_history").apply();}).show();}catch(Exception ignored){}}
    private void openWeb(String url){
        if(!https(url))return;closeBrowser();sourcesOpen=true;screen(PAPER);LinearLayout bar=horizontal();bar.addView(button("‹",()->{if(browser!=null&&browser.canGoBack())browser.goBack();else sources();}));
        TextView host=text(Uri.parse(url).getHost(),14,INK);host.setSingleLine(true);host.setEllipsize(android.text.TextUtils.TruncateAt.END);bar.addView(host,new LinearLayout.LayoutParams(0,-2,1));bar.addView(button("↻",()->{if(browser!=null)browser.reload();}));bar.addView(button(tr("关闭","閉じる","Close"),this::sources));root.addView(bar);
        ProgressBar loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);loading.setMax(100);root.addView(loading,new LinearLayout.LayoutParams(-1,dp(3)));
        browser=new WebView(this);browser.setWebChromeClient(new WebChromeClient(){@Override public void onProgressChanged(WebView v,int p){loading.setProgress(p);loading.setVisibility(p>=100?View.GONE:View.VISIBLE);}});WebSettings ws=browser.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setJavaScriptCanOpenWindowsAutomatically(false);ws.setSupportMultipleWindows(false);ws.setUserAgentString(ws.getUserAgentString());ws.setSafeBrowsingEnabled(true);CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(browser,false);
        browser.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !https(r.getUrl().toString());}
            @Override public void onPageFinished(WebView v,String u){host.setText(Uri.parse(u).getHost());CookieManager.getInstance().flush();}
        });browser.setDownloadListener((u,agent,disposition,mime,length)->{
            if(!https(u)){new AlertDialog.Builder(this).setTitle(tr("此下载需要网站浏览器","ブラウザが必要なダウンロード","Browser download required")).setMessage(tr("该网站使用临时链接或网页脚本生成文件。可尝试在系统浏览器中下载，再导入本地文件。","一時リンクやスクリプトによるファイルです。外部ブラウザで保存してから追加してください。","This site uses a temporary or script-generated link. Try downloading in your external browser, then import the file.")).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("打开浏览器","ブラウザで開く","Open browser"),(d,w)->externalBrowser()).show();return;}
            confirmDownload(u,agent,disposition,mime);
        });
        browser.setOnLongClickListener(v->{WebView.HitTestResult hit=browser.getHitTestResult();String link=hit.getExtra();if(link!=null&&https(link)&&(hit.getType()==WebView.HitTestResult.SRC_ANCHOR_TYPE||hit.getType()==WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)){new AlertDialog.Builder(this).setItems(new String[]{tr("下载此链接","リンクをダウンロード","Download link"),tr("打开浏览器","ブラウザで開く","Open browser")},(d,w)->{if(w==0)confirmDownload(link,browser.getSettings().getUserAgentString(),null,null);else externalBrowser();}).show();return true;}return false;});
        bar.addView(button("↗",this::externalBrowser));root.addView(browser,new LinearLayout.LayoutParams(-1,0,1));browser.loadUrl(url);
    }
    private void externalBrowser(){if(browser==null)return;String u=browser.getUrl();if(u!=null&&https(u))try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)));}catch(Exception e){toast(tr("无法打开浏览器","ブラウザを開けません","Unable to open browser"));}}
    private String ext(String name){int dot=name.lastIndexOf('.');return dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);}
    private void confirmDownload(String u,String agent,String disposition,String mime){
        if(downloading){toast(tr("已有下载任务","ダウンロード中です","Download already running"));return;}
        String name=URLUtil.guessFileName(u,disposition,mime);String ref=browser==null?null:browser.getUrl();
        new AlertDialog.Builder(this).setTitle(tr("下载并导入","ダウンロードして追加","Download and import")).setMessage(name+"\n"+Uri.parse(u).getHost()).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("下载","ダウンロード","Download"),(d,w)->downloadBook(u,name,agent,ref)).show();
    }
    private String sizeLabel(long n){return n>=1048576?String.format(Locale.ROOT,"%.1f MB",n/1048576.0):String.format(Locale.ROOT,"%.1f KB",n/1024.0);}
    private void drainDownloads(){if(!downloading&&!downloadQueue.isEmpty()&&!isFinishing()&&!isDestroyed()){String[] task=downloadQueue.removeFirst();downloadBook(task[0],task[1],task[2],task[3]);}}
    private void downloadBook(String url,String filename,String agent,String referer){
        if(downloading){downloadQueue.add(new String[]{url,filename,agent,referer});toast(tr("已加入下载队列","ダウンロード待ち","Queued"));return;}downloading=true;java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean(false);
        LinearLayout pane=vertical();pane.setPadding(dp(22),dp(12),dp(22),dp(12));TextView label=text(filename,16,INK),status=text(tr("正在连接…","接続中…","Connecting…"),14,INK);
        ProgressBar meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);meter.setIndeterminate(true);pane.addView(label);pane.addView(meter);pane.addView(status);
        AlertDialog progress=new AlertDialog.Builder(this).setTitle(tr("下载图书","本をダウンロード","Download book")).setView(pane).setNegativeButton(tr("取消下载","中止","Cancel download"),(d,w)->cancelled.set(true)).setCancelable(false).create();progress.show();
        new Thread(()->{
            File target=null;HttpURLConnection connection=null;String failure="";long start=SystemClock.elapsedRealtime();
            try{
                File dir=new File(getCacheDir(),"downloads");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Cache unavailable");
                String current=url;String chosen=filename;long length=-1;
                for(int redirects=0;;redirects++){
                    if(cancelled.get())throw new InterruptedIOException("Cancelled");
                    if(!https(current)||redirects>8)throw new IOException("Redirect");
                    connection=(HttpURLConnection)new URL(current).openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(15000);connection.setReadTimeout(20000);connection.setRequestProperty("Accept","*/*");connection.setRequestProperty("Accept-Encoding","identity");if(agent!=null)connection.setRequestProperty("User-Agent",agent);
                    if(referer!=null&&https(referer)){Uri a=Uri.parse(referer),b=Uri.parse(current);if(a.getHost().equalsIgnoreCase(b.getHost())&&a.getPort()==b.getPort())connection.setRequestProperty("Referer",referer);}
                    String cookie=CookieManager.getInstance().getCookie(current);if(cookie!=null)connection.setRequestProperty("Cookie",cookie);
                    int code=connection.getResponseCode();if(code>=300&&code<400){String next=connection.getHeaderField("Location");if(next==null)throw new IOException("Redirect");current=new URL(new URL(current),next).toString();connection.disconnect();connection=null;continue;}
                    if(code!=200){failure="HTTP "+code;throw new IOException(failure);}
                    length=connection.getContentLengthLong();if(length>128L*1024*1024){failure=tr("文件超过 128 MB","128 MB を超えています","File exceeds 128 MB");throw new IOException(failure);}
                    String ct=connection.getContentType();String disposition=connection.getHeaderField("Content-Disposition");
                    if(disposition!=null||!BookFormats.TYPES.contains(ext(chosen))){String guess=URLUtil.guessFileName(current,disposition,ct==null?null:ct.split(";")[0]);if(BookFormats.TYPES.contains(ext(guess)))chosen=guess;}
                    if(ct!=null&&ct.toLowerCase(Locale.ROOT).contains("text/html")&&!(Arrays.asList("html","htm","xhtml").contains(ext(chosen))&&disposition!=null)){failure=tr("服务器返回网页而非电子书，请检查登录或下载权限","電子書籍ではなくページが返されました。ログインを確認してください","Server returned a webpage instead of a book. Check login and permissions.");throw new IOException(failure);}
                    if(!BookFormats.TYPES.contains(ext(chosen))){failure=tr("未识别文件格式","ファイル形式を認識できません","Unrecognized file type");throw new IOException(failure);}
                    String safe=chosen.replaceAll("[^\\p{L}\\p{N} ._()-]","_");if(safe.length()>180)safe=safe.substring(safe.length()-180);if(safe.startsWith("."))safe="book"+safe;target=new File(dir,UUID.randomUUID()+"-"+safe);
                    final String display=safe;final long expected=length;runOnUiThread(()->{label.setText(display);meter.setIndeterminate(expected<=0);});
                    try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(target)){
                        byte[] buf=new byte[32768];int n;long bytes=0,last=0;long began=SystemClock.elapsedRealtime();
                        while((n=in.read(buf))!=-1){if(cancelled.get()||isFinishing())throw new InterruptedIOException("Cancelled");bytes+=n;if(bytes>128L*1024*1024||SystemClock.elapsedRealtime()-start>300000)throw new IOException("Limit");out.write(buf,0,n);long now=SystemClock.elapsedRealtime();
                            if(now-last>=200){last=now;final long got=bytes;final int pct=expected>0?(int)Math.min(100,got*100/expected):0;final String detail=(expected>0?pct+"%  ":"")+sizeLabel(got)+(expected>0?" / "+sizeLabel(expected):"")+"  ·  "+sizeLabel(got*1000/Math.max(1,now-began))+"/s";runOnUiThread(()->{if(progress.isShowing()){meter.setProgress(pct);status.setText(detail);}});}
                        }
                        if(bytes==0||(expected>0&&bytes!=expected))throw new IOException("Incomplete download");
                    }break;
                }
                if(cancelled.get())throw new InterruptedIOException("Cancelled");File done=target;runOnUiThread(()->{downloading=false;progress.dismiss();logDownload(filename,"Downloaded");if(!isFinishing()&&!isDestroyed()&&!cancelled.get()){toast(tr("下载完成，正在导入","ダウンロード完了、追加中","Downloaded, importing"));importBook(Uri.fromFile(done));}else{done.delete();drainDownloads();}});
            }catch(Exception e){if(target!=null)target.delete();final String reason=failure.isEmpty()?tr("连接超时、文件不完整或网络错误","接続・通信エラー","Connection timed out or download incomplete"):failure;runOnUiThread(()->{downloading=false;progress.dismiss();logDownload(filename,cancelled.get()?"Cancelled":"Failed");if(!cancelled.get()&&!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle(tr("下载失败","ダウンロード失敗","Download failed")).setMessage(reason).setNegativeButton(tr("关闭","閉じる","Close"),(d,w)->drainDownloads()).setNeutralButton(tr("系统浏览器","外部ブラウザ","External browser"),(d,w)->{externalBrowser();drainDownloads();}).setPositiveButton(tr("重试","再試行","Retry"),(d,w)->downloadBook(url,filename,agent,referer)).setOnCancelListener(d->drainDownloads()).show();else drainDownloads();});}
            finally{if(connection!=null)connection.disconnect();}
        }).start();
    }

    private AlertDialog showDisclaimer(){
        return new AlertDialog.Builder(this).setTitle(Disclaimer.title(lang)).setMessage(Disclaimer.body(lang))
            .setPositiveButton(tr("关闭","閉じる","Close"),null).show();
    }

        private void appSettings(){
        LinearLayout pane=vertical();pane.setPadding(dp(20),dp(12),dp(20),dp(12));
        pane.addView(text(tr("界面语言","表示言語","Language"),16,INK));
        Spinner languages=new Spinner(this);languages.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"简体中文","日本語","English"}));languages.setSelection(lang);pane.addView(languages);
        pane.addView(text(tr("翻页手势","ページ操作","Page gestures"),16,INK));
        CheckBox swipe=new CheckBox(this);swipe.setText(tr("左右滑动","左右スワイプ","Horizontal swipe"));swipe.setChecked((gestures&1)!=0);pane.addView(swipe);
        CheckBox tap=new CheckBox(this);tap.setText(tr("点击屏幕两侧","画面左右のタップ","Tap screen edges"));tap.setChecked((gestures&2)!=0);pane.addView(tap);
        CheckBox rev=new CheckBox(this);rev.setText(tr("反转翻页方向","ページ送り方向を反転","Reverse page direction"));rev.setChecked(reverse);pane.addView(rev);CheckBox rtl=new CheckBox(this);rtl.setText(tr("漫画从右向左","漫画右から左","Right-to-left comics"));rtl.setChecked(getPreferences(0).getBoolean("comic_rtl",false));pane.addView(rtl);
        pane.addView(button(Disclaimer.title(lang),this::showDisclaimer));
        new AlertDialog.Builder(this).setTitle(tr("软件设置","アプリ設定","App settings")).setView(pane).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("保存","保存","Save"),(d,w)->{remember();lang=languages.getSelectedItemPosition();gestures=(swipe.isChecked()?1:0)|(tap.isChecked()?2:0);reverse=rev.isChecked();getPreferences(0).edit().putBoolean("comic_rtl",rtl.isChecked()).apply();save();if(active==null)home();else refresh();}).show();
    }
    private void move(int delta){if(active==null)return;int next=active.page+delta;if(next<0||next>=total())return;active.page=next;active.offset=0;active.anchor=-1;save();refresh();if(readerScroll!=null){readerScroll.setAlpha(.65f);readerScroll.setTranslationX(verticalPaging()?0:delta*dp(22));readerScroll.setTranslationY(verticalPaging()?delta*dp(22):0);readerScroll.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(180).start();}}
    private void refresh(){if(textLoading)return;try{render();}catch(Exception e){toast(tr("无法显示书籍","本を表示できません","Unable to display book"));home();}}
    private void contents(){
        if(active!=null&&"txt".equalsIgnoreCase(active.type)){
            final Book book=active;final TxtChapters chapters=cachedTextBook==book?cachedChapters:null;
            if(chapters==null||chapters.entries.isEmpty()){toast(tr("未识别到独立章节标题","章の見出しが見つかりません","No chapter headings detected"));return;}
            String[] labels=new String[chapters.entries.size()];
            for(int i=0;i<labels.length;i++){String title=chapters.entries.get(i).title;labels[i]=title.isEmpty()?tr("正文前","本文の前","Front matter"):title;}
            int current=chapters.indexAt(Math.max(0,book.anchor));
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr("TXT 章节目录","TXT 目次","TXT contents")).setSingleChoiceItems(labels,current,(d,w)->{d.dismiss();if(active!=book)return;book.anchor=chapters.entries.get(w).offset;book.offset=0;save();refresh();}).setNegativeButton(tr("取消","キャンセル","Cancel"),null).create();dialog.show();if(current>=0)dialog.getListView().setSelection(current);return;
        }
        if(epub!=null){final Epub opened=epub;String[] names=new String[opened.toc.size()];int current=-1;
            for(int i=0;i<names.length;i++){Epub.TocEntry e=opened.toc.get(i);StringBuilder label=new StringBuilder();for(int j=0;j<Math.min(e.depth,5);j++)label.append("　");label.append(e.title);names[i]=label.toString();if(current<0&&e.chapter==active.page)current=i;}
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr("章节目录","目次","Contents")).setSingleChoiceItems(names,current,(d,w)->{d.dismiss();if(epub==opened)gotoEpub(opened.toc.get(w));}).setNegativeButton(tr("取消","キャンセル","Cancel"),null).create();dialog.show();if(current>=0)dialog.getListView().setSelection(current);return;}if(total()==1)return;EditText input=new EditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setHint("1 – "+total());
        new AlertDialog.Builder(this).setTitle((pdf!=null||comicPages!=null)?tr("跳转页码","ページへ移動","Go to page"):tr("跳转章节","章へ移動","Go to chapter")).setView(input).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("跳转","移動","Go"),(d,w)->{try{int n=Integer.parseInt(input.getText().toString());if(n<1||n>total())throw new Exception();active.page=n-1;active.offset=0;active.anchor=-1;save();refresh();}catch(Exception e){toast(tr("输入的数字无效","無効な番号","Invalid number"));}}).show();
    }
    private void settings(){
        LinearLayout pane=vertical();pane.setPadding(dp(18),dp(12),dp(18),dp(12));TextView size=text(tr("字号：","文字サイズ：","Text size: ")+font,16,INK);pane.addView(size);
        SeekBar slider=new SeekBar(this);slider.setMax(20);slider.setProgress(font-12);pane.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean u){size.setText(tr("字号：","文字サイズ：","Text size: ")+(p+12));}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        RadioGroup themes=new RadioGroup(this);String[] names={tr("浅色","ライト","Light"),tr("护眼纸色","セピア","Sepia"),tr("深色","ダーク","Dark"),"OLED",tr("跟随系统","システム","System")};for(int i=0;i<names.length;i++){RadioButton r=new RadioButton(this);r.setId(1000+i);r.setText(names[i]);themes.addView(r);}themes.check(1000+theme);pane.addView(themes);SeekBar lines=settingSlider(pane,tr("行距","行間","Line spacing"),20,lineGap);SeekBar letters=settingSlider(pane,tr("字距","字間","Letter spacing"),15,letterGap);SeekBar margins=settingSlider(pane,tr("页边距","余白","Margins"),30,marginExtra);
        RadioGroup paging=new RadioGroup(this);TextView pagingLabel=text(tr("翻页方向","ページ送り方向","Page direction"),16,INK);pane.addView(pagingLabel);RadioButton horizontalPage=new RadioButton(this);horizontalPage.setId(1101);horizontalPage.setText(tr("左右分页（默认）","左右ページ送り","Horizontal pages (default)"));paging.addView(horizontalPage);RadioButton verticalPage=new RadioButton(this);verticalPage.setId(1102);verticalPage.setText(tr("上下分页","上下ページ送り","Vertical pages"));paging.addView(verticalPage);paging.check(verticalPaging()?1102:1101);pane.addView(paging);CheckBox continuousMode=new CheckBox(this);continuousMode.setText(tr("连续纵向滚动（文本）","連続スクロール（テキスト）","Continuous scrolling (text)"));continuousMode.setChecked(continuous());pane.addView(continuousMode);CheckBox chapterBreaks=new CheckBox(this);chapterBreaks.setText(tr("TXT 章节另起一页","TXT 章ごとに改ページ","TXT start chapters on a new page"));chapterBreaks.setChecked(getPreferences(0).getBoolean("txt_chapter_breaks",false));pane.addView(chapterBreaks);CheckBox rich=new CheckBox(this);rich.setText(tr("EPUB 原版排版（关闭可使用标记和朗读）","EPUB 原文表示","EPUB original layout"));rich.setChecked(getPreferences(0).getBoolean("rich_epub",true));pane.addView(rich);CheckBox vert=new CheckBox(this);vert.setText(tr("日语竖排","縦書き","Vertical text"));vert.setChecked(getPreferences(0).getBoolean("vertical_epub",false));pane.addView(vert);CheckBox spread=new CheckBox(this);spread.setText(tr("横屏双栏","横画面二段","Landscape columns"));spread.setChecked(getPreferences(0).getBoolean("spread_epub",false));pane.addView(spread);CheckBox crop=new CheckBox(this);crop.setText(tr("PDF 自动裁边","PDF 余白除去","PDF crop"));crop.setChecked(getPreferences(0).getBoolean("pdf_crop",false));pane.addView(crop);ScrollView form=new ScrollView(this);form.addView(pane);new AlertDialog.Builder(this).setTitle(tr("阅读外观","読書表示","Reading appearance")).setView(form).setNegativeButton(tr("取消","キャンセル","Cancel"),null).setPositiveButton(tr("应用","適用","Apply"),(d,w)->{remember();getPreferences(0).edit().putBoolean("continuous_text",continuousMode.isChecked()).putBoolean("txt_chapter_breaks",chapterBreaks.isChecked()).putBoolean("vertical_paging",paging.getCheckedRadioButtonId()==1102).putBoolean("rich_epub",rich.isChecked()).putBoolean("vertical_epub",vert.isChecked()).putBoolean("spread_epub",spread.isChecked()).putBoolean("pdf_crop",crop.isChecked()).apply();lineGap=lines.getProgress();letterGap=letters.getProgress();marginExtra=margins.getProgress();font=slider.getProgress()+12;theme=themes.getCheckedRadioButtonId()-1000;save();refresh();}).show();
    }
    @Override public void onBackPressed(){if(browser!=null){if(browser.canGoBack())browser.goBack();else sources();}else if(active!=null||sourcesOpen)home();else super.onBackPressed();}
    @Override protected void onPause(){remember();if(browser!=null)CookieManager.getInstance().flush();super.onPause();}
    @Override protected void onDestroy(){loadGeneration++;cancelPages();textWorker.shutdownNow();autoScroll=false;readerHandler.removeCallbacksAndMessages(null);closeRich();if(speech!=null)speech.shutdown();closeBrowser();closePdf();super.onDestroy();}
}

