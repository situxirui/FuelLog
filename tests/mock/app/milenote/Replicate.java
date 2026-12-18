package app.milenote;
import android.content.*;import java.util.*;import app.milenote.Book.Row;
public class Replicate{
 static void eq(boolean b){if(!b)throw new AssertionError();}
 static int run(Store s,Context c)throws Exception{Store.singleton=s;return Exchange.sync(c);}
 public static void main(String[] args)throws Exception{
  ContentResolver shared=new ContentResolver();
  Context p=new Context(shared),q=new Context(shared);
  Store a=new Store(p),b=new Store(q);
  Row car=new Row("car");car.name="旅行车";car.km=100;a.save(car);
  eq(run(a,p)==0);eq(shared.files.size()==1);eq(run(b,q)==1);
  eq(b.read().cars().get(0).name.equals("旅行车"));
  Row x=Check.make("fuel",a.node,car.id,1);x.km=150;x.ml=20000;x.flags=1;x.cents=15000;x.station="文一路加油站";x.price=798;x.fuelType="柴油";
  a.save(x);
  Row y=Check.make("cost",b.node,car.id,1);y.cents=450;b.save(y);
  run(a,p);run(b,q);run(a,p);run(b,q);
  eq(Arrays.equals(a.read().pack(),b.read().pack()));eq(a.read().rows(car.id).size()==2);
  eq(b.read().entries.get(x.id).station.equals(x.station));eq(b.read().entries.get(x.id).price==798);
  String csv=new String(Exchange.csv(b.read()),"UTF-8");
  eq(csv.contains("当前里程km")&&csv.contains("文一路加油站")&&csv.contains(",柴油,20,7.50,150.00,"));
  eq(b.read().entries.get(x.id).fuelType.equals("柴油"));
  Row updated=new Row(b.read().entries.get(x.id));updated.cents=14600;updated.price=0;updated.fuelType="其他";b.save(updated);
  run(b,q);run(a,p);run(b,q);
  eq(Fuel.unit(a.read().entries.get(x.id))==730 && a.read().entries.get(x.id).fuelType.equals("其他"));
  int prev=shared.writes;run(a,p);run(b,q);eq(prev==shared.writes);
  Row r=new Row(a.read().entries.get(y.id));r.deleted=true;a.save(r);run(a,p);run(b,q);eq(b.read().rows(car.id).size()==1);
  shared.files.put("milenote-"+Book.uuid()+"-1.json",new byte[]{1,2,3});
  run(b,q);eq(q.prefs.getString("status","").contains("跳过"));eq(b.read().rows(car.id).size()==1);
  Row del=new Row(b.read().cars().get(0));del.deleted=true;b.save(del);run(b,q);run(a,p);
  eq(a.read().cars().isEmpty()&&a.read().rows(car.id).isEmpty());
  eq(Book.unpack(a.read().pack()).cars().isEmpty());
  System.out.println("PASS two mocked phones: new device, offline merge, stable sync without writes, deletion, corrupted file, vehicle cascade.");
 }
}