package com.example.demo.controller;

import java.security.Principal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.model.Categoria;
import com.example.demo.model.Destino;
import com.example.demo.model.Itinerario;
import com.example.demo.model.Pago;
import com.example.demo.model.Region;
import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.DestinoRepository;
import com.example.demo.repository.ItinerarioRepository;
import com.example.demo.repository.PagoRepository;
import com.example.demo.repository.PaqueteRepository;
import com.example.demo.repository.RegionRepository;
import com.example.demo.repository.ReservaRepository;
import com.example.demo.repository.RolRepository;
import com.example.demo.repository.UsuarioRepository;

/** Mantenimiento (CRUD) de Destinos, Categorías, Itinerarios, Pagos y Usuarios. Solo ADMIN (/admin/**). */
@Controller
@RequestMapping("/admin")
public class MantenimientoController {

    private final DestinoRepository destinos;
    private final RegionRepository regiones;
    private final CategoriaRepository categorias;
    private final ItinerarioRepository itinerarios;
    private final PaqueteRepository paquetes;
    private final PagoRepository pagos;
    private final ReservaRepository reservas;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder encoder;

    public MantenimientoController(DestinoRepository destinos, RegionRepository regiones,
                                   CategoriaRepository categorias, ItinerarioRepository itinerarios,
                                   PaqueteRepository paquetes, PagoRepository pagos,
                                   ReservaRepository reservas, UsuarioRepository usuarios,
                                   RolRepository roles, PasswordEncoder encoder) {
        this.destinos = destinos;
        this.regiones = regiones;
        this.categorias = categorias;
        this.itinerarios = itinerarios;
        this.paquetes = paquetes;
        this.pagos = pagos;
        this.reservas = reservas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.encoder = encoder;
    }

    // ====================== DESTINOS ======================
    @GetMapping("/destinos")
    public String destinos(@RequestParam(required = false) Long editar, Model model) {
        model.addAttribute("lista", destinos.findAll());
        model.addAttribute("item", editar != null ? destinos.findById(editar).orElse(new Destino()) : new Destino());
        model.addAttribute("regiones", regiones.findAll());
        model.addAttribute("active", "destinos");
        return "admin/destinos";
    }

    @PostMapping("/destinos/guardar")
    public String guardarDestino(@ModelAttribute Destino d, RedirectAttributes ra) {
        if (d.getCiudad() == null || d.getCiudad().isBlank()) {
            ra.addFlashAttribute("error", "La ciudad es obligatoria.");
            return "redirect:/admin/destinos";
        }
        d.setRegion(d.getRegion() == null || d.getRegion().getId() == null
                ? null : regiones.findById(d.getRegion().getId()).orElse(null));
        return guardar(destinos, d, "Destino", "destinos", ra);
    }

    @PostMapping("/destinos/eliminar/{id}")
    public String eliminarDestino(@PathVariable Long id, RedirectAttributes ra) {
        return eliminar(destinos, id, "Destino", "destinos", ra);
    }

    // ====================== REGIONES ======================
    @GetMapping("/regiones")
    public String regiones(@RequestParam(required = false) Long editar, Model model) {
        model.addAttribute("lista", regiones.findAll());
        model.addAttribute("item", editar != null ? regiones.findById(editar).orElse(new Region()) : new Region());
        model.addAttribute("active", "regiones");
        return "admin/regiones";
    }

    @PostMapping("/regiones/guardar")
    public String guardarRegion(@ModelAttribute Region r, RedirectAttributes ra) {
        if (r.getNombre() == null || r.getNombre().isBlank()) {
            ra.addFlashAttribute("error", "El nombre es obligatorio.");
            return "redirect:/admin/regiones";
        }
        r.setNombre(r.getNombre().trim());
        return guardar(regiones, r, "Región", "regiones", ra);
    }

    @PostMapping("/regiones/eliminar/{id}")
    public String eliminarRegion(@PathVariable Long id, RedirectAttributes ra) {
        return eliminar(regiones, id, "Región", "regiones", ra);
    }

    // ====================== CATEGORÍAS ======================
    @GetMapping("/categorias")
    public String categorias(@RequestParam(required = false) Long editar, Model model) {
        model.addAttribute("lista", categorias.findAll());
        model.addAttribute("item", editar != null ? categorias.findById(editar).orElse(new Categoria()) : new Categoria());
        model.addAttribute("active", "categorias");
        return "admin/categorias";
    }

    @PostMapping("/categorias/guardar")
    public String guardarCategoria(@ModelAttribute Categoria c, RedirectAttributes ra) {
        if (c.getNombre() == null || c.getNombre().isBlank()) {
            ra.addFlashAttribute("error", "El nombre es obligatorio.");
            return "redirect:/admin/categorias";
        }
        c.setNombre(c.getNombre().trim());
        return guardar(categorias, c, "Categoría", "categorias", ra);
    }

    @PostMapping("/categorias/eliminar/{id}")
    public String eliminarCategoria(@PathVariable Long id, RedirectAttributes ra) {
        return eliminar(categorias, id, "Categoría", "categorias", ra);
    }

    // ====================== ITINERARIOS ======================
    @GetMapping("/itinerarios")
    public String itinerarios(@RequestParam(required = false) Long editar, Model model) {
        List<Itinerario> lista = itinerarios.findAll();
        lista.sort(Comparator
                .comparingLong((Itinerario i) -> i.getPaquete() == null ? 0L : i.getPaquete().getId())
                .thenComparingInt(i -> i.getDiaNumero() == null ? 0 : i.getDiaNumero()));
        model.addAttribute("lista", lista);
        model.addAttribute("item", editar != null ? itinerarios.findById(editar).orElse(new Itinerario()) : new Itinerario());
        model.addAttribute("paquetes", paquetes.findAll());
        model.addAttribute("active", "itinerarios");
        return "admin/itinerarios";
    }

    @PostMapping("/itinerarios/guardar")
    public String guardarItinerario(@ModelAttribute Itinerario i, RedirectAttributes ra) {
        if (i.getPaquete() == null || i.getPaquete().getId() == null || i.getDiaNumero() == null
                || i.getTituloDia() == null || i.getTituloDia().isBlank()) {
            ra.addFlashAttribute("error", "Paquete, día y título son obligatorios.");
            return "redirect:/admin/itinerarios";
        }
        i.setPaquete(paquetes.findById(i.getPaquete().getId()).orElse(null));
        if (i.getPaquete() == null) {
            ra.addFlashAttribute("error", "El paquete seleccionado no existe.");
            return "redirect:/admin/itinerarios";
        }
        return guardar(itinerarios, i, "Itinerario", "itinerarios", ra);
    }

    @PostMapping("/itinerarios/eliminar/{id}")
    public String eliminarItinerario(@PathVariable Long id, RedirectAttributes ra) {
        return eliminar(itinerarios, id, "Itinerario", "itinerarios", ra);
    }

    // ====================== PAGOS ======================
    @GetMapping("/pagos")
    public String pagos(@RequestParam(required = false) Long editar, Model model) {
        model.addAttribute("lista", pagos.findAll());
        model.addAttribute("item", editar != null ? pagos.findById(editar).orElse(new Pago()) : new Pago());
        model.addAttribute("reservas", reservas.findAll());
        model.addAttribute("metodos", List.of("Tarjeta", "Transferencia", "Yape", "Plin", "Efectivo"));
        model.addAttribute("active", "pagos");
        return "admin/pagos";
    }

    @PostMapping("/pagos/guardar")
    public String guardarPago(@ModelAttribute Pago p, RedirectAttributes ra) {
        if (p.getReserva() == null || p.getReserva().getId() == null) {
            ra.addFlashAttribute("error", "Selecciona la reserva a la que corresponde el pago.");
            return "redirect:/admin/pagos";
        }
        p.setReserva(reservas.findById(p.getReserva().getId()).orElse(null));
        if (p.getReserva() == null) {
            ra.addFlashAttribute("error", "La reserva seleccionada no existe.");
            return "redirect:/admin/pagos";
        }
        if (p.getMonto() == null) {
            p.setMonto(p.getReserva().getTotal()); // por defecto, el total de la reserva
        }
        if (p.getMonto() == null || p.getMonto() <= 0) {
            ra.addFlashAttribute("error", "El monto debe ser mayor que cero.");
            return "redirect:/admin/pagos";
        }
        if (p.getId() != null) { // al editar se conserva la fecha original del pago
            pagos.findById(p.getId()).ifPresent(antiguo -> p.setFechaPago(antiguo.getFechaPago()));
        }
        return guardar(pagos, p, "Pago", "pagos", ra);
    }

    @PostMapping("/pagos/eliminar/{id}")
    public String eliminarPago(@PathVariable Long id, RedirectAttributes ra) {
        return eliminar(pagos, id, "Pago", "pagos", ra);
    }

    // ====================== USUARIOS Y ROLES ======================
    @GetMapping("/usuarios")
    public String usuarios(@RequestParam(required = false) Long editar, Model model) {
        model.addAttribute("lista", usuarios.findAll());
        model.addAttribute("item", editar != null ? usuarios.findById(editar).orElse(new Usuario()) : new Usuario());
        model.addAttribute("roles", roles.findAll());
        model.addAttribute("active", "usuarios");
        return "admin/usuarios";
    }

    @PostMapping("/usuarios/guardar")
    public String guardarUsuario(@RequestParam(required = false) Long id,
                                 @RequestParam String username,
                                 @RequestParam(required = false) String password,
                                 @RequestParam Long rolId,
                                 @RequestParam(defaultValue = "false") boolean activo,
                                 Principal principal, RedirectAttributes ra) {
        Usuario u = id == null ? new Usuario() : usuarios.findById(id).orElse(new Usuario());
        boolean esUnoMismo = u.getId() != null && principal.getName().equals(u.getUsername());

        String user = username == null ? "" : username.trim();
        if (esUnoMismo) {
            user = u.getUsername(); // no se cambia el propio usuario para no romper la sesión
        }
        if (!user.matches("[A-Za-z0-9_.-]{3,30}")) {
            ra.addFlashAttribute("error", "Usuario inválido: 3 a 30 caracteres (letras, números, . - _).");
            return "redirect:/admin/usuarios";
        }
        boolean repetido = usuarios.findByUsername(user)
                .filter(x -> !Objects.equals(x.getId(), u.getId())).isPresent();
        if (repetido) {
            ra.addFlashAttribute("error", "Ese nombre de usuario ya existe.");
            return "redirect:/admin/usuarios";
        }
        boolean hayPassword = password != null && !password.isBlank();
        if ((u.getId() == null && !hayPassword) || (hayPassword && password.length() < 6)) {
            ra.addFlashAttribute("error", "La contraseña es obligatoria (mínimo 6 caracteres) para usuarios nuevos.");
            return "redirect:/admin/usuarios";
        }
        Rol rol = roles.findById(rolId).orElse(null);
        if (rol == null) {
            ra.addFlashAttribute("error", "El rol seleccionado no existe.");
            return "redirect:/admin/usuarios";
        }

        u.setUsername(user);
        if (hayPassword) {
            u.setPassword(encoder.encode(password));
        }
        if (esUnoMismo) {
            u.setActivo(true); // un admin no puede desactivarse ni quitarse su propio rol
        } else {
            u.setRol(rol);
            u.setActivo(activo);
        }
        usuarios.save(u);
        ra.addFlashAttribute("ok", "Usuario guardado correctamente.");
        return "redirect:/admin/usuarios";
    }

    @PostMapping("/usuarios/eliminar/{id}")
    public String eliminarUsuario(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        boolean esUnoMismo = usuarios.findById(id)
                .map(x -> principal.getName().equals(x.getUsername())).orElse(false);
        if (esUnoMismo) {
            ra.addFlashAttribute("error", "No puedes eliminar tu propio usuario.");
            return "redirect:/admin/usuarios";
        }
        return eliminar(usuarios, id, "Usuario", "usuarios", ra);
    }

    // ====================== utilidades ======================
    private <T> String guardar(JpaRepository<T, Long> repo, T entidad, String nombre, String ruta, RedirectAttributes ra) {
        try {
            repo.save(entidad);
            ra.addFlashAttribute("ok", nombre + " guardado correctamente.");
        } catch (DataIntegrityViolationException e) {
            ra.addFlashAttribute("error", "No se pudo guardar: ya existe un registro con ese valor o hay datos relacionados.");
        }
        return "redirect:/admin/" + ruta;
    }

    private String eliminar(JpaRepository<?, Long> repo, Long id, String nombre, String ruta, RedirectAttributes ra) {
        try {
            repo.deleteById(id);
            ra.addFlashAttribute("ok", nombre + " eliminado.");
        } catch (DataIntegrityViolationException e) {
            ra.addFlashAttribute("error", "No se puede eliminar: tiene registros relacionados.");
        }
        return "redirect:/admin/" + ruta;
    }
}
