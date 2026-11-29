package pe.academiafuturo.siga.common;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class Texto {
    private static final Set<String> PARTICULAS = Set.of("de", "del", "la", "las", "los", "san", "santa", "da", "y", "van", "von");

    private Texto() {
    }

    /** Recorta y colapsa espacios; devuelve null si queda vacío. */
    public static String limpio(String value) {
        if (value == null) return null;
        String text = value.replaceAll("\\s+", " ").trim();
        return text.isEmpty() ? null : text;
    }

    /** Clave de comparación: sin tildes, sin mayúsculas, sin signos. */
    public static String clave(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    public static String primerNombre(String nombres) {
        String text = limpio(nombres);
        return text == null ? "" : text.split(" ")[0];
    }

    /** "De la Cruz Rojas" devuelve "De la Cruz". */
    public static String primerApellido(String apellidos) {
        String text = limpio(apellidos);
        if (text == null) return "";
        List<String> parts = new ArrayList<>();
        for (String word : text.split(" ")) {
            parts.add(word);
            if (!PARTICULAS.contains(word.toLowerCase())) break;
        }
        return String.join(" ", parts);
    }
}
