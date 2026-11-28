// Pre-fetch inmediato al interpretar el script para evitar retardos
let prefetchAlumnosPromise = fetch('/api/alumnos?_t=' + Date.now(), { cache: 'no-store' })
    .then(r => r.ok ? r.json() : [])
    .catch(() => []);

let alumnosCache = [];
let alumnosFiltradosActuales = [];
let paginaActualAlumnos = 1;
let registrosPorPaginaAlumnos = 25;
let especialidadesConfig = [];
let alumnoSeleccionado = null;
let timerBusquedaAlumnos = null;

document.addEventListener('DOMContentLoaded', () => {
    conectarEventosFiltros();
    Promise.all([
        cargarConfiguracionEscolar(),
        cargarAlumnos()
    ]);
});

function conectarEventosFiltros() {
    const inputBusqueda = document.getElementById('busquedaGeneral');
    if (inputBusqueda) {
        inputBusqueda.addEventListener('input', () => {
            if (timerBusquedaAlumnos) clearTimeout(timerBusquedaAlumnos);
            timerBusquedaAlumnos = setTimeout(filtrarAlumnos, 65);
        });
    }

    ['filtroEspecialidad', 'filtroEstatus', 'filtroGrado', 'filtroGrupo', 'filtroTurno'].forEach(id => {
        const el = document.getElementById(id);
        if (el) {
            el.addEventListener('input', filtrarAlumnos);
            el.addEventListener('change', filtrarAlumnos);
        }
    });
}

async function cargarConfiguracionEscolar() {
    try {
        const res = await fetch('/api/configuracion/escolar');
        if (res.ok) {
            const data = await res.json();
            especialidadesConfig = data.especialidades || [];
            
            const selectEsp = document.getElementById('filtroEspecialidad');
            if (selectEsp) {
                const existentes = new Set(Array.from(selectEsp.options).map(o => o.value));
                const nuevasOpts = [];
                if (!existentes.has("")) {
                    nuevasOpts.push('<option value="">-- Todas las Especialidades --</option>');
                }
                especialidadesConfig.forEach(esp => {
                    if (esp.nombre && !existentes.has(esp.nombre)) {
                        existentes.add(esp.nombre);
                        nuevasOpts.push(`<option value="${esp.nombre}">${esp.nombre}</option>`);
                    }
                });
                if (nuevasOpts.length > 0) {
                    selectEsp.insertAdjacentHTML('beforeend', nuevasOpts.join(''));
                }
            }
        }
    } catch (e) { console.error("Error al cargar especialidades:", e); }
}

async function cargarAlumnos(forzar = false) {
    try {
        let raw = [];
        if (prefetchAlumnosPromise && !forzar) {
            raw = await prefetchAlumnosPromise;
            prefetchAlumnosPromise = null;
        } else {
            prefetchAlumnosPromise = null;
            const res = await fetch('/api/alumnos?_t=' + Date.now(), { cache: 'no-store' });
            if (res.ok) raw = await res.json();
        }
        if (raw) {
            alumnosCache = (Array.isArray(raw) ? raw : []).map(al => {
                const mat = al.ncontrol || al.matricula || '';
                const pat = al.apepat || al.primerApellido || '';
                const matApe = al.apemat || al.segundoApellido || '';
                al._searchStr = `${al.nombre || ''} ${pat} ${matApe} ${mat}`.toLowerCase();
                return al;
            });
            
            // Auto-sincronizar cualquier especialidad de alumnos que no esté en la lista
            const especialidadesAlumnos = [...new Set(alumnosCache.map(a => a.especialidad).filter(Boolean))];
            const selectEsp = document.getElementById('filtroEspecialidad');
            if (selectEsp) {
                const existentes = new Set(Array.from(selectEsp.options).map(o => o.value));
                especialidadesAlumnos.forEach(espNombre => {
                    if (!existentes.has(espNombre)) {
                        existentes.add(espNombre);
                        const option = document.createElement('option');
                        option.value = espNombre;
                        option.textContent = espNombre;
                        selectEsp.appendChild(option);
                    }
                });
            }

            filtrarAlumnos();
        }
    } catch (e) {
        console.error("Error al cargar alumnos:", e);
    }
}

function obtenerMiniaturaAlumno(al) {
    if (!al) return '/img/default_avatar.png';
    const mat = (al.ncontrol || al.matricula || al.id || '').toString().trim();
    const raw = al.fotoUrl || al.foto_url || al.foto || (mat ? `/uploads/alumnos/${encodeURIComponent(mat)}.jpg?v=2` : '/img/default_avatar.png');
    if (raw.startsWith('/uploads/') && !raw.includes('?')) {
        return `${raw}?v=2`;
    }
    return raw;
}

function cambiarTamanoPaginaAlumnos(nuevoTam) {
    registrosPorPaginaAlumnos = parseInt(nuevoTam, 10) || 25;
    paginaActualAlumnos = 1;
    renderizarPaginaAlumnos();
}
window.cambiarTamanoPaginaAlumnos = cambiarTamanoPaginaAlumnos;

function irAPaginaAlumnos(numPagina) {
    const totalPaginas = Math.max(1, Math.ceil(alumnosFiltradosActuales.length / registrosPorPaginaAlumnos));
    if (numPagina < 1 || numPagina > totalPaginas) return;
    paginaActualAlumnos = numPagina;
    renderizarPaginaAlumnos();
}
window.irAPaginaAlumnos = irAPaginaAlumnos;

function filtrarAlumnos() {
    const tbody = document.getElementById('tablaAlumnosBody') || document.getElementById('tablaAlumnos');
    if (!tbody) return;

    const busqueda = (document.getElementById('busquedaGeneral')?.value || '').toLowerCase().trim();
    const filtroEsp = document.getElementById('filtroEspecialidad')?.value || '';
    const filtroEstatus = document.getElementById('filtroEstatus')?.value || '';
    const filtroGrado = document.getElementById('filtroGrado')?.value || '';
    const filtroGrupo = (document.getElementById('filtroGrupo')?.value || '').toUpperCase().trim();
    const filtroTurno = (document.getElementById('filtroTurno')?.value || '').toLowerCase();

    alumnosFiltradosActuales = alumnosCache.filter(al => {
        const estatusVal = (al.estatus_escolar || al.estatus || 'Activo');

        if (busqueda && !(al._searchStr || '').includes(busqueda)) return false;
        if (filtroEsp && al.especialidad !== filtroEsp) return false;
        if (filtroEstatus && estatusVal !== filtroEstatus) return false;
        if (filtroGrado && String(al.grado) !== filtroGrado) return false;
        if (filtroGrupo && (al.grupo || '').toUpperCase() !== filtroGrupo) return false;
        if (filtroTurno && String(al.turno || '').toLowerCase() !== filtroTurno) return false;

        return true;
    });

    paginaActualAlumnos = 1;
    renderizarPaginaAlumnos();
}

function renderizarPaginaAlumnos() {
    const tbody = document.getElementById('tablaAlumnosBody') || document.getElementById('tablaAlumnos');
    if (!tbody) return;

    const total = alumnosFiltradosActuales.length;
    const elTotal = document.getElementById('totalAlumnosFiltrados');
    const elRango = document.getElementById('rangoAlumnosMostrados');
    const elPaginacion = document.getElementById('contenedorPaginacionAlumnos');

    if (elTotal) elTotal.innerText = total;

    if (total === 0) {
        if (elRango) elRango.innerText = '0 - 0';
        if (elPaginacion) elPaginacion.innerHTML = '';
        tbody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">No se encontraron estudiantes con los filtros seleccionados.</td></tr>`;
        return;
    }

    const totalPaginas = Math.max(1, Math.ceil(total / registrosPorPaginaAlumnos));
    if (paginaActualAlumnos > totalPaginas) paginaActualAlumnos = totalPaginas;

    const inicio = (paginaActualAlumnos - 1) * registrosPorPaginaAlumnos;
    const fin = Math.min(inicio + registrosPorPaginaAlumnos, total);
    const lote = alumnosFiltradosActuales.slice(inicio, fin);

    if (elRango) elRango.innerText = `${inicio + 1} - ${fin}`;

    // Renderizar únicamente la página actual con miniaturas circulares lazy-loaded
    const rowsHtml = lote.map(al => {
        const mat = al.ncontrol || al.matricula || '';
        const pat = al.apepat || al.primerApellido || '';
        const matApe = al.apemat || al.segundoApellido || '';
        const nombreCompleto = `${pat} ${matApe} ${al.nombre || ''}`.replace(/\s+/g, ' ').trim();
        const estatus = al.estatus_escolar || al.estatus || 'Activo';
        
        let badgeClass = 'bg-success';
        if (estatus === 'Baja') badgeClass = 'bg-danger';
        else if (estatus === 'Egresado') badgeClass = 'bg-secondary';

        const colorSem = getColorSemaforo(al.color_semaforo);
        const docId = al.id || mat;
        const fotoSrc = obtenerMiniaturaAlumno(al);

        return `
            <tr>
                <td class="ps-3 text-start">
                    <div class="d-flex align-items-center">
                        <img src="${fotoSrc}" loading="lazy" decoding="async" class="rounded-circle me-2 border shadow-sm flex-shrink-0" style="width: 38px; height: 38px; object-fit: cover; background: #f8f9fa;" onerror="this.onerror=null; this.src='/img/default_avatar.png';" alt="${nombreCompleto}">
                        <div class="lh-sm">
                            <span class="d-block fw-bold text-dark">${nombreCompleto}</span>
                            <small class="text-guinda fw-bold font-monospace">${mat}</small>
                        </div>
                    </div>
                </td>
                <td><span class="badge bg-light text-dark border">${al.especialidad || 'N/A'}</span></td>
                <td class="text-nowrap">${al.grado || ''}° "${al.grupo || ''}" ${al.turno || ''}</td>
                <td class="text-center">
                    <span class="badge rounded-circle p-2" style="background-color: ${colorSem};" title="${al.color_semaforo || 'Verde'}"> </span>
                </td>
                <td class="text-center"><span class="badge ${badgeClass}">${estatus}</span></td>
                <td class="text-center pe-3 text-nowrap">
                    <div class="btn-group" role="group">
                        <button class="btn btn-sm btn-outline-guinda" onclick="verExpedienteQuick('${mat}')" title="Ver Ficha">
                            <i class="bi bi-eye-fill"></i>
                        </button>
                        <button class="btn btn-sm btn-outline-success" onclick="enviarWhatsappPersonalizado('${mat}')" title="Enviar WhatsApp a Tutor">
                            <i class="bi bi-whatsapp"></i>
                        </button>
                        <button class="btn btn-sm btn-outline-secondary" onclick="editarAlumno('${mat}')" title="Editar">
                            <i class="bi bi-pencil-fill"></i>
                        </button>
                        <button class="btn btn-sm btn-outline-danger" onclick="eliminarAlumno('${docId}', '${mat}')" title="Baja y Limpieza Multimedia">
                            <i class="bi bi-trash-fill"></i>
                        </button>
                    </div>
                </td>
            </tr>`;
    }).join('');

    tbody.innerHTML = rowsHtml;

    if (elPaginacion) {
        elPaginacion.innerHTML = construirControlesPaginacion(paginaActualAlumnos, totalPaginas, 'irAPaginaAlumnos');
    }
}

function construirControlesPaginacion(paginaActual, totalPaginas, fnCallbackName) {
    if (totalPaginas <= 1) return '';
    let botones = '';

    botones += `
        <li class="page-item ${paginaActual === 1 ? 'disabled' : ''}">
            <button class="page-link" type="button" onclick="${fnCallbackName}(${paginaActual - 1})">&laquo; Anterior</button>
        </li>`;

    const maxBotones = 5;
    let startPage = Math.max(1, paginaActual - 2);
    let endPage = Math.min(totalPaginas, startPage + maxBotones - 1);
    if (endPage - startPage < maxBotones - 1) {
        startPage = Math.max(1, endPage - maxBotones + 1);
    }

    if (startPage > 1) {
        botones += `<li class="page-item"><button class="page-link" type="button" onclick="${fnCallbackName}(1)">1</button></li>`;
        if (startPage > 2) {
            botones += `<li class="page-item disabled"><span class="page-link">...</span></li>`;
        }
    }

    for (let p = startPage; p <= endPage; p++) {
        const activeStyle = p === paginaActual ? 'background-color: #7b1b37; border-color: #7b1b37; color: #fff;' : 'color: #7b1b37;';
        botones += `
            <li class="page-item ${p === paginaActual ? 'active' : ''}">
                <button class="page-link fw-bold" type="button" style="${activeStyle}" onclick="${fnCallbackName}(${p})">${p}</button>
            </li>`;
    }

    if (endPage < totalPaginas) {
        if (endPage < totalPaginas - 1) {
            botones += `<li class="page-item disabled"><span class="page-link">...</span></li>`;
        }
        botones += `<li class="page-item"><button class="page-link" type="button" onclick="${fnCallbackName}(${totalPaginas})">${totalPaginas}</button></li>`;
    }

    botones += `
        <li class="page-item ${paginaActual === totalPaginas ? 'disabled' : ''}">
            <button class="page-link" type="button" onclick="${fnCallbackName}(${paginaActual + 1})">Siguiente &raquo;</button>
        </li>`;

    return `
        <div class="small text-muted">Página <strong>${paginaActual}</strong> de <strong>${totalPaginas}</strong></div>
        <nav aria-label="Paginación">
            <ul class="pagination pagination-sm mb-0">${botones}</ul>
        </nav>`;
}

async function verExpedienteQuick(matricula) {
    alumnoSeleccionado = alumnosCache.find(a => (a.ncontrol || a.matricula) === matricula);
    if (!alumnoSeleccionado) return;

    try {
        const pat = alumnoSeleccionado.apepat || alumnoSeleccionado.primerApellido || '';
        const matApe = alumnoSeleccionado.apemat || alumnoSeleccionado.segundoApellido || '';

        if (document.getElementById('modalNombre')) document.getElementById('modalNombre').innerText = `${alumnoSeleccionado.nombre} ${pat} ${matApe}`.toUpperCase();
        if (document.getElementById('modalMatricula')) document.getElementById('modalMatricula').innerText = matricula;
        if (document.getElementById('modalEspecialidad')) document.getElementById('modalEspecialidad').innerText = alumnoSeleccionado.especialidad || 'N/A';
        if (document.getElementById('modalGradoGrupo')) document.getElementById('modalGradoGrupo').innerText = `${alumnoSeleccionado.grado || ''}° "${alumnoSeleccionado.grupo || ''}" - ${alumnoSeleccionado.turno || ''}`;

        const fotoEl = document.getElementById('modalFoto');
        if (fotoEl) {
            let src = alumnoSeleccionado.fotoUrl || alumnoSeleccionado.foto_url || alumnoSeleccionado.foto || `/uploads/alumnos/${encodeURIComponent(matricula)}.jpg?v=2`;
            if (src.startsWith('/uploads/') && !src.includes('?')) src += '?v=2';
            fotoEl.src = src;
        }

        const contenedorQR = document.getElementById('imgQR');
        // Usar formato ASCII sin acentos para evitar el bug de overflow de QRCode.js con UTF-8
        const qrText = `${matricula}|${alumnoSeleccionado.nombre || ''}`
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .replace(/[^\x20-\x7E]/g, "")
            .trim()
            .substring(0, 48);
        if (contenedorQR) {
            contenedorQR.innerHTML = "";
            try {
                new QRCode(contenedorQR, {
                    text: qrText || String(matricula),
                    width: 170,
                    height: 170,
                    colorDark : "#000000",
                    colorLight : "#ffffff",
                    correctLevel : QRCode.CorrectLevel.M 
                });
            } catch (errQr) {
                contenedorQR.innerHTML = "";
                new QRCode(contenedorQR, {
                    text: String(matricula),
                    width: 170,
                    height: 170,
                    colorDark : "#000000",
                    colorLight : "#ffffff",
                    correctLevel : QRCode.CorrectLevel.L 
                });
            }
        }

        const modalEl = document.getElementById('modalQR');
        if (modalEl) {
            const modal = bootstrap.Modal.getInstance(modalEl) || new bootstrap.Modal(modalEl);
            modal.show();
        }
    } catch (err) { console.error("Error al abrir ficha de alumno:", err); }
}

function editarAlumno(matricula) {
    window.location.href = `/admin/alumnos/nuevo?edit=${matricula}`;
}

async function eliminarAlumno(docId, matricula) {
    const result = await Swal.fire({
        title: '¿Eliminar expediente y multimedia?',
        text: `Se eliminarán el registro del alumno ${matricula}, su foto de perfil, patrón biométrico y archivos multimedia asociados de forma permanente.`,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#7b1b37',
        confirmButtonText: 'Sí, eliminar todo',
        cancelButtonText: 'Cancelar'
    });

    if (result.isConfirmed) {
        try {
            // Actualización optimista de UI inmediata
            alumnosCache = alumnosCache.filter(a => {
                const mat = a.ncontrol || a.matricula || '';
                const idVal = a.id || mat;
                return idVal !== docId && mat !== matricula;
            });
            filtrarAlumnos();

            const res = await fetch(`/api/alumnos/${docId}`, {
                method: 'DELETE'
            });
            if (!res.ok) {
                throw new Error("El servidor respondió con código " + res.status);
            }
            Swal.fire('Eliminado', 'El estudiante y todos sus datos multimedia han sido removidos en cascada.', 'success');
            await cargarAlumnos(true);
        } catch (error) {
            Swal.fire('Error', 'No se pudo procesar la eliminación: ' + error.message, 'error');
            await cargarAlumnos(true);
        }
    }
}

function limpiarFiltros() {
    ['busquedaGeneral', 'filtroEspecialidad', 'filtroEstatus', 'filtroGrado', 'filtroGrupo', 'filtroTurno'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.value = "";
    });
    filtrarAlumnos();
}

function getColorSemaforo(color) {
    if (!color) return "#6c757d";
    if (color.includes("Verde")) return "#198754";
    if (color.includes("Amarillo")) return "#ffc107";
    return "#dc3545"; 
}

async function enviarWhatsappPersonalizado(matricula) {
    const alumno = alumnosCache.find(a => (a.ncontrol || a.matricula) === matricula);
    if (!alumno) return;

    const tel = alumno.teltutor || (alumno.tutor && alumno.tutor.telefono) || alumno.celular;
    if (!tel) {
        return Swal.fire("Sin número de teléfono", "El estudiante no tiene registrado un número telefónico de tutor.", "warning");
    }

    const pat = alumno.apepat || alumno.primerApellido || '';
    const matApe = alumno.apemat || alumno.segundoApellido || '';
    const nombreCompleto = `${alumno.nombre} ${pat} ${matApe}`.trim();
    const nombreTutor = alumno.nombretutor || alumno.nombre_tutor || alumno.tutor_nombre || alumno.nombreTutor || (typeof alumno.tutor === 'object' ? alumno.tutor?.nombre : alumno.tutor) || 'Padre / Tutor';

    const { value: mensajeTxt } = await Swal.fire({
        title: `<div class="fs-5 fw-bold text-dark mb-0"><i class="bi bi-whatsapp text-success me-2"></i>Enviar WhatsApp a Tutor</div>`,
        html: `
            <div class="text-start small mb-2 p-2 bg-light rounded border">
                <div class="mb-1"><b>Estudiante:</b> ${nombreCompleto}</div>
                <div class="mb-1"><b>Tutor:</b> <span class="fw-bold text-dark">${nombreTutor}</span></div>
                <div><b>Teléfono Tutor:</b> <code class="text-success fw-bold">${tel}</code></div>
            </div>
            <textarea id="swalWsMensajePersonalizado" class="form-control form-control-sm border-success mt-2" placeholder="Escribe tu mensaje aquí..." rows="4" style="width: 100%; box-sizing: border-box; resize: vertical; font-size: 0.9rem; text-transform: none !important;">🏫 *[CBTis 134 - AVISO OFICIAL]*:\n</textarea>
        `,
        showCancelButton: true,
        confirmButtonText: '<i class="bi bi-send me-1"></i>Enviar Mensaje',
        confirmButtonColor: '#198754',
        cancelButtonText: 'Cancelar',
        focusConfirm: false,
        preConfirm: () => {
            const val = document.getElementById('swalWsMensajePersonalizado').value.trim();
            if (!val) Swal.showValidationMessage('Ingresa el texto del mensaje.');
            return val;
        }
    });

    if (!mensajeTxt) return;

    Swal.fire({ title: 'Despachando mensaje por WhatsApp...', didOpen: () => Swal.showLoading() });

    try {
        const resWs = await fetch('/api/configuracion/whatsapp');
        if (!resWs.ok) throw new Error("No hay API de WhatsApp configurada.");
        const configWs = await resWs.json();

        const tipoEndpoint = (configWs.tipo_api || 'EVOLUTION').toLowerCase();

        const res = await fetch(`/api/whatsapp/${tipoEndpoint}`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                apiUrl: configWs.apiUrl || configWs.serverUrl,
                apiKey: configWs.apiKey || configWs.token,
                token: configWs.token || configWs.apiKey,
                instanceName: configWs.instanceName || configWs.sessionName || (window.cfgSistemaGlobal && window.cfgSistemaGlobal.cct_escuela) || 'asistencia',
                to: tel,
                body: mensajeTxt
            })
        });

        const resText = await res.text();
        if (res.ok) {
            Swal.fire("¡Mensaje Enviado!", `El mensaje ha sido entregado a la API de WhatsApp con éxito.`, "success");
        } else {
            Swal.fire("Error al Enviar", `La API respondió con error (HTTP ${res.status}): ${resText}`, "error");
        }
    } catch(e) {
        Swal.fire("Error", e.message, "error");
    }
}
window.enviarWhatsappPersonalizado = enviarWhatsappPersonalizado;

// Refrescar automáticamente al regresar a la vista (evita datos obsoletos por BFCache o navegación hacia atrás)
window.addEventListener('pageshow', (event) => {
    if (event.persisted) {
        cargarAlumnos(true);
    }
});