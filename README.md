# Andes Travel

Aplicación Spring Boot (Thymeleaf + Spring Security + JPA/PostgreSQL) para venta de paquetes turísticos.

## Ejecutar
1. Java 21.
2. Copia `secrets.properties.example` como `secrets.properties` (junto a `pom.xml`) y escribe tus valores:
   clave de la base de datos, token de apiperu y correo/contraseña de aplicación de Gmail.
   También puedes usar variables de entorno: `DB_PASSWORD`, `APIPERU_TOKEN`, `MAIL_USER`, `MAIL_PASSWORD`.
   **`secrets.properties` nunca se sube a GitHub ni se incluye en el zip de entrega.**
3. `./mvnw spring-boot:run` → http://localhost:8080

## Usuarios de prueba (DataSeeder)
| Rol | Usuario | Clave |
|---|---|---|
| ADMIN | admin | admin123 |
| CLIENTE | cliente | cliente123 |

Cualquier persona puede crear una cuenta CLIENTE en `/registro`.
El primer arranque también crea regiones, destinos y categorías iniciales (si las tablas están vacías).

## Roles y menús
- **Público:** inicio, destinos, paquetes, nosotros, contacto/cotización (con validación de DNI). Los precios se
  muestran también en dólares (API de tipo de cambio) y la cotización calcula el presupuesto en S/ y US$.
- **CLIENTE:** `/cliente/mis-reservas` (ver, cancelar y ver el **QR del voucher** de sus reservas).
- **ADMIN:** `/admin/**` → paquetes, reservas (**crear, editar, atender, cancelar, eliminar y QR**), clientes,
  gráficos y Mantenimiento (destinos, regiones, categorías, itinerarios, pagos, usuarios y roles).
  Los desplegables de destino y categoría del formulario de paquetes salen de Mantenimiento.

## API REST propia (JSON) — cadena de seguridad propia en `SecurityConfig` (sin sesión, CORS abierto)
| Método | Ruta | Acceso |
|---|---|---|
| GET | `/api/paquetes?destino=&q=` · `/api/paquetes/{id}` · `/api/paquetes/{id}/qr` (PNG) | público |
| GET | `/api/destinos` · `/api/destinos/{destino}/paquetes` | público |
| GET | `/api/tipo-cambio?base=USD&destino=PEN` · `/api/convertir?monto=100&de=PEN&a=USD` | público |
| GET | `/api/dni/{dni}` (10 por minuto por IP) | público |
| POST | `/api/reservas` (5 por minuto por IP) | público |
| POST · PUT · DELETE | `/api/paquetes` · `/api/paquetes/{id}` | ADMIN (HTTP Basic) |

Códigos HTTP: 200, 201 (creado), 204 (eliminado), 400 (datos inválidos), 401, 404, 409, 429, 502.

## Cliente externo (otro entorno)
`consumidor/` es una aplicación HTML + CSS + JavaScript puros que NO usa Spring. Para demostrar que corre en otro
origen, sírvela por otro puerto: `cd consumidor && python -m http.server 5500` → http://localhost:5500
(o la extensión Live Server de VS Code). Con Spring encendido en el puerto 8080 se conecta sola.

## APIs externas
- Tipo de cambio: open.er-api.com (sin token), con caché de 1 hora y tiempos máximos de espera.
- DNI (RENIEC): apiperu.dev (token en `APIPERU_TOKEN`).

## QR
Se genera en el servidor con ZXing (`QrService`): voucher de reserva (cliente y admin) y QR de paquete por la API.
