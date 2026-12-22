package com.manuel.recordatorios;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import java.text.DateFormat;
import java.util.Date;

public final class AlarmReceiver extends android.content.BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent) {
        long id=intent.getLongExtra("id",-1);
        int slot=intent.getIntExtra("slot",0);
        try (Store s=new Store(c)) {
            Store.Item i=s.get(id);
            if(i==null||i.done)return;
            long originalWhen=i.whenMs;
            boolean isRecurring=!"none".equals(i.repeat);
            long occurrenceMs=intent.getLongExtra("occurrenceMs",originalWhen);
            boolean advanced=intent.getBooleanExtra("advanced",false);
            if(slot==0 && isRecurring) {
                occurrenceMs=originalWhen;
                advanced=true;
                i.whenMs=Scheduler.next(originalWhen,i.repeat);
                s.save(i);
                Scheduler.scheduleNextOccurrence(c,i);
            }
            Scheduler.channel(c);
            Intent open=new Intent(c,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent content=PendingIntent.getActivity(c,Scheduler.request(id,Scheduler.CONTENT_SLOT),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            long displayMs=(slot==0||slot==Scheduler.SNOOZE_SLOT)?occurrenceMs:originalWhen;
            Notification.Builder b=new Notification.Builder(c,Scheduler.CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(i.title)
                .setContentText((slot==0||slot==Scheduler.SNOOZE_SLOT)?"Es el momento · "+DateFormat.getDateTimeInstance().format(new Date(displayMs)):"Próximo · "+DateFormat.getDateTimeInstance().format(new Date(displayMs)))
                .setAutoCancel(true).setContentIntent(content);
            b.addAction(new Notification.Action.Builder(null,"Posponer 10 min",action(c,id,"snooze",0,displayMs,advanced)).build());
            b.addAction(new Notification.Action.Builder(null,"Realizado",action(c,id,"done",1,displayMs,advanced)).build());
            if(c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) {
                c.getSystemService(NotificationManager.class).notify(Scheduler.request(id,slot),b.build());
            }
        }
    }

    private PendingIntent action(Context c,long id,String what,int slot,long occurrenceMs,boolean advanced) {
        Intent in=new Intent(c,ActionReceiver.class).setAction(what)
            // Extras do not distinguish PendingIntents. Bind each action to its occurrence.
            .setData(android.net.Uri.parse("recordat://notification/" + id + "/" + occurrenceMs + "/" + advanced))
            .putExtra("id",id)
            .putExtra("occurrenceMs",occurrenceMs)
            .putExtra("advanced",advanced);
        return PendingIntent.getBroadcast(c,Scheduler.request(id,Scheduler.ACTION_BASE_SLOT+slot),in,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
}
