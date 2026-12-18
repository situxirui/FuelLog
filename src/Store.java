package app.milenote;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import app.milenote.Book.Row;

final class Store extends SQLiteOpenHelper {
    static final ExecutorService local=Executors.newSingleThreadExecutor();
    static final ExecutorService files=Executors.newSingleThreadExecutor();
    static volatile Store singleton;
    final SharedPreferences prefs;
    final String node;
    static synchronized Store get(Context ctx){
        if(singleton==null)singleton=new Store(ctx.getApplicationContext());return singleton;
    }
    Store(Context ctx){
        super(ctx,"mileage.db",null,1);
        prefs=ctx.getSharedPreferences("config",0);
        node=prefs.getString("device",Book.uuid());
        prefs.edit().putString("device",node).apply();
    }
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE ledger(id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)");}
    public void onUpgrade(SQLiteDatabase db,int a,int b){throw new IllegalStateException("不支持此版本升级");}
    // Published books are read-only. Writers and import previews get a private map.
    private Book cached;
    synchronized Book read()throws Exception{
        if(cached!=null)return cached;
        Book book=new Book();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT body FROM ledger",null)){
            while(c.moveToNext())book.accept(new Row(new JSONObject(c.getString(0))));
        }
        cached=book;
        return book;
    }
    private void write(Row r)throws Exception{
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO ledger(id,body) VALUES(?,?)",new Object[]{r.id,r.json().toString()});
    }
    synchronized void save(Row edited)throws Exception{
        Book b=read().copy();
        Row old=b.entries.get(edited.id);
        if(old!=null&&!old.tag().equals(edited.tag()))throw new IllegalArgumentException("数据已更新，请重新打开编辑");
        if(!edited.kind.equals("car")){
            Row parent=b.entries.get(edited.car);
            if(parent==null || parent.deleted) throw new IllegalArgumentException("车辆已删除");
        }
        if(!edited.deleted && edited.kind.equals("fuel"))
            for(Row row:b.rows(edited.car))if(row.kind.equals("fuel")&&row.km==edited.km&&!row.id.equals(edited.id))
                throw new IllegalArgumentException("已有相同里程的加油记录，请编辑原记录");
        Row r=new Row(edited);r.node=node;r.gen=b.max+1;r.check();b.accept(r);
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            write(r);
            if(r.deleted && r.kind.equals("car"))for(Row child:b.rows(r.id)){
                Row copy=new Row(child);copy.deleted=true;copy.gen=r.gen;copy.node=node;b.accept(copy);write(copy);
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        cached=b;
    }
    synchronized int merge(Book remote)throws Exception{
        Book own=read().copy();List<Row> changed=new ArrayList<>();
        for(Row r:remote.entries.values())if(own.accept(r))changed.add(r);
        if(changed.isEmpty())return 0;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{for(Row r:changed)write(r);db.setTransactionSuccessful();}finally{db.endTransaction();}
        cached=own;return changed.size();
    }
}
