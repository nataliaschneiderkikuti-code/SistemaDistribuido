package service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Regras oficiais de horários UTFPR: dia da semana + turno + aula. */
public final class HorarioUtfpr {
    public record Aula(String codigo, String inicio, String fim, int ordem) {}
    private static final List<String[]> PERIODOS = List.of(
        new String[]{"M1","07:30","08:20"}, new String[]{"M2","08:20","09:10"},
        new String[]{"M3","09:10","10:00"}, new String[]{"M4","10:20","11:10"},
        new String[]{"M5","11:10","12:00"}, new String[]{"M6","12:00","12:50"},
        new String[]{"T1","13:00","13:50"}, new String[]{"T2","13:50","14:40"},
        new String[]{"T3","14:40","15:30"}, new String[]{"T4","15:50","16:40"},
        new String[]{"T5","16:40","17:30"}, new String[]{"T6","17:30","18:20"},
        new String[]{"N1","18:40","19:30"}, new String[]{"N2","19:30","20:20"},
        new String[]{"N3","20:20","21:10"}, new String[]{"N4","21:20","22:10"},
        new String[]{"N5","22:10","23:00"}
    );
    private HorarioUtfpr() {}

    public static boolean validarSlot(String slot) {
        if (slot == null || !slot.matches("^[2-7][MTN][1-6]$")) return false;
        String periodo = slot.substring(1);
        return PERIODOS.stream().anyMatch(p -> p[0].equals(periodo));
    }
    public static boolean validarSlots(List<String> slots) {
        return slots != null && !slots.isEmpty() && slots.stream().allMatch(HorarioUtfpr::validarSlot)
            && new HashSet<>(slots).size() == slots.size();
    }
    public static int diaUtfpr(LocalDate date) { return date.getDayOfWeek().getValue() + 1; }
    public static List<Aula> aulasDoPeriodo(String inicio, String fim) {
        if (inicio == null || fim == null) return List.of();
        int a = -1, b = -1;
        for (int i=0;i<PERIODOS.size();i++) {
            if (PERIODOS.get(i)[1].equals(inicio)) a=i;
            if (PERIODOS.get(i)[2].equals(fim)) b=i;
        }
        if (a < 0 || b < 0 || b < a) return List.of();
        List<Aula> result = new ArrayList<>();
        for (int i=a;i<=b;i++) {
            String[] p=PERIODOS.get(i);
            // Inclui todas as aulas entre os extremos, ignorando os intervalos.
            result.add(new Aula(p[0],p[1],p[2],i));
        }
        if (result.isEmpty() || !result.get(0).inicio().equals(inicio) || !result.get(result.size()-1).fim().equals(fim)) return List.of();
        return result;
    }
    public static List<Aula> aulasDoDia(List<String> slots, LocalDate date) {
        int dia=diaUtfpr(date);
        List<Aula> out=new ArrayList<>();
        for (String[] p: PERIODOS) {
            String code=dia+p[0];
            if (slots.contains(code)) out.add(new Aula(code,p[1],p[2],PERIODOS.indexOf(p)));
        }
        return out;
    }
    public static boolean dataValida(String s) {
        try { LocalDate.parse(s, DateTimeFormatter.ISO_LOCAL_DATE); return true; }
        catch (DateTimeParseException e) { return false; }
    }
    public static LocalDate parseDate(String s) { return LocalDate.parse(s); }
    public static boolean horarioValido(String inicio,String fim) { return !aulasDoPeriodo(inicio,fim).isEmpty(); }
    public static boolean dataPassada(String s) { return parseDate(s).isBefore(LocalDate.now()); }
    public static List<String> codigosOcupados(String date,String inicio,String fim) {
        LocalDate d=parseDate(date); int dia=diaUtfpr(d);
        return aulasDoPeriodo(inicio,fim).stream().map(a->dia+a.codigo()).toList();
    }
}
