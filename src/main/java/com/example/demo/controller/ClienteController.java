package com.example.demo.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.model.Paquete;
import com.example.demo.model.Reserva;
import com.example.demo.repository.DestinoRepository;
import com.example.demo.service.ApiExternaService;
import com.example.demo.service.EmailService;
import com.example.demo.service.PaqueteService;
import com.example.demo.service.ReservaService;

@Controller
public class ClienteController {

    private final PaqueteService paqueteService;
    private final ReservaService reservaService;
    private final EmailService emailService;
    private final DestinoRepository destinoRepository;
    private final ApiExternaService externa;

    public ClienteController(PaqueteService paqueteService,
                             ReservaService reservaService,
                             EmailService emailService,
                             DestinoRepository destinoRepository,
                             ApiExternaService externa) {
        this.paqueteService = paqueteService;
        this.reservaService = reservaService;
        this.emailService = emailService;
        this.destinoRepository = destinoRepository;
        this.externa = externa;
    }

    /** Tipo de cambio PEN -> USD (API externa, con caché de 1 hora). Si falla, la web sigue funcionando sin dólares. */
    private void agregarTasaUsd(Model model) {
        model.addAttribute("tasaUsd", externa.tasaOpcional("PEN", "USD"));
    }

    @GetMapping("/")
    public String inicio(Model model) {
        model.addAttribute("paquetes", paqueteService.listarTodos());
        agregarTasaUsd(model);
        return "cliente/index";
    }

    @GetMapping("/destinos")
    public String destinos(@RequestParam(required = false) String destino, Model model) {
        List<Paquete> lista = (destino != null && !destino.isEmpty())
                ? paqueteService.listarPorDestino(destino)
                : paqueteService.listarTodos();

        model.addAttribute("paquetes", lista);
        model.addAttribute("destinoSeleccionado", destino);
        model.addAttribute("destinosLista", destinoRepository.findAll());
        agregarTasaUsd(model);
        return "cliente/destinos";
    }

    @GetMapping("/paquetes")
    public String paquetes(Model model) {
        model.addAttribute("paquetes", paqueteService.listarTodos());
        agregarTasaUsd(model);
        return "cliente/paquetes";
    }

    @GetMapping("/confirmacion")
    public String confirmacion() {
        return "cliente/confirmacion";
    }

    @GetMapping("/nosotros")
    public String nosotros() {
        return "cliente/nosotros";
    }

    @GetMapping("/contacto")
    public String contacto(Model model) {
        model.addAttribute("paquetes", paqueteService.listarTodos());
        model.addAttribute("reserva", new Reserva());
        agregarTasaUsd(model);
        return "cliente/contacto";
    }

    @PostMapping("/reservar")
    public String guardarReserva(@ModelAttribute("reserva") Reserva reserva, Principal principal,
                                 RedirectAttributes redirectAttributes) {
        reserva.setId(null);
        reserva.setEstado("PENDIENTE");
        reserva.setTotal(null);
        reserva.setUsuario(principal != null ? principal.getName() : null);
        reservaService.guardar(reserva);

        if (reserva.getCorreoCliente() != null && !reserva.getCorreoCliente().isBlank()) {
            try {
                emailService.enviarConfirmacionCotizacion(reserva);
            } catch (Exception e) {
                System.err.println("Error al enviar correo: " + e.getMessage());
            }
        }
        return "redirect:/confirmacion";
    }
}