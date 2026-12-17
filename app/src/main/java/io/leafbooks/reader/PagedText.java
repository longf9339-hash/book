package io.leafbooks.reader;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.TreeMap;
import java.util.TreeSet;

/** Worker-confined page intervals [start,end), indexed by absolute UTF-16 offsets.
 * Explicit chapter and reflow boundaries let TOC jumps and resumes avoid scanning the whole book. */
final class PagedText {
    final String text;
    final int width,height;
    private final TextPaint paint;
    private final float spacing,multiplier;
    private final TreeSet<Integer> boundaries=new TreeSet<>();
    private final TreeMap<Integer,Integer> ends=new TreeMap<>();
    PagedText(String text,TextPaint paint,int width,int height,float spacing,float multiplier){
        this(text,paint,width,height,spacing,multiplier,new int[0],-1);
    }
    PagedText(String text,TextPaint paint,int width,int height,float spacing,float multiplier,int[] chapters,int anchor){
        this.text=text;this.paint=new TextPaint(paint);this.width=Math.max(1,width);this.height=Math.max(1,height);
        this.spacing=spacing;this.multiplier=multiplier;
        boundaries.add(0);boundaries.add(text.length());
        for(int c:chapters)if(c>0&&c<text.length())boundaries.add(c);
        if(anchor>0&&anchor<text.length())boundaries.add(safeBoundary(anchor));
    }
    private int safeBoundary(int p){
        if(p>0&&p<text.length()&&(Character.isLowSurrogate(text.charAt(p))||(text.charAt(p)=='\n'&&text.charAt(p-1)=='\r')))return p-1;
        return p;
    }
    private StaticLayout layout(int start,int end){
        return StaticLayout.Builder.obtain(text.substring(start,end),0,end-start,paint,width)
            .setIncludePad(false).setLineSpacing(spacing,multiplier)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build();
    }
    int end(int from){
        if(from>=text.length())return text.length();
        Integer cached=ends.get(from);if(cached!=null)return cached;
        int boundary=boundaries.higher(from);
        int limit=safeBoundary(Math.min(boundary,from+8192));
        if(limit<=from)limit=Math.min(boundary,from+Character.charCount(text.codePointAt(from)));
        StaticLayout l=layout(from,limit);
        int lines=l.getLineCount(),n=0;
        while(n<lines&&l.getLineBottom(n)<=height)n++;
        n=Math.max(1,n);
        if(n==lines&&limit<boundary&&n>1)n--;
        int to=safeBoundary(Math.min(limit,from+l.getLineEnd(n-1)));
        while(n>1&&layout(from,displayEnd(from,to)).getHeight()>height){
            to=safeBoundary(from+l.getLineEnd(--n-1));
        }
        if(to<=from)to=Math.min(boundary,from+Character.charCount(text.codePointAt(from)));
        ends.put(from,to);return to;
    }
    int displayEnd(int from,int to){
        if(to>from&&text.charAt(to-1)=='\n'){to--;if(to>from&&text.charAt(to-1)=='\r')to--;}
        return to;
    }
    /** Returns the exact start offset of the containing page. */
    int pageFor(int anchor){
        if(text.isEmpty())return 0;
        int offset=Math.max(0,Math.min(text.length()-1,anchor));
        int start=boundaries.floor(offset);
        Integer cached=ends.floorKey(offset);
        if(cached!=null&&cached>=start)start=cached;
        while(end(start)<=offset){
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
            start=end(start);
        }
        return start;
    }
    int pageForLegacyPixels(int pixels){
        int target=Math.max(0,pixels)/height,p=0;
        while(target-->0&&end(p)<text.length()){
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
            p=end(p);
        }
        return p;
    }
}
