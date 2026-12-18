package android.content;
import android.database.Cursor;import android.net.Uri;import java.util.*; import java.io.*;
public class ContentResolver{
 public Map<String,byte[]> files=new HashMap<>(); public int writes;
 public Cursor query(Uri u,String[] p,String s,String[] args,String order){return new Cursor(files.keySet());}
 public InputStream openInputStream(Uri u){return new ByteArrayInputStream(files.get(u.s));}
 public OutputStream openOutputStream(Uri u,String mode){
 return new ByteArrayOutputStream(){public void close(){writes++;files.put(u.s,toByteArray());}};}
}