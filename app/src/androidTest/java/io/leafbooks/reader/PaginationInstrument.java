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
                StringBuilder text=new StringBuilder();
                for(int i=0;i<300;i++)text.append(i).append(" 中文阅读完整行。日本語の文章。 English words and emoji 😀.\n");
                for(int i=0;i<10000;i++)text.append('A');text.append("\n最后一行。");
                String content=text.toString();
                for(int width:new int[]{320,600,900})for(int size:new int[]{22,35}){
                    TextView view=new TextView(getTargetContext());
                    view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size);
                    view.setTypeface(Typeface.SERIF);view.setIncludeFontPadding(false);
                    view.setFallbackLineSpacing(false);view.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
                    view.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);view.setLetterSpacing(.03f);view.setLineSpacing(8f,1.15f);view.setTextIsSelectable(true);
                    int height=550;
                    PagedText pages=new PagedText(content,new TextPaint(view.getPaint()),width,height,8f,1.15f);
                    StringBuilder joined=new StringBuilder();
                    int previous=0;
                    for(int p=0;p<20000;p++){
                        int start=pages.start(p),end=pages.end(p);
                        check(start==previous&&end>start,"gap, duplication or stalled page");
                        check(!Character.isLowSurrogate(content.charAt(start)),"surrogate split");
                        joined.append(content,start,end);
                        view.setText(content.substring(start,pages.displayEnd(start,end)));
                        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                        check(view.getMeasuredHeight()<=height,"page overflows: "+view.getMeasuredHeight()+" > "+height);
                        check(pages.pageFor(start)==p,"anchor does not map back to page");
                        previous=end;if(end==content.length())break;
                    }
                    check(joined.toString().equals(content),"text not fully preserved");
                    int anchor=content.length()/2;
                    int selected=pages.pageFor(anchor);
                    check(pages.start(selected)<=anchor&&pages.end(selected)>anchor,"reflow anchor missing");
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
