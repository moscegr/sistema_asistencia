let timerPadre = null;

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
});

async function cargarPadres() {
    const q = (document.getElementById('buscarPadre')?.value || '').trim();
    const url = q ? `/api/admin/padres?q=${encodeURIComponent(q)}` : '/api/admin/padres';
    try {
        const res = await fetch(url);
        if (!res.ok) throw new Error('Error cargando padres');
        const lista = await res.json();
        document.getElementById('cntPadres').innerText = lista.length;

        const tbody = document.getElementById('tbodyPadres');
        if (!lista.length) {
            tbody.innerHTML = '<tr><td colspan="6" class="py-4 text-muted small">No hay cuentas de padres registradas.</td></tr>';
            return;
        }

        tbody.innerHTML = lista.map(p => {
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
                            <button class="btn btn-sm btn-outline-primary rounded-pill" onclick="vincularManual('${escP(p.id)}')" title="Vincular No. Control">
                                <i class="bi bi-person-plus"></i>
                            </button>
                            <button class="btn btn-sm btn-outline-warning text-dark rounded-pill" onclick="resetPassword('${escP(p.id)}','${escP(p.telefono)}')" title="Restablecer contraseña">
                                <i class="bi bi-key"></i>
                            </button>
                            <button class="btn btn-sm ${p.activo ? 'btn-outline-danger' : 'btn-outline-success'} rounded-pill" onclick="toggleEstatus('${escP(p.id)}', ${!p.activo})">
                                ${p.activo ? 'Desactivar' : 'Activar'}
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
