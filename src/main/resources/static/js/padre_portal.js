let padrePerfil = null;
let hijoSeleccionado = null;
let expedienteActual = null;
let periodoBoletaIdx = 0;
let docPadreArchivoNombre = 'Documento_Escolar';
let docPadreTipo = 'pase';
let docPadreHtmlOficial = '';

const PUNTOS_OFICIALES_INCIDENCIA = [
    "NO PORTA EL UNIFORME CORRECTAMENTE",
    "NO CUMPLE CON LOS TRABAJOS ESCOLARES",
    "UTILIZAR LENGUAJE SOEZ",
    "PROVOCAR DESORDEN EN LOS PASILLOS O AULAS",
    "FALTA DE RESPETO A SUS COMPAÑEROS",
    "FALTA DE RESPETO A PERSONAL DOCENTE, ADMINISTRATIVO O SERVICIOS",
    "NO PORTA CREDENCIAL",
    "CABELLO LARGO, TATUAJES VISIBLES, PERFORACIONES (PIERCING), CABELLO TEÑIDO, UÑAS EXTRAVAGANTES (MUJERES)",
    "DAÑOS A LA INFRAESTRUCTURA DEL PLANTEL",
    "FUMAR DENTRO DE LAS INSTALACIONES EDUCATIVAS (VAPEADOR, CIGARRO)",
    "PRESENTARSE BAJO LOS EFECTOS DEL ALCOHOL U OTRA SUSTANCIA NOCIVA",
    "FALTA DE RESPETO A LOS SÍMBOLOS PATRIOS",
    "FALTAS A LA MORAL Y BUENAS COSTUMBRES",
    "UTILIZAR DISPOSITIVO ELECTRÓNICO ESTANDO EN CLASES",
    "AUSENTISMO EN CLASES",
    "PORTAR OBJETOS NO PERMITIDOS POR LA INSTITUCION EDUCATIVA",
    "OTRO (ESPECIFIQUE)"
];

const MESES_ES = ["ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO", "JULIO", "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"];

function normalizarSinAcentos(txt) {
    return String(txt ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toUpperCase().trim();
}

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

function formatearFechaPasePadre(fechaStr) {
    if (!fechaStr) {
        const d = new Date();
        return `${String(d.getDate()).padStart(2, '0')} de ${MESES_ES[d.getMonth()]} del ${d.getFullYear()}`;
    }
    const p = String(fechaStr).split('T')[0].split('-');
    if (p.length === 3) {
        const m = parseInt(p[1], 10) - 1;
        if (m >= 0 && m < 12) {
            return `${p[2].padStart(2, '0')} de ${MESES_ES[m]} del ${p[0]}`;
        }
    }
    return String(fechaStr);
}

function formatearFechaFaltaJustPadre(fechaStr) {
    if (!fechaStr) return '';
    const p = String(fechaStr).split('T')[0].split('-');
    if (p.length === 3) {
        const dia = parseInt(p[2], 10);
        const mes = parseInt(p[1], 10) - 1;
        if (!isNaN(dia) && mes >= 0 && mes < 12) {
            return `${dia} DE ${MESES_ES[mes]}`;
        }
    }
    return String(fechaStr).toUpperCase();
}

function formatearRangoFechasJustPadre(fIniRaw, fFinRaw) {
    const fIni = (fIniRaw || fFinRaw || '').split('T')[0];
    const fFin = (fFinRaw || fIniRaw || '').split('T')[0];
    if (!fIni && !fFin) return { prefijo: 'el día', texto: '' };
    if (fIni === fFin) {
        return { prefijo: 'el día', texto: formatearFechaFaltaJustPadre(fIni) };
    }
    const pIni = fIni.split('-');
    const pFin = fFin.split('-');
    if (pIni.length < 3 || pFin.length < 3) {
        return { prefijo: 'los días', texto: `${fIni} AL ${fFin}`.toUpperCase() };
    }
    const diaIni = parseInt(pIni[2], 10);
    const mesIni = parseInt(pIni[1], 10) - 1;
    const diaFin = parseInt(pFin[2], 10);
    const mesFin = parseInt(pFin[1], 10) - 1;
    if (mesIni === mesFin && pIni[0] === pFin[0]) {
        return { prefijo: 'los días', texto: `${diaIni} AL ${diaFin} DE ${MESES_ES[mesIni]}` };
    }
    if (pIni[0] === pFin[0]) {
        return { prefijo: 'los días', texto: `${diaIni} DE ${MESES_ES[mesIni]} AL ${diaFin} DE ${MESES_ES[mesFin]}` };
    }
    return { prefijo: 'los días', texto: `${diaIni} DE ${MESES_ES[mesIni]} DE ${pIni[0]} AL ${diaFin} DE ${MESES_ES[mesFin]} DE ${pFin[0]}` };
}

function formatearFechaEmisionJustPadre(fechaRaw) {
    const opciones = { day: 'numeric', month: 'long', year: 'numeric' };
    if (!fechaRaw) return new Date().toLocaleDateString('es-MX', opciones);
    const f = String(fechaRaw).includes('T') ? new Date(fechaRaw) : new Date(String(fechaRaw) + 'T12:00:00');
    if (isNaN(f.getTime())) return String(fechaRaw);
    return f.toLocaleDateString('es-MX', opciones);
}

function verDocumentoPasePadre(idx) {
    const p = (expedienteActual?.pases || [])[idx];
    if (!p) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = p.folio_pase || '0001';
    const nomPlantel = cfg.nombre_oficial_plantel || cfg.nombre_plantel || 'Centro de Bachillerato Tecnológico Industrial y de Servicios';
    const orientacionResp = (cfg.responsable_orientacion || 'Sello y Firma').toUpperCase();
    const fechaTxt = formatearFechaPasePadre(p.fecha);

    const html = `
        <div class="hoja-pase mx-auto">
            <div class="cabecera">
                <div class="logo-izq">
                    <img src="/img/logoMujerGob.png" alt="Gobierno" onerror="this.src='/img/logo_sep_educacion.png'">
                </div>
                <div class="texto-inst">
                    Dirección General de Educación Tecnológica y de Servicios<br>
                    <span class="nombre-oficial-plantel fw-bold">${esc(nomPlantel)}</span><br>
                    Departamento de Servicios Escolares<br>
                    Oficina de Orientación Educativa<br>
                    <div class="titulo-doc">PASE DE SALIDA INDIVIDUAL.</div>
                </div>
                <div class="logo-der">
                    <img src="/img/logoSep.png" alt="SEP" onerror="this.src='/img/logo_sep_educacion.png'">
                    <div class="folio-caja">
                        <div class="folio-label">FOLIO</div>
                        <div class="folio-numero">${esc(folio)}</div>
                    </div>
                </div>
            </div>

            <div class="fila-dest-fecha">
                <div class="destinatario">
                    CC: PREFECTOS Y PERSONAL DE VIGILANCIA.<br>
                    P R E S E N T E S
                </div>
                <div class="bloque-fecha">
                    <span>Fecha:</span>
                    <span class="linea-dato" style="text-align: center;">${esc(fechaTxt)}</span>
                </div>
            </div>

            <div class="cuerpo">
                <div class="linea-cuerpo">
                    <span>Por medio del presente se les solicita permitan la salida del alumno (a):</span>
                    <span class="dato dato-xl text-center fw-bold">${esc((al.nombreCompleto || '').toUpperCase())}</span>
                </div>
                <div class="linea-cuerpo">
                    <span>del</span>
                    <span class="dato dato-sm text-center fw-bold">${esc(al.grado || p.grado || '')}</span>
                    <span>SEMESTRE, GRUPO: “</span>
                    <span class="dato dato-sm text-center fw-bold">${esc(al.grupo || p.grupo || '')}</span>
                    <span>” ESPECIALIDAD</span>
                    <span class="dato dato-lg text-center fw-bold">${esc((al.especialidad || p.especialidad || '').toUpperCase())}</span>
                    <span style="margin-left:6px;">Hora de Salida:</span>
                    <span class="dato dato-med text-center fw-bold">${esc(p.hora_salida || p.hora || '--:--')}</span>
                </div>
                <div class="linea-motivo">
                    <span>horas por motivo de</span>
                    <span class="dato-mot text-center fw-bold">${esc((p.motivo || 'ASUNTOS PERSONALES / MÉDICOS').toUpperCase())}</span>
                </div>
            </div>

            <div class="observacion">
                OBSERVACIONES: EL PRESENTE PASE DE SALIDA NO JUSTIFICA LAS INASISTENCIAS DE LOS MÓDULOS EN QUE SE AUSENTA.
            </div>

            <div class="fila-firmas">
                <div class="bloque-firma">
                    <div class="espacio-firma"></div>
                    <div class="linea-firma"></div>
                    <div class="etiqueta-firma">Autoriza Salida de Alumno</div>
                    <div class="subetiqueta-firma">(Firma de Autorización)</div>
                </div>
                <div class="bloque-firma">
                    <div class="espacio-firma"></div>
                    <div class="linea-firma"></div>
                    <div class="etiqueta-firma">Orientación Educativa</div>
                    <div class="subetiqueta-firma text-uppercase fw-bold">${esc(orientacionResp)}</div>
                </div>
            </div>
        </div>`;
    abrirModalDocumentoPadre(`Pase de Salida Individual - Folio ${folio}`, html, `Pase_Salida_${folio}`, 'pase');
}

function construirHojaDobleJustificanteHtml(htmlTanto) {
    return `
        <div class="hoja-doble-justificante" style="width:216mm;height:279mm;max-height:279mm;background:#ffffff;display:flex;flex-direction:column;justify-content:space-between;box-sizing:border-box;overflow:hidden;font-family:'Calibri','Segoe UI',Arial,sans-serif;">
            ${htmlTanto}
            <div style="width:216mm;height:1.4mm;display:flex;align-items:center;justify-content:space-between;padding:0 6mm;box-sizing:border-box;">
                <span style="font-size:8pt;color:#666;line-height:1;padding-right:4px;">&#9986;</span>
                <div style="flex-grow:1;border-top:1.5px dashed #666666;height:0;"></div>
                <span style="font-size:8pt;color:#666;line-height:1;padding-left:4px;">&#9986;</span>
            </div>
            ${htmlTanto}
        </div>`;
}

function verDocumentoJustificantePadre(idx) {
    const j = (expedienteActual?.justificantes || [])[idx];
    if (!j) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = j.folio_justificante || '0001';
    const nomPlantel = (cfg.nombre_plantel || 'CBTIS 134').toUpperCase();
    const cct = (cfg.cct_escuela || cfg.cct_plantel || '12DCT0001L').toUpperCase();
    const ciudad = cfg.ciudad_plantel || 'Chilpancingo de los Bravo, Guerrero';
    const respOrientacion = (cfg.responsable_orientacion || 'ORIENTACIÓN EDUCATIVA').toUpperCase();
    let slogan = (cfg.slogan_plantel || '"PORQUE EL PRESTIGIO SE GANA CON ESFUERZO, SOMOS CBTIS 134"').trim();
    if (!slogan.startsWith('"') && !slogan.startsWith('“')) slogan = `"${slogan}"`;
    slogan = slogan.toUpperCase();
    const direccion = cfg.direccion_plantel || 'Carretera Nacional México-Acapulco, km. 275.5, Col. Salubridad, Chilpancingo, Gro.';
    const telefono = cfg.telefono_escuela || '7474723464';

    const fechaEmiTxt = formatearFechaEmisionJustPadre(j.fecha_expedicion || j.fecha_emision || j.fecha);

    let prefijoFecha = j.prefijo_fecha || 'el día';
    let textoFechaFalta = (j.inasistencia_texto || '').toUpperCase();
    if (!textoFechaFalta) {
        if (j.tipo_inasistencia === 'RANGO' || (j.fecha_inicio && j.fecha_fin && j.fecha_inicio !== j.fecha_fin) || (j.inasistencia_dia && j.inasistencia_dia.includes(' al '))) {
            let fIni = j.fecha_inicio;
            let fFin = j.fecha_fin;
            if (!fIni && j.inasistencia_dia && j.inasistencia_dia.includes(' al ')) {
                const partes = j.inasistencia_dia.split(' al ');
                fIni = partes[0].trim();
                fFin = partes[1].trim();
            }
            const resRango = formatearRangoFechasJustPadre(fIni, fFin);
            prefijoFecha = resRango.prefijo;
            textoFechaFalta = resRango.texto;
        } else {
            prefijoFecha = 'el día';
            textoFechaFalta = formatearFechaFaltaJustPadre(j.inasistencia_dia || j.fecha_inicio || '');
        }
    }

    const htmlTanto = `
        <div class="diseno-justificante-estilo bg-white" style="margin:0;box-shadow:none;">
            <div>
                <div class="d-flex align-items-center justify-content-between" style="gap: 8px;">
                    <div class="d-flex align-items-center" style="gap: 10px; flex-shrink: 0;">
                        <img src="/img/logo_sep_educacion.png" alt="Educación SEP" style="height: 13.5mm; width: auto; object-fit: contain;">
                        <img src="/img/logo_dgeti_oficial.png" alt="DGETI" style="height: 14mm; width: auto; object-fit: contain;">
                    </div>
                    <div class="text-end flex-grow-1 px-1" style="line-height: 1.18;">
                        <div style="font-size: 10.5pt; font-weight: 700; color: #1f1f1f;">SEMS</div>
                        <div style="font-size: 8.5pt; font-weight: 700; color: #111; text-transform: uppercase;">${esc(nomPlantel)}</div>
                        <div style="font-size: 7.8pt; font-weight: 700; color: #111; margin-top: 1px;">${esc(cct)}</div>
                    </div>
                    <div style="flex-shrink: 0;">
                        <img src="/img/logo_joven_patria.png" alt="Emblema Nacional" style="height: 21mm; width: auto; object-fit: contain;">
                    </div>
                </div>

                <div class="text-end fw-bold" style="margin-top: 1mm; padding-right: 20mm; font-size: 10.5pt;">
                    <span>FOLIO: ${esc(folio)}</span>
                </div>

                <div class="text-center fw-bold" style="margin-top: 1mm; font-size: 10.5pt;">
                    <span>${esc(ciudad)}</span>; a <span>${esc(fechaEmiTxt)}</span>
                </div>

                <div class="fw-bold" style="margin-top: 2mm; font-size: 10.5pt; line-height: 1.2;">
                    CC. CATEDRÁTICOS DE ESTA INSTITUCIÓN<br>
                    PRESENTE.
                </div>
            </div>

            <div style="margin-top: 1.5mm;">
                <div class="fw-bold" style="font-size: 10.5pt; text-align: justify; line-height: 1.55;">
                    De la manera más atenta se les pide JUSTIFICAR la inasistencia del alumno:
                    <span class="text-uppercase border-bottom-dark" style="min-width: 65mm;">${esc((al.nombreCompleto || '').toUpperCase())}</span>
                    <span style="white-space: nowrap;">del <span class="border-bottom-dark" style="min-width: 8mm;">${esc(al.grado || j.grado || '')}</span>° semestre</span>,
                    <span style="white-space: nowrap;">grupo: "<span class="border-bottom-dark" style="min-width: 8mm;">${esc(al.grupo || j.grupo || '')}</span>"</span> de la
                    especialidad de <span class="text-uppercase border-bottom-dark" style="min-width: 48mm;">${esc((al.especialidad || j.especialidad || '').toUpperCase())}</span>
                    <span>${esc(prefijoFecha)}</span> <span class="text-uppercase border-bottom-dark" style="min-width: 35mm;">${esc(textoFechaFalta || '\u00A0')}</span> del año en curso,
                    por motivos <span class="text-uppercase border-bottom-dark" style="min-width: 55mm;">${esc((j.motivo_detalle || j.motivo || 'MOTIVO JUSTIFICADO').toUpperCase())}</span>.
                </div>

                <div class="fw-bold" style="margin-top: 2mm; font-size: 10pt; color: #2b2b2b;">
                    Sin más por el momento, les envío un cordial saludo.
                </div>
            </div>

            <div class="text-center" style="margin-top: 1mm;">
                <div class="fw-bold" style="font-size: 10pt; color: #2b2b2b; margin-bottom: 7mm;">Atentamente</div>
                <div style="border-top: 1.5px solid #000; display: inline-block; min-width: 72mm; padding-top: 1mm; line-height: 1.15;">
                    <div class="fw-bold text-uppercase" style="font-size: 10pt; color: #000;">${esc(respOrientacion)}</div>
                    <div class="fw-bold" style="font-size: 9.5pt; color: #2b2b2b;">Orientación Educativa</div>
                </div>
            </div>

            <div class="text-center" style="margin-top: 1mm; line-height: 1.15;">
                <div class="just-barra-institucional"></div>
                <div class="fw-bold" style="font-size: 8.2pt; color: #2b2b2b;">${esc(slogan)}</div>
                <div style="font-size: 7.2pt; font-weight: 600; color: #444;">${esc(direccion)}</div>
                <div style="font-size: 7.2pt; font-weight: 600; color: #444;">Tel. ${esc(telefono)}</div>
            </div>
        </div>`;

    const htmlDoble = construirHojaDobleJustificanteHtml(htmlTanto);
    abrirModalDocumentoPadre(`Justificante de Inasistencias - Folio ${folio}`, htmlDoble, `Justificante_${folio}`, 'justificante');
}

function verDocumentoIncidenciaPadre(idx) {
    const inc = (expedienteActual?.incidencias || [])[idx];
    if (!inc) return;
    const al = expedienteActual.alumno || {};
    const cfg = expedienteActual.plantelConfig || {};
    const folio = inc.folio_incidencia || 'INC-0001';
    const nomPlantel = (cfg.nombre_plantel || cfg.nombre_oficial_plantel || 'CBTIS 134').toUpperCase();
    const cct = (cfg.cct_plantel || cfg.cct_escuela || '12DCT0001L').toUpperCase();
    const ciudad = (cfg.ciudad_plantel || 'CHILPANCINGO DE LOS BRAVO, GUERRERO').toUpperCase();
    const respOrientacion = (cfg.responsable_orientacion || '').toUpperCase();
    const slogan = cfg.slogan_plantel || '"PORQUE EL PRESTIGIO SE GANA CON ESFUERZO, SOMOS CBTIS 134"';
    const direccion = cfg.direccion_plantel || 'Carretera Nacional México-Acapulco, km. 275.5, Col. Salubridad, Chilpancingo, Gro.';
    const telefono = cfg.telefono_escuela || '7474723464';

    const fechaRaw = inc.fecha || inc.fecha_registro;
    const fechaObj = fechaRaw
        ? (String(fechaRaw).includes('T') ? new Date(fechaRaw) : new Date(String(fechaRaw) + 'T12:00:00'))
        : new Date();
    const fechaValida = !isNaN(fechaObj.getTime()) ? fechaObj : new Date();
    const diaTxt = String(fechaValida.getDate()).padStart(2, '0');
    const mesTxt = MESES_ES[fechaValida.getMonth()];
    const anioTxt = String(fechaValida.getFullYear());

    const tutorNombre = (al.nombreTutor || inc.tutor || inc.nombretutor || inc.nombre_tutor || padrePerfil?.nombre || 'PADRE DE FAMILIA O TUTOR').toUpperCase();

    const faltasRaw = Array.isArray(inc.faltas_checklist) ? inc.faltas_checklist : (inc.faltas_checklist ? [inc.faltas_checklist] : []);
    const faltasNorm = faltasRaw.map(f => normalizarSinAcentos(f));
    const puntosNorm = PUNTOS_OFICIALES_INCIDENCIA.map(p => normalizarSinAcentos(p));
    const faltasNoCatalogadas = faltasRaw.filter((_, i) => !puntosNorm.includes(faltasNorm[i]));
    const textoOtro = ((inc.descripcion_detallada || inc.descripcion_hechos || inc.motivo || inc.observaciones || '').trim() || faltasNoCatalogadas.join(', ')).toUpperCase();

    const filasPuntosHtml = PUNTOS_OFICIALES_INCIDENCIA.map((falta, pIdx) => {
        const esOtro = (pIdx === PUNTOS_OFICIALES_INCIDENCIA.length - 1);
        const marcado = faltasNorm.includes(puntosNorm[pIdx]) || (esOtro && Boolean(textoOtro));
        if (esOtro) {
            return `
                <div class="fila-falta-item py-1">
                    <div style="flex-grow: 1; max-width: 88%;">
                        <span class="fw-bold text-muted me-1">&gt;</span>
                        <span class="fw-bold text-uppercase">OTRO (ESPECIFIQUE):</span>
                        <span class="border-bottom-dark fw-bold text-uppercase" style="min-width: 200px; display: inline-block; padding-left: 6px;">${textoOtro ? esc(textoOtro) : '&nbsp;'}</span>
                    </div>
                    <div class="ovalo-falta ${marcado ? 'marcado' : ''}">X</div>
                </div>`;
        }
        return `
            <div class="fila-falta-item">
                <div style="max-width: 88%;">
                    <span class="fw-bold text-muted me-1">&gt;</span>
                    <span>${esc(falta)}</span>
                </div>
                <div class="ovalo-falta ${marcado ? 'marcado' : ''}">X</div>
            </div>`;
    }).join('');

    const html = `
        <div class="formato-incidencia-oficial bg-white">
            <div>
                <div class="d-flex align-items-center justify-content-between mb-2" style="gap: 10px;">
                    <div class="d-flex align-items-center" style="gap: 8px; flex-shrink: 0;">
                        <img src="/img/logo_sep_educacion.png" alt="Secretaría de Educación Pública" style="height: 14mm; width: auto; object-fit: contain;">
                        <div style="height: 12mm; border-left: 1.5px solid #a0a0a0; margin: 0 4px;"></div>
                        <img src="/img/logo_dgeti_oficial.png" alt="DGETI" style="height: 13.5mm; width: auto; object-fit: contain;">
                    </div>
                    <div class="text-end" style="line-height: 1.18; flex-grow: 1; padding: 0 8px;">
                        <div style="font-size: 10pt; font-weight: 700; color: #1f1f1f;">SEMS</div>
                        <div class="fw-bold text-uppercase" style="font-size: 8.8pt; color: #7b1b37;">${esc(nomPlantel)}</div>
                        <div class="fw-bold" style="font-size: 7.8pt; color: #444; margin-top: 1px;">${esc(cct)}</div>
                    </div>
                    <div style="flex-shrink: 0;">
                        <img src="/img/logo_joven_patria.png" alt="Joven Patria con Bandera" style="height: 15mm; width: auto; object-fit: contain;">
                    </div>
                </div>

                <div class="d-flex justify-content-between align-items-center mt-2 mb-2 pb-1 border-bottom" style="border-color: #7b1b37 !important;">
                    <div>
                        <span class="badge bg-guinda px-3 py-1 fs-6">FOLIO: ${esc(folio)}</span>
                    </div>
                    <div class="fw-bold text-uppercase text-end" style="font-size: 11pt; letter-spacing: 0.5px; color: #000;">
                        Asunto: <span style="text-decoration: underline;">REPORTE DE INCIDENCIA</span>
                    </div>
                </div>

                <div class="text-end fw-bold mb-2" style="font-size: 9.2pt; color: #222;">
                    <span>${esc(ciudad)}</span>;
                    A <span class="border-bottom-dark" style="min-width: 25px;">${esc(diaTxt)}</span>
                    DE <span class="border-bottom-dark" style="min-width: 80px;">${esc(mesTxt)}</span>
                    DEL <span class="border-bottom-dark" style="min-width: 45px;">${esc(anioTxt)}</span>.
                </div>

                <div class="mb-2 p-2 rounded" style="background-color: #fafafa; border: 1px solid #e2e8f0; font-size: 9pt; line-height: 1.6;">
                    <div>
                        <span class="fw-bold">NOMBRE DEL ALUMNO (A):</span>
                        <span class="border-bottom-dark fw-bold text-uppercase" style="width: 72%; text-align: left; padding-left: 8px;">${esc((al.nombreCompleto || '').toUpperCase())}</span>
                    </div>
                    <div class="d-flex justify-content-between align-items-center mt-1">
                        <div>
                            <span class="fw-bold">SEMESTRE:</span>
                            <span class="border-bottom-dark fw-bold" style="min-width: 30px;">${esc(al.grado || inc.grado || '')}</span>
                        </div>
                        <div>
                            <span class="fw-bold">GRUPO:</span>
                            <span class="border-bottom-dark fw-bold" style="min-width: 30px;">${esc(al.grupo || inc.grupo || '')}</span>
                        </div>
                        <div style="flex-grow: 1; margin-left: 15px;">
                            <span class="fw-bold">ESPECIALIDAD:</span>
                            <span class="border-bottom-dark fw-bold text-uppercase" style="min-width: 140px; text-align: left; padding-left: 6px;">${esc((al.especialidad || inc.especialidad || '').toUpperCase())}</span>
                        </div>
                    </div>
                </div>

                <div class="mb-2">
                    <div class="fw-bold text-uppercase mb-1" style="font-size: 8.8pt; letter-spacing: 0.5px; color: #111;">
                        FALTA EN LAS QUE INCURRE:
                    </div>
                    <div>${filasPuntosHtml}</div>
                </div>
            </div>

            <div>
                <div class="d-flex justify-content-around text-center mt-2 mb-1" style="page-break-inside: avoid;">
                    <div style="width: 44%;">
                        <div style="height: 38px;"></div>
                        <div style="border-top: 1.5px solid #000; width: 100%; margin-bottom: 4px;"></div>
                        <div class="fw-bold text-uppercase" style="font-size: 7.8pt; color: #000;">
                            Nombre y Firma de Orientación Educativa
                        </div>
                        <div class="fw-bold text-uppercase" style="font-size: 7.5pt; color: #555;">${esc(respOrientacion)}</div>
                    </div>
                    <div style="width: 44%;">
                        <div style="height: 38px;"></div>
                        <div style="border-top: 1.5px solid #000; width: 100%; margin-bottom: 4px;"></div>
                        <div class="fw-bold text-uppercase" style="font-size: 7.8pt; color: #000;">
                            Nombre y Firma de Enterado del Padre de Familia o Tutor
                        </div>
                        <div class="fw-bold text-uppercase" style="font-size: 7.5pt; color: #555; min-height: 12px;">${esc(tutorNombre)}</div>
                    </div>
                </div>

                <div class="p-1 px-2 my-1 rounded text-center fw-bold" style="background: #f8f9fa; border: 1px solid #dee2e6; font-size: 7pt; line-height: 1.25; color: #222;">
                    AL RECIBIR ESTE REPORTE, DISPONE DE 24 HORAS PARA ENTREGARLO A LA OFICINA DE ORIENTACIÓN EDUCATIVA EL PADRE DE FAMILIA O TUTOR CON COPIA DE LA CREDENCIAL DE ELECTOR VIGENTE.
                </div>

                <div class="text-center mt-1" style="line-height: 1.15;">
                    <div class="just-barra-institucional mb-1"></div>
                    <div class="fw-bold" style="font-size: 7.5pt; color: #2b2b2b;">${esc(slogan)}</div>
                    <div style="font-size: 6.8pt; font-weight: 600; color: #444;">${esc(direccion)}</div>
                    <div style="font-size: 6.8pt; font-weight: 600; color: #444;">Tel. ${esc(telefono)}</div>
                </div>
            </div>
        </div>`;

    abrirModalDocumentoPadre(`Reporte de Incidencia - Folio ${folio}`, html, `Incidencia_${folio}_${al.ncontrol || ''}`, 'incidencia');
}

function abrirModalDocumentoPadre(titulo, htmlOficial, nombreArchivo, tipo) {
    document.getElementById('tituloModalDocumentoPadre').innerHTML = `<i class="bi bi-file-earmark-text me-2"></i>${esc(titulo)}`;
    docPadreHtmlOficial = htmlOficial;
    docPadreArchivoNombre = nombreArchivo || 'Documento_Escolar';
    docPadreTipo = tipo || 'pase';

    const cuerpo = document.getElementById('cuerpoModalDocumentoPadre');
    cuerpo.innerHTML = '';

    const wrapper = document.createElement('div');
    wrapper.style.width = '100%';
    wrapper.style.display = 'flex';
    wrapper.style.justifyContent = 'center';
    wrapper.style.overflow = 'hidden';

    const temp = document.createElement('div');
    temp.innerHTML = htmlOficial;
    const hoja = temp.firstElementChild;
    hoja.style.boxShadow = '0 8px 24px rgba(0,0,0,0.15)';
    hoja.style.borderRadius = '4px';

    wrapper.appendChild(hoja);
    cuerpo.appendChild(wrapper);

    const modalEl = document.getElementById('modalDocumentoPadre');
    const modal = bootstrap.Modal.getOrCreateInstance(modalEl);

    const ajustarEscalaModal = () => {
        const anchoModal = (cuerpo.clientWidth || 760) - 16;
        const anchoHoja = hoja.offsetWidth || (docPadreTipo === 'pase' ? 720 : 816);
        const escala = Math.min(1, Math.max(0.32, anchoModal / anchoHoja));
        if (escala < 0.99) {
            hoja.style.transform = `scale(${escala})`;
            hoja.style.transformOrigin = 'top center';
            const altoOriginal = hoja.offsetHeight || 950;
            const reduccion = Math.round(altoOriginal * (1 - escala));
            hoja.style.marginBottom = `-${reduccion}px`;
        } else {
            hoja.style.transform = '';
            hoja.style.marginBottom = '';
        }
    };

    modalEl.addEventListener('shown.bs.modal', ajustarEscalaModal, { once: true });
    modal.show();
    setTimeout(ajustarEscalaModal, 120);
}

async function descargarPdfDocumentoPadre() {
    if (!docPadreHtmlOficial || typeof html2pdf === 'undefined') return;
    Swal.fire({ title: 'Generando PDF...', didOpen: () => Swal.showLoading() });

    const tempContainer = document.createElement('div');
    tempContainer.style.position = 'fixed';
    tempContainer.style.left = '-9999px';
    tempContainer.style.top = '0';
    tempContainer.style.background = '#ffffff';
    tempContainer.innerHTML = docPadreHtmlOficial;
    const targetEl = tempContainer.firstElementChild;
    if (targetEl) targetEl.style.boxShadow = 'none';
    document.body.appendChild(tempContainer);

    try {
        const imgs = tempContainer.querySelectorAll('img');
        await Promise.all(Array.from(imgs).map(img => {
            if (img.complete) return Promise.resolve();
            return new Promise(res => { img.onload = res; img.onerror = res; });
        }));

        const esFormatoCartaExacto = (docPadreTipo === 'justificante' || docPadreTipo === 'incidencia');
        const opt = esFormatoCartaExacto
            ? {
                margin: 0,
                filename: `${docPadreArchivoNombre}.pdf`,
                image: { type: 'jpeg', quality: 0.98 },
                html2canvas: { scale: 2, useCORS: true, scrollY: 0, scrollX: 0 },
                jsPDF: { unit: 'mm', format: [216, 279], orientation: 'portrait' }
            }
            : {
                margin: [8, 8, 10, 8],
                filename: `${docPadreArchivoNombre}.pdf`,
                image: { type: 'jpeg', quality: 0.98 },
                html2canvas: { scale: 2, useCORS: true, scrollY: 0, scrollX: 0 },
                jsPDF: { unit: 'mm', format: 'letter', orientation: 'portrait' }
            };

        await html2pdf().set(opt).from(targetEl).save();
        Swal.close();
    } catch (err) {
        console.error(err);
        Swal.fire('Error', 'No se pudo generar el PDF.', 'error');
    } finally {
        if (document.body.contains(tempContainer)) {
            document.body.removeChild(tempContainer);
        }
    }
}

function imprimirDocumentoPadre() {
    if (!docPadreHtmlOficial) return;
    const win = window.open('', '_blank');
    if (!win) {
        Swal.fire('Ventana bloqueada', 'Permite las ventanas emergentes para imprimir el formato.', 'info');
        return;
    }
    const pageRule = docPadreTipo === 'pase'
        ? '@page { size: letter portrait; margin: 10mm 12mm; }'
        : '@page { size: letter portrait; margin: 0mm; }';

    win.document.write(`<!DOCTYPE html><html><head><title>${esc(docPadreArchivoNombre)}</title>
        <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css" rel="stylesheet">
        <style>
            ${pageRule}
            body { margin: 0; background: #fff; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
            .bg-guinda { background-color: #7b1b37 !important; color: #fff !important; }
            .hoja-pase { width: 100%; max-width: 190mm; background: #FFFAB9 !important; border: 1.5px solid #c8b44a !important; padding: 16px 20px 26px 20px; font-size: 11.5px; color: #000; margin: 0 auto; box-sizing: border-box; }
            .hoja-pase .cabecera { display:flex; align-items:flex-start; justify-content:space-between; gap:8px; margin-bottom:8px; }
            .hoja-pase .logo-izq { width:74px; flex-shrink:0; }
            .hoja-pase .logo-izq img { width:74px; height:auto; display:block; }
            .hoja-pase .texto-inst { flex:1; text-align:center; line-height:1.4; font-size:11px; color:#7b1b37; }
            .hoja-pase .texto-inst .titulo-doc { font-style:italic; font-weight:bold; font-size:15px; margin-top:4px; }
            .hoja-pase .logo-der { flex-shrink:0; display:flex; flex-direction:column; align-items:center; }
            .hoja-pase .logo-der img { width:68px; height:auto; display:block; }
            .hoja-pase .folio-caja { width:72px; margin-top:4px; }
            .hoja-pase .folio-label { background:#7b1b37 !important; color:#fff !important; font-weight:bold; font-size:10px; letter-spacing:2.5px; text-align:center; padding:2px 0; border:2px solid #7b1b37; }
            .hoja-pase .folio-numero { background:#fffde4 !important; color:#7b1b37; font-weight:bold; font-size:20px; text-align:center; border:2px solid #7b1b37; border-top:none; padding:1px 0; }
            .hoja-pase .fila-dest-fecha { display:flex; justify-content:space-between; align-items:flex-start; margin-bottom:6px; }
            .hoja-pase .destinatario { font-weight:bold; font-size:11.5px; line-height:1.4; }
            .hoja-pase .bloque-fecha { font-size:11.5px; display:flex; align-items:center; gap:5px; white-space:nowrap; }
            .hoja-pase .linea-dato { display:inline-block; border-bottom:1px solid #000; min-width:160px; }
            .hoja-pase .linea-cuerpo { font-size:11.5px; line-height:1.7; display:flex; flex-wrap:wrap; align-items:baseline; gap:4px; margin-bottom:4px; }
            .hoja-pase .linea-cuerpo .dato { display:inline-block; border-bottom:1px solid #000; min-width:90px; flex:1; }
            .hoja-pase .linea-cuerpo .dato-sm { min-width:55px; max-width:75px; }
            .hoja-pase .linea-cuerpo .dato-med { min-width:90px; max-width:130px; }
            .hoja-pase .linea-cuerpo .dato-lg { min-width:150px; max-width:280px; }
            .hoja-pase .linea-cuerpo .dato-xl { min-width:300px; max-width:100%; }
            .hoja-pase .linea-motivo { font-size:11.5px; line-height:1.7; display:flex; align-items:baseline; gap:4px; margin-bottom:6px; }
            .hoja-pase .linea-motivo .dato-mot { display:inline-block; border-bottom:1px solid #000; flex:1; }
            .hoja-pase .observacion { font-weight:bold; text-decoration:underline; font-size:10.5px; text-align:justify; margin:10px 0 14px 0; line-height:1.35; }
            .hoja-pase .fila-firmas { display:flex; justify-content:space-between; align-items:flex-end; margin-top:26px; padding:0 12px; }
            .hoja-pase .bloque-firma { width:44%; text-align:center; }
            .hoja-pase .espacio-firma { height:48px; }
            .hoja-pase .linea-firma { border-top:1.5px solid #000; margin-bottom:5px; }
            .hoja-pase .etiqueta-firma { font-weight:bold; font-size:11.5px; }
            .hoja-pase .subetiqueta-firma { font-size:10px; font-weight:600; color:#333; margin-top:2px; }
            .diseno-justificante-estilo { width:216mm; height:138.5mm; max-height:138.5mm; background:#ffffff; font-family:'Calibri','Segoe UI',Arial,sans-serif; color:#000; box-sizing:border-box; overflow:hidden; padding:5.5mm 14mm 4mm 14mm; display:flex; flex-direction:column; justify-content:space-between; }
            .formato-incidencia-oficial { width:216mm; min-height:279mm; background:#ffffff; padding:12mm 24mm 10mm 24mm; font-family:'Calibri','Segoe UI',Arial,sans-serif; color:#000; box-sizing:border-box; display:flex; flex-direction:column; justify-content:space-between; }
            .border-bottom-dark { border-bottom:1.5px solid #000; display:inline-block; min-width:24px; text-align:center; padding:0 4px; line-height:1.2; }
            .just-barra-institucional { width:100%; height:4px; background:linear-gradient(90deg, #5e1329 0%, #7b1b37 80%, #c59b6d 80%, #c59b6d 84%, #5e1329 84%, #5e1329 100%); margin-bottom:1.5mm; }
            .fila-falta-item { display:flex; justify-content:space-between; align-items:center; padding:2.2px 4px; border-bottom:1px dotted #e0e0e0; line-height:1.25; font-size:8pt; }
            .ovalo-falta { width:28px; height:15px; border:1.5px solid #333; border-radius:12px; display:inline-flex; align-items:center; justify-content:center; font-weight:900; font-size:8.5pt; color:transparent; background:#fff; }
            .ovalo-falta.marcado { color:#000 !important; background-color:#fff9db !important; border-color:#000 !important; border-width:2px !important; }
        </style>
        </head><body><div class="d-flex justify-content-center">${docPadreHtmlOficial}</div><script>window.onload=function(){window.print();};<\/script></body></html>`);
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
