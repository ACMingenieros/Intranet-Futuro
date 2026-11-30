package pe.academiafuturo.siga.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import pe.academiafuturo.siga.common.Db;

/** Verifica la cadena de la bitácora: detecta filas alteradas, borradas o bifurcadas. */
@Service
public class BitacoraService {
    private final Db db;

    public BitacoraService(Db db) {
        this.db = db;
    }

    public Map<String, Object> verificar() {
        List<Map<String, Object>> filas = db.list("""
                SELECT b.id, b.hash, b.hash_previo, bitacora_calcular(b.hash_previo, b) AS recalculado
                  FROM bitacora b ORDER BY b.id
                """);
        Set<String> hashes = new HashSet<>();
        Set<String> previos = new HashSet<>();
        List<Long> alteradas = new ArrayList<>();
        int bifurcaciones = 0;
        int inicios = 0;
        for (Map<String, Object> f : filas) {
            long id = ((Number) f.get("id")).longValue();
            String hash = (String) f.get("hash");
            String previo = (String) f.get("hash_previo");
            if (!String.valueOf(f.get("recalculado")).equals(hash)) alteradas.add(id);
            if (hash != null) hashes.add(hash);
            if (previo == null) {
                inicios++;
            } else if (!previos.add(previo)) {
                bifurcaciones++;
            }
        }
        int eslabonesRotos = 0;
        for (String previo : previos) {
            if (!hashes.contains(previo)) eslabonesRotos++;
        }
        boolean integra = alteradas.isEmpty() && eslabonesRotos == 0 && bifurcaciones == 0 && inicios <= 1;
        return Map.of("filas", filas.size(), "integra", integra, "filasAlteradas", alteradas,
                "eslabonesRotos", eslabonesRotos, "bifurcaciones", bifurcaciones, "inicios", inicios);
    }
}
