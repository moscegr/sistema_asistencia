let padrePerfil = null;
let hijoSeleccionado = null;
let expedienteActual = null;
let periodoBoletaIdx = 0;
let offsetSemanaPadre = 0;

function esc(str) {
    return window.FormatosOficiales
        ? window.FormatosOficiales.esc(str)
        : String(str ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function colorSemaforoCss(sem) {
    const s = String(sem || 'Verde').toUpperCase();
    if (s === 'ROJO') return '#dc3545';
    if (s === 'AMARILLO') return '#ffc107';
    return '#198754';
}

function activarTabPadre(targetSelector) {
    const btn = document.querySelector(`#tabsPadreExpediente button[data-bs-target="${targetSelector}"]`);
    if (btn && typeof bootstrap !== 'undefined') {
        bootstrap.Tab.getOrCreateInstance(btn).show();
        btn.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    }
}
window.activarTabPadre = activarTabPadre;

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
                <div class="col-12 col-sm-6 col-lg-4">
                    <div class="card hijo-card p-2 p-sm-3 shadow-sm ${activo ? 'active' : ''}" data-nc="${esc(h.ncontrol)}">
                        <div class="d-flex align-items-center gap-2 gap-sm-3 min-w-0">
                            <img src="${esc(h.fotoUrl)}" onerror="this.src='/img/default_avatar.png'"
                                 class="rounded-circle border flex-shrink-0" style="width: 48px; height: 48px; object-fit: cover;">
                            <div class="min-w-0 flex-grow-1">
                                <div class="fw-bold text-guinda lh-sm text-break small">${esc(h.nombreCompleto)}</div>
                                <div class="text-muted text-truncate mt-1" style="font-size: 0.78rem;">${esc(h.ncontrol)} · ${esc(h.grado || '')}° ${esc(h.grupo || '')}</div>
                                <div class="d-flex flex-wrap align-items-center gap-1 mt-1">
                                    <span class="badge bg-light text-dark border">Prom: ${esc(h.promedio ?? 'N/D')}</span>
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
        offsetSemanaPadre = 0;
        renderizarExpedienteHijo();
    } catch (err) {
        Swal.fire('Error', err.message, 'error');
    }
}

function renderizarQrAlumno(textoQr, ncontrol) {
    const cont = document.getElementById('hijoQrContainer');
    const cap = document.getElementById('hijoQrCaption');
    if (cap) cap.innerText = ncontrol || '---';
    if (!cont) return;

    cont.innerHTML = '';
    const raw = String(textoQr || ncontrol || '')
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/[^\x20-\x7E]/g, '')
        .trim() || String(ncontrol || '0000');

    if (typeof QRCode === 'undefined') {
        cont.innerHTML = '<small class="text-muted">QR no disponible</small>';
        return;
    }

    try {
        new QRCode(cont, {
            text: raw,
            width: 132,
            height: 132,
            colorDark: '#000000',
            colorLight: '#ffffff',
            correctLevel: QRCode.CorrectLevel.L
        });
    } catch (e) {
        cont.innerHTML = '';
        new QRCode(cont, {
            text: String(ncontrol || '0000'),
            width: 132,
            height: 132,
            colorDark: '#000000',
            colorLight: '#ffffff',
            correctLevel: QRCode.CorrectLevel.L
        });
    }
}

function renderizarExpedienteHijo() {
    if (!expedienteActual) return;
    const al = expedienteActual.alumno || {};
    const pases = expedienteActual.pasesSalida || [];
    const justs = expedienteActual.justificantes || [];
    const incs = expedienteActual.incidencias || [];

    document.getElementById('panelExpedienteHijo').classList.remove('d-none');

    // Panel guinda izquierdo (estilo Expediente Digital)
    document.getElementById('hijoFoto').src = al.fotoUrl || '/img/default_avatar.png';
    document.getElementById('hijoNombre').innerText = al.nombreCompleto || al.ncontrol || '---';
    document.getElementById('hijoControl').innerText = al.ncontrol || '---';
    document.getElementById('hijoGrupo').innerText = `${al.grado || ''}° "${al.grupo || ''}" · ${al.turno || 'Matutino'}`;
    document.getElementById('hijoEspecialidad').innerText = al.especialidad || 'SIN ESPECIALIDAD';
    document.getElementById('hijoCurp').innerText = al.curp || 'N/D';
    document.getElementById('hijoTutorNombre').innerText = al.nombreTutor || (padrePerfil && padrePerfil.nombre) || 'No registrado';
    document.getElementById('hijoTutorTel').innerText = al.teltutor || (padrePerfil && padrePerfil.telefono) || 'No registrado';

    const sem = String(al.colorSemaforo || 'Verde').toUpperCase();
    const semEl = document.getElementById('hijoSemaforo');
    semEl.innerText = sem;
    semEl.style.backgroundColor = colorSemaforoCss(sem);
    semEl.className = sem === 'AMARILLO' ? 'badge text-dark fw-bold px-2 py-1' : 'badge text-white fw-bold px-2 py-1';

    const cajaMed = document.getElementById('hijoCajaMedica');
    const pads = Array.isArray(al.padecimientos) ? al.padecimientos : [];
    if (pads.length > 0) {
        const nombres = pads.map(p => p.condicion || p.nombre || p.padecimiento || p.descripcion || 'Condición registrada').filter(Boolean);
        cajaMed.innerHTML = `<div class="fw-bold text-warning mb-1"><i class="bi bi-heart-pulse-fill me-1"></i>Condiciones registradas:</div>
            <div class="small text-white">${esc(nombres.join(', '))}</div>`;
    } else {
        cajaMed.innerHTML = `<i class="bi bi-check-circle-fill text-success me-1"></i>Sin condiciones médicas graves`;
    }

    renderizarQrAlumno(al.qrTexto || al.ncontrol, al.ncontrol);

    // 3 KPIs clicables
    document.getElementById('kpiPadrePases').innerText = pases.length;
    document.getElementById('kpiPadreJustificantes').innerText = justs.length;
    document.getElementById('kpiPadreIncidencias').innerText = incs.length;

    // Render de las 6 pestañas
    renderizarTabBoleta();
    renderizarTabAsistencias();
    renderizarTabPases();
    renderizarTabJustificantes();
    renderizarTabIncidencias();
    renderizarTabCalendario();
}

function renderizarTabBoleta() {
    const cont = document.getElementById('contenidoBoletaPadre');
    const boletas = expedienteActual.boletas || [];

    if (boletas.length === 0) {
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-journal-x fs-1 d-block mb-2"></i>
            Aún no hay boletas de calificaciones cargadas desde SISEEMS para este alumno.
        </div>`;
        return;
    }

    const b = boletas[periodoBoletaIdx] || boletas[0];
    const ncRuta = hijoSeleccionado || b.noControl;
    const urlPdf = `/api/padre/hijos/${encodeURIComponent(ncRuta)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;
    const urlPdfInline = `${urlPdf}&inline=true`;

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

    const materias = b.materias || [];

    const filasDesktop = materias.map(m => `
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

    const cardsMobile = materias.map(m => `
        <div class="materia-mobile-card ${m.esModuloPadre ? 'bg-light' : ''}">
            <div class="d-flex justify-content-between align-items-start gap-2 mb-2">
                <div class="min-w-0">
                    <div class="fw-bold text-dark small lh-sm">${esc(m.nombreAsignatura)}</div>
                    ${m.nombreDocente ? `<div class="text-muted mt-1" style="font-size:0.73rem;"><i class="bi bi-person me-1"></i>${esc(m.nombreDocente)}</div>` : ''}
                </div>
                <span class="badge flex-shrink-0 ${m.tipoAcreditacion === 'NA' || m.tipoAcreditacion === 'NP' ? 'bg-danger' : 'bg-light text-dark border'}">${esc(m.tipoAcreditacion || '—')}</span>
            </div>
            <div class="materia-chip-grid">
                <div class="materia-chip">
                    <span class="chip-lbl">1er Parcial</span>
                    <span class="chip-val">${badgeCalif(m.parcial1)}</span>
                </div>
                <div class="materia-chip">
                    <span class="chip-lbl">2do Parcial</span>
                    <span class="chip-val">${badgeCalif(m.parcial2)}</span>
                </div>
                <div class="materia-chip">
                    <span class="chip-lbl">3er Parcial</span>
                    <span class="chip-val">${badgeCalif(m.parcial3)}</span>
                </div>
                <div class="materia-chip" style="grid-column: span 2;">
                    <span class="chip-lbl">Asistencias (1/2/3)</span>
                    <span class="chip-val small text-muted">${esc(m.asistencia1 || '—')} / ${esc(m.asistencia2 || '—')} / ${esc(m.asistencia3 || '—')}</span>
                </div>
                <div class="materia-chip bg-white border-guinda">
                    <span class="chip-lbl">Final</span>
                    <span class="chip-val">${badgeCalif(m.calificacionFinal)}</span>
                </div>
            </div>
        </div>`).join('');

    cont.innerHTML = `
        <div class="row g-2 align-items-center mb-3">
            <div class="col-12 col-md-5">
                <select id="selPeriodoPadre" class="form-select form-select-sm fw-semibold">${opts}</select>
            </div>
            <div class="col-12 col-md-7 d-flex flex-wrap justify-content-md-end align-items-center gap-2">
                <span class="badge bg-light text-dark border py-2 px-3">Promedio: <b>${esc(b.promedioGeneral ?? 'N/D')}</b></span>
                <span class="badge ${b.materiasReprobadas > 0 ? 'bg-danger' : 'bg-success'} py-2 px-3">
                    ${b.materiasReprobadas > 0 ? `${b.materiasReprobadas} materia(s) con alerta` : 'Sin materias reprobadas'}
                </span>
                <a href="${esc(urlPdfInline)}" target="_blank" class="btn btn-sm btn-outline-primary rounded-pill px-3 btn-mobile-full">
                    <i class="bi bi-printer-fill me-1"></i>Ver / Imprimir
                </a>
                <a href="${esc(urlPdf)}" target="_blank" class="btn btn-sm btn-danger rounded-pill px-3 btn-mobile-full">
                    <i class="bi bi-file-earmark-pdf-fill me-1"></i>Descargar Boleta PDF
                </a>
            </div>
        </div>

        <!-- Tabla Desktop -->
        <div class="table-responsive d-none d-md-block">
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
                <tbody>${filasDesktop}</tbody>
            </table>
        </div>

        <!-- Tarjetas Smartphone -->
        <div class="d-md-none d-flex flex-column gap-2 mb-2">
            ${cardsMobile}
        </div>

        <div class="small text-muted text-end">Corte informativo SISEEMS: ${esc(b.fechaCorte || 'Vigente')}</div>`;

    document.getElementById('selPeriodoPadre')?.addEventListener('change', (e) => {
        periodoBoletaIdx = Number(e.target.value) || 0;
        renderizarTabBoleta();
    });
}

function cambiarSemanaPadre(delta) {
    offsetSemanaPadre = delta === 0 ? 0 : offsetSemanaPadre + delta;
    renderizarTabAsistencias();
}
window.cambiarSemanaPadre = cambiarSemanaPadre;

function justificanteCubreFecha(j, fechaIso) {
    if (!j || !fechaIso) return false;
    const campo = String(j.inasistencia_dia || j.fecha || '').toLowerCase();
    if (campo.includes(fechaIso)) return true;
    const partes = fechaIso.split('-');
    if (partes.length === 3 && campo.includes(`${partes[2]}/${partes[1]}/${partes[0]}`)) return true;
    if (j.fecha_inicio && j.fecha_fin) {
        return fechaIso >= String(j.fecha_inicio).slice(0, 10) && fechaIso <= String(j.fecha_fin).slice(0, 10);
    }
    return false;
}

function renderizarTabAsistencias() {
    const cont = document.getElementById('contenidoAsistenciasPadre');
    if (!cont || !expedienteActual) return;

    const hoy = new Date();
    const pad = n => String(n).padStart(2, '0');
    const hoyStr = `${hoy.getFullYear()}-${pad(hoy.getMonth() + 1)}-${pad(hoy.getDate())}`;

    const diaSemana = hoy.getDay();
    const distALunes = (diaSemana === 0 ? -6 : 1 - diaSemana) + (offsetSemanaPadre * 7);
    const lunes = new Date(hoy);
    lunes.setDate(hoy.getDate() + distALunes);
    lunes.setHours(0, 0, 0, 0);

    const nombresDias = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes'];
    const mesesNombres = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'];

    const diasSemana = [];
    for (let i = 0; i < 5; i++) {
        const d = new Date(lunes);
        d.setDate(lunes.getDate() + i);
        diasSemana.push({
            diaNombre: nombresDias[i],
            fechaStr: `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`,
            diaTexto: `${d.getDate()} de ${mesesNombres[d.getMonth()]} de ${d.getFullYear()}`,
            objDate: d
        });
    }

    const primerDia = diasSemana[0];
    const ultimoDia = diasSemana[4];
    const rangoTexto = `Semana del ${primerDia.diaNombre} ${primerDia.objDate.getDate()} al ${ultimoDia.diaNombre} ${ultimoDia.diaTexto}`;

    const registros = expedienteActual.registrosDiarios || [];
    const justificantes = expedienteActual.justificantes || [];

    let asistenciasCnt = 0;
    let faltasCnt = 0;
    let omisionesCnt = 0;
    let justificadosCnt = 0;
    let htmlDias = '';

    diasSemana.forEach(d => {
        const fecha = d.fechaStr;
        const esHoy = (fecha === hoyStr);
        const esFuturo = (fecha > hoyStr);
        const reg = registros.find(r => r.fecha === fecha);
        const justIdx = justificantes.findIndex(j => justificanteCubreFecha(j, fecha));
        const just = justIdx >= 0 ? justificantes[justIdx] : null;

        let claseTarjeta = '';
        let badgeHtml = '';
        let detalleHtml = '';

        if (esFuturo) {
            claseTarjeta = 'tarjeta-dia-futuro';
            badgeHtml = `<span class="badge bg-secondary px-2 py-1"><i class="bi bi-clock me-1"></i>POR TRANSCURRIR</span>`;
            detalleHtml = `<span class="text-muted"><i class="bi bi-info-circle me-1"></i>Jornada escolar aún no transcurrida.</span>`;
        } else if (reg && reg.hora_entrada && String(reg.hora_entrada).trim() !== '') {
            const tieneSalida = !!((reg.hora_salida && String(reg.hora_salida).trim() !== '') || reg.estatus_actual === 'FUERA');
            if (tieneSalida) {
                asistenciasCnt++;
                claseTarjeta = 'tarjeta-dia-asistio';
                badgeHtml = `<span class="badge bg-success px-2 py-1"><i class="bi bi-check-circle-fill me-1"></i>ASISTIÓ</span>`;
                detalleHtml = `<div class="d-flex flex-wrap gap-3 align-items-center">
                    <span><i class="bi bi-box-arrow-in-right text-success me-1"></i>Entrada: <b>${esc(reg.hora_entrada)}</b></span>
                    <span><i class="bi bi-box-arrow-right text-primary me-1"></i>Salida: <b>${esc(reg.hora_salida || 'Registrada')}</b></span>
                </div>`;
            } else if (esHoy) {
                claseTarjeta = 'tarjeta-dia-asistio';
                badgeHtml = `<span class="badge bg-primary px-2 py-1"><i class="bi bi-geo-alt-fill me-1"></i>EN PLANTEL</span>`;
                detalleHtml = `<div class="d-flex flex-wrap gap-2 align-items-center">
                    <span><i class="bi bi-box-arrow-in-right text-success me-1"></i>Entrada: <b>${esc(reg.hora_entrada)}</b></span>
                    <span class="text-muted"><i class="bi bi-hourglass-split me-1"></i>Salida pendiente de registrar</span>
                </div>`;
            } else {
                omisionesCnt++;
                claseTarjeta = 'tarjeta-dia-omision';
                badgeHtml = `<span class="badge bg-warning text-dark px-2 py-1"><i class="bi bi-exclamation-triangle-fill me-1"></i>SIN SALIDA</span>`;
                detalleHtml = `<div class="d-flex flex-wrap justify-content-between align-items-center gap-2">
                    <span><i class="bi bi-box-arrow-in-right text-success me-1"></i>Entrada: <b>${esc(reg.hora_entrada)}</b> · <span class="text-danger">Sin checada de salida</span></span>
                    <span class="badge bg-danger-subtle text-danger border border-danger">Omisión de Salida</span>
                </div>`;
            }
        } else if (just) {
            justificadosCnt++;
            claseTarjeta = 'tarjeta-dia-justificado';
            badgeHtml = `<span class="badge bg-info text-dark px-2 py-1"><i class="bi bi-file-medical-fill me-1"></i>JUSTIFICADO</span>`;
            detalleHtml = `<div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
                <div>
                    <span class="text-dark"><i class="bi bi-shield-check text-info me-1"></i>${esc(just.motivo_detalle || just.motivo || 'Motivo oficial')}</span>
                    <span class="badge bg-light text-dark border ms-1">Folio: ${esc(just.folio_justificante || 'S/F')}</span>
                </div>
                <button class="btn btn-sm btn-outline-info text-dark rounded-pill px-3" onclick="verDocumentoJustificantePadre(${justIdx})">
                    <i class="bi bi-eye-fill me-1"></i>Ver Justificante
                </button>
            </div>`;
        } else if (esHoy) {
            claseTarjeta = 'tarjeta-dia-falto';
            badgeHtml = `<span class="badge bg-secondary px-2 py-1"><i class="bi bi-dash-circle me-1"></i>SIN ENTRADA HOY</span>`;
            detalleHtml = `<span class="text-muted"><i class="bi bi-clock-history me-1"></i>No ha registrado entrada en el plantel el día de hoy.</span>`;
        } else {
            faltasCnt++;
            claseTarjeta = 'tarjeta-dia-falto';
            badgeHtml = `<span class="badge bg-danger px-2 py-1"><i class="bi bi-x-circle-fill me-1"></i>FALTÓ</span>`;
            detalleHtml = `<div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
                <span class="text-danger"><i class="bi bi-person-x-fill me-1"></i>Inasistencia no justificada en día hábil.</span>
                <span class="badge bg-light text-danger border border-danger">1 Inasistencia</span>
            </div>`;
        }

        htmlDias += `
            <div class="p-3 shadow-sm tarjeta-dia-semana ${claseTarjeta}">
                <div class="d-flex justify-content-between align-items-center mb-2 flex-wrap gap-2 border-bottom pb-2">
                    <div>
                        <span class="fw-bold text-dark me-1">${d.diaNombre}</span>
                        <span class="text-muted small">${d.diaTexto}</span>
                        ${esHoy ? '<span class="badge bg-primary-subtle text-primary border border-primary ms-1">Hoy</span>' : ''}
                    </div>
                    <div>${badgeHtml}</div>
                </div>
                <div class="small">${detalleHtml}</div>
            </div>`;
    });

    cont.innerHTML = `
        <div class="d-flex flex-column flex-sm-row justify-content-between align-items-sm-center gap-2 mb-3">
            <div>
                <h6 class="fw-bold text-guinda mb-0"><i class="bi bi-calendar2-week me-1"></i>Asistencia Semanal (Lunes a Viernes)</h6>
                <small class="text-muted" id="rangoSemanaTextoPadre">${esc(rangoTexto)}</small>
            </div>
            <div class="btn-group btn-group-sm" role="group">
                <button type="button" class="btn btn-outline-secondary" onclick="cambiarSemanaPadre(-1)">
                    <i class="bi bi-chevron-left"></i> Anterior
                </button>
                <button type="button" class="btn btn-outline-primary fw-semibold" onclick="cambiarSemanaPadre(0)">Hoy</button>
                <button type="button" class="btn btn-outline-secondary" onclick="cambiarSemanaPadre(1)">
                    Siguiente <i class="bi bi-chevron-right"></i>
                </button>
            </div>
        </div>

        <div class="row g-2 mb-3 text-center">
            <div class="col-6 col-md-3">
                <div class="p-2 rounded bg-success-subtle border border-success-subtle">
                    <div class="fw-bold text-success fs-5 lh-1">${asistenciasCnt}</div>
                    <small class="text-success fw-semibold" style="font-size:0.75rem;">Asistencias</small>
                </div>
            </div>
            <div class="col-6 col-md-3">
                <div class="p-2 rounded bg-danger-subtle border border-danger-subtle">
                    <div class="fw-bold text-danger fs-5 lh-1">${faltasCnt}</div>
                    <small class="text-danger fw-semibold" style="font-size:0.75rem;">Faltas</small>
                </div>
            </div>
            <div class="col-6 col-md-3">
                <div class="p-2 rounded bg-warning-subtle border border-warning-subtle">
                    <div class="fw-bold text-warning-emphasis fs-5 lh-1">${omisionesCnt}</div>
                    <small class="text-warning-emphasis fw-semibold" style="font-size:0.75rem;">Omisiones Salida</small>
                </div>
            </div>
            <div class="col-6 col-md-3">
                <div class="p-2 rounded bg-info-subtle border border-info-subtle">
                    <div class="fw-bold text-info-emphasis fs-5 lh-1">${justificadosCnt}</div>
                    <small class="text-info-emphasis fw-semibold" style="font-size:0.75rem;">Justificados</small>
                </div>
            </div>
        </div>

        <div class="d-flex flex-column gap-2">
            ${htmlDias}
        </div>`;
}

function renderizarTabPases() {
    const cont = document.getElementById('contenidoPasesPadre');
    if (!cont || !expedienteActual) return;
    const pases = expedienteActual.pasesSalida || [];

    if (pases.length === 0) {
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-door-open fs-1 d-block mb-2"></i>
            Sin pases de salida registrados para este alumno.
        </div>`;
        return;
    }

    cont.innerHTML = `
        <h6 class="fw-bold text-primary mb-3"><i class="bi bi-door-open me-1"></i>Historial de Pases de Salida (${pases.length})</h6>
        <div class="d-flex flex-column gap-2">
            ${pases.map((p, idx) => `
                <div class="border rounded-3 p-3 bg-light-subtle d-flex flex-column flex-sm-row justify-content-between align-items-sm-center gap-2">
                    <div class="min-w-0">
                        <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                            <span class="badge bg-primary-subtle text-primary border border-primary-subtle fw-bold">Folio: ${esc(p.folio_pase || 'S/F')}</span>
                            <span class="small fw-semibold text-dark">${esc(p.fecha || 'S/F')}</span>
                            ${p.hora_salida || p.hora ? `<span class="small text-muted"><i class="bi bi-clock me-1"></i>${esc(p.hora_salida || p.hora)}</span>` : ''}
                        </div>
                        <div class="small text-muted text-break">${esc(p.motivo || 'Sin motivo especificado')}</div>
                    </div>
                    <button class="btn btn-sm btn-outline-primary rounded-pill px-3 flex-shrink-0 btn-mobile-full" onclick="verDocumentoPasePadre(${idx})">
                        <i class="bi bi-eye-fill me-1"></i>Ver / PDF
                    </button>
                </div>`).join('')}
        </div>`;
}

function renderizarTabJustificantes() {
    const cont = document.getElementById('contenidoJustificantesPadre');
    if (!cont || !expedienteActual) return;
    const justs = expedienteActual.justificantes || [];

    if (justs.length === 0) {
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-file-earmark-check fs-1 d-block mb-2"></i>
            Sin justificantes registrados para este alumno.
        </div>`;
        return;
    }

    cont.innerHTML = `
        <h6 class="fw-bold text-warning-emphasis mb-3"><i class="bi bi-file-earmark-medical me-1"></i>Historial de Justificantes (${justs.length})</h6>
        <div class="d-flex flex-column gap-2">
            ${justs.map((j, idx) => `
                <div class="border rounded-3 p-3 bg-light-subtle d-flex flex-column flex-sm-row justify-content-between align-items-sm-center gap-2">
                    <div class="min-w-0">
                        <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                            <span class="badge bg-warning-subtle text-dark border border-warning-subtle fw-bold">Folio: ${esc(j.folio_justificante || 'S/F')}</span>
                            <span class="small fw-semibold text-dark">${esc(j.inasistencia_dia || j.fecha_inicio || 'S/F')}</span>
                        </div>
                        <div class="small text-muted text-break">${esc(j.motivo_detalle || j.motivo || 'Sin motivo detallado')}</div>
                    </div>
                    <button class="btn btn-sm btn-outline-warning text-dark rounded-pill px-3 flex-shrink-0 btn-mobile-full" onclick="verDocumentoJustificantePadre(${idx})">
                        <i class="bi bi-eye-fill me-1"></i>Ver / PDF
                    </button>
                </div>`).join('')}
        </div>`;
}

function renderizarTabIncidencias() {
    const cont = document.getElementById('contenidoIncidenciasPadre');
    if (!cont || !expedienteActual) return;
    const incs = expedienteActual.incidencias || [];

    if (incs.length === 0) {
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-shield-check text-success fs-1 d-block mb-2"></i>
            Sin reportes disciplinarios registrados.
        </div>`;
        return;
    }

    cont.innerHTML = `
        <h6 class="fw-bold text-danger mb-3"><i class="bi bi-exclamation-triangle me-1"></i>Historial de Incidencias (${incs.length})</h6>
        <div class="d-flex flex-column gap-2">
            ${incs.map((i, idx) => {
                const faltasTxt = Array.isArray(i.faltas_checklist) ? i.faltas_checklist.join(', ') : (i.motivo || 'Sin detalle');
                return `
                    <div class="border rounded-3 p-3 bg-light-subtle d-flex flex-column flex-sm-row justify-content-between align-items-sm-center gap-2">
                        <div class="min-w-0">
                            <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                                <span class="badge bg-danger-subtle text-danger border border-danger-subtle fw-bold">Folio: ${esc(i.folio_incidencia || 'S/F')}</span>
                                <span class="small fw-semibold text-dark">${esc(i.fecha || i.fecha_registro || 'S/F')}</span>
                            </div>
                            <div class="small text-muted text-break">${esc(faltasTxt)}</div>
                        </div>
                        <button class="btn btn-sm btn-outline-danger rounded-pill px-3 flex-shrink-0 btn-mobile-full" onclick="verDocumentoIncidenciaPadre(${idx})">
                            <i class="bi bi-eye-fill me-1"></i>Ver / PDF
                        </button>
                    </div>`;
            }).join('')}
        </div>`;
}

// ============================================================================
// VISOR OFICIAL COMPARTIDO EN MODAL (Pases, Justificante media hoja, Incidencias)
// ============================================================================

function verDocumentoPasePadre(idx) {
    const p = (expedienteActual?.pasesSalida || [])[idx];
    if (!p || !window.FormatosOficiales) return;

    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.configPlantel || {};
    const folio = p.folio_pase || '0001';
    const html = window.FormatosOficiales.construirHtmlPase(p, al, cfg);

    window.FormatosOficiales.mostrarEnModal({
        modalId: 'modalDocumentoPadre',
        tituloId: 'tituloModalDocumentoPadre',
        cuerpoId: 'cuerpoModalDocumentoPadre',
        titulo: `Pase de Salida Individual - Folio ${folio}`,
        html,
        nombreArchivo: `Pase_Salida_${folio}`,
        docType: 'pase'
    });
}
window.verDocumentoPasePadre = verDocumentoPasePadre;

function verDocumentoJustificantePadre(idx) {
    const j = (expedienteActual?.justificantes || [])[idx];
    if (!j || !window.FormatosOficiales) return;

    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.configPlantel || {};
    const folio = j.folio_justificante || '0001';
    // Para el portal de padres: 1 solo tanto (media hoja carta)
    const html = window.FormatosOficiales.construirHtmlJustificante(j, al, cfg, { dobleCopia: false });

    window.FormatosOficiales.mostrarEnModal({
        modalId: 'modalDocumentoPadre',
        tituloId: 'tituloModalDocumentoPadre',
        cuerpoId: 'cuerpoModalDocumentoPadre',
        titulo: `Justificante de Inasistencias - Folio ${folio}`,
        html,
        nombreArchivo: `Justificante_${folio}`,
        docType: 'justificante-simple'
    });
}
window.verDocumentoJustificantePadre = verDocumentoJustificantePadre;

function verDocumentoIncidenciaPadre(idx) {
    const inc = (expedienteActual?.incidencias || [])[idx];
    if (!inc || !window.FormatosOficiales) return;

    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.configPlantel || {};
    const folio = inc.folio_incidencia || 'INC-0001';
    const html = window.FormatosOficiales.construirHtmlIncidencia(inc, al, cfg);

    window.FormatosOficiales.mostrarEnModal({
        modalId: 'modalDocumentoPadre',
        tituloId: 'tituloModalDocumentoPadre',
        cuerpoId: 'cuerpoModalDocumentoPadre',
        titulo: `Reporte de Incidencia - Folio ${folio}`,
        html,
        nombreArchivo: `Reporte_Incidencia_${folio}`,
        docType: 'incidencia'
    });
}
window.verDocumentoIncidenciaPadre = verDocumentoIncidenciaPadre;

function descargarPdfDocumentoPadre() {
    if (window.FormatosOficiales) {
        window.FormatosOficiales.descargarPdf();
    }
}
window.descargarPdfDocumentoPadre = descargarPdfDocumentoPadre;

function imprimirDocumentoPadre() {
    if (window.FormatosOficiales) {
        window.FormatosOficiales.imprimir();
    }
}
window.imprimirDocumentoPadre = imprimirDocumentoPadre;

function renderizarTabCalendario() {
    const cont = document.getElementById('contenidoCalendarioPadre');
    const eventos = expedienteActual.eventosCalendario || [];
    if (!eventos.length) {
        cont.innerHTML = `<div class="text-center py-4 text-muted">
            <i class="bi bi-calendar-x fs-1 d-block mb-2"></i>
            No hay eventos próximos en el calendario escolar.
        </div>`;
        return;
    }
    cont.innerHTML = `
        <h6 class="fw-bold text-guinda mb-3"><i class="bi bi-calendar-event me-1"></i>Calendario del Plantel</h6>
        <div class="list-group list-group-flush">
            ${eventos.map(ev => `
                <div class="list-group-item px-0">
                    <div class="d-flex flex-wrap justify-content-between align-items-center gap-1">
                        <span class="fw-bold text-dark">${esc(ev.title || 'Evento')}</span>
                        <span class="badge bg-light text-dark border">${esc(ev.start || '')}</span>
                    </div>
                    ${ev.descripcion ? `<div class="small text-muted mt-1">${esc(ev.descripcion)}</div>` : ''}
                </div>`).join('')}
        </div>`;
}
