package io.leafbooks.reader;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;

/** Worker-confined, lazily indexed UTF-16 page boundaries. */
final class PagedText {
    final String text;
    final int width, height;
    private final TextPaint paint;
    private final float spacing, multiplier;
    private final ArrayList<Integer> starts = new ArrayList<>();
    PagedText(String text, TextPaint paint, int width, int height, float spacing, float multiplier) {
        this.text = text; this.paint = new TextPaint(paint);
        this.width = Math.max(1,width); this.height = Math.max(1,height);
        this.spacing = spacing; this.multiplier = multiplier; starts.add(0);
    }
    private StaticLayout layout(int start,int end) {
        return StaticLayout.Builder.obtain(text.substring(start,end),0,end-start,paint,width)
            .setIncludePad(false).setLineSpacing(spacing,multiplier)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build();
    }
    int start(int page) { return starts.get(page); }
    int end(int page) {
        if (page+1<starts.size()) return starts.get(page+1);
        int from=start(page);
        if(from>=text.length()) return from;
        int limit=Math.min(text.length(),from+8192);
        if(limit<text.length() && Character.isHighSurrogate(text.charAt(limit-1))) limit--;
        StaticLayout l=layout(from,limit);
        int lines=l.getLineCount(), n=0;
        while(n<lines && l.getLineBottom(n)<=height) n++;
        n=Math.max(1,n);
        // Do not use the last, potentially artificially wrapped line of a bounded chunk.
        if(n==lines && limit<text.length() && n>1) n--;
        int to=l.getLineEnd(n-1);
        // StaticLayout offsets are relative to the supplied start.
        to=Math.min(limit,from+Math.max(1,to));
        while(to<text.length() && Character.isLowSurrogate(text.charAt(to))) to++;
        // A page laid out independently must fit as well (e.g. trailing newline).
        while(n>1 && layout(from,displayEnd(from,to)).getHeight()>height) {
            n--; to=from+l.getLineEnd(n-1);
        }
        if(to<=from) to=Math.min(text.length(),from+Character.charCount(text.codePointAt(from)));
        starts.add(to);
        return to;
    }
    int displayEnd(int from,int to) {
        return to>from && text.charAt(to-1)=='\n' ? to-1 : to;
    }
    int pageFor(int anchor) {
        int offset=Math.max(0,Math.min(Math.max(0,text.length()-1),anchor));
        while(starts.get(starts.size()-1)<=offset && starts.get(starts.size()-1)<text.length()) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            int p=starts.size()-1;
            if(end(p)>offset) break;
        }
        int low=0,high=starts.size()-1;
        while(low<high){int middle=(low+high+1)/2;if(starts.get(middle)<=offset)low=middle;else high=middle-1;}
        return low;
    }
    int pageForLegacyPixels(int pixels) {
        int target=Math.max(0,pixels)/height, p=0;
        while(p<target && end(p)<text.length()) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            p++;
        }
        return p;
    }
}
