/* Cliente externo de la API REST de Andes Travel (no usa Spring Boot ni Thymeleaf).
   Endpoints usados:
     GET    /api/paquetes?destino=&q=      GET /api/destinos       GET /api/paquetes/{id}/qr
     POST   /api/reservas                  GET /api/tipo-cambio    GET /api/convertir
     GET    /api/dni/{dni}
     POST | PUT | DELETE /api/paquetes     (HTTP Basic con un usuario ADMIN)
*/
const $ = (id) => document.getElementById(id);
const esc = (t) => String(t ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const alerta = (tipo, msg) => `<div class="alert alert-${tipo} py-2 mb-0">${esc(msg)}</div>`;

let paquetes = [];     // últimos paquetes descargados
let tasaUsd = null;    // 1 PEN = tasaUsd USD
let basicAuth = sessionStorage.getItem('basic') || '';

const base = () => $('apiUrl').value.trim().replace(/\/+$/, '');

/* ---------- Llamada genérica a la API ---------- */
async function api(ruta, { method = 'GET', body, auth = false } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (auth) {
    if (!basicAuth) throw new Error('Primero guarda el usuario y la contraseña de administrador.');
    headers.Authorization = 'Basic ' + basicAuth;
  }
  let r;
  try {
    r = await fetch(base() + ruta, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
  } catch (e) {
    throw new Error('No se pudo conectar con ' + base() + '. ¿Está encendido el servidor Spring Boot?');
  }
  if (r.status === 204) return null;
  const esJson = (r.headers.get('content-type') || '').includes('json');
  const datos = esJson ? await r.json() : null;
  if (!r.ok) {
    if (r.status === 401) throw new Error('Usuario o contraseña incorrectos, o sin permiso de ADMIN.');
    throw new Error((datos && datos.error) || 'Error ' + r.status);
  }
  return datos;
}

/* ---------- Conexión ---------- */
async function probar() {
  const badge = $('estadoApi');
  try {
    await api('/api/paquetes');
    badge.className = 'badge text-bg-success'; badge.textContent = 'conectado';
    localStorage.setItem('apiUrl', base());
    await Promise.all([cargarDestinos(), cargarTasa()]);
    await cargarPaquetes();
  } catch (e) {
    badge.className = 'badge text-bg-danger'; badge.textContent = 'sin conexión';
    $('avisoPaquetes').innerHTML = alerta('danger', e.message);
  }
}

async function cargarTasa() {
  try { tasaUsd = (await api('/api/tipo-cambio?base=PEN&destino=USD')).tasa; } catch (e) { tasaUsd = null; }
}

async function cargarDestinos() {
  const destinos = await api('/api/destinos');
  const opciones = destinos.map((d) => `<option value="${esc(d.ciudad)}">${esc(d.ciudad)}</option>`).join('');
  $('fDestino').innerHTML = '<option value="">Todos</option>' + opciones;
  $('pDestino').innerHTML = '<option value="">(sin destino)</option>' + opciones;
}

/* ---------- Paquetes ---------- */
function precioTexto(soles) {
  if ($('fMoneda').value === 'USD' && tasaUsd) return 'US$ ' + (soles * tasaUsd).toFixed(2);
  return 'S/ ' + Number(soles).toFixed(2);
}

async function cargarPaquetes() {
  const params = new URLSearchParams();
  if ($('fBuscar').value.trim()) params.set('q', $('fBuscar').value.trim());
  if ($('fDestino').value) params.set('destino', $('fDestino').value);
  try {
    paquetes = await api('/api/paquetes' + (params.toString() ? '?' + params : ''));
    $('avisoPaquetes').innerHTML = paquetes.length ? '' : alerta('warning', 'No se encontraron paquetes con esos filtros.');
    pintarPaquetes(); pintarTablaAdmin(); llenarSelectReserva();
  } catch (e) { $('avisoPaquetes').innerHTML = alerta('danger', e.message); }
}

function pintarPaquetes() {
  $('listaPaquetes').innerHTML = paquetes.map((p) => `
    <div class="col-12 col-md-6 col-lg-4">
      <div class="card card-paquete h-100 shadow-sm">
        <img src="${esc(p.imagenUrl)}" class="card-img-top" alt="${esc(p.nombre)}" onerror="this.style.display='none'">
        <div class="card-body d-flex flex-column">
          <span class="badge text-bg-secondary align-self-start mb-2">${esc(p.duracion)}</span>
          <h3 class="h6">${esc(p.nombre)}</h3>
          <p class="small text-muted flex-grow-1">${esc(p.descripcion)}</p>
          <div class="d-flex justify-content-between align-items-center mt-2">
            <span class="precio">${precioTexto(p.precio)}</span>
            <div class="btn-group btn-group-sm">
              <button class="btn btn-outline-dark" data-qr="${p.id}" title="Ver QR"><i class="bi bi-qr-code"></i></button>
              <button class="btn btn-warning" data-reservar="${esc(p.nombre)}">Reservar</button>
            </div>
          </div>
        </div>
      </div>
    </div>`).join('');
}

function llenarSelectReserva() {
  const actual = $('rPaquete').value;
  $('rPaquete').innerHTML = '<option value="">Selecciona un paquete...</option>' +
    paquetes.map((p) => `<option value="${esc(p.nombre)}">${esc(p.nombre)} (S/ ${Number(p.precio).toFixed(2)})</option>`).join('');
  $('rPaquete').value = actual;
}

$('listaPaquetes').addEventListener('click', (ev) => {
  const qr = ev.target.closest('[data-qr]');
  const reservar = ev.target.closest('[data-reservar]');
  if (qr) {
    const p = paquetes.find((x) => String(x.id) === qr.dataset.qr);
    $('qrTitulo').textContent = p ? p.nombre : 'QR';
    $('qrImg').src = base() + '/api/paquetes/' + qr.dataset.qr + '/qr?t=' + Date.now();
    new bootstrap.Modal($('modalQr')).show();
  }
  if (reservar) {
    $('rPaquete').value = reservar.dataset.reservar;
    bootstrap.Tab.getOrCreateInstance(document.querySelector('[data-bs-target="#tabReservar"]')).show();
  }
});

/* ---------- Reservar (POST /api/reservas) ---------- */
$('formReserva').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  try {
    const r = await api('/api/reservas', {
      method: 'POST',
      body: {
        nombreCliente: $('rNombre').value.trim(), correoCliente: $('rCorreo').value.trim(),
        telefonoCliente: $('rTelefono').value.trim(), dni: $('rDni').value.trim(),
        paqueteSeleccionado: $('rPaquete').value, cantidadPersonas: parseInt($('rPersonas').value, 10),
        fechaViaje: $('rFecha').value
      }
    });
    $('resReserva').innerHTML = alerta('success',
      `Reserva #${r.id} registrada (${r.estado}). Total estimado: ${r.total != null ? 'S/ ' + Number(r.total).toFixed(2) : 'por confirmar'}. ${r.mensaje}`);
    $('formReserva').reset(); $('rPersonas').value = 1;
  } catch (e) { $('resReserva').innerHTML = alerta('danger', e.message); }
});

/* ---------- Moneda y DNI ---------- */
$('btnConvertir').addEventListener('click', async () => {
  const q = new URLSearchParams({ monto: $('cMonto').value || '0', de: $('cDe').value.trim(), a: $('cA').value.trim() });
  try {
    const r = await api('/api/convertir?' + q);
    $('resConvertir').innerHTML = alerta('success',
      `${r.monto} ${r.de} = ${r.resultado} ${r.a}  (1 ${r.de} = ${Number(r.tasa).toFixed(4)} ${r.a})`);
  } catch (e) { $('resConvertir').innerHTML = alerta('danger', e.message); }
});

$('btnDni').addEventListener('click', async () => {
  const dni = $('dDni').value.trim();
  try {
    const r = await api('/api/dni/' + encodeURIComponent(dni));
    $('resDni').innerHTML = alerta('success', `${r.nombreCompleto || (r.nombres + ' ' + r.apellidoPaterno + ' ' + r.apellidoMaterno)} (DNI ${r.dni})`);
  } catch (e) { $('resDni').innerHTML = alerta('danger', e.message); }
});

/* ---------- Administrar paquetes (HTTP Basic) ---------- */
$('btnAdminLogin').addEventListener('click', () => {
  const u = $('aUser').value.trim(), p = $('aPass').value;
  if (!u || !p) { $('resAdmin').innerHTML = alerta('warning', 'Escribe usuario y contraseña.'); return; }
  const bytes = new TextEncoder().encode(u + ':' + p);
  basicAuth = btoa(String.fromCharCode(...bytes));
  sessionStorage.setItem('basic', basicAuth);
  $('aPass').value = '';
  $('resAdmin').innerHTML = alerta('info', 'Acceso guardado. Se comprobará al crear, editar o eliminar un paquete.');
});

function pintarTablaAdmin() {
  $('tablaAdmin').innerHTML = paquetes.map((p) => `
    <tr>
      <td>${p.id}</td><td>${esc(p.nombre)}</td><td>${esc(p.destino)}</td>
      <td class="text-end">S/ ${Number(p.precio).toFixed(2)}</td>
      <td class="text-end text-nowrap">
        <button class="btn btn-warning btn-sm" data-editar="${p.id}" title="Editar"><i class="bi bi-pencil"></i></button>
        <button class="btn btn-outline-danger btn-sm" data-eliminar="${p.id}" title="Eliminar"><i class="bi bi-trash"></i></button>
      </td>
    </tr>`).join('');
}

function limpiarFormPaquete() {
  $('formPaquete').reset(); $('pId').value = '';
  $('tituloFormPaquete').textContent = 'Nuevo paquete';
}
$('btnCancelarEdicion').addEventListener('click', limpiarFormPaquete);

$('tablaAdmin').addEventListener('click', async (ev) => {
  const ed = ev.target.closest('[data-editar]');
  const el = ev.target.closest('[data-eliminar]');
  if (ed) {
    const p = paquetes.find((x) => String(x.id) === ed.dataset.editar);
    $('pId').value = p.id; $('pNombre').value = p.nombre || ''; $('pDuracion').value = p.duracion || '';
    $('pPrecio').value = p.precio; $('pIncluye').value = p.incluye || ''; $('pImagen').value = p.imagenUrl || '';
    $('pDestino').value = p.destino || ''; $('pCategoria').value = p.categoria || ''; $('pDescripcion').value = p.descripcion || '';
    $('tituloFormPaquete').textContent = 'Editar paquete #' + p.id;
    $('formPaquete').scrollIntoView({ behavior: 'smooth' });
  }
  if (el && confirm('¿Eliminar este paquete?')) {
    try {
      await api('/api/paquetes/' + el.dataset.eliminar, { method: 'DELETE', auth: true });
      $('resPaquete').innerHTML = alerta('success', 'Paquete eliminado.');
      await cargarPaquetes();
    } catch (e) { $('resPaquete').innerHTML = alerta('danger', e.message); }
  }
});

$('formPaquete').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const id = $('pId').value;
  const cuerpo = {
    nombre: $('pNombre').value.trim(), duracion: $('pDuracion').value.trim(), precio: parseFloat($('pPrecio').value),
    incluye: $('pIncluye').value.trim(), imagenUrl: $('pImagen').value.trim(), destino: $('pDestino').value,
    categoria: $('pCategoria').value.trim(), descripcion: $('pDescripcion').value.trim(), activo: true
  };
  try {
    await api(id ? '/api/paquetes/' + id : '/api/paquetes', { method: id ? 'PUT' : 'POST', body: cuerpo, auth: true });
    $('resPaquete').innerHTML = alerta('success', id ? 'Paquete actualizado.' : 'Paquete creado.');
    limpiarFormPaquete();
    await cargarPaquetes();
  } catch (e) { $('resPaquete').innerHTML = alerta('danger', e.message); }
});

/* ---------- Eventos de filtros e inicio ---------- */
$('btnProbar').addEventListener('click', probar);
$('btnBuscar').addEventListener('click', cargarPaquetes);
$('fBuscar').addEventListener('keydown', (ev) => { if (ev.key === 'Enter') cargarPaquetes(); });
$('fDestino').addEventListener('change', cargarPaquetes);
$('fMoneda').addEventListener('change', pintarPaquetes);
$('btnLimpiar').addEventListener('click', () => { $('fBuscar').value = ''; $('fDestino').value = ''; cargarPaquetes(); });

$('apiUrl').value = localStorage.getItem('apiUrl') || 'http://localhost:8080';
probar();
