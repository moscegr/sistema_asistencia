let timerPadre = null;
let padresListaCache = [];
let padreHijosActual = null;
let alumnoEncontradoVincular = null;

function escP(s) {
    return String(s ?? '').replace(/[&<>"']/g, c => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
}

document.addEventListener('DOMContentLoaded', () => {
    cargarPadres();
    document.getElementById('buscarPadre')?.addEventListener('input', () => {
        if (timerPadre) clearTimeout(timerPadre);
        timerPadre = setTimeout(cargarPadres, 180);
    });
    document.getElementById('btnNuevoPadre')?.addEventListener('click', () => abrirModalFormPadre(null));
    document.getElementById('btnBuscarHijoPadreCrud')?.addEventListener('click', buscarAlumnoParaTutor);
    document.getElementById('formPadreCrud')?.addEventListener('submit', guardarPadreCrud);
    document.getElementById('padreTel')?.addEventListener('input', (e) => {
        e.target.value = e.target.value.replace(/\D/g, '').slice(0, 10);
    });
    document.getElementById('btnBuscarAlumnoVincular')?.addEventListener('click', buscarAlumnoParaVincular);
    const inputBuscarHijo = document.getElementById('inputBuscarHijoVincular');
    inputBuscarHijo?.addEventListener('input', () => {
        alumnoEncontradoVincular = null;
        const preview = document.getElementById('previewAlumnoVincular');
        if (preview) {
            preview.innerHTML = '';
            preview.classList.add('d-none');
        }
    });
    inputBuscarHijo?.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
            e.preventDefault();
            buscarAlumnoParaVincular();
        }
    });
});

async function cargarPadres() {
    const q = (document.getElementById('buscarPadre')?.value || '').trim();
    const url = q ? `/api/admin/padres?q=${encodeURIComponent(q)}` : '/api/admin/padres';
    try {
        const res = await fetch(url);
        if (!res.ok) throw new Error('Error cargando padres');
        const lista = await res.json();
        padresListaCache = Array.isArray(lista) ? lista : [];
        document.getElementById('cntPadres').innerText = padresListaCache.length;

        const tbody = document.getElementById('tbodyPadres');
        if (!padresListaCache.length) {
            tbody.innerHTML = '<tr><td colspan="6" class="py-4 text-muted small">No hay cuentas de padres registradas.</td></tr>';
            return;
        }

        tbody.innerHTML = padresListaCache.map(p => {
            const hijosDetalle = Array.isArray(p.hijosDetalle) && p.hijosDetalle.length
                ? p.hijosDetalle
                : (Array.isArray(p.hijosNcontrol) ? p.hijosNcontrol.map(nc => ({ ncontrol: nc, encontrado: false })) : []);

            let hijosHtml;
            if (hijosDetalle.length) {
                const visibles = hijosDetalle.slice(0, 2).map(h => {
                    const etiquetaGrupo = [h.grado ? `${escP(h.grado)}°` : '', h.grupo ? escP(h.grupo) : ''].filter(Boolean).join(' ');
                    const textoPrincipal = h.encontrado && h.nombreCompleto
                        ? escP(h.nombreCompleto)
                        : `No. Control ${escP(h.ncontrol)}`;
                    return `
                        <div class="d-flex align-items-center gap-2 flex-wrap">
                            <span class="fw-semibold text-dark small">${textoPrincipal}</span>
                            ${etiquetaGrupo ? `<span class="badge bg-light text-secondary border">${etiquetaGrupo}</span>` : ''}
                        </div>`;
                }).join('');
                const extra = hijosDetalle.length > 2
                    ? `<div class="small text-muted mt-1">+${hijosDetalle.length - 2} alumno(s) más</div>`
                    : '';
                hijosHtml = `
                    <button type="button" class="btn btn-sm btn-hijos-cell text-start px-2 py-1 d-inline-flex align-items-center gap-2"
                            onclick="abrirModalHijosPadre('${escP(p.id)}')"
                            title="Clic para ver ficha completa, agregar o eliminar hijos">
                        <div>${visibles}${extra}</div>
                        <i class="bi bi-chevron-right text-guinda small"></i>
                    </button>`;
            } else {
                hijosHtml = `
                    <button type="button" class="btn btn-sm btn-outline-primary rounded-pill py-0 px-2"
                            onclick="abrirModalHijosPadre('${escP(p.id)}')"
                            title="Buscar y vincular alumno">
                        <i class="bi bi-person-plus me-1"></i>Vincular hijo
                    </button>`;
            }

            return `
                <tr>
                    <td class="fw-bold text-guinda">${escP(p.telefono)}</td>
                    <td class="text-start fw-semibold">${escP(p.nombre || '—')}</td>
                    <td class="text-start">${hijosHtml}</td>
                    <td class="small text-muted">${escP(p.ultimoAcceso || 'Sin accesos')}</td>
                    <td>
                        <span class="badge ${p.activo ? 'bg-success' : 'bg-secondary'}">${p.activo ? 'Activo' : 'Inactivo'}</span>
                    </td>
                    <td>
                        <div class="d-flex justify-content-center gap-1 flex-wrap">
                            <button class="btn btn-sm btn-outline-secondary rounded-pill" onclick="abrirModalFormPadre('${escP(p.id)}')" title="Editar cuenta y contraseña">
                                <i class="bi bi-pencil-fill"></i>
                            </button>
                            <button class="btn btn-sm ${p.activo ? 'btn-outline-warning text-dark' : 'btn-outline-success'} rounded-pill" onclick="toggleEstatus('${escP(p.id)}', ${!p.activo})">
                                ${p.activo ? 'Desactivar' : 'Activar'}
                            </button>
                            <button class="btn btn-sm btn-outline-danger rounded-pill" onclick="eliminarPadre('${escP(p.id)}','${escP(p.telefono)}')" title="Eliminar cuenta">
                                <i class="bi bi-trash3-fill"></i>
                            </button>
                        </div>
                    </td>
                </tr>`;
        }).join('');
    } catch (err) {
        console.error(err);
    }
}

async function toggleEstatus(id, activo) {
    const res = await fetch(`/api/admin/padres/${encodeURIComponent(id)}/estatus`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ activo })
    });
    if (res.ok) cargarPadres();
}

async function abrirModalHijosPadre(padreId) {
    const padre = padresListaCache.find(item => item.id === padreId);
    if (!padre) return;
    padreHijosActual = padre;
    alumnoEncontradoVincular = null;

    const subEl = document.getElementById('modalHijosSubtitulo');
    if (subEl) {
        subEl.textContent = `Tutor: ${padre.nombre || '—'} • Tel: ${padre.telefono || '—'}`;
    }
    const input = document.getElementById('inputBuscarHijoVincular');
    if (input) input.value = '';
    const preview = document.getElementById('previewAlumnoVincular');
    if (preview) {
        preview.innerHTML = '';
        preview.classList.add('d-none');
    }

    const modalEl = document.getElementById('modalHijosPadre');
    if (modalEl && window.bootstrap) {
        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }
    await cargarHijosDePadre(padreId);
}

async function cargarHijosDePadre(padreId) {
    const cont = document.getElementById('contenedorHijosVinculados');
    if (!cont) return;
    cont.innerHTML = '<div class="text-muted small py-3 text-center border rounded-3">Cargando información de hijos...</div>';

    try {
        const res = await fetch(`/api/admin/padres/${encodeURIComponent(padreId)}/hijos`);
        if (!res.ok) throw new Error('Error consultando hijos');
        const data = await res.json();
        if (data.padre) {
            padreHijosActual = data.padre;
            const subEl = document.getElementById('modalHijosSubtitulo');
            if (subEl) {
                subEl.textContent = `Tutor: ${data.padre.nombre || '—'} • Tel: ${data.padre.telefono || '—'}`;
            }
        }
        const hijos = Array.isArray(data.hijos) ? data.hijos : [];
        if (!hijos.length) {
            cont.innerHTML = '<div class="text-muted small py-3 text-center border rounded-3 bg-light">Esta cuenta aún no tiene hijos vinculados.</div>';
            return;
        }

        cont.innerHTML = hijos.map(h => {
            const gradoGrupoTurno = [
                h.grado ? `${escP(h.grado)}°` : '',
                h.grupo ? escP(h.grupo) : '',
                h.turno ? `• ${escP(h.turno)}` : ''
            ].filter(Boolean).join(' ');
            const nombreSeguro = escP(h.nombreCompleto || h.ncontrol);
            return `
                <div class="border rounded-3 p-3 bg-white shadow-sm d-flex justify-content-between align-items-start gap-3 flex-wrap">
                    <div class="flex-grow-1" style="min-width: 240px;">
                        <div class="fw-bold text-guinda mb-1">${nombreSeguro}</div>
                        <div class="small text-muted d-flex flex-wrap gap-3">
                            <span><b>No. Control:</b> ${escP(h.ncontrol)}</span>
                            ${h.curp ? `<span><b>CURP:</b> ${escP(h.curp)}</span>` : ''}
                            ${h.especialidad ? `<span><b>Carrera:</b> ${escP(h.especialidad)}</span>` : ''}
                            ${gradoGrupoTurno ? `<span><b>Grupo:</b> ${gradoGrupoTurno}</span>` : ''}
                        </div>
                        ${h.encontrado ? `<div class="small text-secondary mt-1">
                            <b>Tutor en ficha del alumno:</b> ${escP(h.nombretutor || 'Sin nombre')} (${escP(h.teltutor || 'Sin teléfono')})
                        </div>` : `<div class="small text-warning mt-1">No se encontró expediente activo con este número de control en alumnos.</div>`}
                    </div>
                    <div>
                        <button type="button" class="btn btn-sm btn-outline-danger rounded-pill px-3"
                                onclick="desvincularHijoDesdeModal('${escP(padreId)}','${escP(h.ncontrol)}','${nombreSeguro}')">
                            <i class="bi bi-trash3 me-1"></i>Eliminar
                        </button>
                    </div>
                </div>`;
        }).join('');
    } catch (err) {
        console.error(err);
        cont.innerHTML = '<div class="text-danger small py-3 text-center border rounded-3">No se pudieron cargar los datos de los hijos vinculados.</div>';
    }
}

async function buscarAlumnoParaVincular() {
    const nc = (document.getElementById('inputBuscarHijoVincular')?.value || '').trim().toUpperCase();
    const preview = document.getElementById('previewAlumnoVincular');
    if (!preview) return;

    if (!nc) {
        alumnoEncontradoVincular = null;
        preview.classList.remove('d-none');
        preview.innerHTML = '<div class="alert alert-warning small mb-0">Ingresa un Número de Control antes de buscar.</div>';
        return;
    }

    preview.classList.remove('d-none');
    preview.innerHTML = '<div class="text-muted small p-3 border rounded-3">Buscando alumno en Control Escolar...</div>';

    try {
        const res = await fetch(`/api/alumnos/ncontrol/${encodeURIComponent(nc)}`);
        if (!res.ok) {
            alumnoEncontradoVincular = null;
            preview.innerHTML = '<div class="alert alert-danger small mb-0">No se encontró ningún alumno con ese Número de Control.</div>';
            return;
        }
        const al = await res.json();
        alumnoEncontradoVincular = al;

        const ncCanonico = String(al.ncontrol || al.matricula || nc).trim().toUpperCase();
        const nombreAl = [al.nombre, al.apepat || al.primerApellido, al.apemat || al.segundoApellido].filter(Boolean).join(' ') || 'Sin nombre';
        const gradoGrupoTurno = [
            (al.grado || al.semestre) ? `${escP(al.grado || al.semestre)}°` : '',
            al.grupo ? escP(al.grupo) : '',
            al.turno ? `• ${escP(al.turno)}` : ''
        ].filter(Boolean).join(' ');
        const yaVinculado = (padreHijosActual?.hijosNcontrol || []).some(h => String(h).trim().toUpperCase() === ncCanonico);

        preview.innerHTML = `
            <div class="border rounded-3 p-3 bg-light">
                <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-2">
                    <div>
                        <span class="badge bg-success mb-1">Alumno encontrado</span>
                        <div class="fw-bold text-guinda fs-6">${escP(nombreAl)}</div>
                    </div>
                    <span class="badge bg-white text-dark border px-2 py-1">No. Control: ${escP(ncCanonico)}</span>
                </div>
                <div class="small text-muted d-flex flex-wrap gap-3 mb-2">
                    ${al.curp ? `<span><b>CURP:</b> ${escP(al.curp)}</span>` : ''}
                    ${al.especialidad ? `<span><b>Carrera:</b> ${escP(al.especialidad)}</span>` : ''}
                    ${gradoGrupoTurno ? `<span><b>Grupo:</b> ${gradoGrupoTurno}</span>` : ''}
                    <span><b>Tutor actual en alumno:</b> ${escP(al.nombretutor || 'Sin registrar')} (${escP(al.teltutor || 'Sin teléfono')})</span>
                </div>
                <div class="alert alert-info py-2 px-3 small mb-3">
                    <i class="bi bi-arrow-left-right me-1"></i>
                    Al confirmar el vínculo, los datos del tutor en la ficha del alumno cambiarán a:
                    <b>${escP(padreHijosActual?.nombre || '')}</b> • Tel: <b>${escP(padreHijosActual?.telefono || '')}</b>.
                </div>
                <div class="text-end">
                    ${yaVinculado
                        ? '<button type="button" class="btn btn-secondary btn-sm rounded-pill px-3" disabled>Este alumno ya está vinculado a este tutor</button>'
                        : `<button type="button" id="btnConfirmarVincularHijo" class="btn btn-guinda btn-sm rounded-pill px-4 fw-bold">
                                <i class="bi bi-link-45deg me-1"></i>Confirmar y Vincular Alumno
                           </button>`}
                </div>
            </div>`;

        document.getElementById('btnConfirmarVincularHijo')?.addEventListener('click', confirmarVincularHijo);
    } catch (err) {
        console.error(err);
        alumnoEncontradoVincular = null;
        preview.innerHTML = '<div class="alert alert-danger small mb-0">Error al consultar los datos del alumno.</div>';
    }
}

async function confirmarVincularHijo() {
    if (!padreHijosActual || !alumnoEncontradoVincular) return;
    const ncontrol = String(alumnoEncontradoVincular.ncontrol || alumnoEncontradoVincular.matricula || '').trim();
    if (!ncontrol) return;

    const btn = document.getElementById('btnConfirmarVincularHijo');
    if (btn) btn.disabled = true;

    try {
        const res = await fetch(`/api/admin/padres/${encodeURIComponent(padreHijosActual.id)}/vincular`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ ncontrol })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            Swal.fire('Error', data.error || 'No se pudo vincular el alumno.', 'error');
            if (btn) btn.disabled = false;
            return;
        }
        alumnoEncontradoVincular = null;
        const input = document.getElementById('inputBuscarHijoVincular');
        if (input) input.value = '';
        const preview = document.getElementById('previewAlumnoVincular');
        if (preview) {
            preview.innerHTML = '';
            preview.classList.add('d-none');
        }
        Swal.fire('Vinculado', 'Alumno vinculado y datos del tutor actualizados en su ficha escolar.', 'success');
        await cargarHijosDePadre(padreHijosActual.id);
        cargarPadres();
    } catch (err) {
        console.error(err);
        Swal.fire('Error', 'Ocurrió un problema de conexión al vincular.', 'error');
        if (btn) btn.disabled = false;
    }
}

async function desvincularHijoDesdeModal(padreId, ncontrol, nombreAlumno) {
    const ok = await Swal.fire({
        title: '¿Eliminar vínculo del alumno?',
        text: `${nombreAlumno} (${ncontrol}) dejará de estar vinculado a esta cuenta de tutor.`,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#dc3545',
        confirmButtonText: 'Sí, eliminar vínculo',
        cancelButtonText: 'Cancelar'
    });
    if (!ok.isConfirmed) return;

    const res = await fetch(`/api/admin/padres/${encodeURIComponent(padreId)}/vincular/${encodeURIComponent(ncontrol)}`, {
        method: 'DELETE'
    });
    if (res.ok) {
        await cargarHijosDePadre(padreId);
        cargarPadres();
    } else {
        Swal.fire('Error', 'No se pudo eliminar el vínculo.', 'error');
    }
}

function abrirModalFormPadre(id) {
    const form = document.getElementById('formPadreCrud');
    form?.reset();
    const infoEl = document.getElementById('infoAlumnoPadreCrud');
    if (infoEl) {
        infoEl.textContent = '';
        infoEl.className = 'form-text small';
    }

    const idInput = document.getElementById('padreCrudId');
    const titulo = document.getElementById('modalFormPadreTitulo');
    const grupoNc = document.getElementById('grupoNcontrolInicialPadre');
    const lblPass = document.getElementById('lblPasswordPadreCrud');
    const hintPass = document.getElementById('hintPasswordEditPadre');
    const passInput = document.getElementById('padrePassword');
    const telInput = document.getElementById('padreTel');
    const nomInput = document.getElementById('padreNombre');
    const actInput = document.getElementById('padreActivo');

    if (id) {
        const p = padresListaCache.find(item => item.id === id);
        if (!p) return;
        idInput.value = p.id;
        titulo.textContent = 'Editar Padre / Tutor';
        grupoNc?.classList.add('d-none');
        lblPass.textContent = 'Nueva Contraseña (opcional)';
        hintPass?.classList.remove('d-none');
        passInput.required = false;
        passInput.value = '';
        telInput.value = p.telefono || '';
        nomInput.value = p.nombre || '';
        actInput.checked = Boolean(p.activo);
    } else {
        idInput.value = '';
        titulo.textContent = 'Nuevo Padre / Tutor';
        grupoNc?.classList.remove('d-none');
        lblPass.textContent = 'Contraseña (mín. 8 caracteres) *';
        hintPass?.classList.add('d-none');
        passInput.required = true;
        passInput.value = '';
        actInput.checked = true;
    }

    const modalEl = document.getElementById('modalFormPadre');
    if (modalEl && window.bootstrap) {
        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }
}

async function buscarAlumnoParaTutor() {
    const nc = (document.getElementById('padreNcontrolInicial')?.value || '').trim();
    const infoEl = document.getElementById('infoAlumnoPadreCrud');
    if (!nc) {
        if (infoEl) {
            infoEl.textContent = 'Ingresa un número de control para buscar.';
            infoEl.className = 'form-text small text-danger';
        }
        return;
    }

    try {
        const res = await fetch(`/api/alumnos/ncontrol/${encodeURIComponent(nc)}`);
        if (!res.ok) {
            if (infoEl) {
                infoEl.textContent = 'No se encontró un alumno con ese número de control.';
                infoEl.className = 'form-text small text-danger';
            }
            return;
        }
        const al = await res.json();
        const nombreAl = [al.nombre, al.apepat || al.primerApellido, al.apemat || al.segundoApellido].filter(Boolean).join(' ');
        const gradoAl = al.grado || al.semestre || '';
        if (infoEl) {
            infoEl.textContent = `Alumno encontrado: ${nombreAl}${al.grupo ? ' (' + gradoAl + '° ' + al.grupo + ')' : ''}`;
            infoEl.className = 'form-text small text-success fw-semibold';
        }
        const telInput = document.getElementById('padreTel');
        const nomInput = document.getElementById('padreNombre');
        const telTutor = al.teltutor || al.tutor?.telefono || al.tutor?.telefono1;
        const nomTutor = al.nombretutor || al.tutor?.nombre;
        if (telTutor && !telInput.value.trim()) {
            telInput.value = String(telTutor).replace(/\D/g, '').slice(-10);
        }
        if (nomTutor && !nomInput.value.trim()) {
            nomInput.value = String(nomTutor).trim().toUpperCase();
        }
    } catch (err) {
        console.error(err);
        if (infoEl) {
            infoEl.textContent = 'Error consultando el alumno.';
            infoEl.className = 'form-text small text-danger';
        }
    }
}

async function guardarPadreCrud(e) {
    e.preventDefault();
    const id = (document.getElementById('padreCrudId')?.value || '').trim();
    const telefono = (document.getElementById('padreTel')?.value || '').replace(/\D/g, '');
    const nombre = (document.getElementById('padreNombre')?.value || '').trim();
    const password = document.getElementById('padrePassword')?.value || '';
    const activo = Boolean(document.getElementById('padreActivo')?.checked);
    const ncontrol = (document.getElementById('padreNcontrolInicial')?.value || '').trim();

    if (telefono.length !== 10) {
        Swal.fire('Teléfono inválido', 'El teléfono debe tener exactamente 10 dígitos.', 'warning');
        return;
    }
    if (!id && password.length < 8) {
        Swal.fire('Contraseña inválida', 'La contraseña debe tener al menos 8 caracteres.', 'warning');
        return;
    }
    if (id && password && password.length < 8) {
        Swal.fire('Contraseña inválida', 'Si cambias la contraseña debe tener al menos 8 caracteres.', 'warning');
        return;
    }

    const url = id ? `/api/admin/padres/${encodeURIComponent(id)}` : '/api/admin/padres';
    const method = id ? 'PUT' : 'POST';
    const payload = id
        ? { telefono, nombre, activo, passwordNueva: password || null }
        : { telefono, nombre, password, activo, ncontrol: ncontrol || null };

    try {
        const res = await fetch(url, {
            method,
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            Swal.fire('No se pudo guardar', data.error || 'Verifica los datos ingresados.', 'error');
            return;
        }
        const modalEl = document.getElementById('modalFormPadre');
        if (modalEl && window.bootstrap) {
            bootstrap.Modal.getInstance(modalEl)?.hide();
        }
        Swal.fire('Guardado', id ? 'Cuenta actualizada correctamente.' : 'Cuenta creada correctamente.', 'success');
        cargarPadres();
    } catch (err) {
        console.error(err);
        Swal.fire('Error', 'Ocurrió un problema de conexión.', 'error');
    }
}

async function eliminarPadre(id, telefono) {
    const ok = await Swal.fire({
        title: `¿Eliminar cuenta ${telefono}?`,
        text: 'El padre o tutor perderá acceso al portal y sus vínculos registrados.',
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#dc3545',
        confirmButtonText: 'Sí, eliminar',
        cancelButtonText: 'Cancelar'
    });
    if (!ok.isConfirmed) return;

    const res = await fetch(`/api/admin/padres/${encodeURIComponent(id)}`, {
        method: 'DELETE'
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok) {
        Swal.fire('Eliminada', data.mensaje || 'Cuenta eliminada correctamente.', 'success');
        cargarPadres();
    } else {
        Swal.fire('Error', data.error || 'No se pudo eliminar la cuenta.', 'error');
    }
}
