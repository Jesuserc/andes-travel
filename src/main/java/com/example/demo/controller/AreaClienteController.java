package com.example.demo.controller;

import java.security.Principal;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.ReservaRepository;
import com.example.demo.repository.RolRepository;
import com.example.demo.repository.UsuarioRepository;
import com.example.demo.service.QrService;

/** Área del rol CLIENTE (/cliente/**) y registro público de nuevos clientes (/registro). */
@Controller
public class AreaClienteController {

    private final ReservaRepository reservas;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder encoder;
    private final QrService qr;

    public AreaClienteController(ReservaRepository reservas, UsuarioRepository usuarios,
                                 RolRepository roles, PasswordEncoder encoder, QrService qr) {
        this.qr = qr;
        this.reservas = reservas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.encoder = encoder;
    }

    // ---------- Mis reservas (solo las del usuario logueado) ----------
    @GetMapping("/cliente/mis-reservas")
    public String misReservas(Principal principal, Model model) {
        model.addAttribute("reservas", reservas.findByUsuarioOrderByFechaViajeDesc(principal.getName()));
        return "cliente/mis-reservas";
    }

    @PostMapping("/cliente/reservas/cancelar/{id}")
    public String cancelar(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        reservas.findById(id)
                .filter(r -> principal.getName().equals(r.getUsuario()) && "PENDIENTE".equals(r.getEstado()))
                .ifPresentOrElse(r -> {
                    r.setEstado("CANCELADA");
                    reservas.save(r);
                    ra.addFlashAttribute("ok", "Reserva #" + id + " cancelada.");
                }, () -> ra.addFlashAttribute("error", "Solo puedes cancelar tus reservas en estado PENDIENTE."));
        return "redirect:/cliente/mis-reservas";
    }

    /** QR (PNG) con el voucher de una reserva. Solo su dueño (o un ADMIN) puede verlo. */
    @GetMapping(value = "/cliente/reservas/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrReserva(@PathVariable Long id, Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return reservas.findById(id)
                .filter(r -> admin || auth.getName().equals(r.getUsuario()))
                .map(r -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .contentType(MediaType.IMAGE_PNG)
                        .body(qr.png(qr.textoReserva(r), 300)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ---------- Registro público de clientes ----------
    @GetMapping("/registro")
    public String registro() {
        return "cliente/registro";
    }

    @PostMapping("/registro")
    public String registrar(@RequestParam String username, @RequestParam String password,
                            @RequestParam String confirmar, Model model, RedirectAttributes ra) {
        String user = username == null ? "" : username.trim();
        String error = null;
        if (!user.matches("[A-Za-z0-9_.-]{3,30}")) {
            error = "El usuario debe tener de 3 a 30 caracteres (letras, números, punto, guion o guion bajo).";
        } else if (password == null || password.length() < 6) {
            error = "La contraseña debe tener al menos 6 caracteres.";
        } else if (!password.equals(confirmar)) {
            error = "Las contraseñas no coinciden.";
        } else if (usuarios.findByUsername(user).isPresent()) {
            error = "Ese usuario ya existe. Elige otro.";
        }
        if (error != null) {
            model.addAttribute("error", error);
            model.addAttribute("username", user);
            return "cliente/registro";
        }
        Rol rolCliente = roles.findByNombre("CLIENTE").orElseGet(() -> {
            Rol r = new Rol();
            r.setNombre("CLIENTE");
            return roles.save(r);
        });
        Usuario u = new Usuario();
        u.setUsername(user);
        u.setPassword(encoder.encode(password));
        u.setRol(rolCliente);
        usuarios.save(u);
        ra.addFlashAttribute("registrado", true);
        return "redirect:/login?registrado";
    }
}
