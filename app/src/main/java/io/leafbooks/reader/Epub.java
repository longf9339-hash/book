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
        @Override public String toString(){return name;}
    }
    static class TocEntry {
        final String title, fragment; final int chapter, depth;
        TocEntry(String title,int chapter,String fragment,int depth){this.title=title;this.chapter=chapter;this.fragment=fragment;this.depth=depth;}
    }
    String title="", author="";
    final ArrayList<Chapter> chapters=new ArrayList<>();
    final ArrayList<TocEntry> toc=new ArrayList<>();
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
        DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
        String source=new String(bytes(z,p,4*1024*1024),StandardCharsets.UTF_8);
        // EPUB3 nav often contains the harmless HTML5 doctype. Reject declarations with DTDs/entities.
        source=source.replaceFirst("(?i)<!DOCTYPE\\s+html\\s*>","");
        if(source.indexOf('\0')>=0||source.toUpperCase(Locale.ROOT).contains("<!DOCTYPE")||source.toUpperCase(Locale.ROOT).contains("<!ENTITY"))throw new IOException("Unsupported XML declaration");
        if(source.startsWith("\uFEFF"))source=source.substring(1);
        javax.xml.parsers.DocumentBuilder builder=f.newDocumentBuilder();
        builder.setEntityResolver((publicId,systemId)->{throw new org.xml.sax.SAXException("External XML entities disabled");});
        return builder.parse(new org.xml.sax.InputSource(new StringReader(source)));
    }
    private static NodeList nodes(Document d,String tag){return d.getElementsByTagNameNS("*",tag);}
    private static String first(Document d,String tag){NodeList n=nodes(d,tag);return n.getLength()>0?n.item(0).getTextContent().trim():"";}
    private static String local(Node n){return n.getLocalName()==null?n.getNodeName():n.getLocalName();}
    private static Element child(Element parent,String name){
        for(Node n=parent.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element&&name.equals(local(n)))return (Element)n;
        return null;
    }
    private static boolean token(String s,String word){for(String item:s.trim().split("\\s+"))if(word.equals(item))return true;return false;}
    private static URI resolve(String from,String href){
        try{
            URI uri=new URI(null,null,"/"+from,null).resolve(href.trim().replace(" ","%20")).normalize();
            String path=uri.getPath();
            if(uri.getScheme()!=null||uri.getRawAuthority()!=null||path==null||!path.startsWith("/")||path.indexOf('\\')>=0)return null;
            for(String part:path.split("/"))if("..".equals(part)||".".equals(part))return null;
            return uri;
        }catch(Exception ignored){return null;}
    }
    int chapterIndex(String path){for(int i=0;i<chapters.size();i++)if(chapters.get(i).path.equals(path))return i;return -1;}
    private static String label(String text){return text==null?"":text.replaceAll("\\s+"," ").trim();}
    private void addToc(String from,String href,String name,int depth){
        URI uri=resolve(from,href);if(uri==null)return;int index=chapterIndex(uri.getPath().substring(1));
        name=label(name);if(index<0||name.isEmpty())return;
        String fragment=uri.getFragment();toc.add(new TocEntry(name,index,fragment==null?"":fragment,Math.min(depth,12)));
    }
    private void navList(Element list,String from,int depth){
        if(list==null||depth>30)return;
        for(Node n=list.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element&&"li".equals(local(n))){
            Element li=(Element)n;Element a=child(li,"a");
            if(a!=null)addToc(from,a.getAttribute("href"),a.getTextContent(),depth);
            Element sub=child(li,"ol");if(sub==null)sub=child(li,"ul");navList(sub,from,depth+1);
        }
    }
    private void parseNav(ZipFile z,String path)throws Exception{
        Document doc=xml(z,path);NodeList list=nodes(doc,"nav");Element selected=null;
        for(int i=0;i<list.getLength();i++){
            Element nav=(Element)list.item(i);
            String type=nav.getAttributeNS("http://www.idpf.org/2007/ops","type");if(type.isEmpty())type=nav.getAttribute("epub:type");
            if(token(type,"toc")||token(nav.getAttribute("role"),"doc-toc")){selected=nav;break;}
        }
        if(selected==null&&list.getLength()==1){Element candidate=(Element)list.item(0);String type=candidate.getAttributeNS("http://www.idpf.org/2007/ops","type");if(type.isEmpty()&&candidate.getAttribute("role").isEmpty())selected=candidate;}
        if(selected!=null){Element ol=child(selected,"ol");if(ol==null)ol=child(selected,"ul");navList(ol,path,0);}
    }
    private void ncxPoints(Element parent,String path,int depth){
        if(parent==null||depth>30)return;
        for(Node node=parent.getFirstChild();node!=null;node=node.getNextSibling())if(node instanceof Element&&"navPoint".equals(local(node))){
            Element point=(Element)node,navLabel=child(point,"navLabel"),content=child(point,"content");
            if(navLabel!=null&&content!=null)addToc(path,content.getAttribute("src"),navLabel.getTextContent(),depth);
            ncxPoints(point,path,depth+1);
        }
    }
    static Epub read(File file)throws Exception{
        Epub book=new Epub();
        try(ZipFile z=new ZipFile(file)){
            Document c=xml(z,"META-INF/container.xml");NodeList roots=nodes(c,"rootfile");
            if(roots.getLength()==0)throw new IOException("Invalid EPUB container");
            String opf=((Element)roots.item(0)).getAttribute("full-path");
            Document d=xml(z,opf);book.title=first(d,"title");book.author=first(d,"creator");
            HashMap<String,String> paths=new HashMap<>(),ncxPaths=new HashMap<>();String navPath=null;
            NodeList manifest=nodes(d,"item");
            for(int i=0;i<manifest.getLength();i++){
                Element e=(Element)manifest.item(i);URI uri=resolve(opf,e.getAttribute("href"));if(uri==null)continue;
                String path=uri.getPath().substring(1),mime=e.getAttribute("media-type"),id=e.getAttribute("id");
                if(mime.contains("html"))paths.put(id,path);
                if(token(e.getAttribute("properties"),"nav"))navPath=path;
                if("application/x-dtbncx+xml".equals(mime))ncxPaths.put(id,path);
            }
            NodeList spine=nodes(d,"itemref");
            for(int i=0;i<spine.getLength();i++){
                Element e=(Element)spine.item(i);String p=paths.get(e.getAttribute("idref"));
                if(p!=null)book.chapters.add(new Chapter("Chapter "+(book.chapters.size()+1),p));
            }
            if(book.chapters.isEmpty())throw new IOException("No readable EPUB chapters");
            if(navPath!=null)try{book.parseNav(z,navPath);}catch(Exception ignored){book.toc.clear();}
            if(book.toc.isEmpty()){
                NodeList spines=nodes(d,"spine");String ncxId=spines.getLength()==0?"":((Element)spines.item(0)).getAttribute("toc");
                String ncx=ncxPaths.get(ncxId);if(ncx==null&&!ncxPaths.isEmpty())ncx=ncxPaths.values().iterator().next();
                if(ncx!=null)try{Document doc=xml(z,ncx);NodeList nav=nodes(doc,"navMap");if(nav.getLength()>0)book.ncxPoints((Element)nav.item(0),ncx,0);}catch(Exception ignored){book.toc.clear();}
            }
            boolean[] named=new boolean[book.chapters.size()];
            for(TocEntry entry:book.toc)if(!named[entry.chapter]){
                Chapter old=book.chapters.get(entry.chapter);book.chapters.set(entry.chapter,new Chapter(entry.title,old.path));named[entry.chapter]=true;
            }
            if(book.toc.isEmpty())for(int i=0;i<book.chapters.size();i++)book.toc.add(new TocEntry(book.chapters.get(i).name,i,"",0));
        }
        return book;
    }
    // In extracted-text mode, locate a matching heading when the XHTML fragment has text.
    static int fragmentOffset(File file,Chapter chapter,String fragment,String text){
        if(fragment==null||fragment.isEmpty())return 0;
        try(ZipFile z=new ZipFile(file)){
            Document doc=xml(z,chapter.path);NodeList nodes=doc.getElementsByTagName("*");
            for(int i=0;i<nodes.getLength();i++){
                Element e=(Element)nodes.item(i);
                if(fragment.equals(e.getAttribute("id"))||fragment.equals(e.getAttribute("name"))){
                    String heading=label(e.getTextContent());if(heading.length()>80)heading=heading.substring(0,80);
                    int at=text.indexOf(heading);if(!heading.isEmpty()&&at>=0)return at;break;
                }
            }
        }catch(Exception ignored){}
        return 0;
    }
    static CharSequence chapter(File file,Chapter c)throws Exception{
        try(ZipFile z=new ZipFile(file)){
            String html=new String(bytes(z,c.path,8*1024*1024),StandardCharsets.UTF_8);
            html=html.replaceAll("(?is)<(script|style|head)[^>]*>.*?</\\1\\s*>","");
            return Html.fromHtml(html,Html.FROM_HTML_MODE_LEGACY).toString().trim();
        }
    }
}
