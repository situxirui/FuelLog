package app.milenote;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.nio.charset.StandardCharsets;
import app.milenote.Book.Row;

final class Exchange {
    static byte[] read(ContentResolver cr,Uri u)throws Exception{
        try(InputStream in=cr.openInputStream(u); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException();
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1){
                if(out.size()+n>Book.MAX_BYTES)throw new IOException("文件超过 16 MB");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    static void write(ContentResolver cr,Uri u,byte[] data)throws Exception{
        try(OutputStream os=cr.openOutputStream(u,"wt")){if(os==null)throw new IOException();os.write(data);}
    }
    static String quote(String s){
        if(!s.isEmpty() && "=+-@\t\r\n".indexOf(s.charAt(0))>=0)s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    static byte[] csv(Book b){
        StringBuilder s=new StringBuilder("\ufeff车辆,类型,日期,名称,当前里程km,加油站,燃油类型,加油量L,燃油单价元每升,加油总金额或费用元,加满,亮灯,漏记,已完成\r\n");
        for(Row car:b.cars())for(Row r:b.rows(car.id)){
            boolean f=r.kind.equals("fuel"),m=r.kind.equals("care");
            s.append(quote(car.name)).append(',').append(f?"加油":m?"保养":"费用").append(',').append(r.date).append(',')
            .append(quote(r.name)).append(',').append(r.km<0?"":r.km).append(',').append(f?quote(r.station):"").append(',')
            .append(f?r.fuelType:"").append(',').append(f?Fuel.litres(r.ml):"").append(',').append(f?Fuel.money(Fuel.unit(r)):"").append(',')
            .append(m?"":String.format(Locale.ROOT,"%.2f",r.cents/100.0)).append(',');
            for(int bit=1;bit<=4;bit*=2)s.append(f?(r.flags&bit)!=0?"是":"否":"").append(',');
            s.append(m?r.done?"是":"否":"").append("\r\n");
        }
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }
    static String now(){return LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"));}
    // Only the user's explicitly selected directory is queried. Keep two alternating snapshots per device.
    static int sync(Context ctx)throws Exception{
        Store store=Store.get(ctx);SharedPreferences p=store.prefs;
        String dir=p.getString("dir","");if(dir.isEmpty())return 0;
        ContentResolver cr=ctx.getContentResolver();Uri tree=Uri.parse(dir);
        String root=DocumentsContract.getTreeDocumentId(tree);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,root);
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,root);
        String prefix="milenote-"+store.node+"-";
        Map<String,Uri> names=new HashMap<>();
        try(Cursor c=cr.query(children,new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext()){
                String s=c.getString(0);
                if(s!=null&&s.matches("milenote-[a-f0-9-]{36}-[01]\\.json")){
                    if(names.size()>=100)throw new IOException("同步文件过多");
                    names.put(s,DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(1)));
                }
            }
        }
        int failed=0;
        Book all=new Book();String lastHash=p.getString("hash","");
        int slot=p.getInt("slot",0);
        for(Map.Entry<String,Uri> file:names.entrySet()){
            if(file.getKey().startsWith(prefix))continue;
            if(!dir.equals(p.getString("dir","")))return 0;
            Book peer;
            try{peer=Book.unpack(read(cr,file.getValue()));}
            catch(Exception e){failed++;continue;}
            all.merge(peer);
        }
        if(!dir.equals(p.getString("dir","")))return 0;
        int changed=store.merge(all);
        byte[] snapshot=store.read().pack();String hash=Book.sha(snapshot);
        if(!dir.equals(p.getString("dir","")))return changed;
        if(!hash.equals(lastHash)||!names.containsKey(prefix+slot+".json")){
            slot=1-slot;
            String filename=prefix+slot+".json";Uri to=names.get(filename);
            if(to==null)to=DocumentsContract.createDocument(cr,parent,"application/json",filename);
            if(to==null)throw new IOException();
            write(cr,to,snapshot);
            if(!Arrays.equals(snapshot,read(cr,to)))throw new IOException();
            p.edit().putString("hash",hash).putInt("slot",slot).apply();
        }
        p.edit().putString("status",now()+"  ·  合并 "+changed+" 条"+(failed>0?"，跳过 "+failed+" 个异常文件":"")).apply();
        return changed;
    }
}
