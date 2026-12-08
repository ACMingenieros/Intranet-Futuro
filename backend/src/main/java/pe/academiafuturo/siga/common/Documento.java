package pe.academiafuturo.siga.common;

import java.util.Locale;

/**
 * Documento de identidad del alumno. El tipo lo elige quien registra; por defecto es DNI.
 * DNI = 8 dígitos, carné de extranjería (CE) = 9 dígitos, pasaporte = 6 a 12 letras o números.
 * El número es único en toda la tabla de alumnos, así que el marcado no necesita elegir tipo.
 */
public final class Documento {
    public record Valor(String tipo, String numero) {
    }

    private Documento() {
    }

    /** Tipo normalizado: vacío = DNI; acepta también «carné de extranjería». Lanza error si no se reconoce. */
    public static String tipo(String raw) {
        return switch (Texto.clave(raw)) {
            case "", "dni" -> "DNI";
            case "ce", "carne de extranjeria", "carnet de extranjeria" -> "CE";
            case "pasaporte" -> "PASAPORTE";
            default -> throw ApiException.bad("El tipo de documento debe ser DNI, CE o pasaporte");
        };
    }

    /** Normaliza (sin espacios, mayúsculas) y valida el número según su tipo. */
    public static Valor validar(String tipoRaw, String raw) {
        String tipo = tipo(tipoRaw);
        String numero = normalizar(raw);
        String error = switch (tipo) {
            case "DNI" -> numero.matches("[0-9]{8}") ? null : "El DNI debe tener 8 dígitos";
            case "CE" -> numero.matches("[0-9]{9}") ? null : "El carné de extranjería debe tener 9 dígitos";
            default -> numero.matches("[A-Z0-9]{6,12}") ? null : "El pasaporte debe tener de 6 a 12 letras o números";
        };
        if (error != null) throw ApiException.bad(error);
        return new Valor(tipo, numero);
    }

    /** Para buscar en el marcado: devuelve el número normalizado o null si no tiene formato de documento. */
    public static String buscable(String raw) {
        String numero = normalizar(raw);
        return numero.matches("[A-Z0-9]{6,12}") ? numero : null;
    }

    private static String normalizar(String raw) {
        return raw == null ? "" : raw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
