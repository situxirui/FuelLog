package android.database;
import java.util.*;
public class Cursor implements AutoCloseable{
 Iterator<String> iter;String cur;
 public Cursor(Collection<String> data){iter=data.iterator();}
 public boolean moveToNext(){if(!iter.hasNext())return false;cur=iter.next();return true;}
 public String getString(int n){return cur;}public void close(){}
}