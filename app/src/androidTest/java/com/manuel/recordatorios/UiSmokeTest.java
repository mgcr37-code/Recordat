package com.manuel.recordatorios;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.util.*;

/** Exercises the actual native screens on a disposable emulator, without test dependencies. */
public final class UiSmokeTest extends Instrumentation {
    private MainActivity activity;

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void onStart() {
        Bundle status = new Bundle();
        status.putString("class", getClass().getName());
        status.putString("test", "reminderFlowAndAppearance");
        status.putInt("numtests", 1);
        status.putInt("current", 1);
        sendStatus(1, status);
        try {
            exercise();
            status.putString("stream", ".");
            sendStatus(0, status);
            Bundle result = new Bundle();
            result.putString("stream", "\nOK (1 test)\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            status.putString("stack", trace.toString());
            status.putString("stream", trace.toString());
            sendStatus(-2, status);
            finish(Activity.RESULT_CANCELED, status);
        }
    }

    private void exercise() throws Exception {
        // Only this emulator's disposable application data is used.
        getTargetContext().deleteDatabase("reminders.db");
        if (Build.VERSION.SDK_INT >= 33)
            getUiAutomation().grantRuntimePermission(getTargetContext().getPackageName(), "android.permission.POST_NOTIFICATIONS");
        shell("appops set " + getTargetContext().getPackageName() + " SCHEDULE_EXACT_ALARM allow");
        shell("cmd uimode night no");
        verifyNotificationActions();
        launch();
        require(text("Sin pendientes por ahora") != null, "Empty state missing");
        capture("01-empty-light.png");

        click("+  Nuevo recordatorio");
        click("Guardar recordatorio");
        require(new Store(getTargetContext()).all().isEmpty(), "Empty reminder was saved");
        runOnMainSync(() -> {
            EditText input = (EditText)find(activity.getWindow().getDecorView(), "Texto del recordatorio", true);
            input.setText("Prueba de actualización");
        });
        click("Guardar recordatorio");
        Store store = new Store(getTargetContext());
        require(store.all().size() == 1, "Create failed");
        long id = store.all().get(0).id;
        click("Ver y editar");
        require(text("Editar recordatorio") != null, "Editor missing");
        // Rotate/recreate while editing: the title and chosen schedule must survive.
        ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
        runOnMainSync(() -> activity.recreate());
        Activity recreated = waitForMonitorWithTimeout(monitor, 10000);
        removeMonitor(monitor);
        require(recreated instanceof MainActivity, "Activity did not recreate");
        activity = (MainActivity)recreated;
        waitForIdleSync();
        require(text("Prueba de actualización") != null, "Draft was lost on recreation");
        runOnMainSync(() -> ((EditText)find(activity.getWindow().getDecorView(), "Texto del recordatorio", true)).setText("Prueba editada"));
        click("Guardar recordatorio");
        require("Prueba editada".equals(store.get(id).title), "Edit was not saved");
        click("Ver y editar");
        click("Marcar como realizado");
        require(store.get(id).done, "Completion was not saved");
        require(text("Prueba editada") != null, "Completed reminder missing from selected tab");
        click("Ver y editar");
        click("Reactivar recordatorio");
        require(!store.get(id).done, "Reactivation failed");
        runOnMainSync(() -> activity.finish());
        waitForIdleSync();
        store.delete(id);

        long today = ZonedDateTime.now().plusHours(1).toInstant().toEpochMilli();
        long tomorrow = ZonedDateTime.now().plusDays(1).withHour(9).withMinute(0).toInstant().toEpochMilli();
        store.save(new Store.Item(0, "Llamar a mamá", today, "3", "none", false));
        store.save(new Store.Item(0, "Tomar la vitamina", tomorrow, "1", "daily", false));
        store.save(new Store.Item(0, "Revisar la cita del dentista", tomorrow + 3600000, "5", "none", false));
        store.save(new Store.Item(0, "Regar las plantas", today - 86400000, "1", "weekly", true));
        launch();
        capture("02-home-light.png");
        click("Día");
        require(text("Recordatorios del día seleccionado") != null, "Day view missing");
        capture("06-day.png");
        click("Semana");
        capture("07-week.png");
        click("Mes");
        capture("08-month.png");
        click("Agenda");
        click("Ver y editar");
        capture("03-editor-light.png");
        runOnMainSync(() -> activity.finish());
        waitForIdleSync();
        shell("cmd uimode night yes");
        launch();
        require((activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES, "Night theme was not enabled");
        capture("04-home-dark.png");
        click("Ver y editar");
        capture("05-editor-dark.png");
        store.close();
    }

    private void launch() {
        Intent intent = new Intent(getTargetContext(), MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity = (MainActivity)startActivitySync(intent);
        waitForIdleSync();
    }

    private void verifyNotificationActions() throws Exception {
        Context context = getTargetContext();
        Store store = new Store(context);
        Store.Item item = new Store.Item(0, "Prueba de aviso", System.currentTimeMillis()+3600000, "3", "none", false);
        item.id = store.save(item);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        Scheduler.channel(context);
        for (int slot : new int[]{0, 1, 5}) {
            new AlarmReceiver().onReceive(context, new Intent().putExtra("id", item.id).putExtra("slot", slot));
            SystemClock.sleep(300);
            android.service.notification.StatusBarNotification notification = null;
            for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications())
                if (active.getId() == Scheduler.request(item.id, slot)) notification = active;
            require(notification != null, "Test notification missing for slot " + slot);
            notification.getNotification().actions[0].actionIntent.send();
            SystemClock.sleep(600);
            for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications())
                require(active.getId() != Scheduler.request(item.id, slot), "Snooze left notification visible for slot " + slot);
            require(!store.get(item.id).done, "Snooze marked reminder as completed");
        }
        new AlarmReceiver().onReceive(context, new Intent().putExtra("id", item.id).putExtra("slot", 1));
        SystemClock.sleep(300);
        for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications()) {
            if (active.getId() == Scheduler.request(item.id, 1)) active.getNotification().actions[1].actionIntent.send();
        }
        SystemClock.sleep(600);
        require(store.get(item.id).done, "Done action did not persist");
        for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications())
            require(active.getId() != Scheduler.request(item.id, 1), "Done left notification visible");
        PendingIntent snooze = PendingIntent.getBroadcast(context, Scheduler.request(item.id, Scheduler.SNOOZE_SLOT),
                new Intent(context, AlarmReceiver.class), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        require(snooze != null, "Snooze alarm was not scheduled");
        // AlarmManager cancellation is exercised through the same pending-intent identity.
        Scheduler.cancel(context, item.id);
        store.delete(item.id);

        // Verify recurring reminders stay active when completing from a notification.
        long recWhen = System.currentTimeMillis() + 3600000;
        Store.Item recurring = new Store.Item(0, "Vitamina diaria", recWhen, "3", "daily", false);
        recurring.id = store.save(recurring);
        new AlarmReceiver().onReceive(context, new Intent().putExtra("id", recurring.id).putExtra("slot", 0));
        SystemClock.sleep(300);
        Store.Item advancedItem = store.get(recurring.id);
        require(advancedItem != null && advancedItem.whenMs > recWhen, "Recurring reminder did not advance");
        for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications()) {
            if (active.getId() == Scheduler.request(recurring.id, 0)) active.getNotification().actions[1].actionIntent.send();
        }
        SystemClock.sleep(600);
        Store.Item afterDone = store.get(recurring.id);
        require(afterDone != null && !afterDone.done, "Done cancelled recurring series");
        require(afterDone.whenMs == advancedItem.whenMs, "Done double-advanced recurring series");
        // The original alarm must not cancel an independently scheduled snooze.
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        long previousOccurrence = store.get(recurring.id).whenMs;
        new AlarmReceiver().onReceive(context, new Intent().putExtra("id", recurring.id).putExtra("slot", 1));
        SystemClock.sleep(350);
        PendingIntent earlier = reminderAction(notifications, recurring.id, 1);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        alarms.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis()+3000,
                Scheduler.pending(context, recurring.id, Scheduler.SNOOZE_SLOT));
        new AlarmReceiver().onReceive(context, new Intent().putExtra("id", recurring.id).putExtra("slot", 0));
        SystemClock.sleep(350);
        require(!earlier.equals(reminderAction(notifications, recurring.id, 0)), "Actions for separate occurrences share a token");
        boolean delivered = false;
        long deadline = SystemClock.elapsedRealtime()+12000;
        while (!delivered && SystemClock.elapsedRealtime()<deadline) {
            for (android.service.notification.StatusBarNotification active : notifications.getActiveNotifications())
                if (active.getId()==Scheduler.request(recurring.id, Scheduler.SNOOZE_SLOT)) delivered=true;
            if (!delivered) SystemClock.sleep(250);
        }
        require(delivered, "Advancing a recurring reminder cancelled the snooze");
        require(store.get(recurring.id).whenMs > previousOccurrence, "Series did not advance");
        Scheduler.dismiss(context, recurring.id);
        Scheduler.cancel(context, recurring.id);
        store.delete(recurring.id);
        store.close();
    }

    private View find(View view, String value, boolean description) {
        if ("Ver y editar".equals(value) && view.getContentDescription()!=null
                && view.getContentDescription().toString().startsWith("Editar: ")) return view;
        if (description ? value.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription()) :
                view instanceof TextView && value.contentEquals(((TextView)view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int k = 0; k < group.getChildCount(); k++) {
                View found = find(group.getChildAt(k), value, description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View text(String value) {
        final View[] result = new View[1];
        runOnMainSync(() -> result[0] = find(activity.getWindow().getDecorView(), value, false));
        return result[0];
    }

    private void click(String value) {
        waitForIdleSync();
        runOnMainSync(() -> {
            View view = find(activity.getWindow().getDecorView(), value, false);
            require(view != null, "Missing control: " + value);
            view.performClick();
        });
        waitForIdleSync();
    }

    private PendingIntent reminderAction(NotificationManager manager,long id,int slot) {
        for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications())
            if (active.getId()==Scheduler.request(id,slot)) return active.getNotification().actions[1].actionIntent;
        throw new AssertionError("Missing notification for slot "+slot);
    }

    private void capture(String name) throws IOException {
        shell("am force-stop com.google.android.apps.nexuslauncher");
        waitForIdleSync();
        SystemClock.sleep(4000);
        Bitmap screenshot = getUiAutomation().takeScreenshot();
        require(screenshot != null, "Screenshot unavailable");
        File directory = new File(getTargetContext().getExternalFilesDir(null), "ui-previews");
        require(directory.isDirectory() || directory.mkdirs(), "Cannot create screenshot directory");
        try (FileOutputStream stream = new FileOutputStream(new File(directory, name))) {
            screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
        screenshot.recycle();
        shell("mkdir -p /data/local/tmp/recordat-previews");
        shell("screencap -p /data/local/tmp/recordat-previews/" + name);
    }

    private void shell(String command) throws IOException {
        try (ParcelFileDescriptor descriptor = getUiAutomation().executeShellCommand(command);
                InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[1024];
            while (input.read(buffer) != -1) { /* Wait for command completion. */ }
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
