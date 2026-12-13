let padrePerfil = null;
let hijoSeleccionado = null;
let expedienteActual = null;
let periodoBoletaIdx = 0;

function esc(str) {
    return String(str ?? '').replace(/[&<>"']/g, c => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
}

function colorSemaforoCss(sem) {
    const s = String(sem || 'Verde').toUpperCase();
    if (s === 'ROJO') return '#dc3545';
    if (s === 'AMARILLO') return '#ffc107';
    return '#198754';
}

document.addEventListener('DOMContentLoaded', () => {
    cargarPerfilPadre();

    document.getElementById('formVincularHijo')?.addEventListener('submit', async (e) => {
        e.preventDefault();
        const ncontrol = (document.getElementById('vincNcontrol')?.value || '').trim().toUpperCase();
        const curp = (document.getElementById('vincCurp')?.value || '').trim().toUpperCase();
        try {
            const res = await fetch('/api/padre/hijos/vincular', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ ncontrol, curp })
            });
            const data = await res.json().catch(() => ({}));
            if (!res.ok) throw new Error(data.error || 'No se pudo vincular el alumno.');
            bootstrap.Modal.getInstance(document.getElementById('modalVincularHijo'))?.hide();
            document.getElementById('formVincularHijo').reset();
            await Swal.fire('Vinculado', 'Alumno agregado a tu portal.', 'success');
            await cargarPerfilPadre(ncontrol);
        } catch (err) {
            Swal.fire('Error', err.message, 'error');
        }
    });

    document.getElementById('formCambiarPwd')?.addEventListener('submit', async (e) => {
        e.preventDefault();
        const passwordActual = document.getElementById('pwdActual')?.value || '';
        const passwordNueva = document.getElementById('pwdNueva')?.value || '';
        try {
            const res = await fetch('/api/padre/cambiar-password', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ passwordActual, passwordNueva })
            });
            const data = await res.json().catch(() => ({}));
            if (!res.ok) throw new Error(data.error || 'No se pudo actualizar la contraseña.');
            bootstrap.Modal.getInstance(document.getElementById('modalCambiarPwd'))?.hide();
            document.getElementById('formCambiarPwd').reset();
            Swal.fire('Actualizada', 'Tu contraseña ha sido actualizada.', 'success');
        } catch (err) {
            Swal.fire('Error', err.message, 'error');
        }
    });
});

async function cargarPerfilPadre(seleccionarNcontrol = null) {
    try {
        const res = await fetch('/api/padre/me');
        if (!res.ok) throw new Error('No se pudo cargar tu sesión.');
        padrePerfil = await res.json();

        document.getElementById('lblPadreNombre').innerText = padrePerfil.nombre || 'Padre / Tutor';
        document.getElementById('lblPadreTelefono').innerText = `Cuenta: ${padrePerfil.telefono || ''}`;

        const cont = document.getElementById('contenedorHijos');
        const hijos = padrePerfil.hijos || [];
        if (hijos.length === 0) {
            cont.innerHTML = `<div class="col-12"><div class="alert alert-info mb-0">No tienes hijos vinculados todavía. Usa el botón <b>Vincular hijo</b>.</div></div>`;
            document.getElementById('panelExpedienteHijo').classList.add('d-none');
            return;
        }

        const target = seleccionarNcontrol || hijoSeleccionado || hijos[0].ncontrol;
        cont.innerHTML = hijos.map(h => {
            const activo = h.ncontrol === target;
            const alertaHtml = (h.materiasReprobadas || 0) > 0
                ? `<span class="badge bg-danger">${h.materiasReprobadas} mat. en riesgo</span>`
                : `<span class="badge bg-success-subtle text-success border">Al corriente</span>`;
            return `
                <div class="col-12 col-md-6 col-lg-4">
                    <div class="card hijo-card p-3 shadow-sm ${activo ? 'active' : ''}" data-nc="${esc(h.ncontrol)}">
                        <div class="d-flex align-items-center gap-3 min-w-0">
                            <img src="${esc(h.fotoUrl)}" onerror="this.src='/img/default_avatar.png'"
                                 class="rounded-circle border flex-shrink-0" style="width: 50px; height: 50px; object-fit: cover;">
                            <div class="min-w-0 flex-grow-1">
                                <div class="fw-bold text-guinda lh-sm text-break">${esc(h.nombreCompleto)}</div>
                                <div class="small text-muted text-truncate mt-1">${esc(h.ncontrol)} · ${esc(h.grado || '')}° ${esc(h.grupo || '')}</div>
                                <div class="d-flex flex-wrap align-items-center gap-1 mt-1">
                                    <span class="badge bg-light text-dark border">Prom: ${h.promedio ?? 'N/D'}</span>
                                    ${alertaHtml}
                                </div>
                            </div>
                        </div>
                    </div>
                </div>`;
        }).join('');

        cont.querySelectorAll('.hijo-card').forEach(card => {
            card.addEventListener('click', () => seleccionarHijo(card.getAttribute('data-nc')));
        });

        await seleccionarHijo(target);
    } catch (err) {
        Swal.fire('Error', err.message, 'error');
    }
}

async function seleccionarHijo(ncontrol) {
    hijoSeleccionado = ncontrol;
    document.querySelectorAll('.hijo-card').forEach(c => {
        c.classList.toggle('active', c.getAttribute('data-nc') === ncontrol);
    });

    try {
        const res = await fetch(`/api/padre/hijos/${encodeURIComponent(ncontrol)}/expediente`);
        if (!res.ok) throw new Error('No fue posible consultar el expediente.');
        expedienteActual = await res.json();
        periodoBoletaIdx = 0;
        renderizarExpedienteHijo();
    } catch (err) {
        Swal.fire('Error', err.message, 'error');
    }
}

function renderizarExpedienteHijo() {
    if (!expedienteActual) return;
    const al = expedienteActual.alumno || {};
    document.getElementById('panelExpedienteHijo').classList.remove('d-none');

    document.getElementById('hijoFoto').src = al.fotoUrl || '/img/default_avatar.png';
    document.getElementById('hijoNombre').innerText = al.nombreCompleto || al.ncontrol || '---';
    document.getElementById('hijoControl').innerText = `No. Control: ${al.ncontrol || '---'}`;
    document.getElementById('hijoGrupo').innerText = `${al.grado || ''}° "${al.grupo || ''}" · ${al.turno || ''}`;
    document.getElementById('hijoEspecialidad').innerText = al.especialidad || 'N/A';

    const semEl = document.getElementById('hijoSemaforo');
    semEl.innerText = `Semáforo: ${(al.colorSemaforo || 'Verde').toUpperCase()}`;
    semEl.style.backgroundColor = colorSemaforoCss(al.colorSemaforo);
    semEl.className = 'badge text-white';

    renderizarTabBoleta();
    renderizarTabAsistencias();
    renderizarTabSeguimiento();
    renderizarTabCalendario();
}

function renderizarTabBoleta() {
    const cont = document.getElementById('contenidoBoletaPadre');
    const btnTop = document.getElementById('btnDescargarBoletaTop');
    const boletas = expedienteActual.boletas || [];

    if (boletas.length === 0) {
        btnTop?.classList.add('d-none');
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-journal-x fs-1 d-block mb-2"></i>
            Aún no hay boletas de calificaciones cargadas desde SISEEMS para este alumno.
        </div>`;
        return;
    }

    const b = boletas[periodoBoletaIdx] || boletas[0];
    const urlPdf = `/api/padre/hijos/${encodeURIComponent(b.noControl)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;
    if (btnTop) {
        btnTop.classList.remove('d-none');
        btnTop.onclick = () => window.open(urlPdf, '_blank');
    }

    const opts = boletas.map((item, i) =>
        `<option value="${i}" ${i === periodoBoletaIdx ? 'selected' : ''}>${esc(item.periodo)} — ${esc(item.semestre || '')}° ${esc(item.grupo || '')}</option>`
    ).join('');

    const badgeCalif = (val) => {
        if (val === null || val === undefined || String(val).trim() === '') return '<span class="text-muted">—</span>';
        const s = String(val).trim();
        const num = parseFloat(s.replace(',', '.'));
        if (!isNaN(num) && num < 6) return `<span class="badge bg-danger-subtle text-danger fw-bold">${esc(s)}</span>`;
        if (s.toUpperCase() === 'NA' || s.toUpperCase() === 'NP') return `<span class="badge bg-danger text-white">${esc(s)}</span>`;
        return `<span class="fw-semibold">${esc(s)}</span>`;
    };

    const filas = (b.materias || []).map(m => `
        <tr class="${m.esModuloPadre ? 'table-secondary fw-semibold' : ''}">
            <td class="text-start">
                <div class="fw-semibold small">${esc(m.nombreAsignatura)}</div>
                ${m.nombreDocente ? `<div class="text-muted" style="font-size:0.74rem;">Docente: ${esc(m.nombreDocente)}</div>` : ''}
            </td>
            <td>${badgeCalif(m.parcial1)}</td>
            <td>${badgeCalif(m.parcial2)}</td>
            <td>${badgeCalif(m.parcial3)}</td>
            <td class="small text-muted">${esc(m.asistencia1 || '—')} / ${esc(m.asistencia2 || '—')} / ${esc(m.asistencia3 || '—')}</td>
            <td>${badgeCalif(m.calificacionFinal)}</td>
            <td><span class="badge ${m.tipoAcreditacion === 'NA' || m.tipoAcreditacion === 'NP' ? 'bg-danger' : 'bg-light text-dark border'}">${esc(m.tipoAcreditacion || '—')}</span></td>
        </tr>`).join('');

    cont.innerHTML = `
        <div class="row g-2 align-items-center mb-3">
            <div class="col-12 col-md-5">
                <select id="selPeriodoPadre" class="form-select form-select-sm">${opts}</select>
            </div>
            <div class="col-12 col-md-7 d-flex flex-wrap justify-content-md-end align-items-center gap-2">
                <span class="badge bg-light text-dark border py-2 px-3">Promedio: <b>${b.promedioGeneral ?? 'N/D'}</b></span>
                <span class="badge ${b.materiasReprobadas > 0 ? 'bg-danger' : 'bg-success'} py-2 px-3">
                    ${b.materiasReprobadas > 0 ? `${b.materiasReprobadas} materia(s) con alerta` : 'Sin materias reprobadas'}
                </span>
                <a href="${esc(urlPdf)}" target="_blank" class="btn btn-sm btn-danger rounded-pill px-3 w-100 w-md-auto">
                    <i class="bi bi-file-earmark-pdf-fill me-1"></i>Descargar Boleta PDF
                </a>
            </div>
        </div>
        <div class="table-responsive">
            <table class="table table-hover align-middle text-center mb-2">
                <thead class="table-light small">
                    <tr>
                        <th class="text-start">Asignatura / Módulo</th>
                        <th>1er P.</th>
                        <th>2do P.</th>
                        <th>3er P.</th>
                        <th>Asist. (1/2/3)</th>
                        <th>Final</th>
                        <th>Estatus</th>
                    </tr>
                </thead>
                <tbody>${filas}</tbody>
            </table>
        </div>
        <div class="small text-muted text-end">Corte informativo SISEEMS: ${esc(b.fechaCorte || 'Vigente')}</div>`;

    document.getElementById('selPeriodoPadre')?.addEventListener('change', (e) => {
        periodoBoletaIdx = Number(e.target.value) || 0;
        renderizarTabBoleta();
    });
}

function renderizarTabAsistencias() {
    const cont = document.getElementById('contenidoAsistenciasPadre');
    const regs = expedienteActual.registrosDiarios || [];
    if (regs.length === 0) {
        cont.innerHTML = '<p class="text-muted text-center py-4 mb-0">Sin registros de asistencia al plantel.</p>';
        return;
    }
    const filas = regs.map(r => `
        <tr>
            <td class="fw-semibold">${esc(r.fecha)}</td>
            <td>${esc(r.hora_entrada || '—')}</td>
            <td>${esc(r.hora_salida || '—')}</td>
            <td><span class="badge bg-light text-dark border">${esc(r.estatus_actual || 'REGISTRADO')}</span></td>
        </tr>`).join('');
    cont.innerHTML = `
        <h6 class="fw-bold text-guinda mb-3">Últimos registros de entrada y salida</h6>
        <div class="table-responsive">
            <table class="table table-sm table-hover align-middle text-center mb-0">
                <thead class="table-light small"><tr><th>Fecha</th><th>Entrada</th><th>Salida</th><th>Estatus</th></tr></thead>
                <tbody>${filas}</tbody>
            </table>
        </div>`;
}

function renderizarTabSeguimiento() {
    const cont = document.getElementById('contenidoSeguimientoPadre');
    const pases = expedienteActual.pases || [];
    const just = expedienteActual.justificantes || [];
    const inc = expedienteActual.incidencias || [];

    const renderList = (items, emptyMsg, fmt) => {
        if (!items.length) return `<p class="text-muted small mb-0">${emptyMsg}</p>`;
        return `<ul class="list-group list-group-flush">${items.map(i => `<li class="list-group-item px-0 small">${fmt(i)}</li>`).join('')}</ul>`;
    };

    cont.innerHTML = `
        <div class="row g-3">
            <div class="col-md-4">
                <h6 class="fw-bold text-primary"><i class="bi bi-box-arrow-right me-1"></i>Pases de Salida (${pases.length})</h6>
                ${renderList(pases, 'Sin pases de salida.', p => `<b>${esc(p.fecha || '')}</b> · Folio ${esc(p.folio_pase || 'S/F')}<br><span class="text-muted">${esc(p.motivo || 'Salida')}</span>`)}
            </div>
            <div class="col-md-4">
                <h6 class="fw-bold text-warning"><i class="bi bi-file-medical me-1"></i>Justificantes (${just.length})</h6>
                ${renderList(just, 'Sin justificantes.', j => `<b>Folio ${esc(j.folio_justificante || 'S/F')}</b> · ${esc(j.fecha_expedicion || j.fecha_inicio || '')}<br><span class="text-muted">${esc(j.motivo_detalle || 'Justificante')}</span>`)}
            </div>
            <div class="col-md-4">
                <h6 class="fw-bold text-danger"><i class="bi bi-exclamation-triangle me-1"></i>Incidencias (${inc.length})</h6>
                ${renderList(inc, 'Sin incidencias registradas.', i => {
                    const faltas = Array.isArray(i.faltas_checklist) ? i.faltas_checklist.join(', ') : (i.faltas_checklist || '');
                    return `<b>Folio ${esc(i.folio_incidencia || 'S/F')}</b><br><span class="text-muted">${esc(faltas || i.descripcion_detallada || 'Reporte')}</span>`;
                })}
            </div>
        </div>`;
}

function renderizarTabCalendario() {
    const cont = document.getElementById('contenidoCalendarioPadre');
    const eventos = expedienteActual.eventosCalendario || [];
    if (!eventos.length) {
        cont.innerHTML = '<p class="text-muted text-center py-4 mb-0">No hay eventos próximos en el calendario escolar.</p>';
        return;
    }
    cont.innerHTML = `
        <h6 class="fw-bold text-guinda mb-3">Calendario del Plantel</h6>
        <div class="list-group list-group-flush">
            ${eventos.map(ev => `
                <div class="list-group-item px-0">
                    <div class="d-flex justify-content-between align-items-center">
                        <span class="fw-bold">${esc(ev.title || 'Evento')}</span>
                        <span class="badge bg-light text-dark border">${esc(ev.start || '')}</span>
                    </div>
                    ${ev.descripcion ? `<div class="small text-muted mt-1">${esc(ev.descripcion)}</div>` : ''}
                </div>`).join('')}
        </div>`;
}
