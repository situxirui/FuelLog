package android.database.sqlite;
import java.util.*;import android.database.*;
public class SQLiteDatabase {
 Map<String,String> rows=new HashMap<>();
 public void execSQL(String s){}
 public void execSQL(String s,Object[] data){rows.put((String)data[0],(String)data[1]);}
 public Cursor rawQuery(String s,String[] a){return new Cursor(rows.values());}
 public void beginTransaction(){} public void endTransaction(){} public void setTransactionSuccessful(){}
}