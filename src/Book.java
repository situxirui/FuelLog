package app.milenote;

import java.util.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.security.MessageDigest;
import org.json.*;

final class Book {
    static final String FORMAT="milenote.1";
    static final int MAX_BYTES=16*1024*1024, MAX_ROWS=40000;
    static String uuid(){return UUID.randomUUID().toString();}
    static final class Row {
        String id=uuid(),node="",kind,car="",name="",date="";
        String station="",fuelType="";
        long gen, cents, price;
        int km=-1,ml,flags;
        boolean done,deleted;
        Row(String type){ kind=type; }
        Row(Row r){
            id=r.id; node=r.node; gen=r.gen; kind=r.kind; car=r.car; name=r.name; date=r.date;
            station=r.station;fuelType=r.fuelType;price=r.price;
            cents=r.cents; km=r.km; ml=r.ml; flags=r.flags; done=r.done; deleted=r.deleted;
        }
        Row(JSONObject o)throws Exception{
            id=o.getString("id");node=o.getString("device");gen=o.getLong("rev");kind=o.getString("kind");
            car=o.getString("car");name=o.getString("name");date=o.getString("date");
            cents=o.getLong("cents");km=o.getInt("km");ml=o.getInt("ml");flags=o.getInt("flags");
            fuelType=o.optString("fuelType","");
            station=o.optString("station","").trim();price=o.optLong("priceCentsPerLitre",0);
            done=o.getBoolean("done");deleted=o.getBoolean("deleted");
            check();
        }
        JSONObject json()throws Exception{
            JSONObject obj=new JSONObject().put("id",id).put("device",node).put("rev",gen).put("kind",kind)
                .put("car",car).put("name",name).put("date",date).put("km",km).put("ml",ml)
                .put("cents",cents).put("flags",flags).put("done",done).put("deleted",deleted);
            if(!fuelType.isEmpty())obj.put("fuelType",fuelType);
            if(!station.isEmpty())obj.put("station",station);
            if(price>0)obj.put("priceCentsPerLitre",price);
            return obj;
        }
        void check(){
            boolean valid=gen>0 && gen<9000000000000000L && uuidOk(id) && uuidOk(node)
                && (fuelType.isEmpty() || (kind.equals("fuel") && Fuel.TYPES.contains(fuelType)))
                && station.length()<=80 && price>=0 && price<=9999999
                && name.length()<=80 && !name.trim().isEmpty() && km>=-1 && km<=99999999
                && ml>=0 && ml<=9999999 && cents>=0 && cents<=9999999999L && flags>=0 && flags<8;
            if(kind.equals("car")) valid &= car.isEmpty() && date.isEmpty() && km>=0;
            else {
                valid &= uuidOk(car);
                if(!date.isEmpty()) valid &= date.length()==10 && LocalDate.parse(date).toString().equals(date);
                switch(kind){
                    case "fuel":valid &= !date.isEmpty() && km>=0 && ml>0 && cents>0;break;
                    case "cost":valid &= !date.isEmpty() && cents>0;break;
                    case "care":valid &= !date.isEmpty() || km>0;break;
                    default:valid=false;
                }
            }
            if(!valid)throw new IllegalArgumentException("记录格式或数值不正确");
        }
        boolean newer(Row b){return b==null || gen>b.gen || (gen==b.gen && node.compareTo(b.node)>0);}
        boolean due(int odometer,String today){
            return kind.equals("care") && !done && !deleted && ((km>0 && odometer>=km)||(!date.isEmpty() && date.compareTo(today)<=0));
        }
        String tag(){return id+":"+gen+":"+node;}
    }
    static boolean uuidOk(String x){return x.length()==36 && UUID.fromString(x).toString().equals(x);}
    final TreeMap<String,Row> entries=new TreeMap<>();
    long max;
    Book copy(){Book b=new Book();b.entries.putAll(entries);b.max=max;return b;}
    boolean accept(Row r){
        Row prev=entries.get(r.id);
        if(prev!=null && (!prev.kind.equals(r.kind)||!prev.car.equals(r.car)))throw new IllegalArgumentException("记录标识冲突");
        if(!r.newer(prev))return false;
        if(prev==null && entries.size()>=MAX_ROWS)throw new IllegalArgumentException("记录数量超限");
        entries.put(r.id,r);max=Math.max(max,r.gen);return true;
    }
    int merge(Book b){int n=0;for(Row r:b.entries.values())if(accept(r))n++;return n;}
    List<Row> cars(){
        List<Row> v=new ArrayList<>();
        for(Row r:entries.values())if(!r.deleted && r.kind.equals("car"))v.add(r);
        v.sort(Comparator.comparing(r->r.name));return v;
    }
    List<Row> rows(String car){
        List<Row> v=new ArrayList<>();
        for(Row r:entries.values())if(!r.deleted && r.car.equals(car))v.add(r);
        v.sort(Comparator.comparing((Row r)->r.date).thenComparingInt(r->r.km).thenComparingLong(r->r.gen).reversed());return v;
    }
    static int odometer(Row car,List<Row> list){
        int km=car.km; for(Row r:list)if(!r.kind.equals("care"))km=Math.max(km,r.km); return km;
    }
    static class Stats {
        final ArrayList<Row> fuel=new ArrayList<>();
        final HashMap<String,Double> rates=new HashMap<>();
        double mean;
        int covered,km;
        long gas,cost,litres,month;
        Stats(Row car,List<Row> list,String ym){
            km=odometer(car,list);
            for(Row r:list){
                if(r.kind.equals("care"))continue;
                if(r.date.startsWith(ym))month+=r.cents;
                if(r.kind.equals("fuel")){fuel.add(r);gas+=r.cents;litres+=r.ml;}
                else cost+=r.cents;
            }
            fuel.sort(Comparator.comparingInt(r->r.km));
            if(fuel.size()<2)return;
            ByteBuffer mem=ByteBuffer.allocateDirect(fuel.size()*32).order(ByteOrder.nativeOrder());
            for(Row r:fuel)mem.putDouble(r.km).putDouble(r.ml/1000.0).putDouble(r.flags).putDouble(0);
            mean=Engine.analyze(mem,fuel.size());
            if(mean>0)for(int i=0;i<fuel.size()-1;i++){
                double rate=mem.getDouble(i*32+24);
                if(rate>0){rates.put(fuel.get(i).id,rate);covered+=fuel.get(i+1).km-fuel.get(i).km;}
            }
        }
    }
    static String sha(byte[] data)throws Exception{
        StringBuilder h=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(data))h.append(Integer.toHexString(256+(b&255)).substring(1));
        return h.toString();
    }
    byte[] pack()throws Exception{
        JSONArray a=new JSONArray();for(Row r:entries.values())a.put(r.json());
        String s=a.toString();
        byte[] bytes=new JSONObject().put("format",FORMAT).put("sha256",sha(s.getBytes(StandardCharsets.UTF_8))).put("payload",s).toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("备份超过 16 MB");return bytes;
    }
    static Book unpack(byte[] bytes)throws Exception{
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("文件过大");
        JSONObject o=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        String s=o.getString("payload");
        if(!FORMAT.equals(o.getString("format"))||!sha(s.getBytes(StandardCharsets.UTF_8)).equals(o.getString("sha256")))
            throw new IllegalArgumentException("备份格式或校验失败");
        JSONArray arr=new JSONArray(s);Book b=new Book();
        for(int i=0;i<arr.length();i++){Row r=new Row(arr.getJSONObject(i));if(!b.accept(r))throw new IllegalArgumentException("重复数据");}
        for(Row r:b.entries.values())if(!r.kind.equals("car")){
            Row c=b.entries.get(r.car);
            if(c==null||!c.kind.equals("car"))throw new IllegalArgumentException("缺少车辆");
        }
        return b;
    }
}
