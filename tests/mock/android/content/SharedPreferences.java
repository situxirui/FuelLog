package android.content;
import java.util.*;
public class SharedPreferences {
 Map<String,Object> data=new HashMap<>();
 public String getString(String s,String d){return (String)data.getOrDefault(s,d);}
 public int getInt(String s,int d){return (int)data.getOrDefault(s,d);}
 public SharedPreferences edit(){return this;}
 public SharedPreferences putString(String s,String v){data.put(s,v);return this;}
 public SharedPreferences putInt(String s,int v){data.put(s,v);return this;}
 public void apply(){}
}