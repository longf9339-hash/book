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
                PagedText empty=new PagedText("",new TextPaint(),300,500,0,1);
                check(empty.end(empty.pageFor(0))==0,"empty book");
            }catch(Throwable error){failure.set(error);}});
            if(failure.get()!=null)throw failure.get();
            result.putString("stream","\nLEAFBOOKS_PAGINATION_PASS\n");finish(Activity.RESULT_OK,result);
        } catch(Throwable error) {
            result.putString("stream","\nLEAFBOOKS_PAGINATION_FAIL: "+android.util.Log.getStackTraceString(error));finish(Activity.RESULT_CANCELED,result);
        }
    }
}
