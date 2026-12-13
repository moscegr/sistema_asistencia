let padrePerfil = null;
let hijoSeleccionado = null;
let expedienteActual = null;
let periodoBoletaIdx = 0;
let docPadreArchivoNombre = 'Documento_Escolar';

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
    const ncRuta = hijoSeleccionado || b.noControl;
    const urlPdf = `/api/padre/hijos/${encodeURIComponent(ncRuta)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;
    const urlPdfInline = `${urlPdf}&inline=true`;
    if (btnTop) {
        btnTop.classList.remove('d-none');
        btnTop.onclick = () => window.open(urlPdfInline, '_blank');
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
                <a href="${esc(urlPdfInline)}" target="_blank" class="btn btn-sm btn-outline-primary rounded-pill px-3 btn-mobile-full">
                    <i class="bi bi-printer-fill me-1"></i>Ver / Imprimir
                </a>
                <a href="${esc(urlPdf)}" target="_blank" class="btn btn-sm btn-danger rounded-pill px-3 btn-mobile-full">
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
        return `<ul class="list-group list-group-flush">${items.map((item, idx) => `<li class="list-group-item px-0 small">${fmt(item, idx)}</li>`).join('')}</ul>`;
    };

    cont.innerHTML = `
        <div class="row g-3">
            <div class="col-12 col-lg-4">
                <h6 class="fw-bold text-primary"><i class="bi bi-box-arrow-right me-1"></i>Pases de Salida (${pases.length})</h6>
                ${renderList(pases, 'Sin pases de salida.', (p, idx) => `
                    <div class="d-flex justify-content-between align-items-start gap-2">
                        <div>
                            <b>${esc(p.fecha || '')}</b> · Folio ${esc(p.folio_pase || 'S/F')}<br>
                            <span class="text-muted">${esc(p.motivo || 'Salida')}</span>
                        </div>
                        <button type="button" class="btn btn-sm btn-outline-primary rounded-pill flex-shrink-0" onclick="verDocumentoPasePadre(${idx})">
                            <i class="bi bi-file-earmark-pdf me-1"></i>Ver / PDF
                        </button>
                    </div>`)}
            </div>
            <div class="col-12 col-lg-4">
                <h6 class="fw-bold text-warning"><i class="bi bi-file-medical me-1"></i>Justificantes (${just.length})</h6>
                ${renderList(just, 'Sin justificantes.', (j, idx) => `
                    <div class="d-flex justify-content-between align-items-start gap-2">
                        <div>
                            <b>Folio ${esc(j.folio_justificante || 'S/F')}</b> · ${esc(j.fecha_expedicion || j.fecha_emision || j.fecha_inicio || '')}<br>
                            <span class="text-muted">${esc(j.motivo_detalle || j.motivo || 'Justificante')}</span>
                        </div>
                        <button type="button" class="btn btn-sm btn-outline-warning text-dark rounded-pill flex-shrink-0" onclick="verDocumentoJustificantePadre(${idx})">
                            <i class="bi bi-file-earmark-pdf me-1"></i>Ver / PDF
                        </button>
                    </div>`)}
            </div>
            <div class="col-12 col-lg-4">
                <h6 class="fw-bold text-danger"><i class="bi bi-exclamation-triangle me-1"></i>Incidencias (${inc.length})</h6>
                ${renderList(inc, 'Sin incidencias registradas.', (i, idx) => {
                    const faltas = Array.isArray(i.faltas_checklist) ? i.faltas_checklist.join(', ') : (i.faltas_checklist || '');
                    return `
                    <div class="d-flex justify-content-between align-items-start gap-2">
                        <div class="min-w-0">
                            <b>Folio ${esc(i.folio_incidencia || 'S/F')}</b><br>
                            <span class="text-muted">${esc(faltas || i.descripcion_detallada || i.descripcion_hechos || 'Reporte')}</span>
                        </div>
                        <button type="button" class="btn btn-sm btn-outline-danger rounded-pill flex-shrink-0" onclick="verDocumentoIncidenciaPadre(${idx})">
                            <i class="bi bi-file-earmark-pdf me-1"></i>Ver / PDF
                        </button>
                    </div>`;
                })}
            </div>
        </div>`;
}

function verDocumentoPasePadre(idx) {
    const p = (expedienteActual?.pases || [])[idx];
    if (!p) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = p.folio_pase || '0001';
    const nomPlantel = cfg.nombre_oficial_plantel || cfg.nombre_plantel || 'CBTis 134';
    const orientacionResp = cfg.responsable_orientacion || 'Orientación Educativa';

    const html = `
        <div class="hoja-pase-preview mx-auto">
            <div class="d-flex align-items-start justify-content-between gap-2 mb-2">
                <div style="width: 70px; flex-shrink: 0;">
                    <img src="/img/logoMujerGob.png" alt="Gobierno" style="width: 70px; height: auto;" onerror="this.src='/img/logo_sep_educacion.png'">
                </div>
                <div class="text-center flex-grow-1" style="line-height: 1.35; font-size: 11px; color: #7b1b37;">
                    Dirección General de Educación Tecnológica Industrial y de Servicios<br>
                    <span class="fw-bold">${esc(nomPlantel)}</span><br>
                    Departamento de Servicios Escolares · Oficina de Orientación Educativa<br>
                    <div style="font-style: italic; font-weight: bold; font-size: 14px; margin-top: 3px;">PASE DE SALIDA INDIVIDUAL</div>
                </div>
                <div style="flex-shrink: 0; display: flex; flex-direction: column; align-items: center;">
                    <img src="/img/logoSep.png" alt="SEP" style="width: 64px; height: auto;" onerror="this.src='/img/logo_sep_educacion.png'">
                    <div style="width: 70px; margin-top: 4px;">
                        <div style="background: #7b1b37; color: #fff; font-weight: bold; font-size: 9px; letter-spacing: 2px; text-align: center; padding: 2px 0;">FOLIO</div>
                        <div style="background: #fffde4; color: #7b1b37; font-weight: bold; font-size: 17px; text-align: center; border: 2px solid #7b1b37; border-top: none;">${esc(folio)}</div>
                    </div>
                </div>
            </div>
            <div class="d-flex justify-content-between mb-2">
                <div class="fw-bold">CC: PREFECTOS Y PERSONAL DE VIGILANCIA.<br>P R E S E N T E S</div>
                <div><b>Fecha:</b> <span style="border-bottom: 1px solid #000; padding: 0 12px;">${esc(p.fecha || '')}</span></div>
            </div>
            <div style="line-height: 1.8;">
                <div>Por medio del presente se les solicita permitan la salida del alumno(a):</div>
                <div class="fw-bold text-center my-1" style="border-bottom: 1px solid #000; font-size: 13px;">${esc(al.nombreCompleto || '')}</div>
                <div>del <b>${esc(al.grado || p.grado || '')}</b> SEMESTRE, GRUPO <b>"${esc(al.grupo || p.grupo || '')}"</b>, ESPECIALIDAD <b>${esc(al.especialidad || p.especialidad || '')}</b>, Hora de Salida: <b>${esc(p.hora_salida || p.hora || '--:--')}</b></div>
                <div class="mt-1">por motivo de: <b>${esc((p.motivo || 'ASUNTOS PERSONALES / MÉDICOS').toUpperCase())}</b></div>
            </div>
            <div class="mt-3 fw-bold text-decoration-underline" style="font-size: 10px;">
                OBSERVACIONES: EL PRESENTE PASE DE SALIDA NO JUSTIFICA LAS INASISTENCIAS DE LOS MÓDULOS EN QUE SE AUSENTA.
            </div>
            <div class="d-flex justify-content-between align-items-end mt-4 pt-3 px-3 text-center">
                <div style="width: 44%; border-top: 1.5px solid #000; padding-top: 4px;"><b>Autoriza Salida de Alumno</b><br><small>${esc(p.autorizado_por || 'Plantel')}</small></div>
                <div style="width: 44%; border-top: 1.5px solid #000; padding-top: 4px;"><b>Orientación Educativa</b><br><small>${esc(orientacionResp)}</small></div>
            </div>
        </div>`;
    abrirModalDocumentoPadre(`Pase de Salida - Folio ${folio}`, html, `Pase_Salida_${folio}`);
}

function verDocumentoJustificantePadre(idx) {
    const j = (expedienteActual?.justificantes || [])[idx];
    if (!j) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = j.folio_justificante || '0001';
    const dias = j.inasistencia_dia || j.inasistencia_texto || [j.fecha_inicio, j.fecha_fin].filter(Boolean).join(' al ');
    const fechaEmi = j.fecha_expedicion || j.fecha_emision || j.fecha || '';
    const html = `
        <div class="hoja-justificante-preview mx-auto">
            <div class="d-flex align-items-center justify-content-between mb-3">
                <div class="d-flex align-items-center gap-2">
                    <img src="/img/logo_sep_educacion.png" alt="SEP" style="height: 44px; width: auto;">
                    <img src="/img/logo_dgeti_oficial.png" alt="DGETI" style="height: 44px; width: auto;">
                </div>
                <div class="text-end" style="line-height: 1.2;">
                    <div class="fw-bold" style="font-size: 10pt;">SEMS</div>
                    <div class="fw-bold text-uppercase" style="font-size: 9pt;">${esc(cfg.nombre_plantel || 'CBTis 134')}</div>
                    <div class="fw-bold text-muted" style="font-size: 8pt;">${esc(cfg.cct_escuela || '12DCT0001L')}</div>
                </div>
                <img src="/img/logo_joven_patria.png" alt="Emblema" style="height: 54px; width: auto;">
            </div>
            <div class="text-end fw-bold mb-1" style="color: #7b1b37;">FOLIO: ${esc(folio)}</div>
            <div class="text-center fw-bold mb-3" style="font-size: 10pt;">${esc(cfg.ciudad_plantel || '')}; a ${esc(fechaEmi)}</div>
            <div class="fw-bold mb-3" style="font-size: 10pt;">CC. CATEDRÁTICOS DE ESTA INSTITUCIÓN<br>P R E S E N T E .</div>
            <div style="font-size: 10.5pt; line-height: 1.75; text-align: justify;">
                Por medio de la presente solicito se justifiquen las inasistencias del alumno(a):
                <div class="fw-bold text-center py-1 my-1" style="border-bottom: 1.5px solid #000;">${esc(al.nombreCompleto || '')}</div>
                del <b>${esc(al.grado || j.grado || '')}°</b> Semestre, Grupo <b>"${esc(al.grupo || j.grupo || '')}"</b>, de la Especialidad <b>${esc(al.especialidad || j.especialidad || '')}</b>,
                durante el/los día(s): <span class="fw-bold text-decoration-underline">${esc(dias)}</span>, por motivo de:
                <div class="fw-bold text-center py-1 my-1" style="border-bottom: 1.5px solid #000;">${esc((j.motivo_detalle || j.motivo || 'MOTIVO JUSTIFICADO').toUpperCase())}</div>
            </div>
            <div class="d-flex justify-content-between align-items-end mt-5 pt-3 text-center">
                <div style="width: 44%; border-top: 1.5px solid #000; padding-top: 4px;"><b>${esc((al.nombreTutor || 'PADRE O TUTOR').toUpperCase())}</b><br><small class="text-muted">Nombre y Firma del Tutor</small></div>
                <div style="width: 44%; border-top: 1.5px solid #000; padding-top: 4px;"><b>Orientación Educativa</b><br><small class="text-muted">${esc(cfg.responsable_orientacion || '')}</small></div>
            </div>
        </div>`;
    abrirModalDocumentoPadre(`Justificante - Folio ${folio}`, html, `Justificante_${folio}`);
}

function verDocumentoIncidenciaPadre(idx) {
    const inc = (expedienteActual?.incidencias || [])[idx];
    if (!inc) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = inc.folio_incidencia || 'INC-0001';
    const faltas = Array.isArray(inc.faltas_checklist) ? inc.faltas_checklist : (inc.faltas_checklist ? [inc.faltas_checklist] : []);
    const badges = faltas.map(f => `<span class="badge bg-danger-subtle text-danger border border-danger me-1 mb-1">${esc(f)}</span>`).join('') || '<span class="text-muted">Sin detalle</span>';
    const fechaTxt = inc.fecha || inc.fecha_registro || '';
    const html = `
        <div class="hoja-incidencia-preview mx-auto">
            <div class="d-flex align-items-center justify-content-between mb-2">
                <div class="d-flex align-items-center gap-2">
                    <img src="/img/logo_sep_educacion.png" alt="SEP" style="height: 40px; width: auto;">
                    <img src="/img/logo_dgeti_oficial.png" alt="DGETI" style="height: 40px; width: auto;">
                </div>
                <div class="text-end" style="line-height: 1.2;">
                    <div class="fw-bold" style="font-size: 9.5pt;">SEMS</div>
                    <div class="fw-bold text-uppercase" style="font-size: 9pt; color: #7b1b37;">${esc(cfg.nombre_plantel || 'CBTis 134')}</div>
                    <div class="fw-bold text-muted" style="font-size: 8pt;">${esc(cfg.cct_escuela || '12DCT0001L')}</div>
                </div>
                <img src="/img/logo_joven_patria.png" alt="Emblema" style="height: 50px; width: auto;">
            </div>
            <div class="d-flex justify-content-between align-items-center border-bottom pb-1 mb-2" style="border-color: #7b1b37 !important;">
                <span class="badge bg-danger">FOLIO: ${esc(folio)}</span>
                <span class="fw-bold text-uppercase" style="color: #7b1b37;">Reporte de Incidencia</span>
                <span class="small text-muted">${esc(fechaTxt)}</span>
            </div>
            <div class="p-2 bg-light rounded border mb-2 small">
                <div><b>Alumno:</b> ${esc(al.nombreCompleto || '')} · <b>Matrícula:</b> ${esc(al.ncontrol || '')}</div>
                <div><b>Semestre/Grupo:</b> ${esc(al.grado || inc.grado || '')}° "${esc(al.grupo || inc.grupo || '')}" · <b>Especialidad:</b> ${esc(al.especialidad || inc.especialidad || '')}</div>
                <div><b>Tutor:</b> ${esc(al.nombreTutor || '')} · <b>Tel:</b> ${esc(al.teltutor || '')}</div>
            </div>
            <div class="mb-2"><div class="fw-bold small text-danger mb-1">Faltas / Infracciones Reportadas:</div><div>${badges}</div></div>
            <div class="mb-2"><div class="fw-bold small mb-1">Descripción de los Hechos:</div><div class="p-2 border rounded bg-white small">${esc(inc.descripcion_detallada || inc.descripcion_hechos || inc.motivo || inc.observaciones || 'Sin observaciones adicionales.')}</div></div>
            <div class="mb-3"><div class="fw-bold small mb-1">Compromisos y Medidas Formativas:</div><div class="p-2 border rounded bg-white small">${esc(inc.compromisos_acuerdos || inc.sancion || inc.medida_formativa || 'Compromiso de cumplimiento al reglamento escolar.')}</div></div>
            <div class="d-flex justify-content-between align-items-end mt-4 pt-2 text-center small">
                <div style="width: 30%; border-top: 1.5px solid #000; padding-top: 3px;"><b>Alumno</b></div>
                <div style="width: 30%; border-top: 1.5px solid #000; padding-top: 3px;"><b>${esc(al.nombreTutor || 'Padre o Tutor')}</b></div>
                <div style="width: 30%; border-top: 1.5px solid #000; padding-top: 3px;"><b>${esc(cfg.responsable_orientacion || 'Prefectura / Orientación')}</b></div>
            </div>
        </div>`;
    abrirModalDocumentoPadre(`Reporte de Incidencia - Folio ${folio}`, html, `Reporte_Incidencia_${folio}`);
}

function abrirModalDocumentoPadre(titulo, htmlContenido, nombreArchivo) {
    document.getElementById('tituloModalDocumentoPadre').innerHTML = `<i class="bi bi-file-earmark-text me-2"></i>${esc(titulo)}`;
    document.getElementById('cuerpoModalDocumentoPadre').innerHTML = htmlContenido;
    docPadreArchivoNombre = nombreArchivo || 'Documento_Escolar';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('modalDocumentoPadre')).show();
}

function descargarPdfDocumentoPadre() {
    const el = document.getElementById('cuerpoModalDocumentoPadre')?.firstElementChild;
    if (!el || typeof html2pdf === 'undefined') return;
    Swal.fire({ title: 'Generando PDF...', didOpen: () => Swal.showLoading() });
    html2pdf().set({
        margin: [8, 8, 10, 8],
        filename: `${docPadreArchivoNombre}.pdf`,
        image: { type: 'jpeg', quality: 0.98 },
        html2canvas: { scale: 2, useCORS: true, scrollY: 0, scrollX: 0 },
        jsPDF: { unit: 'mm', format: 'letter', orientation: 'portrait' }
    }).from(el).save().then(() => Swal.close()).catch(() => Swal.fire('Error', 'No se pudo generar el PDF.', 'error'));
}

function imprimirDocumentoPadre() {
    const html = document.getElementById('cuerpoModalDocumentoPadre')?.innerHTML;
    if (!html) return;
    const win = window.open('', '_blank');
    win.document.write(`<!DOCTYPE html><html><head><title>${esc(docPadreArchivoNombre)}</title>
        <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css" rel="stylesheet">
        <style>body{margin:14px;background:#fff}.hoja-pase-preview{width:100%!important;background:#FFFAB9!important;border:1.5px solid #c8b44a!important;padding:18px 22px}.hoja-justificante-preview,.hoja-incidencia-preview{width:100%!important;border:1px solid #ccc!important;padding:20px}</style>
        </head><body><div class="d-flex justify-content-center">${html}</div><script>window.onload=function(){window.print();window.close();};<\/script></body></html>`);
    win.document.close();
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
