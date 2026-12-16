package io.leafbooks.reader;
import android.webkit.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.*;
import android.net.Uri;

final class RichBook {
    static final String HOST="https://leafbooks.invalid/";
    static String url(String path){return HOST+Uri.encode(path,"/");}
    static WebResourceResponse response(File file,String address,String chapter,String css){
        try{
            Uri u=Uri.parse(address);
            if(!"https".equals(u.getScheme())||!"leafbooks.invalid".equals(u.getHost()))return empty();
            String path=u.getPath();if(path==null||path.length()<2)return empty();path=path.substring(1);
            if(path.contains("..")||path.contains("\\"))return empty();
            byte[] data;try(ZipFile z=new ZipFile(file)){data=BookFormats.entry(z,path,16*1024*1024);}
            String lower=path.toLowerCase(Locale.ROOT),mime=URLConnectionMime(lower);
            if(path.equals(chapter)){
                String html=BookFormats.decode(data);
                String style="<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src https://leafbooks.invalid data:; style-src https://leafbooks.invalid 'unsafe-inline'; font-src https://leafbooks.invalid; base-uri 'none'; form-action 'none'\">"
                    +"<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><style>"+css+"</style>";
                if(html.toLowerCase(Locale.ROOT).contains("</head>"))html=html.replaceFirst("(?i)</head>",java.util.regex.Matcher.quoteReplacement(style+"</head>"));
                else html=style+html;
                data=html.getBytes(StandardCharsets.UTF_8);mime="text/html";
            }
            return new WebResourceResponse(mime,mime.startsWith("text/")?"UTF-8":null,new ByteArrayInputStream(data));
        }catch(Exception e){return empty();}
    }
    static String URLConnectionMime(String p){
        if(p.endsWith(".xhtml")||p.endsWith(".html")||p.endsWith(".htm"))return "text/html";
        if(p.endsWith(".css"))return "text/css";
        if(p.endsWith(".svg"))return "image/svg+xml";
        if(p.endsWith(".woff2"))return "font/woff2";
        if(p.endsWith(".woff"))return "font/woff";
        String m=java.net.URLConnection.guessContentTypeFromName(p);return m==null?"application/octet-stream":m;
    }
    static WebResourceResponse empty(){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
}
