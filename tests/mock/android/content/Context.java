package android.content;
public class Context {
 public SharedPreferences prefs=new SharedPreferences();
 public ContentResolver cr;
 public Context(ContentResolver r){cr=r;prefs.putString("dir","dir");}
 public ContentResolver getContentResolver(){return cr;}
 public SharedPreferences getSharedPreferences(String k,int n){return prefs;}
 public Context getApplicationContext(){return this;}
}