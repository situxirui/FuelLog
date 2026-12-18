package app.milenote;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.LocalDate;
import java.util.*;
import app.milenote.Book.Row;

public class Tasks extends JobService {
    static final String CHANNEL="maintenance";
    static void schedule(Context c,Book b){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        boolean enabled= !Store.get(c).prefs.getString("dir","").isEmpty();
        for(Row r:b.entries.values())if(!r.deleted&&!r.done&&r.kind.equals("care")){enabled=true;break;}
        if(!enabled){js.cancel(117);return;}
        if(js.getPendingJob(117)==null)js.schedule(new JobInfo.Builder(117,new ComponentName(c,Tasks.class))
            .setPersisted(true).setPeriodic(6*60*60*1000L).build());
    }
    static void notifyDue(Context ctx,Book b){
        schedule(ctx,b);
        NotificationManager nm=ctx.getSystemService(NotificationManager.class);
        if(Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
        String today=LocalDate.now().toString();
        StringBuilder key=new StringBuilder(today);String first="",firstCar="";int count=0;
        for(Row car:b.cars()){
            List<Row> rows=b.rows(car.id);int km=Book.odometer(car,rows);
            for(Row r:rows)if(r.due(km,today)){
                if(count==0){first=car.name+" · "+r.name;firstCar=car.id;}
                count++;key.append(r.tag());
            }
        }
        SharedPreferences prefs=Store.get(ctx).prefs;
        if(count==0){nm.cancel(33);prefs.edit().remove("sent").apply();return;}
        if(key.toString().equals(prefs.getString("sent","")))return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"保养到期",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent pi=PendingIntent.getActivity(ctx,1,new Intent(ctx,Main.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
           .putExtra("care",true).putExtra("car",firstCar),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(ctx,CHANNEL).setSmallIcon(R.drawable.bell)
            .setContentTitle(count+" 项保养已到期").setContentText(first).setContentIntent(pi)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
        nm.notify(33,n);prefs.edit().putString("sent",key.toString()).apply();
    }
    public boolean onStartJob(JobParameters params){
        Store.files.execute(()->{
            try{notifyDue(this,Store.get(this).read());}catch(Exception ignored){}
            try{if(Exchange.sync(this)>0)notifyDue(this,Store.get(this).read());}
            catch(Exception ex){Store.get(this).prefs.edit().putString("status",Exchange.now()+"  ·  同步失败，请检查文件夹").apply();}
            jobFinished(params,false);
        });return true;
    }
    public boolean onStopJob(JobParameters p){return false;}
}
