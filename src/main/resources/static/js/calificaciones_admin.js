let timerCalif = null;

function escHtml(s) {
    return String(s ?? '').replace(/[&<>"']/g, c => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
}

document.addEventListener('DOMContentLoaded', () => {
    cargarResumen();

    document.getElementById('btnSubirSabana')?.addEventListener('click', subirSabana);
    document.getElementById('btnVerHistorial')?.addEventListener('click', cargarHistorial);

    ['filPeriodo', 'filTurno', 'filSemestre', 'filGrupo', 'filSoloRiesgo'].forEach(id => {
        document.getElementById(id)?.addEventListener('change', cargarResumen);
    });
    document.getElementById('filBuscar')?.addEventListener('input', () => {
        if (timerCalif) clearTimeout(timerCalif);
        timerCalif = setTimeout(cargarResumen, 180);
    });
});

async function subirSabana() {
    const fileInput = document.getElementById('archivoSabana');
    const archivo = fileInput?.files?.[0];
    if (!archivo) {
        return Swal.fire('Selecciona un archivo', 'Elige el archivo detalle_calificaciones.xls o .xlsx/.csv.', 'warning');
    }

    const fd = new FormData();
    fd.append('archivo', archivo);
    const periodo = (document.getElementById('periodoOverride')?.value || '').trim();
    if (periodo) fd.append('periodo', periodo);

    Swal.fire({ title: 'Procesando sábana SISEEMS...', text: 'Esto puede tardar unos segundos.', allowOutsideClick: false, didOpen: () => Swal.showLoading() });

    try {
        const res = await fetch('/api/calificaciones/importar-sabana', { method: 'POST', body: fd });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || 'No se pudo importar la sábana.');

        await Swal.fire({
            title: 'Importación Exitosa',
            html: `<div class="text-start small">
                <b>Periodo:</b> ${escHtml(data.periodo)}<br>
                <b>Filas procesadas:</b> ${data.totalFilas}<br>
                <b>Boletas actualizadas:</b> ${data.totalAlumnos}<br>
                <b>Alumnos vinculados en sistema:</b> ${data.alumnosVinculadosEnSistema}<br>
                <b>Sin registro previo en alumnos:</b> ${data.alumnosSinRegistroEnSistema}
            </div>`,
            icon: 'success',
            confirmButtonColor: '#7b1b37'
        });
        fileInput.value = '';
        await cargarResumen();
    } catch (err) {
        Swal.fire('Error al importar', err.message, 'error');
    }
}

async function cargarResumen() {
    const params = new URLSearchParams();
    const p = document.getElementById('filPeriodo')?.value || '';
    const t = document.getElementById('filTurno')?.value || '';
    const s = document.getElementById('filSemestre')?.value || '';
    const g = document.getElementById('filGrupo')?.value || '';
    const q = document.getElementById('filBuscar')?.value || '';
    const riesgo = document.getElementById('filSoloRiesgo')?.checked ? 'true' : 'false';

    if (p) params.set('periodo', p);
    if (t) params.set('turno', t);
    if (s) params.set('semestre', s);
    if (g) params.set('grupo', g);
    if (q) params.set('q', q);
    params.set('soloEnRiesgo', riesgo);

    try {
        const res = await fetch(`/api/calificaciones/resumen?${params.toString()}`);
        if (!res.ok) throw new Error('Error consultando calificaciones.');
        const data = await res.json();

        document.getElementById('kpiTotalAlumnos').innerText = data.totalAlumnos ?? 0;
        document.getElementById('kpiPromedio').innerText = data.promedioPlantel ?? '--';
        document.getElementById('kpiRiesgo').innerText = data.alumnosEnRiesgo ?? 0;

        poblarSelect('filPeriodo', data.periodos || [], data.periodoActivo, false);
        poblarSelect('filTurno', data.turnos || [], t, true);
        poblarSelect('filSemestre', data.semestres || [], s, true);
        poblarSelect('filGrupo', data.grupos || [], g, true);

        const tbody = document.getElementById('tbodyCalificaciones');
        const lista = data.boletas || [];
        if (!lista.length) {
            tbody.innerHTML = '<tr><td colspan="7" class="py-4 text-muted small">No hay boletas que coincidan con los filtros actuales.</td></tr>';
            return;
        }

        tbody.innerHTML = lista.map(b => {
            const pdfUrl = `/api/calificaciones/alumno/${encodeURIComponent(b.noControl)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;
            const badgeAlerta = (b.materiasReprobadas || 0) > 0
                ? `<span class="badge bg-danger">${b.materiasReprobadas} mat.</span>`
                : `<span class="badge bg-success-subtle text-success">Al corriente</span>`;
            return `
                <tr>
                    <td class="fw-bold text-guinda">${escHtml(b.noControl)}</td>
                    <td class="text-start fw-semibold">${escHtml(b.nombreCompleto)}</td>
                    <td class="small">${escHtml(b.carrera || '—')}</td>
                    <td><span class="badge bg-light text-dark border">${escHtml(b.semestre || '')}° ${escHtml(b.grupo || '')} · ${escHtml(b.turno || '')}</span></td>
                    <td class="fw-bold">${b.promedioGeneral ?? 'N/D'}</td>
                    <td>${badgeAlerta}</td>
                    <td>
                        <div class="d-flex justify-content-center gap-1">
                            <button class="btn btn-sm btn-outline-primary rounded-pill" onclick="verDetalleBoleta('${escHtml(b.noControl)}','${escHtml(b.periodo)}')">
                                <i class="bi bi-eye"></i>
                            </button>
                            <a href="${escHtml(pdfUrl)}" target="_blank" class="btn btn-sm btn-outline-danger rounded-pill" title="Descargar Boleta PDF">
                                <i class="bi bi-file-earmark-pdf-fill"></i>
                            </a>
                        </div>
                    </td>
                </tr>`;
        }).join('');
    } catch (err) {
        console.error(err);
    }
}

function poblarSelect(id, valores, actual, incluirTodos) {
    const sel = document.getElementById(id);
    if (!sel) return;
    const prev = actual ?? '';
    let html = incluirTodos ? '<option value="">Todos</option>' : '';
    valores.forEach(v => {
        html += `<option value="${escHtml(v)}" ${v === prev ? 'selected' : ''}>${escHtml(v)}</option>`;
    });
    sel.innerHTML = html;
}

async function verDetalleBoleta(ncontrol, periodo) {
    const modal = new bootstrap.Modal(document.getElementById('modalDetalleBoleta'));
    const body = document.getElementById('cuerpoDetalleBoleta');
    body.innerHTML = '<div class="text-center py-4 text-muted">Cargando boleta...</div>';
    modal.show();

    try {
        const res = await fetch(`/api/calificaciones/alumno/${encodeURIComponent(ncontrol)}`);
        const boletas = await res.json();
        const b = (boletas || []).find(x => x.periodo === periodo) || boletas[0];
        if (!b) {
            body.innerHTML = '<div class="alert alert-warning mb-0">Boleta no encontrada.</div>';
            return;
        }
        document.getElementById('tituloDetalleBoleta').innerText = `${b.nombreCompleto} (${b.noControl}) — ${b.periodo}`;
        document.getElementById('btnPdfDesdeModal').href = `/api/calificaciones/alumno/${encodeURIComponent(b.noControl)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;

        const filas = (b.materias || []).map(m => `
            <tr class="${m.esModuloPadre ? 'table-secondary fw-semibold' : ''}">
                <td class="text-start small">${escHtml(m.nombreAsignatura)}</td>
                <td class="small text-muted">${escHtml(m.nombreDocente || '—')}</td>
                <td>${escHtml(m.parcial1 || '—')}</td>
                <td>${escHtml(m.parcial2 || '—')}</td>
                <td>${escHtml(m.parcial3 || '—')}</td>
                <td>${escHtml(m.asistencia1 || '—')} / ${escHtml(m.asistencia2 || '—')} / ${escHtml(m.asistencia3 || '—')}</td>
                <td class="fw-bold">${escHtml(m.calificacionFinal || '—')}</td>
                <td>${escHtml(m.tipoAcreditacion || '—')}</td>
            </tr>`).join('');

        body.innerHTML = `
            <div class="table-responsive">
                <table class="table table-sm table-bordered align-middle text-center mb-0">
                    <thead class="table-light small">
                        <tr><th class="text-start">Asignatura / Módulo</th><th>Docente</th><th>P1</th><th>P2</th><th>P3</th><th>Asist. (1/2/3)</th><th>Final</th><th>T.A.</th></tr>
                    </thead>
                    <tbody>${filas}</tbody>
                </table>
            </div>`;
    } catch (e) {
        body.innerHTML = '<div class="alert alert-danger mb-0">Error al cargar la boleta.</div>';
    }
}

async function cargarHistorial() {
    const body = document.getElementById('cuerpoHistorialImport');
    body.innerHTML = 'Cargando historial...';
    try {
        const res = await fetch('/api/calificaciones/historial-importaciones');
        if (!res.ok) throw new Error('Sin acceso al historial.');
        const lista = await res.json();
        if (!lista.length) {
            body.innerHTML = '<p class="text-muted text-center mb-0">No hay cargas registradas todavía.</p>';
            return;
        }
        body.innerHTML = `<div class="table-responsive"><table class="table table-sm align-middle mb-0">
            <thead class="table-light small"><tr><th>Fecha</th><th>Archivo</th><th>Periodo</th><th>Alumnos</th><th>Filas</th><th>Usuario</th></tr></thead>
            <tbody>${lista.map(h => `<tr>
                <td class="small">${escHtml(h.fechaImportacion)}</td>
                <td class="small fw-semibold">${escHtml(h.nombreArchivo)}</td>
                <td class="small">${escHtml(h.periodo)}</td>
                <td>${h.totalAlumnos}</td>
                <td>${h.totalFilas}</td>
                <td class="small text-muted">${escHtml(h.subidoPor)}</td>
            </tr>`).join('')}</tbody>
        </table></div>`;
    } catch (e) {
        body.innerHTML = '<div class="alert alert-warning mb-0">Solo disponible para administradores.</div>';
    }
}
