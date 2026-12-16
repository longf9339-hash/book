package io.leafbooks.reader;

import android.text.Html;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

final class Epub {
    static class Chapter {
        final String name, path;
        Chapter(String n,String p){name=n;path=p;}
    }
    String title="", author="";
    final ArrayList<Chapter> chapters=new ArrayList<>();
    private static byte[] bytes(ZipFile z,String p,int limit)throws IOException{
        ZipEntry e=z.getEntry(p);
        if(e==null)throw new IOException("Missing EPUB file: "+p);
        try(InputStream in=z.getInputStream(e); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192]; int n;
            while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("EPUB entry too large");out.write(b,0,n);}
            return out.toByteArray();
        }
    }
    private static Document xml(ZipFile z,String p)throws Exception{
        DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        String source=new String(bytes(z,p,4*1024*1024),StandardCharsets.UTF_8);
        if(source.indexOf('\0')>=0||source.contains("<!DOCTYPE")||source.contains("<!ENTITY"))
            throw new IOException("Unsupported XML declaration");
        if(source.startsWith("\uFEFF"))source=source.substring(1);
        javax.xml.parsers.DocumentBuilder builder=f.newDocumentBuilder();
        builder.setEntityResolver((publicId,systemId)->{throw new org.xml.sax.SAXException("External XML entities disabled");});
        return builder.parse(new org.xml.sax.InputSource(new StringReader(source)));
    }
    private static NodeList nodes(Document d,String tag){return d.getElementsByTagNameNS("*",tag);}
    private static String first(Document d,String tag){NodeList n=nodes(d,tag);return n.getLength()>0?n.item(0).getTextContent().trim():"";}
    static Epub read(File file)throws Exception{
        Epub book=new Epub();
        try(ZipFile z=new ZipFile(file)){
            Document c=xml(z,"META-INF/container.xml");
            NodeList roots=nodes(c,"rootfile");
            if(roots.getLength()==0)throw new IOException("Invalid EPUB container");
            String opf=((Element)roots.item(0)).getAttribute("full-path");
            Document d=xml(z,opf);
            book.title=first(d,"title");book.author=first(d,"creator");
            HashMap<String,String> paths=new HashMap<>();
            NodeList manifest=nodes(d,"item");
            for(int i=0;i<manifest.getLength();i++){
                Element e=(Element)manifest.item(i);
                String href=e.getAttribute("href");
                if(!e.getAttribute("media-type").contains("html"))continue;
                URI resolved=new URI(null,null,"/"+opf,null).resolve(href).normalize();
                if(resolved.getScheme()!=null||resolved.getHost()!=null||resolved.getPath()==null)continue;
                String path=resolved.getPath();if(path.startsWith("/"))path=path.substring(1);
                paths.put(e.getAttribute("id"),path);
            }
            NodeList spine=nodes(d,"itemref");
            for(int i=0;i<spine.getLength();i++){
                Element e=(Element)spine.item(i);
                String p=paths.get(e.getAttribute("idref"));
                if(p!=null)book.chapters.add(new Chapter("Chapter "+(book.chapters.size()+1),p));
            }
            if(book.chapters.isEmpty())throw new IOException("No readable EPUB chapters");
        }
        return book;
    }
    static CharSequence chapter(File file,Chapter c)throws Exception{
        try(ZipFile z=new ZipFile(file)){
            String html=new String(bytes(z,c.path,8*1024*1024),StandardCharsets.UTF_8);
            html=html.replaceAll("(?is)<(script|style|head)[^>]*>.*?</\\1\\s*>","");
            return Html.fromHtml(html,Html.FROM_HTML_MODE_LEGACY).toString().trim();
        }
    }
}
