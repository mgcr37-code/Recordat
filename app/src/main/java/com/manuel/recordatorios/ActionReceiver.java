package com.manuel.recordatorios;

import android.app.*;
import android.content.*;
import android.widget.Toast;

public final class ActionReceiver extends android.content.BroadcastReceiver {
    @Override public void onReceive(Context c,Intent in) {
        String action=in.getAction();
        if (!"done".equals(action) && !"snooze".equals(action)) return;
        long id=in.getLongExtra("id",-1);
        long occurrenceMs=in.getLongExtra("occurrenceMs",0);
        boolean advanced=in.getBooleanExtra("advanced",false);
        try (Store s=new Store(c)) {
            Store.Item i=s.get(id);
            if(i==null) { Scheduler.dismiss(c,id); return; }
            String message;
            if("done".equals(action)) {
                if("none".equals(i.repeat)) {
                    i.done=true;
                    s.save(i);
                    Scheduler.cancel(c,id);
                    message="Recordatorio realizado";
                } else {
                    if(!advanced && occurrenceMs>0 && occurrenceMs==i.whenMs) {
                        i.whenMs=Scheduler.next(occurrenceMs,i.repeat);
                        s.save(i);
                        Scheduler.schedule(c,i);
                    } else {
                        Scheduler.cancelSlot(c,id,Scheduler.SNOOZE_SLOT);
                    }
                    message="Ocurrencia realizada";
                }
            } else {
                long displayMs=occurrenceMs>0?occurrenceMs:i.whenMs;
                Intent alarm=new Intent(c,AlarmReceiver.class)
                    .putExtra("id",id)
                    .putExtra("slot",Scheduler.SNOOZE_SLOT)
                    .putExtra("occurrenceMs",displayMs)
                    .putExtra("advanced",advanced);
                PendingIntent p=PendingIntent.getBroadcast(c,Scheduler.request(id,Scheduler.SNOOZE_SLOT),alarm,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                AlarmManager am=c.getSystemService(AlarmManager.class);
                long at=System.currentTimeMillis()+600000;
                if(android.os.Build.VERSION.SDK_INT>=31&&!am.canScheduleExactAlarms())am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p);
                else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p);
                message="Recordatorio pospuesto 10 minutos";
            }
            Scheduler.dismiss(c,id);
            Toast.makeText(c, message, Toast.LENGTH_LONG).show();
        }
    }
}
