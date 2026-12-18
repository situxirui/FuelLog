package android.database.sqlite;
import android.content.*;
public class SQLiteOpenHelper {
 SQLiteDatabase db=new SQLiteDatabase();
 public SQLiteOpenHelper(Context c,String name,Object o,int version){}
 public SQLiteDatabase getReadableDatabase(){return db;}public SQLiteDatabase getWritableDatabase(){return db;}
}