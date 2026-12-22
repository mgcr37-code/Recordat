package com.manuel.recordatorios;

import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure Java parser for simple Spanish reminder expressions. */
final class ReminderParser {
    static final class Parsed {
        final String title;
        final long when;
        final int confidence;
        final int offset;

        Parsed(String title, long when, int confidence, int offset) {
            this.title = title;
            this.when = when;
            this.confidence = confidence;
            this.offset = offset;
        }
    }

    private static final Pattern DAY_PART_MORNING = Pattern.compile(
            "\\b(?:de|por|en)\\s+la\\s+ma[ñn]ana\\b");
    private static final Pattern PASADO_MANANA = Pattern.compile(
            "\\bpasado\\s+ma[ñn]ana\\b");
    private static final Pattern MANANA = Pattern.compile(
            "\\bma[ñn]ana\\b");
    private static final Pattern ESTA_MANANA = Pattern.compile(
            "\\besta\\s+ma[ñn]ana\\b");
    private static final Pattern HOY = Pattern.compile("\\bhoy\\b");
    private static final Pattern DATE = Pattern.compile(
            "\\b(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?\\b");
    private static final Pattern TIME = Pattern.compile(
            "(?:\\ba\\s+las?\\s+|\\b)(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|de la tarde|de la noche|de la ma[ñn]ana)?");
    private static final Pattern ALERT_DAY = Pattern.compile(
            "(?:av[ií]same|avisa).*?(?:un d[ií]a|1 d[ií]a).*?antes", Pattern.DOTALL);
    private static final Pattern ALERT_30 = Pattern.compile(
            "(?:av[ií]same|avisa).*?30 minutos?.*?antes", Pattern.DOTALL);
    private static final Pattern ALERT_15 = Pattern.compile(
            "(?:av[ií]same|avisa).*?15 minutos?.*?antes", Pattern.DOTALL);
    private static final Pattern ALERT_HOUR = Pattern.compile(
            "(?:av[ií]same|avisa).*?(?:una hora|1 hora).*?antes", Pattern.DOTALL);

    private ReminderParser() {}

    static Parsed parse(String input) {
        return parse(input, ZonedDateTime.now());
    }

    static Parsed parse(String input, ZonedDateTime now) {
        String s = input == null ? "" : input.toLowerCase(Locale.ROOT);
        // Remove time-of-day phrases like "de la mañana" before matching day keywords.
        String dayText = DAY_PART_MORNING.matcher(s).replaceAll(" ");
        ZonedDateTime at = now.plusMinutes(5).withSecond(0).withNano(0);
        if (!at.toLocalDate().equals(now.toLocalDate())) {
            at = now.withHour(23).withMinute(59).withSecond(0).withNano(0);
        }
        int confidence = 0;
        if (PASADO_MANANA.matcher(dayText).find()) {
            at = now.plusDays(2).withSecond(0).withNano(0);
            confidence++;
        } else if (ESTA_MANANA.matcher(dayText).find() || HOY.matcher(dayText).find()) {
            at = now.withSecond(0).withNano(0);
            confidence++;
        } else if (MANANA.matcher(dayText).find()) {
            at = now.plusDays(1).withSecond(0).withNano(0);
            confidence++;
        }

        Matcher d = DATE.matcher(s);
        if (d.find()) {
            try {
                int year = d.group(3) == null ? now.getYear() : Integer.parseInt(d.group(3));
                if (year < 100) year += 2000;
                at = at.withYear(year)
                        .withMonth(Integer.parseInt(d.group(2)))
                        .withDayOfMonth(Integer.parseInt(d.group(1)))
                        .withSecond(0).withNano(0);
                confidence++;
            } catch (Exception ignored) {
            }
        }

        Matcher h = TIME.matcher(s);
        while (h.find()) {
            int hour = Integer.parseInt(h.group(1));
            if (hour > 23 || (h.group(2) == null && h.group(3) == null)) continue;
            int minute = h.group(2) == null ? 0 : Integer.parseInt(h.group(2));
            String mod = h.group(3);
            if (mod != null && (mod.contains("tarde") || mod.contains("noche") || mod.equals("pm")) && hour < 12) {
                hour += 12;
            }
            if (mod != null && (mod.equals("am") || mod.contains("mañana") || mod.contains("manana")) && hour == 12) {
                hour = 0;
            }
            try {
                at = at.withHour(hour).withMinute(minute).withSecond(0).withNano(0);
                confidence++;
                break;
            } catch (Exception ignored) {
            }
        }

        int offset = -1;
        if (ALERT_DAY.matcher(s).find()) offset = 4;
        else if (ALERT_30.matcher(s).find()) offset = 2;
        else if (ALERT_15.matcher(s).find()) offset = 1;
        else if (ALERT_HOUR.matcher(s).find()) offset = 3;

        return new Parsed(input, at.toInstant().toEpochMilli(), confidence, offset);
    }
}
