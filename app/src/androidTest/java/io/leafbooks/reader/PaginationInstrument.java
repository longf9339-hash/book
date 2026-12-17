package io.leafbooks.reader;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.TextPaint;
import android.view.View;
import android.widget.TextView;

/** No external test dependencies; runs against real Android text layout. */
public final class PaginationInstrument extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static Object field(Object target,String name)throws Exception{
        java.lang.reflect.Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);
    }
    private static void call(Object target,String name,Class<?>[] types,Object... args)throws Exception{
        java.lang.reflect.Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(target,args);
    }
    private int[] readerState(MainActivity activity)throws Exception{
        java.util.concurrent.atomic.AtomicReference<int[]> result=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{
            android.widget.ScrollView scroll=(android.widget.ScrollView)field(activity,"readerScroll");
            if(scroll==null||Boolean.TRUE.equals(field(activity,"pageBusy"))||!(scroll.getChildAt(0) instanceof TextView))return;
            TextView body=(TextView)scroll.getChildAt(0);Layout layout=body.getLayout();
            if(layout==null||layout.getText().length()!=body.length()||body.length()==0)return;
            int available=scroll.getHeight()-body.getPaddingTop()-body.getPaddingBottom();
            int[] pos=new int[2];scroll.getLocationOnScreen(pos);
            result.set(new int[]{(Integer)field(activity,"pageStart"),(Integer)field(activity,"pageEnd"),layout.getLineCount(),layout.getHeight(),available,pos[0],pos[1],scroll.getWidth(),scroll.getHeight()});
        }catch(Throwable error){failure.set(error);}});
        if(failure.get()!=null)throw new IllegalStateException(failure.get());return result.get();
    }
    private int[] waitReader(MainActivity activity,int oldStart)throws Exception{
        for(int attempt=0;attempt<100;attempt++){
            int[] state=readerState(activity);
            if(state!=null&&state[0]!=oldStart){android.os.SystemClock.sleep(220);int[] stable=readerState(activity);if(stable!=null&&stable[0]==state[0]&&stable[4]==state[4])return stable;}
            android.os.SystemClock.sleep(100);
        }
        throw new AssertionError("actual reader timed out");
    }
    private void density(int[] state){
        check(state[2]>=4,"real reader page has only "+state[2]+" lines");
        check(state[3]*100L>=state[4]*65L,"real reader underfilled: "+state[3]+" / "+state[4]);
        check(state[3]<=state[4],"real reader clips text: "+state[3]+" / "+state[4]);
    }
    private void swipe(int[] state,boolean forward){
        float left=state[5]+state[7]*.2f,right=state[5]+state[7]*.8f,y=state[6]+state[8]*.55f;
        float from=forward?right:left,to=forward?left:right;long down=android.os.SystemClock.uptimeMillis();
        for(int k=0;k<=5;k++){int action=k==0?android.view.MotionEvent.ACTION_DOWN:k==5?android.view.MotionEvent.ACTION_UP:android.view.MotionEvent.ACTION_MOVE;
            android.view.MotionEvent e=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,from+(to-from)*k/5f,y,0);
            e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);sendPointerSync(e);e.recycle();android.os.SystemClock.sleep(35);
        }
    }
    private void realReaderRegression()throws Exception{
        android.content.Context context=getTargetContext();
        String id="a0000000-0000-4000-8000-000000000001";
        StringBuilder sample=new StringBuilder();
        for(int i=0;i<160;i++){if(i%4==0)sample.append("第").append(i/4+1).append("章 测试章节\n");sample.append(i).append(" 测试正文：完整显示每一行文字，验证阅读界面使用真实可用高度，不重复也不遗漏。日本語と English mixed text.\n");}
        try(java.io.FileOutputStream file=new java.io.FileOutputStream(new java.io.File(context.getFilesDir(),id+".txt"))){file.write(sample.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
        org.json.JSONObject book=new org.json.JSONObject().put("id",id).put("title","LeafBooks 分页回归测试").put("author","Test fixture").put("type","txt").put("page",0).put("offset",0).put("anchor",-1);
        context.getSharedPreferences("MainActivity",0).edit().clear().putString("books",new org.json.JSONArray().put(book).toString()).putBoolean("txt_chapter_breaks",false).putBoolean("continuous_text",false).putInt("font",19).putInt("lineGap",5).commit();
        android.content.Intent intent=new android.content.Intent(context,MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=(MainActivity)startActivitySync(intent);
        try{
            java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(()->{try{Object first=((java.util.ArrayList<?>)field(activity,"books")).get(0);call(activity,"open",new Class<?>[]{first.getClass()},first);}catch(Throwable t){error.set(t);}});
            if(error.get()!=null)throw new IllegalStateException(error.get());
            int[] first=waitReader(activity,-1);check(first[0]==0,"first page is not at start");density(first);
            // Confirm actual in-app dialog displays the offline notice in all supported languages.
            java.util.concurrent.atomic.AtomicReference<Throwable> noticeFailure=new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(()->{try{
                java.lang.reflect.Field language=MainActivity.class.getDeclaredField("lang");language.setAccessible(true);
                java.lang.reflect.Method notice=MainActivity.class.getDeclaredMethod("showDisclaimer");notice.setAccessible(true);
                int original=language.getInt(activity);
                try{for(int l=0;l<3;l++){language.setInt(activity,l);android.app.AlertDialog dialog=(android.app.AlertDialog)notice.invoke(activity);try{
                    TextView message=dialog.findViewById(android.R.id.message);
                    check(message!=null&&message.getText().toString().equals(Disclaimer.body(l)),"disclaimer missing or localized incorrectly");
                }finally{dialog.dismiss();}}}finally{language.setInt(activity,original);}
            }catch(Throwable t){noticeFailure.set(t);}});
            if(noticeFailure.get()!=null)throw new IllegalStateException(noticeFailure.get());
            android.util.Log.i("LeafBooksTest","DISCLAIMER_UI_PASS Chinese/Japanese/English");
            android.os.SystemClock.sleep(350);
            first=waitReader(activity,-1);density(first);

            android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();
            if(screenshot!=null){try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(context.getFilesDir(),"pagination-screen.png"))){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}screenshot.recycle();}
            int[] page=first;
            for(int i=0;i<3;i++){swipe(page,true);int[] next=waitReader(activity,page[0]);check(next[0]==page[1],"actual next swipe repeats or skips text");density(next);page=next;}
            swipe(page,false);int[] prev=waitReader(activity,page[0]);check(prev[1]==page[0],"actual previous swipe repeats or skips text");density(prev);
            android.util.Log.i("LeafBooksTest","REAL_READER_DENSITY_PASS "+first[2]+" lines; "+first[3]+"/"+first[4]+" px");
        }finally{runOnMainSync(activity::finish);}
    }
    private static void zipEntry(java.util.zip.ZipOutputStream z,String name,String data)throws Exception{
        z.putNextEntry(new java.util.zip.ZipEntry(name));z.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));z.closeEntry();
    }
    private java.io.File makeEpub(android.content.Context context,String id)throws Exception{
        java.io.File file=new java.io.File(context.getFilesDir(),id+".epub");
        try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(file))){
            zipEntry(z,"mimetype","application/epub+zip");
            zipEntry(z,"META-INF/container.xml","<?xml version='1.0'?><container xmlns='urn:oasis:names:tc:opendocument:xmlns:container' version='1.0'><rootfiles><rootfile full-path='OPS/book.opf' media-type='application/oebps-package+xml'/></rootfiles></container>");
            zipEntry(z,"OPS/book.opf","<package xmlns='http://www.idpf.org/2007/opf' version='3.0'><metadata xmlns:dc='http://purl.org/dc/elements/1.1/'><dc:title>EPUB3 regression</dc:title></metadata><manifest><item id='nav' href='nav/contents.xhtml' media-type='application/xhtml+xml' properties='nav scripted'/><item id='c1' href='Text/chapter.xhtml' media-type='application/xhtml+xml'/><item id='c2' href='Text/chapter%202.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='c1'/><itemref idref='c2'/></spine></package>");
            zipEntry(z,"OPS/nav/contents.xhtml","<!DOCTYPE html><html xmlns='http://www.w3.org/1999/xhtml' xmlns:epub='http://www.idpf.org/2007/ops'><head><title>Contents</title></head><body><nav epub:type='landmarks'><ol><li><a href='../Text/chapter.xhtml'>NOT TOC</a></li></ol></nav><nav epub:type='toc'><ol><li><a href='../Text/chapter.xhtml'>第一章 春</a><ol><li><a href='../Text/chapter.xhtml#%E7%AB%A0%E8%8A%82%E4%BA%8C'>第二节 远方</a></li></ol></li><li><a href='../Text/chapter%202.xhtml'>第二章 夏</a></li></ol></nav></body></html>");
            StringBuilder chapter=new StringBuilder("<!DOCTYPE html><html xmlns='http://www.w3.org/1999/xhtml'><head><title>Chapter 1</title><meta name='viewport' content='width=980'/><script>document.documentElement.setAttribute('data-author-ran','yes');</script></head><body><h1>第一章 春</h1>");
            for(int i=0;i<480;i++){
                if(i==170)chapter.append("<h2 id='章节二'>第二节 远方</h2>");
                chapter.append("<p>").append(i).append(" EPUB3 回归测试。每一道文字都应当连续且完整，不随翻页偏移。日本語のテキストと English mixed words are used to exercise the actual browser column layout.</p>");
            }
            chapter.append("</body></html>");zipEntry(z,"OPS/Text/chapter.xhtml",chapter.toString());
            zipEntry(z,"OPS/Text/chapter 2.xhtml","<html xmlns='http://www.w3.org/1999/xhtml'><head><title>Chapter 2</title></head><body><h1>第二章 夏</h1><p>Second chapter.</p></body></html>");
        }
        return file;
    }
    private double[] richState(MainActivity activity)throws Exception{
        java.util.concurrent.atomic.AtomicReference<double[]> result=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{
            android.webkit.WebView web=(android.webkit.WebView)field(activity,"richView");
            if(web==null||!Boolean.TRUE.equals(field(web,"ready"))||Boolean.TRUE.equals(field(web,"turning")))return;
            int[] loc=new int[2];web.getLocationOnScreen(loc);
            result.set(new double[]{(Integer)field(web,"logicalPage"),(Integer)field(web,"lastPage"),(Double)field(web,"stride"),(Double)field(web,"cssX"),web.getWidth(),web.getHeight(),web.getScrollX(),loc[0],loc[1]});
        }catch(Throwable t){error.set(t);}});
        if(error.get()!=null)throw new IllegalStateException(error.get());return result.get();
    }
    private double[] waitRich(MainActivity activity,int requested)throws Exception{
        for(int n=0;n<120;n++){
            double[] state=richState(activity);
            if(state!=null&&(requested<0||state[0]==requested)){android.os.SystemClock.sleep(180);double[] stable=richState(activity);if(stable!=null&&stable[0]==state[0]&&stable[4]==state[4]&&stable[5]==state[5])return stable;}
            android.os.SystemClock.sleep(100);
        }
        throw new AssertionError("EPUB real-reader timeout; expected page "+requested);
    }
    private void epubSwipe(double[] state,boolean forward){
        int[] coordinates=new int[9];coordinates[5]=(int)state[7];coordinates[6]=(int)state[8];coordinates[7]=(int)state[4];coordinates[8]=(int)state[5];swipe(coordinates,forward);
    }
    private void centerTap(double[] state){
        float x=(float)(state[7]+state[4]*.5),y=(float)(state[8]+state[5]*.5);long down=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
            android.view.MotionEvent e=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,x,y,0);e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);sendPointerSync(e);e.recycle();
        }
    }
    private void aligned(double[] state){check(Math.abs(state[3]-state[0]*state[2])<=1.5,"EPUB page drift: "+java.util.Arrays.toString(state));}
    private void realEpubRegression()throws Exception{
        android.content.Context context=getTargetContext();String id="a0000000-0000-4000-8000-000000000002";java.io.File file=makeEpub(context,id);
        Epub parsed=Epub.read(file);
        check(parsed.toc.size()==3,"EPUB3 nav count: "+parsed.toc.size());
        check(parsed.toc.get(0).title.equals("第一章 春")&&parsed.toc.get(1).depth==1&&parsed.toc.get(1).fragment.equals("章节二"),"EPUB3 nested/fragment nav parse");
        check(parsed.toc.get(2).chapter==1&&parsed.chapters.get(1).path.endsWith("chapter 2.xhtml"),"EPUB3 encoded relative href");
        org.json.JSONObject book=new org.json.JSONObject().put("id",id).put("title","EPUB3 regression").put("author","Test fixture").put("type","epub").put("page",0).put("offset",0).put("anchor",-1);
        context.getSharedPreferences("MainActivity",0).edit().clear().putString("books",new org.json.JSONArray().put(book).toString()).putBoolean("rich_epub",true).putBoolean("continuous_text",false).putBoolean("vertical_epub",false).putInt("font",19).putInt("lineGap",5).commit();
        MainActivity activity=(MainActivity)startActivitySync(new android.content.Intent(context,MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(()->{try{Object first=((java.util.ArrayList<?>)field(activity,"books")).get(0);call(activity,"open",new Class<?>[]{first.getClass()},first);}catch(Throwable t){error.set(t);}});
            if(error.get()!=null)throw new IllegalStateException(error.get());
            double[] state=waitRich(activity,0);check(state[1]>=15,"EPUB test chapter has too few pages: "+state[1]);aligned(state);
            java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);java.util.concurrent.atomic.AtomicReference<String> author=new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(()->{try{((android.webkit.WebView)field(activity,"richView")).evaluateJavascript("document.documentElement.getAttribute('data-author-ran')",v->{author.set(v);latch.countDown();});}catch(Exception e){latch.countDown();}});
            check(latch.await(5,java.util.concurrent.TimeUnit.SECONDS)&&"null".equals(author.get()),"EPUB authored script ran or CSP probe failed");
            for(int i=1;i<=12;i++){epubSwipe(state,true);state=waitRich(activity,i);aligned(state);}
            double[] before=state;centerTap(before);state=waitRich(activity,12);
            check(state[4]==before[4]&&state[5]==before[5]&&state[6]==before[6],"menu changed EPUB viewport or scroll location");aligned(state);
            centerTap(state);state=waitRich(activity,12);check(state[4]==before[4]&&state[5]==before[5]&&state[6]==before[6],"closing menu reflowed EPUB");
            epubSwipe(state,false);state=waitRich(activity,11);aligned(state);
            runOnMainSync(()->{try{call(activity,"gotoEpub",new Class<?>[]{Epub.TocEntry.class},parsed.toc.get(1));}catch(Exception e){error.set(e);}});
            if(error.get()!=null)throw new IllegalStateException(error.get());
            // Wait for the new WebView and the anchor location, not the old page.
            double[] anchor=waitRich(activity,-1);check(anchor[0]>12,"EPUB fragment did not jump to later section: "+anchor[0]);aligned(anchor);
            android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();
            if(screenshot!=null){try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(context.getFilesDir(),"epub-screen.png"))){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}screenshot.recycle();}
            runOnMainSync(()->{try{call(activity,"gotoEpub",new Class<?>[]{Epub.TocEntry.class},parsed.toc.get(2));}catch(Exception e){error.set(e);}});
            if(error.get()!=null)throw new IllegalStateException(error.get());
            double[] next=waitRich(activity,0);check(next[0]==0,"EPUB chapter jump failed");
            android.util.Log.i("LeafBooksTest","REAL_EPUB3_PASS 12 forward pages, reverse, menu stable, nested nav and fragment, CSP");
        }finally{runOnMainSync(activity::finish);}
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try {
            java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(()->{try{
                StringBuilder text=new StringBuilder("序章\r\n");
                for(int i=0;i<300;i++){if(i==100)text.append("第一章 春天\r\n");if(i==200)text.append("Chapter 2: Summer\n");text.append(i).append(" 中文阅读完整行。日本語の文章。 English words and emoji 😀.\n");}
                for(int i=0;i<10000;i++)text.append('A');text.append("\n最后一行。");
                String content=text.toString();
                TxtChapters chapters=TxtChapters.detect(content);check(chapters.entries.size()==3,"chapter count "+chapters.entries.size());check(TxtChapters.detect("Ordinary text\nwith no headings.").entries.isEmpty(),"false chapter");
                for(int width:new int[]{320,600,900})for(int size:new int[]{22,35}){
                    TextView view=new TextView(getTargetContext());
                    android.widget.FrameLayout parent=new android.widget.FrameLayout(getTargetContext());
                    parent.addView(view,new android.widget.FrameLayout.LayoutParams(width,android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                    view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size);
                    view.setTypeface(Typeface.SERIF);view.setIncludeFontPadding(false);
                    view.setFallbackLineSpacing(false);view.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
                    view.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);view.setLetterSpacing(.03f);view.setLineSpacing(8f,1.15f);view.setTextIsSelectable(true);
                    int height=550;
                    PagedText pages=new PagedText(content,new TextPaint(view.getPaint()),width,height,8f,1.15f,chapters.offsets(),-1);
                    StringBuilder joined=new StringBuilder();
                    int previous=0;
                    int start=0;
                    for(int p=0;p<20000;p++){
                        int end=pages.end(start);
                        check(start==previous&&end>start,"gap, duplication or stalled page");
                        check(!Character.isLowSurrogate(content.charAt(start)),"surrogate split");
                        joined.append(content,start,end);
                        view.setText(content.substring(start,pages.displayEnd(start,end)));
                        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                        check(view.getMeasuredHeight()<=height,"page overflows: "+view.getMeasuredHeight()+" > "+height);
                        check(pages.pageFor(start)==start,"anchor does not map back to page");
                        if(start>0)check(pages.end(pages.pageFor(start-1))==start,"previous page repeats or skips text");
                        if(end<content.length())check(pages.pageFor(end)==end,"next page repeats or skips text");
                        previous=end;if(end==content.length())break;start=end;
                    }
                    check(joined.toString().equals(content),"text not fully preserved");
                    int anchor=content.length()/2;
                    int selected=pages.pageFor(anchor);
                    check(selected<=anchor&&pages.end(selected)>anchor,"reflow anchor missing");
                    for(TxtChapters.Chapter c:chapters.entries)check(pages.pageFor(c.offset)==c.offset,"chapter not on a fresh page");
                    PagedText reflow=new PagedText(content,new TextPaint(view.getPaint()),width+50,height-40,8f,1.15f,chapters.offsets(),selected);
                    check(reflow.pageFor(selected)==selected,"reflow shifted reading start");
                }
                TextPaint densePaint=new TextPaint();densePaint.setTextSize(28);
                PagedText dense=new PagedText(content,densePaint,400,600,5,1.15f);
                check(dense.end(0)>100,"dense page stopped after one sentence");
                PagedText empty=new PagedText("",new TextPaint(),300,500,0,1);
                check(empty.end(empty.pageFor(0))==0,"empty book");
            }catch(Throwable error){failure.set(error);}});
            if(failure.get()!=null)throw failure.get();
            realReaderRegression();
            android.os.SystemClock.sleep(500);
            realEpubRegression();
            result.putString("stream","\nLEAFBOOKS_PAGINATION_PASS\n");finish(Activity.RESULT_OK,result);
        } catch(Throwable error) {
            result.putString("stream","\nLEAFBOOKS_PAGINATION_FAIL: "+android.util.Log.getStackTraceString(error));finish(Activity.RESULT_CANCELED,result);
        }
    }
}
