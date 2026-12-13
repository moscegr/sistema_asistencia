let timerPadre = null;
let padresListaCache = [];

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
            const hijosHtml = (p.hijosNcontrol || []).map(h =>
                `<span class="badge bg-light text-dark border me-1 mb-1">${escP(h)}
                    <button type="button" class="btn-close ms-1" style="font-size:0.55rem;" onclick="desvincularHijo('${escP(p.id)}','${escP(h)}')" title="Desvincular"></button>
                </span>`
            ).join('') || '<span class="text-muted small">Sin hijos</span>';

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
                            <button class="btn btn-sm btn-outline-secondary rounded-pill" onclick="abrirModalFormPadre('${escP(p.id)}')" title="Editar cuenta">
                                <i class="bi bi-pencil-fill"></i>
                            </button>
                            <button class="btn btn-sm btn-outline-primary rounded-pill" onclick="vincularManual('${escP(p.id)}')" title="Vincular No. Control">
                                <i class="bi bi-person-plus"></i>
                            </button>
                            <button class="btn btn-sm btn-outline-warning text-dark rounded-pill" onclick="resetPassword('${escP(p.id)}','${escP(p.telefono)}')" title="Restablecer contraseña">
                                <i class="bi bi-key"></i>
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

async function resetPassword(id, telefono) {
    const { value: passwordNueva } = await Swal.fire({
        title: `Nueva contraseña para ${telefono}`,
        input: 'text',
        inputPlaceholder: 'Mínimo 8 caracteres',
        showCancelButton: true,
        confirmButtonColor: '#7b1b37'
    });
    if (!passwordNueva) return;
    const res = await fetch(`/api/admin/padres/${encodeURIComponent(id)}/reset-password`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ passwordNueva })
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok) {
        Swal.fire('Listo', data.mensaje || 'Contraseña restablecida.', 'success');
    } else {
        Swal.fire('Error', data.error || 'No se pudo actualizar.', 'error');
    }
}

async function vincularManual(id) {
    const { value: ncontrol } = await Swal.fire({
        title: 'Vincular alumno manualmente',
        input: 'text',
        inputPlaceholder: 'Número de Control',
        showCancelButton: true,
        confirmButtonColor: '#7b1b37'
    });
    if (!ncontrol) return;
    const res = await fetch(`/api/admin/padres/${encodeURIComponent(id)}/vincular`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ncontrol })
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok) {
        Swal.fire('Vinculado', 'Alumno agregado a la cuenta del tutor.', 'success');
        cargarPadres();
    } else {
        Swal.fire('Error', data.error || 'No se pudo vincular.', 'error');
    }
}

async function desvincularHijo(id, ncontrol) {
    const ok = await Swal.fire({
        title: `¿Desvincular a ${ncontrol}?`,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#7b1b37',
        confirmButtonText: 'Desvincular'
    });
    if (!ok.isConfirmed) return;
    const res = await fetch(`/api/admin/padres/${encodeURIComponent(id)}/vincular/${encodeURIComponent(ncontrol)}`, {
        method: 'DELETE'
    });
    if (res.ok) cargarPadres();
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
