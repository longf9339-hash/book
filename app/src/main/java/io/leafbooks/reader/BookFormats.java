package io.leafbooks.reader;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.text.Html;
import java.io.*;
import java.net.URI;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilderFactory;

final class BookFormats {
    static final Set<String> TYPES=new HashSet<>(Arrays.asList("epub","pdf","txt","md","markdown","html","htm","xhtml","fb2","docx","odt","mobi","azw","azw3","rtf","cbz","jpg","jpeg","png","webp"));
    static byte[] read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[16384];int n;
        while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Entry too large");out.write(buf,0,n);}
        return out.toByteArray();
    }
    static byte[] entry(ZipFile z,String path,int max)throws IOException{
        ZipEntry e=z.getEntry(path);if(e==null||e.isDirectory())throw new IOException("Missing entry");
        try(InputStream in=z.getInputStream(e)){return read(in,max);}
    }
    static String decode(byte[] b){
        if(b.length>=2&&(b[0]&255)==255&&(b[1]&255)==254)return new String(b,2,b.length-2,StandardCharsets.UTF_16LE);
        if(b.length>=2&&(b[0]&255)==254&&(b[1]&255)==255)return new String(b,2,b.length-2,StandardCharsets.UTF_16BE);
        try{return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().replaceFirst("^\uFEFF","");}
        catch(CharacterCodingException e){return new String(b,Charset.forName("GB18030"));}
    }
    static boolean image(String n){return n.toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|webp|gif|bmp)$");}
    static ArrayList<String> comic(File f)throws IOException{
        ArrayList<String> names=new ArrayList<>();try(ZipFile z=new ZipFile(f)){
            Enumeration<? extends ZipEntry> es=z.entries();while(es.hasMoreElements()){ZipEntry e=es.nextElement();String n=e.getName();if(!e.isDirectory()&&!n.startsWith("__MACOSX/")&&image(n))names.add(n);if(names.size()>10000)throw new IOException("Too many pages");}
        }
        names.sort((a,b)->natural(a,b));if(names.isEmpty())throw new IOException("No image pages");return names;
    }
    static int natural(String a,String b){
        int i=0,j=0;while(i<a.length()&&j<b.length()){char x=a.charAt(i),y=b.charAt(j);
            if(Character.isDigit(x)&&Character.isDigit(y)){int u=i,v=j;while(i<a.length()&&Character.isDigit(a.charAt(i)))i++;while(j<b.length()&&Character.isDigit(b.charAt(j)))j++;
                String p=a.substring(u,i).replaceFirst("^0+(?!$)",""),q=b.substring(v,j).replaceFirst("^0+(?!$)","");if(p.length()!=q.length())return Integer.compare(p.length(),q.length());int c=p.compareTo(q);if(c!=0)return c;
            }else{int c=Character.compare(Character.toLowerCase(x),Character.toLowerCase(y));if(c!=0)return c;i++;j++;}
        }return Integer.compare(a.length()-i,b.length()-j);
    }
    static Bitmap bitmap(byte[] b,int max){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth<=0||o.outHeight<=0)return null;
        o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>max*2)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;return BitmapFactory.decodeByteArray(b,0,b.length,o);
    }
    static Bitmap comicPage(File f,String name,int max)throws IOException{try(ZipFile z=new ZipFile(f)){return bitmap(entry(z,name,32*1024*1024),max);}}
    static Document xml(byte[] bytes)throws Exception{
        String s=decode(bytes);if(s.indexOf('\0')>=0||s.contains("<!DOCTYPE")||s.contains("<!ENTITY"))throw new IOException("Unsafe XML");
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();factory.setNamespaceAware(true);
        javax.xml.parsers.DocumentBuilder b=factory.newDocumentBuilder();b.setEntityResolver((p,q)->{throw new org.xml.sax.SAXException("External entities disabled");});
        return b.parse(new org.xml.sax.InputSource(new StringReader(s)));
    }
    static CharSequence text(File f,String type)throws Exception{if(type.equals("azw")||type.equals("azw3"))return NativeMobi.text(f);if(type.equals("mobi"))return NativeMobi.AVAILABLE?NativeMobi.text(f):LegacyText.mobi(f);
        if(type.equals("odt")){try(ZipFile z=new ZipFile(f)){Document d=xml(entry(z,"content.xml",16*1024*1024));NodeList ps=d.getElementsByTagNameNS("urn:oasis:names:tc:opendocument:xmlns:text:1.0","p");StringBuilder out=new StringBuilder();for(int i=0;i<ps.getLength();i++)out.append(ps.item(i).getTextContent()).append("\n\n");return out.toString();}} if(type.equals("docx")){try(ZipFile z=new ZipFile(f)){Document d=xml(entry(z,"word/document.xml",16*1024*1024));NodeList ps=d.getElementsByTagNameNS("*","p");StringBuilder out=new StringBuilder();for(int i=0;i<ps.getLength();i++){NodeList ts=((Element)ps.item(i)).getElementsByTagNameNS("*","t");for(int j=0;j<ts.getLength();j++)out.append(ts.item(j).getTextContent());out.append('\n');}return out.toString();}}
        byte[] b;try(InputStream in=new FileInputStream(f)){b=read(in,16*1024*1024);}
        if(type.equals("rtf"))return LegacyText.rtf(b);if(type.equals("fb2")){Document d=xml(b);NodeList ps=d.getElementsByTagNameNS("*","p");StringBuilder out=new StringBuilder();for(int i=0;i<ps.getLength();i++)out.append(ps.item(i).getTextContent()).append("\n\n");return out.toString();}
        String s=decode(b);if(Arrays.asList("html","htm","xhtml").contains(type)){s=s.replaceAll("(?is)<(script|style|head)[^>]*>.*?</\\1\\s*>","");return Html.fromHtml(s,Html.FROM_HTML_MODE_LEGACY).toString();}
        return s;
    }
    static String epubCoverPath(ZipFile z)throws Exception{
        Document container=xml(entry(z,"META-INF/container.xml",1024*1024));NodeList roots=container.getElementsByTagNameNS("*","rootfile");
        if(roots.getLength()==0)return null;String opf=((Element)roots.item(0)).getAttribute("full-path");Document d=xml(entry(z,opf,4*1024*1024));String id="";
        NodeList meta=d.getElementsByTagNameNS("*","meta");for(int i=0;i<meta.getLength();i++){Element e=(Element)meta.item(i);if("cover".equalsIgnoreCase(e.getAttribute("name")))id=e.getAttribute("content");}
        NodeList items=d.getElementsByTagNameNS("*","item");String fallback=null;
        for(int i=0;i<items.getLength();i++){Element e=(Element)items.item(i);String href=e.getAttribute("href");if(!e.getAttribute("media-type").startsWith("image/")||!image(href))continue;
            URI u=new URI(null,null,"/"+opf,null).resolve(href).normalize();if(u.getScheme()!=null||u.getHost()!=null||u.getPath()==null)continue;String p=u.getPath().substring(1);
            if(Arrays.asList(e.getAttribute("properties").split("\\s+")).contains("cover-image")||(!id.isEmpty()&&id.equals(e.getAttribute("id"))))return p;
            if(href.toLowerCase(Locale.ROOT).contains("cover"))fallback=p;
        }return fallback;
    }
    static Bitmap cover(File f,String type)throws Exception{
        if(type.equals("epub")){try(ZipFile z=new ZipFile(f)){String p=epubCoverPath(z);return p==null?null:bitmap(entry(z,p,24*1024*1024),600);}}
        if(type.equals("pdf")){try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer r=new PdfRenderer(fd);PdfRenderer.Page p=r.openPage(0)){
            float scale=Math.min(600f/p.getWidth(),900f/p.getHeight());Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*scale)),Math.max(1,Math.round(p.getHeight()*scale)),Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;}}
        if(type.equals("cbz"))return comicPage(f,comic(f).get(0),600);
        if(image("x."+type)){try(InputStream in=new FileInputStream(f)){return bitmap(read(in,32*1024*1024),600);}}
        if(type.equals("fb2")){byte[] bytes;try(InputStream in=new FileInputStream(f)){bytes=read(in,16*1024*1024);}Document d=xml(bytes);NodeList pages=d.getElementsByTagNameNS("*","coverpage");if(pages.getLength()==0)return null;NodeList imgs=((Element)pages.item(0)).getElementsByTagNameNS("*","image");if(imgs.getLength()==0)return null;Element img=(Element)imgs.item(0);String id=img.getAttributeNS("http://www.w3.org/1999/xlink","href").replaceFirst("^#","");NodeList bins=d.getElementsByTagNameNS("*","binary");for(int i=0;i<bins.getLength();i++){Element e=(Element)bins.item(i);if(id.equals(e.getAttribute("id")))return bitmap(android.util.Base64.decode(e.getTextContent(),android.util.Base64.DEFAULT),600);}}
        return null;
    }
}
