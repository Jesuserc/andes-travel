package com.example.demo.config;

import com.example.demo.model.Categoria;
import com.example.demo.model.Destino;
import com.example.demo.model.Region;
import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.DestinoRepository;
import com.example.demo.repository.RegionRepository;
import com.example.demo.repository.RolRepository;
import com.example.demo.repository.UsuarioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Crea roles y usuarios de prueba si no existen (admin/admin123 y cliente/cliente123). */
@Configuration
public class DataSeeder {

    @Bean
    CommandLineRunner seed(RolRepository roles, UsuarioRepository usuarios, PasswordEncoder enc,
                           RegionRepository regiones, DestinoRepository destinos, CategoriaRepository categorias) {
        return args -> {
            Rol admin = roles.findByNombre("ADMIN").orElseGet(() -> {
                Rol r = new Rol(); r.setNombre("ADMIN"); return roles.save(r); });
            Rol cliente = roles.findByNombre("CLIENTE").orElseGet(() -> {
                Rol r = new Rol(); r.setNombre("CLIENTE"); return roles.save(r); });
            crear(usuarios, enc, "admin", "admin123", admin);
            crear(usuarios, enc, "cliente", "cliente123", cliente);
            sembrarCatalogos(regiones, destinos, categorias);
        };
    }

    /** Regiones, destinos y categorías iniciales (solo si las tablas están vacías), para que el admin pueda gestionarlas. */
    private void sembrarCatalogos(RegionRepository regiones, DestinoRepository destinos, CategoriaRepository categorias) {
        if (regiones.count() == 0) {
            regiones.save(new Region("Costa", "Litoral y desierto costero del Perú"));
            regiones.save(new Region("Sierra", "Andes peruanos"));
            regiones.save(new Region("Selva", "Amazonía y selva alta"));
        }
        if (destinos.count() == 0) {
            destino(destinos, regiones, "Cusco", "Cusco", "Sierra", "Seco de mayo a setiembre", true);
            destino(destinos, regiones, "Arequipa", "Arequipa", "Sierra", "Soleado casi todo el año", false);
            destino(destinos, regiones, "Ica", "Ica", "Costa", "Cálido y seco", false);
            destino(destinos, regiones, "Puno", "Puno", "Sierra", "Frío de altura", false);
            destino(destinos, regiones, "San Martín", "San Martín", "Selva", "Cálido y húmedo", false);
            destino(destinos, regiones, "Lima", "Lima", "Costa", "Templado y húmedo", false);
            destino(destinos, regiones, "Amazonas", "Amazonas", "Selva", "Templado y lluvioso", true);
            destino(destinos, regiones, "Ayacucho", "Ayacucho", "Sierra", "Templado y seco", false);
        }
        if (categorias.count() == 0) {
            for (String nombre : new String[] {
                    "Trekking & Inca Trail", "Arqueológico e Histórico", "Luxury & Todo Incluido",
                    "Cultura y Tradición", "Ruta del Colca & Naturaleza", "Aventura en Cañones",
                    "Oasis & Aventura en Dunas", "Ruta del Pisco", "Sol, Playa y Reserva",
                    "Ecoturismo & Cataratas", "Selva & Excursión", "Relax & Naturaleza",
                    "Misticismo & Lago Titicaca", "Cultura Viva", "Gastronomía VIP", "City Tour Histórico" }) {
                Categoria c = new Categoria();
                c.setNombre(nombre);
                categorias.save(c);
            }
        }
    }

    private void destino(DestinoRepository destinos, RegionRepository regiones, String ciudad,
                         String departamento, String region, String clima, boolean trekking) {
        Destino d = new Destino();
        d.setCiudad(ciudad);
        d.setDepartamento(departamento);
        d.setClimaRecomendado(clima);
        d.setRequiereTrekking(trekking);
        d.setRegion(regiones.findAll().stream().filter(r -> region.equals(r.getNombre())).findFirst().orElse(null));
        destinos.save(d);
    }

    private void crear(UsuarioRepository repo, PasswordEncoder enc, String user, String pass, Rol rol) {
        if (repo.findByUsername(user).isEmpty()) {
            Usuario u = new Usuario();
            u.setUsername(user);
            u.setPassword(enc.encode(pass));
            u.setRol(rol);
            repo.save(u);
        }
    }
}
