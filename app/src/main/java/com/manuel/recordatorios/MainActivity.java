package com.manuel.recordatorios;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.time.*;
import java.util.*;

public class MainActivity extends Activity {
    private Store store;
    private Ui ui;
    private LinearLayout list;
    private EditText draft;
    private TextView pendingTab, doneTab, summary;
    private Store.Item editorItem;
    private Calendar editorWhen;
    private CheckBox[] editorChecks;
    private Spinner editorRepeat;
    private Runnable updateEditorWhen;
    private boolean showingDone = false, editing = false, manualWhen = false, use24h = true;
    private SharedPreferences prefs;
    private static final int SPEECH = 42;
    private int calendarMode = 0;
    private LocalDate selectedDay = LocalDate.now();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        ui = new Ui(this);
        prefs = getSharedPreferences("recordat_prefs", MODE_PRIVATE);
        use24h = prefs.contains("use24h") ? prefs.getBoolean("use24h", true) : android.text.format.DateFormat.is24HourFormat(this);
        Scheduler.channel(this);
        showHome();
        if (state != null) {
            use24h = state.getBoolean("use24h", use24h);
            showingDone = state.getBoolean("showingDone");
            calendarMode = state.getInt("calendarMode");
            selectedDay = LocalDate.parse(state.getString("selectedDay", LocalDate.now().toString()));
            if (state.getBoolean("editing")) {
                long id = state.getLong("editorId");
                editor(id == 0 ? null : store.get(id));
                draft.setText(state.getString("draft", ""));
                manualWhen = state.getBoolean("manualWhen");
                editorWhen.setTimeInMillis(state.getLong("when"));
                updateEditorWhen.run();
                int mask = state.getInt("offsets");
                for (int k = 0; k < editorChecks.length; k++) editorChecks[k].setChecked((mask & (1 << k)) != 0);
                editorRepeat.setSelection(state.getInt("repeat"));
            } else refresh();
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("calendarMode", calendarMode);
        state.putString("selectedDay", selectedDay.toString());
        state.putBoolean("use24h", use24h);
        state.putBoolean("showingDone", showingDone);
        state.putBoolean("editing", editing);
        if (editing && draft != null) {
            state.putLong("editorId", editorItem == null ? 0 : editorItem.id);
            state.putString("draft", draft.getText().toString());
            state.putBoolean("manualWhen", manualWhen);
            state.putLong("when", editorWhen.getTimeInMillis());
            int mask = 0;
            for (int k = 0; k < editorChecks.length; k++) if (editorChecks[k].isChecked()) mask |= 1 << k;
            state.putInt("offsets", mask);
            state.putInt("repeat", editorRepeat.getSelectedItemPosition());
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (list != null && !editing) refresh();
    }

    @Override protected void onDestroy() {
        if (store != null) store.close();
        super.onDestroy();
    }

    private void showHome() {
        editing = false;
        draft = null;
        LinearLayout root = ui.column();
        LinearLayout brand = ui.row();
        brand.addView(ui.icon("bell", ui.accent, 24));
        TextView wordmark = ui.text("  Recordat", 19, ui.ink, true);
        brand.addView(wordmark, new LinearLayout.LayoutParams(0, -2, 1));
        brand.addView(ui.text(java.time.LocalDate.now().format(
                java.time.format.DateTimeFormatter.ofPattern("d MMM", new Locale("es"))), 13, ui.muted, false));
        root.addView(brand);
        ui.gap(root, 14);
        root.addView(ui.text("Tu agenda", 26, ui.ink, true));
        ui.gap(root, 8);
        summary = ui.text("", 15, ui.muted, false);
        root.addView(summary);
        ui.gap(root, 14);

        LinearLayout tabs = ui.row();
        tabs.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
        tabs.setBackground(ui.shape(ui.line, 17, false));
        pendingTab = tab("Pendientes", false);
        doneTab = tab("Realizados", true);
        tabs.addView(pendingTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(doneTab, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(tabs);
        ui.gap(root, 10);
        LinearLayout views = ui.row();
        String[] viewNames = {"Agenda", "Día", "Semana", "Mes"};
        for (int k=0;k<viewNames.length;k++) {
            final int mode=k;
            TextView choice=ui.text(viewNames[k], 13, calendarMode==k?ui.accent:ui.muted, true);
            choice.setGravity(Gravity.CENTER); choice.setMinHeight(ui.dp(48));
            ui.touch(choice, calendarMode==k?ui.tint:ui.background, 12);
            choice.setSelected(calendarMode==k);
            choice.setOnClickListener(v->{calendarMode=mode; showHome();});
            views.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
        }
        root.addView(views);
        ui.gap(root, 10);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        list = ui.column();
        list.setPadding(0, 0, 0, ui.dp(8));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        ui.gap(root, 10);
        root.addView(ui.button("+  Nuevo recordatorio", true, () -> editor(null)),
                new LinearLayout.LayoutParams(-1, -2));
        ui.screen(root);
        refresh();
    }

    private TextView tab(String title, boolean done) {
        TextView tab = ui.text(title, 14, ui.muted, true);
        tab.setGravity(Gravity.CENTER);
        tab.setMinHeight(ui.dp(48));
        tab.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        tab.setFocusable(true);
        tab.setOnClickListener(v -> { showingDone = done; refresh(); });
        return tab;
    }

    private void refresh() {
        list.removeAllViews();
        List<Store.Item> items = store.all();
        int pending = 0, completed = 0;
        for (Store.Item item : items) { if (item.done) completed++; else pending++; }
        summary.setText(pending == 0 ? "Tus próximos planes empiezan aquí." :
                pending == 1 ? "Tienes un recordatorio pendiente." : "Tienes " + pending + " recordatorios pendientes.");
        pendingTab.setText("Pendientes · " + pending);
        doneTab.setText("Realizados · " + completed);
        for (TextView tab : new TextView[]{pendingTab, doneTab}) {
            boolean selected = tab == (showingDone ? doneTab : pendingTab);
            tab.setSelected(selected);
            tab.setTextColor(selected ? ui.accent : ui.muted);
            ui.touch(tab, selected ? ui.surface : ui.line, 12);
        }
        if (calendarMode != 0) new CalendarPanel(this, ui, selectedDay, calendarMode, items, showingDone,
                day -> { selectedDay=day; refresh(); }).render(list);
        String previousGroup = "";
        int visible = 0;
        for (Store.Item item : items) {
            if (item.done != showingDone) continue;
            if(calendarMode!=0 && !Instant.ofEpochMilli(item.whenMs).atZone(ZoneId.systemDefault()).toLocalDate().equals(selectedDay)) continue;
            visible++;
            String group = dayGroup(item.whenMs);
            if (!group.equals(previousGroup)) {
                if (visible > 1) ui.gap(list, 12);
                TextView heading = ui.text(group, 11, ui.muted, true);
                heading.setLetterSpacing(0.09f);
                list.addView(heading);
                ui.gap(list, 10);
                previousGroup = group;
            }
            reminderCard(item);
            ui.gap(list, 6);
        }
        if (visible == 0) {
            LinearLayout empty = ui.column();
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(ui.dp(20), ui.dp(32), ui.dp(20), ui.dp(32));
            LinearLayout symbol = ui.row();
            symbol.setGravity(Gravity.CENTER);
            symbol.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20));
            symbol.setBackground(ui.shape(ui.tint, 28, false));
            symbol.addView(ui.icon(showingDone ? "check" : "bell", ui.accent, 38));
            empty.addView(symbol);
            ui.gap(empty, 22);
            TextView title = ui.text(showingDone ? "Todo lo que completes, aquí" : "Sin pendientes por ahora", 21, ui.ink, true);
            title.setGravity(Gravity.CENTER);
            empty.addView(title);
            ui.gap(empty, 10);
            TextView body = ui.text(showingDone ? "Marca un recordatorio como realizado\npara encontrarlo en esta lista." :
                    "Añade lo que quieres recordar.\nNos encargamos del aviso.", 15, ui.muted, false);
            body.setGravity(Gravity.CENTER);
            empty.addView(body);
            list.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private String dayGroup(long when) {
        java.time.LocalDate date = Instant.ofEpochMilli(when).atZone(ZoneId.systemDefault()).toLocalDate();
        java.time.LocalDate today = java.time.LocalDate.now();
        if (date.isBefore(today)) return date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM",new Locale("es"))).toUpperCase(new Locale("es"));
        if (date.equals(today)) return "HOY";
        if (date.equals(today.plusDays(1))) return "MAÑANA";
        return date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM",new Locale("es"))).toUpperCase(new Locale("es"));
    }

    private void reminderCard(Store.Item item) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(12),ui.dp(12),ui.dp(12),ui.dp(12));
        ui.touch(row,ui.surface,14);
        row.setMinimumHeight(ui.dp(72));
        ZonedDateTime itemTime = Instant.ofEpochMilli(item.whenMs).atZone(ZoneId.systemDefault());
        TextView hour=ui.text(formatTime(itemTime.getHour(), itemTime.getMinute(), use24h),15,ui.accent,true);
        row.addView(hour,new LinearLayout.LayoutParams(ui.dp(use24h ? 58 : 78),-2));
        LinearLayout words=ui.column();
        TextView title=ui.text(item.title,16,item.done?ui.muted:ui.ink,true);
        title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(item.done)title.setPaintFlags(title.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        words.addView(title); ui.gap(words,4);
        words.addView(ui.text(repeatName(item.repeat)+" · "+noticeSummary(item.offsets),12,ui.muted,false));
        row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(ui.icon(item.done?"check":"clock",item.done?ui.success:ui.muted,18));
        row.setContentDescription("Editar: "+item.title);
        row.setFocusable(true); row.setOnClickListener(v->editor(item));
        list.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }

    private String noticeSummary(String offsets) {
        int count = Integer.bitCount(Scheduler.parseOffsets(offsets) & 31);
        return count == 1 ? "1 aviso" : count + " avisos";
    }

    static String formatTime(int hour24, int minute, boolean is24h) {
        if (is24h) return String.format(Locale.getDefault(), "%02d:%02d", hour24, minute);
        int hour12 = hour24 % 12 == 0 ? 12 : hour24 % 12;
        String period = hour24 < 12 ? "AM" : "PM";
        return String.format(Locale.getDefault(), "%d:%02d %s", hour12, minute, period);
    }

    private String repeatName(String r) {
        switch (r) { case "daily": return "Cada día"; case "weekly": return "Cada semana";
            case "monthly": return "Cada mes"; default: return "Una vez"; }
    }

    private void editor(Store.Item current) {
        editing = true;
        editorItem = current;
        manualWhen = current != null;
        LinearLayout root = ui.column();
        LinearLayout header = ui.row();
        Button back = ui.button("Volver", false, this::leaveEditor);
        header.addView(back);
        TextView headerTitle = ui.text(current == null ? "Nuevo recordatorio" : "Editar recordatorio", 19, ui.ink, true);
        headerTitle.setPadding(ui.dp(14), 0, 0, 0);
        header.addView(headerTitle, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);
        ui.gap(root, 16);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout form = ui.column();
        scroll.addView(form);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout titleCard = ui.card();
        ui.section(titleCard, "¿Qué quieres recordar?", null);
        draft = new EditText(this);
        draft.setTextSize(18);
        draft.setTextColor(ui.ink);
        draft.setHintTextColor(ui.muted);
        draft.setBackground(ui.shape(ui.background, 12, false));
        draft.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14));
        draft.setGravity(Gravity.TOP | Gravity.START);
        draft.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        draft.setMinLines(2);
        draft.setHint("Ej.: Llamar a Juan mañana a las 15:30");
        draft.setContentDescription("Texto del recordatorio");
        draft.setText(current == null ? "" : current.title);
        titleCard.addView(draft, new LinearLayout.LayoutParams(-1, -2));
        ui.gap(titleCard, 12);
        titleCard.addView(ui.button("Dictar recordatorio", false, this::listen), new LinearLayout.LayoutParams(-1, -2));
        form.addView(titleCard);
        ui.gap(form, 16);

        ReminderParser.Parsed parsed = current == null ? ReminderParser.parse("") : new ReminderParser.Parsed(current.title, current.whenMs, 0, -1);
        Calendar selected = Calendar.getInstance();
        selected.setTimeInMillis(parsed.when);
        editorWhen = selected;
        LinearLayout whenCard = ui.card();
        ui.section(whenCard, "Fecha y hora", "Comprueba estos datos antes de guardar.");
        Button dateButton = ui.button("", false, () -> {});
        Button timeButton = ui.button("", false, () -> {});
        Runnable updateWhen = () -> {
            dateButton.setText(DateFormat.getDateInstance(DateFormat.MEDIUM).format(selected.getTime()));
            timeButton.setText(formatTime(selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), use24h));
        };
        updateEditorWhen = updateWhen;
        dateButton.setContentDescription("Elegir fecha");
        timeButton.setContentDescription("Elegir hora");
        dateButton.setOnClickListener(v -> new DatePickerDialog(this, (picker, year, month, day) -> {
            manualWhen = true; selected.set(year, month, day); updateWhen.run();
        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show());
        timeButton.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            manualWhen = true; selected.set(Calendar.HOUR_OF_DAY, hour); selected.set(Calendar.MINUTE, minute); updateWhen.run();
        }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), use24h).show());
        LinearLayout formatRow = ui.row();
        formatRow.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        formatRow.setBackground(ui.shape(ui.line, 14, false));
        TextView fmt24 = ui.text("24 h", 14, ui.muted, true);
        TextView fmt12 = ui.text("12 h (AM/PM)", 14, ui.muted, true);
        Runnable updateFormatTabs = () -> {
            for (TextView choice : new TextView[]{fmt24, fmt12}) {
                boolean isSelected = (choice == fmt24) == use24h;
                choice.setSelected(isSelected);
                choice.setTextColor(isSelected ? ui.accent : ui.muted);
                ui.touch(choice, isSelected ? ui.surface : ui.line, 10);
            }
        };
        for (TextView choice : new TextView[]{fmt24, fmt12}) {
            final boolean choose24 = choice == fmt24;
            choice.setGravity(Gravity.CENTER);
            choice.setMinHeight(ui.dp(48));
            choice.setFocusable(true);
            choice.setContentDescription(choose24 ? "Formato de 24 horas" : "Formato de 12 horas AM o PM");
            choice.setOnClickListener(v -> {
                use24h = choose24;
                prefs.edit().putBoolean("use24h", use24h).apply();
                updateFormatTabs.run();
                updateWhen.run();
            });
            formatRow.addView(choice, new LinearLayout.LayoutParams(0, -2, 1));
        }
        updateFormatTabs.run();
        updateWhen.run();
        whenCard.addView(dateButton, new LinearLayout.LayoutParams(-1, -2));
        ui.gap(whenCard, 8);
        whenCard.addView(timeButton, new LinearLayout.LayoutParams(-1, -2));
        ui.gap(whenCard, 10);
        whenCard.addView(ui.text("Formato de hora", 13, ui.muted, true));
        ui.gap(whenCard, 6);
        whenCard.addView(formatRow, new LinearLayout.LayoutParams(-1, -2));
        form.addView(whenCard);
        ui.gap(form, 16);

        LinearLayout alertCard = ui.card();
        ui.section(alertCard, "Cuándo avisarte", "Puedes elegir más de un aviso.");
        CheckBox[] checks = new CheckBox[5];
        editorChecks = checks;
        String[] labels = {"A la hora indicada", "15 minutos antes", "30 minutos antes", "1 hora antes", "1 día antes"};
        int mask = current == null ? 3 : Scheduler.parseOffsets(current.offsets);
        for (int k = 0; k < checks.length; k++) {
            checks[k] = new CheckBox(this);
            checks[k].setText(labels[k]);
            checks[k].setTextColor(ui.ink);
            checks[k].setTextSize(15);
            checks[k].setMinHeight(ui.dp(48));
            checks[k].setButtonTintList(new android.content.res.ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}}, new int[]{ui.accent, ui.muted}));
            checks[k].setChecked((mask & (1 << k)) != 0);
            alertCard.addView(checks[k], new LinearLayout.LayoutParams(-1, -2));
        }
        form.addView(alertCard);
        ui.gap(form, 16);
        LinearLayout repeatCard = ui.card();
        ui.section(repeatCard, "Repetición", null);
        Spinner repeat = new Spinner(this);
        editorRepeat = repeat;
        String[] names = {"Una vez", "Cada día", "Cada semana", "Cada mes"};
        String[] rules = {"none", "daily", "weekly", "monthly"};
        repeat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        repeat.setMinimumHeight(ui.dp(48));
        repeat.setContentDescription("Repetición del recordatorio");
        if (current != null) for (int k = 0; k < rules.length; k++) if (rules[k].equals(current.repeat)) repeat.setSelection(k);
        repeatCard.addView(repeat, new LinearLayout.LayoutParams(-1, -2));
        form.addView(repeatCard);
        ui.gap(form, 16);

        draft.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable value) {
                if (current != null) return;
                ReminderParser.Parsed p = ReminderParser.parse(value.toString());
                if (!manualWhen && p.confidence > 0) { selected.setTimeInMillis(p.when); updateWhen.run(); }
                if (p.offset >= 0 && p.offset < checks.length) checks[p.offset].setChecked(true);
            }
        });
        if (current != null) {
            LinearLayout actions = ui.card();
            ui.section(actions, "Este recordatorio", null);
            actions.addView(ui.button(current.done ? "Reactivar recordatorio" : "Marcar como realizado", false, () -> {
                current.done = !current.done;
                store.save(current);
                Scheduler.schedule(this, current);
                showingDone = current.done;
                showHome();
            }), new LinearLayout.LayoutParams(-1, -2));
            ui.gap(actions, 10);
            Button delete = ui.button("Eliminar recordatorio", false, () -> new AlertDialog.Builder(this)
                    .setTitle("¿Eliminar recordatorio?").setMessage(current.title)
                    .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (d, w) -> {
                        Scheduler.cancel(this, current.id); store.delete(current.id); showHome();
                    }).show());
            delete.setTextColor(ui.danger);
            actions.addView(delete, new LinearLayout.LayoutParams(-1, -2));
            form.addView(actions);
            ui.gap(form, 16);
        }
        ui.gap(root, 12);
        root.addView(ui.button("Guardar recordatorio", true, () -> {
            String title = draft.getText().toString().trim();
            if (title.isEmpty()) { draft.setError("Escribe el recordatorio"); draft.requestFocus(); return; }
            selected.set(Calendar.SECOND, 0); selected.set(Calendar.MILLISECOND, 0);
            if (selected.getTimeInMillis() <= System.currentTimeMillis()) { toast("Elige una fecha y hora futuras"); return; }
            int bits = 0;
            for (int k = 0; k < checks.length; k++) if (checks[k].isChecked()) bits |= 1 << k;
            if (bits == 0) { toast("Selecciona al menos un aviso"); return; }
            Store.Item item = new Store.Item(current == null ? 0 : current.id, title,
                    selected.getTimeInMillis(), String.valueOf(bits), rules[repeat.getSelectedItemPosition()], false);
            item.id = store.save(item);
            Scheduler.schedule(this, item);
            if (current != null) Scheduler.dismiss(this, current.id);
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(draft.getWindowToken(), 0);
            showingDone = false;
            showHome();
            askExactPermission();
        }), new LinearLayout.LayoutParams(-1, -2));
        root.setFocusableInTouchMode(true);
        ui.screen(root);
        root.requestFocus();
    }

    private void leaveEditor() {
        new AlertDialog.Builder(this).setTitle("¿Salir del recordatorio?")
                .setMessage("Los cambios sin guardar se perderán.")
                .setNegativeButton("Seguir editando", null)
                .setPositiveButton("Salir", (dialog, which) -> showHome()).show();
    }

    @Override public void onBackPressed() {
        if (editing) leaveEditor(); else super.onBackPressed();
    }

    private void askExactPermission() { if(Build.VERSION.SDK_INT>=31){AlarmManager am=getSystemService(AlarmManager.class);if(!am.canScheduleExactAlarms())new AlertDialog.Builder(this).setMessage("Para que los avisos lleguen a la hora indicada, permite las alarmas exactas de Recordat en los ajustes de Android.").setPositiveButton("Abrir ajustes",(d,w)->startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(android.net.Uri.parse("package:"+getPackageName())))).setNegativeButton("Después",null).show();} }
    private void listen() { Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"es-ES");i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Di tu recordatorio");try{startActivityForResult(i,SPEECH);}catch(Exception e){toast("No hay servicio de reconocimiento de voz disponible");} }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==SPEECH&&result==RESULT_OK&&data!=null){ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()&&draft!=null){manualWhen=false;draft.setText(words.get(0));}}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
