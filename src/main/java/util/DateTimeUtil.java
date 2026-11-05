package util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class DateTimeUtil {

    private static final DateTimeFormatter CREATED_AT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm");

    public static String agoraFormatado() {
        return LocalDateTime.now().format(CREATED_AT_FORMATTER);
    }

    public static String dataAtual() {
        return LocalDate.now().format(DATE_FORMATTER);
    }

    public static String horaAtual() {
        return LocalTime.now().format(TIME_FORMATTER);
    }

    public static boolean horarioEhValido(String startTime, String endTime) {
        if (startTime == null || endTime == null) {
            return false;
        }
        // endTime deve ser maior que startTime
        return startTime.compareTo(endTime) < 0;
    }

    public static boolean dataHoraJaPassou(String date, String startTime) {
        LocalDate dataReserva = LocalDate.parse(date, DATE_FORMATTER);
        LocalDate hoje = LocalDate.now();

        if (dataReserva.isBefore(hoje)) {
            return true;
        }

        if (dataReserva.isEqual(hoje)) {
            LocalTime horaReserva = LocalTime.parse(startTime, TIME_FORMATTER);
            LocalTime agora = LocalTime.now();
            return !horaReserva.isAfter(agora);
        }

        return false;
    }

    public static boolean reservaJaEncerrou(String date, String endTime) {
        LocalDate dataReserva = LocalDate.parse(date, DATE_FORMATTER);
        LocalDate hoje = LocalDate.now();

        if (dataReserva.isBefore(hoje)) {
            return true;
        }

        if (dataReserva.isEqual(hoje)) {
            LocalTime horaFim = LocalTime.parse(endTime, TIME_FORMATTER);
            LocalTime agora = LocalTime.now();
            return !horaFim.isAfter(agora);
        }

        return false;
    }

    public static boolean haConflito(String inicio1, String fim1, String inicio2, String fim2) {
        // Regra 5.4: novo_inicio < fim_existente E novo_fim > inicio_existente
        return inicio1.compareTo(fim2) < 0 && fim1.compareTo(inicio2) > 0;
    }
}

