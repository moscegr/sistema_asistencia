let timerCalif = null;
let timerBuscarCrud = null;
let paginaActual = 1;
let totalPaginas = 1;
let esAdminCalif = false;

function escHtml(s) {
    return String(s ?? '').replace(/[&<>"']/g, c => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
}

function formatearSemestre(semRaw) {
    const s = String(semRaw || '').trim().toUpperCase();
    if (!s) return '';
    if (/^\d+$/.test(s)) return `${s}°`;
    const mapa = {
        'PRIMER': '1°', 'PRIMERO': '1°', 'SEGUNDO': '2°', 'TERCER': '3°', 'TERCERO': '3°',
        'CUARTO': '4°', 'QUINTO': '5°', 'SEXTO': '6°', 'SEPTIMO': '7°', 'SÉPTIMO': '7°', 'OCTAVO': '8°'
    };
    for (const [k, v] of Object.entries(mapa)) {
        if (s.includes(k)) return v;
    }
    return s;
}

document.addEventListener('DOMContentLoaded', () => {
    esAdminCalif = document.getElementById('wrapper')?.getAttribute('data-is-admin') === 'true';

    cargarResumen();

    document.getElementById('btnPrevalidarSabana')?.addEventListener('click', prevalidarSabana);
    document.getElementById('btnConfirmarImportacion')?.addEventListener('click', confirmarImportacionSabana);
    document.getElementById('btnVerHistorial')?.addEventListener('click', cargarHistorial);
    document.getElementById('btnNuevaBoleta')?.addEventListener('click', () => abrirModalFormBoleta(null));
    document.getElementById('btnBuscarAlumnoCrud')?.addEventListener('click', () => autocompletarAlumnoCrud(false));
    document.getElementById('crudNoControl')?.addEventListener('input', () => {
        if (timerBuscarCrud) clearTimeout(timerBuscarCrud);
        const val = (document.getElementById('crudNoControl')?.value || '').trim();
        if (val.length >= 8) {
            timerBuscarCrud = setTimeout(() => autocompletarAlumnoCrud(true), 350);
        } else {
            const st = document.getElementById('estadoBusquedaAlumnoCrud');
            if (st) st.innerText = '';
        }
    });
    document.getElementById('crudNoControl')?.addEventListener('blur', () => {
        const val = (document.getElementById('crudNoControl')?.value || '').trim();
        if (val.length >= 6 && !document.getElementById('crudNombre')?.value?.trim()) {
            autocompletarAlumnoCrud(true);
        }
    });
    document.getElementById('crudNoControl')?.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
            e.preventDefault();
            autocompletarAlumnoCrud(false);
        }
    });
    document.getElementById('btnAgregarMateriaCrud')?.addEventListener('click', () => agregarFilaMateriaCrud({}));
    document.getElementById('formBoletaCrud')?.addEventListener('submit', guardarBoletaCrud);

    document.getElementById('btnEliminarPeriodoCompleto')?.addEventListener('click', () => eliminarPorFiltro('TODO'));
    document.getElementById('btnEliminarGrupoActual')?.addEventListener('click', () => eliminarPorFiltro('GRUPO'));
    document.getElementById('btnLimpiarSinAlumno')?.addEventListener('click', () => eliminarPorFiltro('SIN_ALUMNO'));

    ['filPeriodo', 'filTurno', 'filSemestre', 'filGrupo', 'filVinculacion', 'filSoloRiesgo', 'filPageSize'].forEach(id => {
        document.getElementById(id)?.addEventListener('change', () => {
            paginaActual = 1;
            cargarResumen();
        });
    });
    document.getElementById('filBuscar')?.addEventListener('input', () => {
        if (timerCalif) clearTimeout(timerCalif);
        timerCalif = setTimeout(() => {
            paginaActual = 1;
            cargarResumen();
        }, 200);
    });

    document.getElementById('btnPagPrev')?.addEventListener('click', () => {
        if (paginaActual > 1) {
            paginaActual--;
            cargarResumen();
        }
    });
    document.getElementById('btnPagNext')?.addEventListener('click', () => {
        if (paginaActual < totalPaginas) {
            paginaActual++;
            cargarResumen();
        }
    });
});

async function prevalidarSabana() {
    const fileInput = document.getElementById('archivoSabana');
    const archivo = fileInput?.files?.[0];
    if (!archivo) {
        return Swal.fire('Selecciona un archivo', 'Elige el archivo detalle_calificaciones.xls o .xlsx/.csv.', 'warning');
    }

    const fd = new FormData();
    fd.append('archivo', archivo);
    const periodo = (document.getElementById('periodoOverride')?.value || '').trim();
    if (periodo) fd.append('periodo', periodo);

    Swal.fire({ title: 'Validando sábana contra Alumnos...', text: 'Verificando matrículas, CURPs y estructura sin modificar la base de datos.', allowOutsideClick: false, didOpen: () => Swal.showLoading() });

    try {
        const res = await fetch('/api/calificaciones/prevalidar-sabana', { method: 'POST', body: fd });
        const d = await res.json().catch(() => ({}));
        Swal.close();
        if (!res.ok) throw new Error(d.error || 'No se pudo validar el archivo.');

        renderizarModalPrevalidacion(d);
        new bootstrap.Modal(document.getElementById('modalPrevalidacion')).show();
    } catch (err) {
        Swal.fire('Error de validación', err.message, 'error');
    }
}

function renderizarModalPrevalidacion(d) {
    const cont = document.getElementById('cuerpoPrevalidacion');
    const tablaSinReg = (d.muestraSinRegistro || []).map(x => `
        <tr>
            <td class="fw-bold">${escHtml(x.noControl)}</td>
            <td>${escHtml(x.curp || '—')}</td>
            <td class="text-start">${escHtml(x.nombre)}</td>
            <td>${escHtml(x.semestre || '')} ${escHtml(x.grupo || '')}</td>
        </tr>`).join('') || '<tr><td colspan="4" class="text-muted py-3">Todos los alumnos del archivo existen en tu base de Alumnos.</td></tr>';

    const tablaCurp = (d.muestraPorCurp || []).map(x => `
        <tr>
            <td>${escHtml(x.noControlSiseems)}</td>
            <td class="fw-bold text-primary">${escHtml(x.noControlSistema)}</td>
            <td>${escHtml(x.curp)}</td>
            <td class="text-start">${escHtml(x.nombre)}</td>
        </tr>`).join('') || '<tr><td colspan="4" class="text-muted py-3">No hubo diferencias de matrícula con coincidencia por CURP.</td></tr>';

    const tablaFaltantes = (d.muestraSistemaSinBoleta || []).map(x => `
        <tr>
            <td class="fw-bold">${escHtml(x.ncontrol)}</td>
            <td>${escHtml(x.curp || '—')}</td>
            <td class="text-start">${escHtml(x.nombre)}</td>
            <td>${escHtml(x.grado || '')}° ${escHtml(x.grupo || '')}</td>
        </tr>`).join('') || '<tr><td colspan="4" class="text-muted py-3">Todos los alumnos del sistema aparecen en este archivo.</td></tr>';

    const advHtml = (d.advertencias && d.advertencias.length)
        ? `<div class="alert alert-warning small py-2"><b>Advertencias de formato (${d.filasInvalidas} filas omitidas):</b> ${escHtml(d.advertencias.slice(0, 3).join(' | '))}</div>`
        : '';

    cont.innerHTML = `
        <div class="d-flex flex-wrap justify-content-between align-items-center mb-3">
            <div>Periodo detectado: <span class="badge bg-dark">${escHtml(d.periodoDetectado)}</span></div>
            <div class="small text-muted">Filas válidas: <b>${d.totalFilas}</b> · Alumnos en tu sistema: <b>${d.totalAlumnosSistema}</b></div>
        </div>
        ${advHtml}
        <div class="row g-2 mb-3 text-center">
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-light"><div class="small text-muted">En Archivo</div><div class="fs-5 fw-bold">${d.totalBoletasArchivo}</div></div></div>
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-success-subtle"><div class="small text-success">Por No. Control</div><div class="fs-5 fw-bold text-success">${d.coincidenPorNcontrol}</div></div></div>
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-info-subtle"><div class="small text-info-emphasis">Por CURP</div><div class="fs-5 fw-bold text-info-emphasis">${d.coincidenPorCurp}</div></div></div>
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-warning-subtle"><div class="small text-warning-emphasis">Sin Registro</div><div class="fs-5 fw-bold text-warning-emphasis">${d.sinRegistroEnAlumnos}</div></div></div>
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-light"><div class="small text-muted">Sobrescribirá</div><div class="fs-5 fw-bold text-primary">${d.boletasExistentesEnPeriodo}</div></div></div>
            <div class="col-6 col-md-2"><div class="p-2 border rounded bg-light"><div class="small text-muted">Sistema s/ Boleta</div><div class="fs-5 fw-bold text-secondary">${d.alumnosSistemaSinBoleta}</div></div></div>
        </div>

        <ul class="nav nav-tabs small" role="tablist">
            <li class="nav-item"><button class="nav-link active" data-bs-toggle="tab" data-bs-target="#tabPreSinReg" type="button">Sin registro en Alumnos (${d.sinRegistroEnAlumnos})</button></li>
            <li class="nav-item"><button class="nav-link" data-bs-toggle="tab" data-bs-target="#tabPreCurp" type="button">Coinciden por CURP (${d.coincidenPorCurp})</button></li>
            <li class="nav-item"><button class="nav-link" data-bs-toggle="tab" data-bs-target="#tabPreFaltantes" type="button">En sistema sin boleta (${d.alumnosSistemaSinBoleta})</button></li>
        </ul>
        <div class="tab-content border border-top-0 p-2" style="max-height: 260px; overflow-y: auto;">
            <div class="tab-pane fade show active" id="tabPreSinReg">
                <table class="table table-sm text-center mb-0 small"><thead class="table-light"><tr><th>No. Control</th><th>CURP</th><th class="text-start">Nombre</th><th>Sem/Gpo</th></tr></thead><tbody>${tablaSinReg}</tbody></table>
            </div>
            <div class="tab-pane fade" id="tabPreCurp">
                <table class="table table-sm text-center mb-0 small"><thead class="table-light"><tr><th>Control SISEEMS</th><th>Control Sistema</th><th>CURP</th><th class="text-start">Nombre</th></tr></thead><tbody>${tablaCurp}</tbody></table>
            </div>
            <div class="tab-pane fade" id="tabPreFaltantes">
                <table class="table table-sm text-center mb-0 small"><thead class="table-light"><tr><th>No. Control</th><th>CURP</th><th class="text-start">Nombre</th><th>Grupo</th></tr></thead><tbody>${tablaFaltantes}</tbody></table>
            </div>
        </div>`;
}

async function confirmarImportacionSabana() {
    const fileInput = document.getElementById('archivoSabana');
    const archivo = fileInput?.files?.[0];
    if (!archivo) return;

    const soloVinculados = !!document.getElementById('chkSoloVinculados')?.checked;
    const sincronizarPorCurp = !!document.getElementById('chkSincronizarCurp')?.checked;

    const fd = new FormData();
    fd.append('archivo', archivo);
    const periodo = (document.getElementById('periodoOverride')?.value || '').trim();
    if (periodo) fd.append('periodo', periodo);
    fd.append('soloVinculados', String(soloVinculados));
    fd.append('sincronizarPorCurp', String(sincronizarPorCurp));

    bootstrap.Modal.getInstance(document.getElementById('modalPrevalidacion'))?.hide();
    Swal.fire({ title: 'Importando sábana SISEEMS...', text: 'Guardando boletas validadas...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });

    try {
        const res = await fetch('/api/calificaciones/importar-sabana', { method: 'POST', body: fd });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || 'No se pudo importar la sábana.');

        await Swal.fire({
            title: 'Importación Exitosa',
            html: `<div class="text-start small">
                <b>Periodo:</b> ${escHtml(data.periodo)}<br>
                <b>Filas procesadas:</b> ${data.totalFilas}<br>
                <b>Boletas guardadas:</b> ${data.totalAlumnos}<br>
                <b>Vinculadas a alumnos:</b> ${data.alumnosVinculadosEnSistema}<br>
                <b>Omitidas sin alumno:</b> ${data.boletasOmitidasSinAlumno ?? 0}
            </div>`,
            icon: 'success',
            confirmButtonColor: '#7b1b37'
        });
        fileInput.value = '';
        paginaActual = 1;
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
    const v = document.getElementById('filVinculacion')?.value || '';
    const q = document.getElementById('filBuscar')?.value || '';
    const ps = document.getElementById('filPageSize')?.value || '50';
    const riesgo = document.getElementById('filSoloRiesgo')?.checked ? 'true' : 'false';

    if (p) params.set('periodo', p);
    if (t) params.set('turno', t);
    if (s) params.set('semestre', s);
    if (g) params.set('grupo', g);
    if (v) params.set('vinculacion', v);
    if (q) params.set('q', q);
    params.set('soloEnRiesgo', riesgo);
    params.set('page', String(paginaActual));
    params.set('pageSize', ps);

    try {
        const res = await fetch(`/api/calificaciones/resumen?${params.toString()}`);
        if (!res.ok) throw new Error('Error consultando calificaciones.');
        const data = await res.json();

        document.getElementById('kpiTotalAlumnos').innerText = data.totalAlumnos ?? 0;
        document.getElementById('kpiPromedio').innerText = data.promedioPlantel ?? '--';
        document.getElementById('kpiRiesgo').innerText = data.alumnosEnRiesgo ?? 0;
        document.getElementById('kpiVinculados').innerText = data.totalVinculados ?? 0;
        document.getElementById('kpiSinRegistro').innerText = data.totalSinRegistro ?? 0;

        poblarSelect('filPeriodo', data.periodos || [], data.periodoActivo, false);
        poblarSelect('filTurno', data.turnos || [], t, true);
        poblarSelect('filSemestre', data.semestres || [], s, true);
        poblarSelect('filGrupo', data.grupos || [], g, true);

        paginaActual = data.page || 1;
        totalPaginas = data.totalPages || 1;
        document.getElementById('lblPaginaActual').innerText = `${paginaActual} / ${totalPaginas}`;
        document.getElementById('btnPagPrev').disabled = paginaActual <= 1;
        document.getElementById('btnPagNext').disabled = paginaActual >= totalPaginas;

        const lista = data.boletas || [];
        document.getElementById('lblPaginacionInfo').innerText = `Mostrando ${lista.length} de ${data.totalAlumnos ?? 0} boletas`;

        const tbody = document.getElementById('tbodyCalificaciones');
        if (!lista.length) {
            tbody.innerHTML = '<tr><td colspan="6" class="py-4 text-center text-muted small">No hay boletas que coincidan con los filtros actuales.</td></tr>';
            return;
        }

        tbody.innerHTML = lista.map(b => {
            const pdfUrl = `/api/calificaciones/alumno/${encodeURIComponent(b.noControl)}/boleta.pdf?periodo=${encodeURIComponent(b.periodo)}`;
            const badgeAlerta = (b.materiasReprobadas || 0) > 0
                ? `<span class="badge bg-danger">${b.materiasReprobadas} mat.</span>`
                : `<span class="badge bg-success-subtle text-success">Al corriente</span>`;
            const badgeVinc = b.vinculadoAlumno
                ? `<span class="badge bg-success-subtle text-success border ms-1" style="font-size:0.65rem;">Vinculado</span>`
                : `<span class="badge bg-warning-subtle text-warning-emphasis border ms-1" style="font-size:0.65rem;">Sin alumno</span>`;
            const semTxt = formatearSemestre(b.semestre);
            const gpoTxt = [semTxt, escHtml(b.grupo || '')].filter(Boolean).join(' ');

            const botonesAdmin = esAdminCalif
                ? `<button class="btn btn-sm btn-outline-warning text-dark rounded-pill" onclick="abrirModalFormBoleta('${escHtml(b.id)}')" title="Editar Boleta">
                       <i class="bi bi-pencil-fill"></i>
                   </button>
                   <button class="btn btn-sm btn-outline-danger rounded-pill" onclick="eliminarBoletaIndividual('${escHtml(b.id)}','${escHtml(b.nombreCompleto)}')" title="Eliminar Boleta">
                       <i class="bi bi-trash3-fill"></i>
                   </button>`
                : '';

            return `
                <tr>
                    <td class="text-start ps-3">
                        <div class="fw-semibold small">${escHtml(b.nombreCompleto)}</div>
                        <div class="small text-guinda fw-bold">${escHtml(b.noControl)}${badgeVinc}</div>
                    </td>
                    <td class="text-start small col-carrera-wrap">${escHtml(b.carrera || '—')}</td>
                    <td class="text-center">
                        <span class="badge bg-light text-dark border">${gpoTxt}</span>
                        <div class="text-muted" style="font-size: 0.7rem;">${escHtml(b.turno || '')}</div>
                    </td>
                    <td class="text-center fw-bold">${b.promedioGeneral ?? 'N/D'}</td>
                    <td class="text-center">${badgeAlerta}</td>
                    <td class="text-center">
                        <div class="d-flex justify-content-center gap-1 flex-wrap">
                            <button class="btn btn-sm btn-outline-primary rounded-pill" onclick="verDetalleBoleta('${escHtml(b.noControl)}','${escHtml(b.periodo)}')" title="Ver Calificaciones">
                                <i class="bi bi-eye"></i>
                            </button>
                            ${botonesAdmin}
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

// ─── CRUD Individual de Boletas ────────────────────────────────────────────────

async function abrirModalFormBoleta(id) {
    const modalEl = document.getElementById('modalFormBoleta');
    const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
    document.getElementById('formBoletaCrud').reset();
    document.getElementById('crudBoletaId').value = id || '';
    document.getElementById('tbodyMateriasCrud').innerHTML = '';
    const stCrud = document.getElementById('estadoBusquedaAlumnoCrud');
    if (stCrud) { stCrud.className = 'd-block mt-1 text-muted'; stCrud.innerText = ''; }

    if (!id) {
        document.getElementById('tituloModalFormBoleta').innerText = 'Nueva Boleta';
        const periodoActual = document.getElementById('filPeriodo')?.value || '';
        if (periodoActual) document.getElementById('crudPeriodo').value = periodoActual;
        agregarFilaMateriaCrud({});
        modal.show();
        return;
    }

    document.getElementById('tituloModalFormBoleta').innerText = 'Editar Boleta';
    try {
        const res = await fetch(`/api/calificaciones/${encodeURIComponent(id)}`);
        if (!res.ok) throw new Error('No se encontró la boleta.');
        const b = await res.json();
        document.getElementById('crudNoControl').value = b.noControl || '';
        document.getElementById('crudPeriodo').value = b.periodo || '';
        document.getElementById('crudCurp').value = b.curp || '';
        document.getElementById('crudNombre').value = b.nombreCompleto || '';
        document.getElementById('crudCarrera').value = b.carrera || '';
        document.getElementById('crudSemestre').value = b.semestre || '';
        document.getElementById('crudGrupo').value = b.grupo || '';
        document.getElementById('crudTurno').value = b.turno || '';
        document.getElementById('crudGeneracion').value = b.generacion || '';
        (b.materias && b.materias.length ? b.materias : [{}]).forEach(m => agregarFilaMateriaCrud(m));
        modal.show();
    } catch (err) {
        Swal.fire('Error', err.message, 'error');
    }
}

async function autocompletarAlumnoCrud(silencioso = false) {
    const nc = (document.getElementById('crudNoControl')?.value || '').trim().toUpperCase();
    const st = document.getElementById('estadoBusquedaAlumnoCrud');
    if (!nc) {
        if (!silencioso) Swal.fire('Falta No. Control', 'Escribe el número de control primero.', 'warning');
        return;
    }
    if (st) { st.className = 'd-block mt-1 text-muted'; st.innerText = 'Buscando en base de alumnos...'; }
    try {
        const res = await fetch(`/api/calificaciones/buscar-alumno/${encodeURIComponent(nc)}`);
        const al = await res.json().catch(() => ({}));
        if (!res.ok || !al.encontrado) {
            throw new Error(al.error || 'No se encontró ese número de control en Alumnos.');
        }
        document.getElementById('crudNoControl').value = al.ncontrol || nc;
        document.getElementById('crudNombre').value = al.nombreCompleto || '';
        document.getElementById('crudCurp').value = al.curp || '';
        document.getElementById('crudCarrera').value = al.carrera || '';
        document.getElementById('crudSemestre').value = al.semestre || '';
        document.getElementById('crudGrupo').value = al.grupo || '';
        document.getElementById('crudTurno').value = (al.turno || '').toUpperCase();
        const genInput = document.getElementById('crudGeneracion');
        if (genInput && !genInput.value && (al.ncontrol || nc).match(/^\d{2}/)) {
            const yy = parseInt((al.ncontrol || nc).substring(0, 2), 10);
            if (yy >= 18 && yy <= 40) genInput.value = `${2000 + yy}-${2003 + yy}`;
        }
        if (st) {
            st.className = 'd-block mt-1 text-success fw-semibold';
            st.innerText = `Alumno encontrado: ${al.nombreCompleto}`;
        }
    } catch (err) {
        if (st) {
            st.className = 'd-block mt-1 text-warning-emphasis';
            st.innerText = err.message;
        }
        if (!silencioso) Swal.fire('No encontrado', err.message, 'info');
    }
}

function agregarFilaMateriaCrud(m) {
    const tbody = document.getElementById('tbodyMateriasCrud');
    const tr = document.createElement('tr');
    tr.innerHTML = `
        <td><input type="text" class="form-control form-control-sm mat-clave" value="${escHtml(m.claveMateria || '')}" placeholder="Clave"></td>
        <td><input type="text" class="form-control form-control-sm mat-nombre" value="${escHtml(m.nombreAsignatura || '')}" required placeholder="Nombre de la asignatura"></td>
        <td><input type="text" class="form-control form-control-sm mat-docente" value="${escHtml(m.nombreDocente || '')}" placeholder="Docente"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-p1" value="${escHtml(m.parcial1 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-p2" value="${escHtml(m.parcial2 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-p3" value="${escHtml(m.parcial3 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-a1" value="${escHtml(m.asistencia1 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-a2" value="${escHtml(m.asistencia2 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-a3" value="${escHtml(m.asistencia3 || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-final" value="${escHtml(m.calificacionFinal || '')}"></td>
        <td><input type="text" class="form-control form-control-sm text-center mat-ta" value="${escHtml(m.tipoAcreditacion || '')}" placeholder="A/NA"></td>
        <td><button type="button" class="btn btn-sm btn-outline-danger btn-quitar-mat" title="Quitar"><i class="bi bi-x-lg"></i></button></td>`;
    tr.querySelector('.btn-quitar-mat').addEventListener('click', () => tr.remove());
    tbody.appendChild(tr);
}

async function guardarBoletaCrud(e) {
    e.preventDefault();
    const id = document.getElementById('crudBoletaId').value;
    const materias = Array.from(document.querySelectorAll('#tbodyMateriasCrud tr')).map(tr => ({
        claveMateria: tr.querySelector('.mat-clave').value.trim(),
        nombreAsignatura: tr.querySelector('.mat-nombre').value.trim(),
        nombreDocente: tr.querySelector('.mat-docente').value.trim(),
        parcial1: tr.querySelector('.mat-p1').value.trim(),
        parcial2: tr.querySelector('.mat-p2').value.trim(),
        parcial3: tr.querySelector('.mat-p3').value.trim(),
        asistencia1: tr.querySelector('.mat-a1').value.trim(),
        asistencia2: tr.querySelector('.mat-a2').value.trim(),
        asistencia3: tr.querySelector('.mat-a3').value.trim(),
        calificacionFinal: tr.querySelector('.mat-final').value.trim(),
        tipoAcreditacion: tr.querySelector('.mat-ta').value.trim()
    })).filter(m => m.nombreAsignatura);

    if (materias.length === 0) {
        return Swal.fire('Sin materias', 'Agrega al menos una asignatura a la boleta.', 'warning');
    }

    const payload = {
        noControl: document.getElementById('crudNoControl').value.trim().toUpperCase(),
        periodo: document.getElementById('crudPeriodo').value.trim(),
        curp: document.getElementById('crudCurp').value.trim().toUpperCase(),
        nombreCompleto: document.getElementById('crudNombre').value.trim().toUpperCase(),
        carrera: document.getElementById('crudCarrera').value.trim(),
        semestre: document.getElementById('crudSemestre').value.trim(),
        grupo: document.getElementById('crudGrupo').value.trim().toUpperCase(),
        turno: document.getElementById('crudTurno').value.trim().toUpperCase(),
        generacion: document.getElementById('crudGeneracion').value.trim(),
        materias
    };

    const url = id ? `/api/calificaciones/${encodeURIComponent(id)}` : '/api/calificaciones';
    const method = id ? 'PUT' : 'POST';

    try {
        const res = await fetch(url, {
            method,
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || 'No se pudo guardar la boleta.');
        bootstrap.Modal.getInstance(document.getElementById('modalFormBoleta'))?.hide();
        await Swal.fire('Guardada', 'La boleta se guardó correctamente.', 'success');
        await cargarResumen();
    } catch (err) {
        Swal.fire('Error', err.message, 'error');
    }
}

async function eliminarBoletaIndividual(id, nombre) {
    const conf = await Swal.fire({
        title: '¿Eliminar boleta?',
        text: `Se eliminará la boleta de ${nombre} en el periodo actual.`,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#dc3545',
        confirmButtonText: 'Sí, eliminar'
    });
    if (!conf.isConfirmed) return;

    const res = await fetch(`/api/calificaciones/${encodeURIComponent(id)}`, { method: 'DELETE' });
    if (res.ok) {
        await cargarResumen();
    } else {
        Swal.fire('Error', 'No se pudo eliminar la boleta.', 'error');
    }
}

async function eliminarPorFiltro(modo) {
    const periodo = document.getElementById('filPeriodo')?.value || '';
    if (!periodo) return Swal.fire('Sin periodo', 'No hay un periodo activo seleccionado.', 'info');

    const params = new URLSearchParams({ periodo });
    let titulo = '';
    let texto = '';

    if (modo === 'TODO') {
        titulo = `¿Eliminar TODAS las boletas de "${periodo}"?`;
        texto = 'Esta acción borrará todas las calificaciones cargadas en ese periodo y no se puede deshacer.';
    } else if (modo === 'GRUPO') {
        const g = document.getElementById('filGrupo')?.value || '';
        const t = document.getElementById('filTurno')?.value || '';
        const s = document.getElementById('filSemestre')?.value || '';
        if (!g && !t && !s) {
            return Swal.fire('Falta filtro', 'Selecciona primero al menos Turno, Semestre o Grupo para borrar un subconjunto.', 'warning');
        }
        if (g) params.set('grupo', g);
        if (t) params.set('turno', t);
        if (s) params.set('semestre', s);
        titulo = '¿Eliminar boletas del grupo/filtro actual?';
        texto = `Periodo: ${periodo} ${s ? '· ' + s : ''} ${g ? '· Grupo ' + g : ''} ${t ? '· ' + t : ''}`;
    } else if (modo === 'SIN_ALUMNO') {
        params.set('soloSinAlumno', 'true');
        titulo = `¿Limpiar boletas sin alumno en "${periodo}"?`;
        texto = 'Se eliminarán únicamente las boletas que no tienen un alumno coincidente en la base de Alumnos.';
    }

    const conf = await Swal.fire({
        title: titulo,
        text: texto,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonColor: '#dc3545',
        confirmButtonText: 'Sí, eliminar'
    });
    if (!conf.isConfirmed) return;

    const res = await fetch(`/api/calificaciones/periodo?${params.toString()}`, { method: 'DELETE' });
    const data = await res.json().catch(() => ({}));
    if (res.ok) {
        await Swal.fire('Eliminadas', `Se eliminaron ${data.eliminadas ?? 0} boletas de ${data.periodo}.`, 'success');
        paginaActual = 1;
        await cargarResumen();
    } else {
        Swal.fire('Error', data.error || 'No se pudieron eliminar las boletas.', 'error');
    }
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
            <thead class="table-light small"><tr><th>Fecha</th><th>Archivo</th><th>Periodo</th><th>Boletas</th><th>Filas</th><th>Usuario</th></tr></thead>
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
