package tv.local.usview;

import android.graphics.*;
import android.util.LruCache;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class Covers {
 private final File dir;
 private final Object[] locks=new Object[16];
 private static final long LIMIT=128L*1024*1024, TTL=TimeUnit.HOURS.toMillis(12);
 private final LruCache<String,Bitmap> memory=new LruCache<String,Bitmap>(12*1024){
    protected int sizeOf(String key,Bitmap b){return b.getByteCount()/1024+1;}
 };
 Covers(File cache){
    dir=new File(cache,"posters");dir.mkdirs();
    for(int i=0;i<locks.length;i++)locks[i]=new Object();
 }
 private File path(String key)throws Exception{
    byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes("UTF-8"));
    return new File(dir,android.util.Base64.encodeToString(digest,11));
 }
 private synchronized void trim(){
    File[] files=dir.listFiles();if(files==null)return;
    long total=0;for(File f:files)total+=f.length();
    if(total<LIMIT)return;
    Arrays.sort(files,Comparator.comparingLong(File::lastModified));
    for(File f:files){
       if(total<LIMIT*9/10)break;
       if(f.getName().endsWith(".part"))continue;
       long n=f.length();if(f.delete())total-=n;
    }
 }
 Bitmap disk(String key)throws Exception{
   File f=path(key);
   Bitmap b=memory.get(key);
   if(b==null&&f.isFile()){
     try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
       in.readUTF();in.readLong();b=BitmapFactory.decodeStream(in);
       if(b!=null)memory.put(key,b);
     }catch(IOException ignored){}
   }
   return b;
 }
 Bitmap fetch(String key)throws Exception{
   URL url=new URL(key);String host=url.getHost();
   if(!url.getProtocol().equals("https")||(!host.endsWith(".media-amazon.com")&&!host.endsWith(".ssl-images-amazon.com")))return null;
   synchronized(locks[key.hashCode()&15]){
     File f=path(key);Bitmap old=disk(key);
     if(old!=null&&System.currentTimeMillis()-f.lastModified()<TTL&&f.exists())return old;
     HttpURLConnection c=(HttpURLConnection)url.openConnection();
     c.setReadTimeout(9000);c.setConnectTimeout(6000);
     try{
       if(old!=null&&f.exists()){
         try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
           String etag=in.readUTF();long stamp=in.readLong();
           if(!etag.isEmpty())c.setRequestProperty("If-None-Match",etag);
           if(stamp>0)c.setIfModifiedSince(stamp);
         }
       }
       if(c.getResponseCode()==304&&old!=null){f.setLastModified(System.currentTimeMillis());return old;}
       if(c.getResponseCode()!=200)return old;
       Bitmap b;BitmapFactory.Options opt=new BitmapFactory.Options();opt.inPreferredConfig=Bitmap.Config.RGB_565;
       try(InputStream in=c.getInputStream()){b=BitmapFactory.decodeStream(in,null,opt);}
       if(b==null)return old;
       if(b.getWidth()>850)b=Bitmap.createScaledBitmap(b,850,Math.max(1,b.getHeight()*850/b.getWidth()),true);
       memory.put(key,b);
       File tmp=new File(f.getPath()+".part");
       try{
         try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
           String etag=c.getHeaderField("ETag");out.writeUTF(etag==null?"":etag);out.writeLong(c.getLastModified());
           if(!b.compress(Bitmap.CompressFormat.JPEG,88,out))throw new IOException();
         }
         if(tmp.renameTo(f))trim();
       }catch(IOException ignored){}finally{tmp.delete();}
       return b;
     }finally{c.disconnect();}
   }
 }
}
