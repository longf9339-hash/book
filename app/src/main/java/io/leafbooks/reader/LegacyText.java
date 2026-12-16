package io.leafbooks.reader;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import android.text.Html;

final class LegacyText {
    static String mobi(File f)throws Exception {
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            if(in.length()<100||in.length()>128L*1024*1024)throw new IOException("Invalid Palm database");
            in.seek(60);byte[] kind=new byte[8];in.readFully(kind);
            if(!new String(kind,StandardCharsets.US_ASCII).equals("BOOKMOBI"))throw new IOException("Not MOBI");
            in.seek(76);int count=in.readUnsignedShort();if(count<2||78L+8L*count>in.length())throw new IOException("Invalid records");
            long[] offsets=new long[count+1];for(int i=0;i<count;i++){offsets[i]=Integer.toUnsignedLong(in.readInt());in.skipBytes(4);if(offsets[i]<78L+8L*count||offsets[i]>=in.length()||(i>0&&offsets[i]<=offsets[i-1]))throw new IOException("Invalid offset");}offsets[count]=in.length();
            in.seek(offsets[0]);int compression=in.readUnsignedShort();in.skipBytes(2);long length=Integer.toUnsignedLong(in.readInt());int records=in.readUnsignedShort();in.skipBytes(2);int encryption=in.readUnsignedShort();
            if(encryption!=0||length>16*1024*1024||records>=count||records==0||(compression!=1&&compression!=2))throw new IOException("Encrypted or unsupported MOBI compression");
            if(offsets[1]-offsets[0]<40)throw new IOException("Short header");
            in.seek(offsets[0]+16);if(in.readInt()!=0x4d4f4249)throw new IOException("Invalid MOBI header");int header=in.readInt();in.skipBytes(4);int encoding=in.readInt();in.skipBytes(4);int version=in.readInt();
            if(version>=8)throw new IOException("KF8/AZW3 requires a dedicated parser");
            int flags=0;if(header>=244&&offsets[0]+16+244<=offsets[1]){in.seek(offsets[0]+16+242);flags=in.readUnsignedShort();}
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            for(int i=1;i<=records&&out.size()<length;i++){long size=offsets[i+1]-offsets[i];if(size>2*1024*1024)throw new IOException("Record too large");byte[] raw=new byte[(int)size];in.seek(offsets[i]);in.readFully(raw);int end=raw.length;
                for(int bits=flags>>>1;bits!=0;bits>>>=1){if((bits&1)==0)continue;int value=0,shift=0;for(int j=end-1;j>=0&&shift<28;j--,shift+=7){int b=raw[j]&255;value|=(b&127)<<shift;if((b&128)!=0)break;}if(value<1||value>end)throw new IOException("Invalid trailing data");end-=value;}
                if((flags&1)!=0){if(end==0)throw new IOException("Invalid trailing data");end-=(raw[end-1]&3)+1;}
                if(end<0)throw new IOException("Invalid data");
                byte[] plain=compression==1?Arrays.copyOf(raw,end):palm(raw,end);out.write(plain,0,(int)Math.min(plain.length,length-out.size()));
            }
            if(out.size()!=length)throw new IOException("Incomplete MOBI");
            String html=new String(out.toByteArray(),encoding==65001?StandardCharsets.UTF_8:Charset.forName("windows-1252"));
            return Html.fromHtml(html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1\\s*>",""),Html.FROM_HTML_MODE_LEGACY).toString();
        }
    }
    static byte[] palm(byte[] raw,int end)throws IOException{
        byte[] out=new byte[65536];int p=0;
        for(int i=0;i<end;){int c=raw[i++]&255;
            if(c>=1&&c<=8){if(i+c>end||p+c>out.length)throw new IOException("Bad literal");System.arraycopy(raw,i,out,p,c);i+=c;p+=c;}
            else if(c<128){if(p>=out.length)throw new IOException("Record overflow");out[p++]=(byte)c;}
            else if(c>=192){if(p+2>out.length)throw new IOException("Record overflow");out[p++]=32;out[p++]=(byte)(c^128);}
            else {if(i>=end)throw new IOException("Bad reference");int v=(c<<8)|(raw[i++]&255),dist=(v>>3)&2047,n=(v&7)+3;if(dist==0||dist>p||p+n>out.length)throw new IOException("Bad reference");for(int k=0;k<n;k++){out[p]=out[p-dist];p++;}}
        }return Arrays.copyOf(out,p);
    }
    static String rtf(byte[] data)throws IOException{
        String s=new String(data,StandardCharsets.ISO_8859_1);if(!s.startsWith("{\\rtf"))throw new IOException("Invalid RTF");
        StringBuilder out=new StringBuilder();ArrayDeque<int[]> stack=new ArrayDeque<>();int skip=0,uc=1,ignore=0;Charset charset=Charset.forName("windows-1252");
        for(int i=0;i<s.length();){char c=s.charAt(i++);if(c=='{'){if(stack.size()>256)throw new IOException("RTF depth");stack.push(new int[]{skip,uc});continue;}if(c=='}'){if(!stack.isEmpty()){int[] v=stack.pop();skip=v[0];uc=v[1];}continue;}if(c=='\r'||c=='\n')continue;
            if(c!='\\'){if(ignore>0){ignore--;continue;}if(skip==0)out.append(c<128?c:new String(new byte[]{(byte)c},charset));continue;}
            if(i>=s.length())break;char x=s.charAt(i++);
            if(x=='*'){skip=1;continue;}if(x=='\\'||x=='{'||x=='}'){if(ignore>0)ignore--;else if(skip==0)out.append(x);continue;}
            if(x=='\''&&i+2<=s.length()){try{int b=Integer.parseInt(s.substring(i,i+2),16);if(ignore>0)ignore--;else if(skip==0)out.append(new String(new byte[]{(byte)b},charset));}catch(Exception ignored){}i+=2;continue;}
            if(!Character.isLetter(x)){if(x=='~'&&skip==0)out.append(' ');continue;}
            int start=i-1;while(i<s.length()&&Character.isLetter(s.charAt(i)))i++;String word=s.substring(start,i);int nstart=i;if(i<s.length()&&s.charAt(i)=='-')i++;while(i<s.length()&&Character.isDigit(s.charAt(i)))i++;int num=0;try{num=Integer.parseInt(s.substring(nstart,i));}catch(Exception ignored){}if(i<s.length()&&s.charAt(i)==' ')i++;
            if(Arrays.asList("fonttbl","colortbl","stylesheet","info","pict","object","header","footer","filetbl","datastore").contains(word)){skip=1;continue;}
            if(word.equals("bin")){if(num<0||num>s.length()-i)throw new IOException("Invalid binary");i+=num;continue;}
            if(word.equals("uc")){uc=Math.max(0,Math.min(16,num));continue;}
            if(skip!=0)continue;
            if(word.equals("u")){out.append((char)num);ignore=uc;}else if(word.equals("par")||word.equals("line"))out.append('\n');else if(word.equals("tab"))out.append('\t');else if(word.equals("emdash"))out.append('\u2014');else if(word.equals("endash"))out.append('\u2013');
        }return out.toString();
    }
}
