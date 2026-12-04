package com.example.demo.service;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.example.demo.model.Reserva;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void enviarConfirmacionCotizacion(Reserva reserva) {
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setTo(reserva.getCorreoCliente());
        mensaje.setSubject("Confirmación de Solicitud - Andes Travel");
        mensaje.setText("Hola " + reserva.getNombreCliente() + ",\n\n"
                + "Hemos recibido tu solicitud de cotización en Andes Travel con los siguientes datos:\n"
                + "- Paquete: " + reserva.getPaqueteSeleccionado() + "\n"
                + "- Fecha de viaje: " + reserva.getFechaViaje() + "\n"
                + "- Viajeros: " + reserva.getCantidadPersonas() + "\n\n"
                + "Un asesor se comunicará contigo a la brevedad.\n\n"
                + "Atentamente,\nEquipo Andes Travel");
        mailSender.send(mensaje);
    }
}