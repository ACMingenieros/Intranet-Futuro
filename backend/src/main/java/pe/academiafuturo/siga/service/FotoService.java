package pe.academiafuturo.siga.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.security.Actual;

/**
 * Fotos de alumnos en una carpeta del servidor. Se re-codifican como JPEG de 480 px:
 * así se descartan los metadatos (GPS, cámara) y el archivo pesa poco.
 */
@Service
public class FotoService {
    static final long MAX_BYTES = 2L * 1024 * 1024;
    static final int LADO_MAX = 480;
    private static final long MAX_PUNTOS = 100_000_000;
    private final Db db;
    private final Auditoria bitacora;
    private final Path carpeta;

    public FotoService(Db db, Auditoria bitacora, @Value("${siga.fotos-dir}") String carpeta) {
        this.db = db;
        this.bitacora = bitacora;
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
    }

    public static ResponseEntity<byte[]> respuesta(byte[] jpeg) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .body(jpeg);
    }

    @Transactional
    public void guardar(UUID alumnoId, MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) throw ApiException.bad("Elige una foto");
        if (archivo.getSize() > MAX_BYTES) throw ApiException.bad("La foto pesa más de 2 MB");
        var alumno = db.require("SELECT aula_id AS \"aulaId\", foto_archivo AS anterior FROM alumno WHERE id = :id",
                Db.p("id", alumnoId), "Alumno no encontrado");
        if (!Actual.usuario().veAula((UUID) alumno.get("aulaId"))) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        byte[] jpeg = aJpeg(archivo);
        String nombre = UUID.randomUUID() + ".jpg";
        try {
            Files.createDirectories(carpeta);
            Path temporal = Files.createTempFile(carpeta, "foto-", ".tmp");
            Files.write(temporal, jpeg);
            Files.move(temporal, carpeta.resolve(nombre), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw ApiException.bad("No se pudo guardar la foto en el servidor. Avisa al administrador.");
        }
        db.run("UPDATE alumno SET foto_archivo = :archivo WHERE id = :id", Db.p("archivo", nombre, "id", alumnoId));
        String anterior = (String) alumno.get("anterior");
        if (anterior != null) borrar(anterior);
        bitacora.registrar("FOTO", "alumno", alumnoId, anterior == null ? "Subió la foto del alumno" : "Reemplazó la foto del alumno");
    }

    /** Foto de un alumno cuya aula está entre las del usuario actual. */
    public Optional<byte[]> leerAutorizado(UUID alumnoId) {
        var alumno = db.require("SELECT aula_id AS \"aulaId\" FROM alumno WHERE id = :id", Db.p("id", alumnoId), "Alumno no encontrado");
        if (!Actual.usuario().veAula((UUID) alumno.get("aulaId"))) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        return leer(alumnoId);
    }

    /** Sin comprobar permisos: quien llama debe haberlo hecho. */
    public Optional<byte[]> leer(UUID alumnoId) {
        Optional<String> nombre = db.one("SELECT foto_archivo AS archivo FROM alumno WHERE id = :id", Db.p("id", alumnoId))
                .map(f -> (String) f.get("archivo"));
        return nombre.map(n -> {
            try {
                return Files.readAllBytes(carpeta.resolve(n));
            } catch (IOException e) {
                throw ApiException.notFound("Falta el archivo de la foto en el servidor");
            }
        });
    }

    private void borrar(String nombre) {
        try {
            Files.deleteIfExists(carpeta.resolve(nombre));
        } catch (IOException e) {
            // La foto anterior queda huérfana en disco; no impide guardar la nueva.
        }
    }

    /**
     * Mira el tamaño antes de abrir la imagen y lee solo los puntos necesarios: un archivo de pocos KB puede
     * declarar millones de puntos y ocupar toda la memoria del servidor. Null si no se puede leer.
     */
    private static BufferedImage decodificar(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if ((long) w * h > MAX_PUNTOS) throw ApiException.bad("La foto tiene demasiada resolución. Redúcela y vuelve a intentar.");
                ImageReadParam param = reader.getDefaultReadParam();
                int salto = Math.max(1, Math.max(w, h) / (LADO_MAX * 2));
                param.setSourceSubsampling(salto, salto, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Cuartos de vuelta a la derecha que pide la cámara. Los celulares guardan la foto echada y anotan el giro en los
     * metadatos (EXIF); como aquí se descartan, hay que girarla o el alumno sale de lado.
     */
    static int giro(byte[] b) {
        try {
            int i = 2;
            while ((b[i] & 0xFF) == 0xFF && (b[i + 1] & 0xFF) != 0xDA) {
                if ((b[i + 1] & 0xFF) == 0xE1 && b[i + 4] == 'E' && b[i + 5] == 'x' && b[i + 6] == 'i' && b[i + 7] == 'f') {
                    ByteBuffer tiff = ByteBuffer.wrap(b, i + 10, b.length - i - 10).slice();
                    tiff.order(tiff.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                    int ifd = tiff.getInt(4);
                    int campos = tiff.getShort(ifd);
                    for (int k = 0; k < campos; k++) {
                        int campo = ifd + 2 + 12 * k;
                        if (tiff.getShort(campo) == 0x0112) return switch (tiff.getShort(campo + 8)) {
                            case 3 -> 2;
                            case 6 -> 1;
                            case 8 -> 3;
                            default -> 0;
                        };
                    }
                    return 0;
                }
                i += 2 + ((b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF);
            }
        } catch (IndexOutOfBoundsException e) {
            // metadatos incompletos: se deja como está
        }
        return 0;
    }

    /** Acepta solo JPEG o PNG (por contenido, no por extensión) y devuelve un JPEG reducido. */
    static byte[] aJpeg(MultipartFile archivo) {
        byte[] bytes;
        try {
            bytes = archivo.getBytes();
        } catch (IOException e) {
            throw ApiException.bad("No se pudo leer la foto");
        }
        boolean jpeg = bytes.length > 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        boolean png = bytes.length > 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        if (!jpeg && !png) throw ApiException.bad("Solo se aceptan fotos JPG o PNG");
        BufferedImage original = decodificar(bytes);
        if (original == null) throw ApiException.bad("No se pudo leer la foto. Prueba con otra imagen.");
        double f = Math.min(1.0, (double) LADO_MAX / Math.max(original.getWidth(), original.getHeight()));
        int w = Math.max(1, (int) Math.round(original.getWidth() * f));
        int h = Math.max(1, (int) Math.round(original.getHeight() * f));
        int giro = jpeg ? giro(bytes) : 0;
        BufferedImage reducida = giro % 2 == 0 ? new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
                : new BufferedImage(h, w, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = reducida.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, reducida.getWidth(), reducida.getHeight());
        if (giro > 0) {
            g.translate(giro == 3 ? 0 : reducida.getWidth(), giro == 1 ? 0 : reducida.getHeight());
            g.transform(AffineTransform.getQuadrantRotateInstance(giro));
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(original, 0, 0, w, h, null);
        g.dispose();
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(reducida, "jpg", salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw ApiException.bad("No se pudo procesar la foto");
        }
    }
}
