package io.leafbooks.reader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Conservative recognition of standalone chapter headings; offsets refer to the original text. */
final class TxtChapters {
    static final class Chapter {
        final int offset;
        final String title;
        Chapter(int offset,String title){this.offset=offset;this.title=title;}
    }
    private static final Pattern HEADING=Pattern.compile(
        "(?iu)^(?:(?:正文[\\s　]+)?第[\\s　]*[0-9０-９零〇一二三四五六七八九十百千万两壹贰叁肆伍陆柒捌玖拾佰仟]+[\\s　]*[章节回卷部話话集](?:[\\s　:：.、—–-]*.{0,72})?"
        +"|(?:chapter|part|book)[\\s　]+(?:[0-9０-９]+|[ivxlcdm]+)(?:[\\s　:：.、—–-]+.{0,72})?"
        +"|(?:序章|序言|前言|引子|楔子|终章|終章|后记|後記|尾声|尾聲|番外|プロローグ|エピローグ|prologue|epilogue)(?:[\\s　:：.、—–-]+.{0,72})?)$");
    final List<Chapter> entries;
    private TxtChapters(List<Chapter> entries){this.entries=Collections.unmodifiableList(entries);}
    static TxtChapters detect(String text){
        ArrayList<Chapter> found=new ArrayList<>();
        for(int start=0;start<text.length();){
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
            int next=text.indexOf('\n',start);if(next<0)next=text.length();
            if(next-start<=100){
                String title=text.substring(start,next).replace("\ufeff","").trim().replaceAll("^[　]+|[　]+$","");
                if(!title.isEmpty()&&HEADING.matcher(title).matches())found.add(new Chapter(start,title));
            }
            if(next==text.length())break;start=next+1;
        }
        if(!found.isEmpty()&&found.get(0).offset>0)found.add(0,new Chapter(0,""));
        return new TxtChapters(found);
    }
    int[] offsets(){int[] a=new int[entries.size()];for(int i=0;i<a.length;i++)a[i]=entries.get(i).offset;return a;}
    int indexAt(int offset){
        int low=0,high=entries.size()-1;
        if(high<0)return -1;
        while(low<high){int m=(low+high+1)/2;if(entries.get(m).offset<=offset)low=m;else high=m-1;}
        return low;
    }
}
