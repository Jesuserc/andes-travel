package com.example.demo.controller;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.example.demo.model.Destino;
import com.example.demo.model.Paquete;
import com.example.demo.model.Reserva;
import com.example.demo.repository.DestinoRepository;
import com.example.demo.service.ApiExternaService;
import com.example.demo.service.PaqueteService;
import com.example.demo.service.QrService;
import com.example.demo.service.RateLimiter;
import com.example.demo.service.ReservaService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * API REST propia (JSON). Se consume desde fuera de Spring: ver la carpeta /consumidor.
 *
 *  Públicas (GET):   /api/paquetes, /api/paquetes/{id}, /api/paquetes/{id}/qr, /api/destinos,
 *                    /api/tipo-cambio, /api/convertir, /api/dni/{dni}
 *  Pública (POST):   /api/reservas  (crea una solicitud PENDIENTE, con límite por IP)
 *  Solo ADMIN:       POST/PUT/DELETE /api/paquetes  (con HTTP Basic: usuario y contraseña de un ADMIN)
 *
 *  CORS y seguridad de la API: ver SecurityConfig (cadena "/api/**").
 */
@RestController
@RequestMapping("/api")
public class ApiController {

    private final PaqueteService paqueteService;
    private final ReservaService reservaService;
    private final DestinoRepository destinos;
    private final ApiExternaService externa;
    private final QrService qr;
    private final RateLimiter limiter;

    public ApiController(PaqueteService paqueteService, ReservaService reservaService,
                         DestinoRepository destinos, ApiExternaService externa,
                         QrService qr, RateLimiter limiter) {
        this.paqueteService = paqueteService;
        this.reservaService = reservaService;
        this.destinos = destinos;
        this.externa = externa;
        this.qr = qr;
        this.limiter = limiter;
    }

    // ====================== PAQUETES ======================

    /** GET /api/paquetes?destino=Cusco&q=machu  (ambos filtros son opcionales) */
    @GetMapping("/paquetes")
    public List<Paquete> listar(@RequestParam(required = false) String destino,
                                @RequestParam(required = false) String q) {
        List<Paquete> base = (destino != null && !destino.isBlank())
                ? paqueteService.listarPorDestino(destino)
                : paqueteService.listarTodos();
        if (q == null || q.isBlank()) {
            return base;
        }
        String t = q.toLowerCase().trim();
        return base.stream()
                .filter(p -> contiene(p.getNombre(), t) || contiene(p.getDescripcion(), t))
                .toList();
    }

    @GetMapping("/paquetes/{id}")
    public ResponseEntity<Object> obtener(@PathVariable Long id) {
        Optional<Paquete> p = paqueteService.obtenerPorId(id);
        if (p.isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "No existe el paquete " + id);
        }
        return ResponseEntity.ok(p.get());
    }

    @GetMapping("/destinos")
    public List<Destino> listarDestinos() {
        return destinos.findAll();
    }

    @GetMapping("/destinos/{destino}/paquetes")
    public List<Paquete> porDestino(@PathVariable String destino) {
        return paqueteService.listarPorDestino(destino);
    }

    /** QR (imagen PNG) de un paquete: sirve para compartirlo o imprimirlo. */
    @GetMapping(value = "/paquetes/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrPaquete(@PathVariable Long id) {
        return paqueteService.obtenerPorId(id).map(p -> {
            String sitio = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
            byte[] png = qr.png(qr.textoPaquete(p, sitio), 300);
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noCache())
                    .contentType(MediaType.IMAGE_PNG)
                    .body(png);
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    // --- Mantenimiento (solo ADMIN, ver SecurityConfig) ---

    @PostMapping("/paquetes")
    public ResponseEntity<Object> crear(@RequestBody Paquete p) {
        String problema = validar(p);
        if (problema != null) {
            return error(HttpStatus.BAD_REQUEST, problema);
        }
        p.setId(null);
        paqueteService.guardar(p);
        return ResponseEntity.status(HttpStatus.CREATED).body(p);
    }

    @PutMapping("/paquetes/{id}")
    public ResponseEntity<Object> actualizar(@PathVariable Long id, @RequestBody Paquete p) {
        if (paqueteService.obtenerPorId(id).isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "No existe el paquete " + id);
        }
        String problema = validar(p);
        if (problema != null) {
            return error(HttpStatus.BAD_REQUEST, problema);
        }
        p.setId(id);
        paqueteService.guardar(p);
        return ResponseEntity.ok(p);
    }

    @DeleteMapping("/paquetes/{id}")
    public ResponseEntity<Object> eliminar(@PathVariable Long id) {
        if (paqueteService.obtenerPorId(id).isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "No existe el paquete " + id);
        }
        try {
            paqueteService.eliminar(id);
            return ResponseEntity.noContent().build();
        } catch (DataIntegrityViolationException e) {
            return error(HttpStatus.CONFLICT, "No se puede eliminar: el paquete tiene datos relacionados.");
        }
    }

    // ====================== RESERVAS ======================

    /** Crea una solicitud de reserva PENDIENTE desde cualquier aplicación externa (límite: 5 por minuto por IP). */
    @PostMapping("/reservas")
    public ResponseEntity<Object> reservar(@RequestBody Reserva r, HttpServletRequest request) {
        if (!limiter.permitir("reserva-" + request.getRemoteAddr(), 5, 60_000)) {
            return error(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas solicitudes. Intenta nuevamente en un minuto.");
        }
        if (r.getNombreCliente() == null || r.getNombreCliente().isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "El nombre del cliente es obligatorio.");
        }
        if (r.getCorreoCliente() == null || !r.getCorreoCliente().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return error(HttpStatus.BAD_REQUEST, "El correo no es válido.");
        }
        if (r.getPaqueteSeleccionado() == null
                || paqueteService.listarTodos().stream()
                        .noneMatch(p -> p.getNombre() != null && p.getNombre().equalsIgnoreCase(r.getPaqueteSeleccionado()))) {
            return error(HttpStatus.BAD_REQUEST, "El paquete no existe. Consulta GET /api/paquetes.");
        }
        if (r.getCantidadPersonas() == null || r.getCantidadPersonas() < 1 || r.getCantidadPersonas() > 50) {
            return error(HttpStatus.BAD_REQUEST, "La cantidad de personas debe estar entre 1 y 50.");
        }
        if (r.getFechaViaje() == null || r.getFechaViaje().isBefore(LocalDate.now())) {
            return error(HttpStatus.BAD_REQUEST, "La fecha de viaje es obligatoria y no puede ser pasada.");
        }
        r.setId(null);
        r.setEstado("PENDIENTE");
        r.setTotal(null);
        r.setUsuario(null);
        Reserva guardada = reservaService.guardar(r);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", guardada.getId());
        out.put("estado", guardada.getEstado());
        out.put("total", guardada.getTotal());
        out.put("mensaje", "Solicitud registrada. Nuestro equipo te contactará pronto.");
        return ResponseEntity.status(HttpStatus.CREATED).body(out);
    }

    // ====================== APIs EXTERNAS ======================

    /** GET /api/tipo-cambio?base=USD&destino=PEN */
    @GetMapping("/tipo-cambio")
    public ResponseEntity<Object> tipoCambio(@RequestParam(defaultValue = "USD") String base,
                                             @RequestParam(defaultValue = "PEN") String destino) {
        try {
            return ResponseEntity.ok(externa.tipoCambio(base, destino));
        } catch (ApiExternaService.CambioException e) {
            return error(e.getStatus(), e.getMessage());
        }
    }

    /** GET /api/convertir?monto=1200&de=PEN&a=USD */
    @GetMapping("/convertir")
    public ResponseEntity<Object> convertir(@RequestParam double monto,
                                            @RequestParam(defaultValue = "PEN") String de,
                                            @RequestParam(defaultValue = "USD") String a) {
        if (monto < 0) {
            return error(HttpStatus.BAD_REQUEST, "El monto no puede ser negativo.");
        }
        try {
            return ResponseEntity.ok(externa.convertir(monto, de, a));
        } catch (ApiExternaService.CambioException e) {
            return error(e.getStatus(), e.getMessage());
        }
    }

    /** Reconoce un DNI peruano (RENIEC) y devuelve los nombres y apellidos. */
    @GetMapping("/dni/{dni}")
    public ResponseEntity<Object> dni(@PathVariable String dni, HttpServletRequest request) {
        // Endpoint público: se limita a 10 consultas por minuto por IP para proteger la cuota del token
        if (!limiter.permitir(request.getRemoteAddr(), 10, 60_000)) {
            return error(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas consultas. Intenta nuevamente en un minuto.");
        }
        try {
            return ResponseEntity.ok(externa.consultarDni(dni));
        } catch (ApiExternaService.DniException e) {
            return error(e.getStatus(), e.getMessage());
        }
    }

    // ====================== utilidades ======================

    private static ResponseEntity<Object> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("error", mensaje));
    }

    private static boolean contiene(String texto, String buscado) {
        return texto != null && texto.toLowerCase().contains(buscado);
    }

    private static String validar(Paquete p) {
        if (p == null || p.getNombre() == null || p.getNombre().isBlank()) {
            return "El nombre del paquete es obligatorio.";
        }
        if (p.getPrecio() == null || p.getPrecio() <= 0) {
            return "El precio debe ser mayor que cero.";
        }
        return null;
    }
}
