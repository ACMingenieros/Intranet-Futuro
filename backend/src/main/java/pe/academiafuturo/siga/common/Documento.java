package pe.academiafuturo.siga.common;

import java.util.Locale;

/**
 * Documento de identidad del alumno. El tipo se deduce del formato:
 * DNI = 8 dígitos, carné de extranjería (CE) = 9 dígitos, pasaporte = 6 a 12 letras o números.
 * El número es único en toda la tabla de alumnos, así que el marcado no necesita elegir tipo.
 */
public final class Documento {
    public record Valor(String tipo, String numero) {
    }

    private Documento() {
    }

    /** Normaliza (sin espacios, mayúsculas) y valida. Lanza error si el formato no corresponde a ningún documento. */
    public static Valor validar(String raw) {
        String numero = normalizar(raw);
        if (numero.matches("[0-9]{8}")) return new Valor("DNI", numero);
        if (numero.matches("[0-9]{9}")) return new Valor("CE", numero);
        if (numero.matches("[A-Z0-9]{6,12}")) return new Valor("PASAPORTE", numero);
        throw ApiException.bad("El documento debe ser un DNI de 8 dígitos, un carné de extranjería de 9 dígitos "
                + "o un pasaporte de 6 a 12 letras o números");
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
