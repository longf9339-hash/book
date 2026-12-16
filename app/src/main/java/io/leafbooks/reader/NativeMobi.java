package io.leafbooks.reader;
import java.io.*;
import android.text.Html;
final class NativeMobi {
    static final boolean AVAILABLE;
    static {boolean loaded;try{System.loadLibrary("leafmobi");loaded=true;}catch(LinkageError e){loaded=false;}AVAILABLE=loaded;}
    private static native byte[] markup(String path);
    static String text(File f)throws IOException{
        if(!AVAILABLE)throw new IOException("Native MOBI library not installed");
        byte[] data=markup(f.getAbsolutePath());
        if(data==null||data.length==0)throw new IOException("Unsupported or encrypted Kindle book");
        return Html.fromHtml(BookFormats.decode(data).replaceAll("(?is)<(script|style)[^>]*>.*?</\\1\\s*>",""),Html.FROM_HTML_MODE_LEGACY).toString();
    }
}
