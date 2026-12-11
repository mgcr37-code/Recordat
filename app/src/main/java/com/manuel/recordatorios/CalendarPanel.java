package com.manuel.recordatorios;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

/** Calendar selection uses the same stored dates as the agenda. */
final class CalendarPanel {
    private final Activity activity;
    private final Ui ui;
    private final LocalDate selected;
    private final int mode;
    private final List<Store.Item> items;
    private final boolean done;
    private final Consumer<LocalDate> choose;
    private final Locale spanish = new Locale("es");
    CalendarPanel(Activity activity, Ui ui, LocalDate selected, int mode, List<Store.Item> items,
                  boolean done, Consumer<LocalDate> choose) {
        this.activity=activity; this.ui=ui; this.selected=selected; this.mode=mode;
        this.items=items; this.done=done; this.choose=choose;
    }
    void render(LinearLayout parent) {
        LinearLayout header=ui.row();
        Button previous=ui.button("‹",false,()->move(-1));
        previous.setContentDescription("Periodo anterior");
        header.addView(previous,new LinearLayout.LayoutParams(ui.dp(48),-2));
        String title=selected.format(DateTimeFormatter.ofPattern(mode==3?"MMMM yyyy":"EEE d MMM yyyy",spanish));
        TextView date=ui.text(title,15,ui.ink,true); date.setGravity(Gravity.CENTER);
        date.setMinHeight(ui.dp(48)); date.setFocusable(true);
        date.setContentDescription("Elegir fecha: "+title);
        date.setOnClickListener(v->new DatePickerDialog(activity,(picker,y,m,d)->choose.accept(LocalDate.of(y,m+1,d)),
                selected.getYear(),selected.getMonthValue()-1,selected.getDayOfMonth()).show());
        header.addView(date,new LinearLayout.LayoutParams(0,-2,1));
        Button next=ui.button("›",false,()->move(1)); next.setContentDescription("Periodo siguiente");
        header.addView(next,new LinearLayout.LayoutParams(ui.dp(48),-2));
        parent.addView(header); ui.gap(parent,8);
        TextView today=ui.text("Ir a hoy",13,ui.accent,true); today.setGravity(Gravity.CENTER);
        today.setMinHeight(ui.dp(48)); today.setFocusable(true); today.setOnClickListener(v->choose.accept(LocalDate.now()));
        parent.addView(today,new LinearLayout.LayoutParams(-1,-2));
        if(mode==2 || mode==3) {
            LinearLayout weekdays=ui.row();
            for(String name:new String[]{"L","M","X","J","V","S","D"}) {
                TextView label=ui.text(name,12,ui.muted,true); label.setGravity(Gravity.CENTER);
                weekdays.addView(label,new LinearLayout.LayoutParams(0,ui.dp(24),1));
            }
            parent.addView(weekdays);
            LocalDate first=mode==3?selected.withDayOfMonth(1):selected;
            first=first.minusDays(first.getDayOfWeek().getValue()-1);
            int rows=mode==3?(selected.withDayOfMonth(1).getDayOfWeek().getValue()-1+selected.lengthOfMonth()+6)/7:1;
            for(int week=0;week<rows;week++) {
                LinearLayout row=ui.row();
                for(int day=0;day<7;day++) {
                    LocalDate value=first.plusDays(week*7+day);
                    int count=0;
                    for(Store.Item item:items) if(item.done==done && Instant.ofEpochMilli(item.whenMs)
                            .atZone(ZoneId.systemDefault()).toLocalDate().equals(value)) count++;
                    boolean chosen=value.equals(selected);
                    String marker=count>0?"\n"+count+" ·":"\n";
                    TextView cell=ui.text(value.getDayOfMonth()+marker,13,chosen?ui.accent:
                            (mode==3 && value.getMonth()!=selected.getMonth()?ui.muted:ui.ink),chosen||value.equals(LocalDate.now()));
                    cell.setGravity(Gravity.CENTER); cell.setMinHeight(ui.dp(48));
                    cell.setSelected(chosen); cell.setFocusable(true);
                    cell.setContentDescription(value.format(DateTimeFormatter.ofPattern("d MMMM yyyy",spanish))+", "+count+" recordatorios");
                    ui.touch(cell,chosen?ui.tint:ui.background,10);
                    cell.setOnClickListener(v->choose.accept(value));
                    row.addView(cell,new LinearLayout.LayoutParams(0,ui.dp(50),1));
                }
                parent.addView(row);
            }
        }
        ui.gap(parent,14);
        parent.addView(ui.text("Recordatorios del día seleccionado",13,ui.muted,true));
        ui.gap(parent,10);
    }
    private void move(int direction) {
        choose.accept(mode==3?selected.plusMonths(direction):selected.plusDays(direction*(mode==2?7:1)));
    }
}
