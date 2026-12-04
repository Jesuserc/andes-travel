package com.example.demo.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Consume APIs externas:
 *  - Tipo de cambio (open.er-api.com, gratis y sin token) con caché de 1 hora.
 *  - Consulta de DNI (apiperu.dev, requiere token).
 */
@Service
public class ApiExternaService {

    private static final long VIGENCIA_CACHE_MS = 60L * 60L * 1000L;

    private final RestClient http = RestClient.builder().requestFactory(fabrica()).build();

    /** Tasas ya descargadas, por moneda base (ej. "USD" -> {PEN=3.7, EUR=0.9, ...}). */
    private final Map<String, Tasas> cache = new ConcurrentHashMap<>();

    @Value("${apis.dni.token:}")
    private String dniToken;

    @Value("${apis.dni.url:https://apiperu.dev/api/dni}")
    private String dniUrl;

    private record Tasas(Map<String, Object> valores, long descargadoEn) { }

    /** Cliente HTTP con tiempos máximos, para que la web no se quede colgada si la API externa falla. */
    private static ClientHttpRequestFactory fabrica() {
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
        JdkClientHttpRequestFactory f = new JdkClientHttpRequestFactory(cliente);
        f.setReadTimeout(Duration.ofSeconds(5));
        return f;
    }

    // ===================== TIPO DE CAMBIO =====================

    private String codigo(String moneda) {
        if (moneda == null || !moneda.trim().matches("[A-Za-z]{3}")) {
            throw new CambioException(HttpStatus.BAD_REQUEST,
                    "Moneda inválida. Usa un código de 3 letras, por ejemplo PEN, USD o EUR.");
        }
        return moneda.trim().toUpperCase();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> tasasDe(String base) {
        Tasas guardadas = cache.get(base);
        long ahora = System.currentTimeMillis();
        if (guardadas != null && ahora - guardadas.descargadoEn() < VIGENCIA_CACHE_MS) {
            return guardadas.valores();
        }
        try {
            Map<String, Object> r = http.get()
                    .uri("https://open.er-api.com/v6/latest/" + base)
                    .retrieve().body(Map.class);
            Map<String, Object> rates = r == null ? null : (Map<String, Object>) r.get("rates");
            if (rates == null) {
                throw new RuntimeException("Respuesta sin tasas");
            }
            cache.put(base, new Tasas(rates, ahora));
            return rates;
        } catch (Exception e) {
            if (guardadas != null) {
                return guardadas.valores(); // si la API cae, se usa la última tasa conocida
            }
            throw new CambioException(HttpStatus.BAD_GATEWAY, "No se pudo consultar el tipo de cambio.");
        }
    }

    /** Cuántas unidades de "destino" vale 1 unidad de "base". Ej.: tasa("PEN","USD") = 0.27 */
    public double tasa(String base, String destino) {
        String b = codigo(base);
        String d = codigo(destino);
        if (b.equals(d)) {
            return 1.0;
        }
        Object valor = tasasDe(b).get(d);
        if (!(valor instanceof Number n)) {
            throw new CambioException(HttpStatus.BAD_REQUEST, "Moneda no soportada: " + d);
        }
        return n.doubleValue();
    }

    public Map<String, Object> tipoCambio(String base, String destino) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("base", codigo(base));
        out.put("destino", codigo(destino));
        out.put("tasa", tasa(base, destino));
        return out;
    }

    public Map<String, Object> convertir(double monto, String de, String a) {
        double tasa = tasa(de, a);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("monto", monto);
        out.put("de", codigo(de));
        out.put("a", codigo(a));
        out.put("tasa", tasa);
        out.put("resultado", Math.round(monto * tasa * 100.0) / 100.0);
        return out;
    }

    /** Para las vistas: la tasa o null si no está disponible (así la página nunca se cae por esta API). */
    public Double tasaOpcional(String base, String destino) {
        try {
            return tasa(base, destino);
        } catch (Exception e) {
            return null;
        }
    }

    // ===================== DNI =====================

    /**
     * Consulta de DNI en RENIEC a través de apiperu.dev.
     * Devuelve un mapa normalizado: dni, nombres, apellidoPaterno, apellidoMaterno, nombreCompleto.
     * Lanza DniException con el mensaje y el estado HTTP que debe ver el cliente.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> consultarDni(String dni) {
        if (dni == null || !dni.matches("\\d{8}")) {
            throw new DniException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos numéricos.");
        }
        if (dniToken == null || dniToken.isBlank()) {
            throw new DniException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Servicio de DNI no configurado (falta apis.dni.token).");
        }
        try {
            Map<String, Object> resp = http.post()
                    .uri(dniUrl)
                    .header("Authorization", "Bearer " + dniToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("dni", dni))
                    .retrieve()
                    .body(Map.class);

            Map<String, Object> data = resp == null ? null : (Map<String, Object>) resp.get("data");
            if (data == null || !Boolean.TRUE.equals(resp.get("success"))) {
                throw new DniException(HttpStatus.NOT_FOUND, "No se encontró información para ese DNI.");
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("dni", data.get("numero"));
            out.put("nombres", data.get("nombres"));
            out.put("apellidoPaterno", data.get("apellido_paterno"));
            out.put("apellidoMaterno", data.get("apellido_materno"));
            out.put("nombreCompleto", data.get("nombre_completo"));
            return out;
        } catch (DniException e) {
            throw e;
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                throw new DniException(HttpStatus.BAD_GATEWAY, "Token de la API de DNI inválido o sin saldo.");
            }
            throw new DniException(HttpStatus.NOT_FOUND, "No se encontró información para ese DNI.");
        } catch (Exception e) {
            throw new DniException(HttpStatus.BAD_GATEWAY, "No se pudo consultar el servicio de DNI.");
        }
    }

    /** Error controlado de la consulta de DNI (lleva el estado HTTP a devolver). */
    public static class DniException extends RuntimeException {
        private final HttpStatus status;
        public DniException(HttpStatus status, String message) { super(message); this.status = status; }
        public HttpStatus getStatus() { return status; }
    }

    /** Error controlado del tipo de cambio (lleva el estado HTTP a devolver). */
    public static class CambioException extends RuntimeException {
        private final HttpStatus status;
        public CambioException(HttpStatus status, String message) { super(message); this.status = status; }
        public HttpStatus getStatus() { return status; }
    }
}
