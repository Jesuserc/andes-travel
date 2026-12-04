package com.example.demo.service;

import java.io.ByteArrayOutputStream;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.demo.model.Paquete;
import com.example.demo.model.Reserva;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/** Genera códigos QR (imagen PNG) con la librería ZXing. */
@Service
public class QrService {

    public byte[] png(String texto, int lado) {
        try {
            Map<EncodeHintType, Object> opciones = new EnumMap<>(EncodeHintType.class);
            opciones.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            opciones.put(EncodeHintType.MARGIN, 1);
            BitMatrix matriz = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado, opciones);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matriz, "PNG", salida);
            return salida.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo generar el código QR", e);
        }
    }

    /** Texto que lleva el QR del voucher de una reserva (se ve al escanearlo con el celular). */
    public String textoReserva(Reserva r) {
        StringBuilder sb = new StringBuilder("ANDES TRAVEL - Voucher de reserva\n");
        sb.append("Reserva N° ").append(r.getId()).append('\n');
        sb.append("Cliente: ").append(nz(r.getNombreCliente())).append('\n');
        sb.append("Paquete: ").append(nz(r.getPaqueteSeleccionado())).append('\n');
        sb.append("Fecha de viaje: ").append(r.getFechaViaje() == null ? "-" : r.getFechaViaje().toString()).append('\n');
        sb.append("Viajeros: ").append(r.getCantidadPersonas() == null ? "-" : r.getCantidadPersonas().toString()).append('\n');
        sb.append("Total: S/ ").append(r.getTotal() == null ? "por confirmar" : String.format("%.2f", r.getTotal())).append('\n');
        sb.append("Estado: ").append(nz(r.getEstado()));
        return sb.toString();
    }

    /** Texto del QR de un paquete turístico (para compartirlo o pegarlo en un afiche). */
    public String textoPaquete(Paquete p, String urlSitio) {
        return "ANDES TRAVEL\n" + nz(p.getNombre()) + " (" + nz(p.getDuracion()) + ")\n"
                + "Desde S/ " + (p.getPrecio() == null ? "-" : String.format("%.2f", p.getPrecio())) + " por persona\n"
                + "Reserva en: " + urlSitio + "/contacto";
    }

    private String nz(String s) {
        return s == null ? "-" : s;
    }
}
