let iaCargada = false;
let descriptorFacialGlobal = null;
let fotoPerfilGlobal = null;
let alumnoEdicionId = null;
let adminUID = "ADMIN_DEFAULT";

document.addEventListener('DOMContentLoaded', async () => {
    await cargarEspecialidadesForm();
    cargarModelosIABackground();
    await verificarEdicion();
});

function limpiarTextoSinAcentos(val) {
    return String(val || '')
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .replace(/[^\x20-\x7E]/g, "")
        .replace(/\s+/g, " ")
        .trim()
        .toUpperCase();
}

async function cargarEspecialidadesForm() {
    const selectEsp = document.getElementById('especialidad');
    if (!selectEsp) return;
    try {
        const res = await fetch('/api/configuracion/escolar');
        if (res.ok) {
            const data = await res.json();
            const especialidades = data.especialidades || [];
            selectEsp.innerHTML = '<option value="" disabled selected>-- Seleccionar Carrera --</option>';
            especialidades.forEach(esp => {
                const nomEsp = limpiarTextoSinAcentos(esp.nombre);
                if (!nomEsp) return;
                const opt = document.createElement('option');
                opt.value = nomEsp;
                opt.textContent = nomEsp;
                selectEsp.appendChild(opt);
            });
        }
    } catch (e) { console.error("Error cargando especialidades:", e); }
}

function ajustarTurnos(especialidadSel) {
    const selectTurno = document.getElementById('turno');
    if (!selectTurno) return;
    selectTurno.value = "Matutino";
}

async function verificarEdicion() {
    const urlParams = new URLSearchParams(window.location.search);
    const matEdit = urlParams.get('edit');
    if (!matEdit) return false;

    try {
        const res = await fetch(`/api/alumnos/ncontrol/${matEdit}`);
        if (res.ok) {
            const d = await res.json();
            
            alumnoEdicionId = d.id;

            if (document.getElementById('matricula')) {
                document.getElementById('matricula').value = limpiarTextoSinAcentos(d.ncontrol || d.matricula).replace(/[^A-Z0-9]/g, '');
                document.getElementById('matricula').readOnly = false;
            }
            if (document.getElementById('curp')) document.getElementById('curp').value = limpiarTextoSinAcentos(d.curp).replace(/[^A-Z0-9]/g, '');
            if (document.getElementById('genero')) {
                const g = limpiarTextoSinAcentos(d.genero);
                if (g.startsWith('H') || g.includes('HOMB') || g.includes('MASC')) {
                    document.getElementById('genero').value = 'H';
                } else if (g.startsWith('M') || g.includes('MUJ') || g.includes('FEM')) {
                    document.getElementById('genero').value = 'M';
                } else {
                    document.getElementById('genero').value = g;
                }
            }
            if (document.getElementById('nombre')) document.getElementById('nombre').value = limpiarTextoSinAcentos(d.nombre);
            if (document.getElementById('apepat')) document.getElementById('apepat').value = limpiarTextoSinAcentos(d.apepat || d.primerApellido);
            if (document.getElementById('apemat')) document.getElementById('apemat').value = limpiarTextoSinAcentos(d.apemat || d.segundoApellido);
            if (document.getElementById('email')) document.getElementById('email').value = String(d.email || '').normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/\s+/g, "").toLowerCase();
            if (document.getElementById('celular')) document.getElementById('celular').value = String(d.celular || '').replace(/[^0-9]/g, '');
            if (document.getElementById('direccion')) document.getElementById('direccion').value = limpiarTextoSinAcentos(d.direccion);
            
            if (document.getElementById('especialidad') && d.especialidad) {
                const selectEsp = document.getElementById('especialidad');
                const espLimpia = limpiarTextoSinAcentos(d.especialidad);
                const matchOpt = Array.from(selectEsp.options).find(opt => limpiarTextoSinAcentos(opt.value) === espLimpia);
                if (matchOpt) {
                    selectEsp.value = matchOpt.value;
                } else {
                    const opt = document.createElement('option');
                    opt.value = espLimpia;
                    opt.textContent = espLimpia;
                    selectEsp.appendChild(opt);
                    selectEsp.value = espLimpia;
                }
            }

            if (document.getElementById('grado')) document.getElementById('grado').value = d.grado || '';
            if (document.getElementById('grupo')) document.getElementById('grupo').value = limpiarTextoSinAcentos(d.grupo).replace(/[^A-Z0-9]/g, '');
            if (document.getElementById('turno')) document.getElementById('turno').value = d.turno || 'Matutino';
            if (document.getElementById('estatus_escolar')) document.getElementById('estatus_escolar').value = d.estatus_escolar || d.estatus || 'Activo';
            if (document.getElementById('color_semaforo')) document.getElementById('color_semaforo').value = d.color_semaforo || 'Verde';
            if (document.getElementById('nombretutor')) document.getElementById('nombretutor').value = limpiarTextoSinAcentos(d.nombretutor);
            if (document.getElementById('teltutor')) document.getElementById('teltutor').value = String(d.teltutor || '').replace(/[^0-9]/g, '');
            if (document.getElementById('ocupaciontutor')) document.getElementById('ocupaciontutor').value = limpiarTextoSinAcentos(d.ocupaciontutor);
            
            if (d.descriptor_facial) descriptorFacialGlobal = d.descriptor_facial;
            
            const fotoExistente = d.fotoUrl || d.foto_url || d.foto;
            if (fotoExistente) {
                fotoPerfilGlobal = (fotoExistente.startsWith('/uploads/') && !fotoExistente.includes('?'))
                    ? `${fotoExistente}?v=2`
                    : fotoExistente;
                mostrarFotoPreview(fotoPerfilGlobal);
            }
            
            toggleAula(d.color_semaforo);
            if (d.aula_especifica && document.getElementById('aula_especifica')) document.getElementById('aula_especifica').value = d.aula_especifica;
            return true;
        }
    } catch (e) { console.error("Error al cargar datos para edición:", e); }
    return false;
}

async function cargarModelosIABackground() {
    // La extracción vectorial FaceID se realiza de forma diferida en Punto de Control (escaneo.js)
    // para evitar bloquear el hilo principal de interfaz durante el registro o selección de fotografía.
    iaCargada = true;
}

let streamWebcamAlumno = null;

async function abrirCamaraWebcamAlumno() {
    const video = document.getElementById('videoWebcamAlumno');
    const modalEl = document.getElementById('modalCamaraWebcamAlumno');
    if (!video || !modalEl) return;

    const esLocal = location.hostname === 'localhost' || location.hostname === '127.0.0.1';
    if ((!window.isSecureContext && !esLocal) || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        Swal.fire({
            icon: 'warning',
            title: 'Conexión HTTPS Requerida en iOS / Móvil',
            html: 'En dispositivos iOS (iPhone/iPad) el navegador bloquea la cámara en conexiones <b>HTTP</b>.<br><br>Por favor ingresa mediante <b>HTTPS</b> o usa el botón <b>"Elegir archivo"</b> para tomar la foto directamente con la cámara nativa de tu iPhone.',
            confirmButtonColor: '#7b1b37'
        });
        return;
    }

    try {
        if (streamWebcamAlumno) {
            streamWebcamAlumno.getTracks().forEach(t => t.stop());
        }
        try {
            streamWebcamAlumno = await navigator.mediaDevices.getUserMedia({
                video: { width: { ideal: 640 }, height: { ideal: 480 }, facingMode: 'user' },
                audio: false
            });
        } catch (eConstraint) {
            streamWebcamAlumno = await navigator.mediaDevices.getUserMedia({
                video: true,
                audio: false
            });
        }
        video.setAttribute('playsinline', 'true');
        video.setAttribute('webkit-playsinline', 'true');
        video.muted = true;
        video.playsInline = true;
        video.srcObject = streamWebcamAlumno;
        try { await video.play(); } catch (ePlay) {}

        const modal = new bootstrap.Modal(modalEl);
        modal.show();
    } catch (err) {
        console.error("Error al abrir webcam alumno:", err);
        Swal.fire({
            icon: 'error',
            title: 'Error de Cámara',
            html: 'No se pudo acceder a la cámara. Verifica que hayas otorgado permisos de cámara al navegador (en iOS Safari: toca <b>aA &rarr; Configuración del sitio web &rarr; Cámara: Permitir</b>) o usa el botón de seleccionar archivo para tomar la foto.',
            confirmButtonColor: '#7b1b37'
        });
    }
}

function cerrarCamaraWebcamAlumno() {
    if (streamWebcamAlumno) {
        streamWebcamAlumno.getTracks().forEach(t => t.stop());
        streamWebcamAlumno = null;
    }
    const video = document.getElementById('videoWebcamAlumno');
    if (video) video.srcObject = null;

    const modalEl = document.getElementById('modalCamaraWebcamAlumno');
    if (modalEl) {
        const modal = bootstrap.Modal.getInstance(modalEl);
        if (modal) modal.hide();
    }
}

async function capturarFotoWebcamAlumno() {
    const video = document.getElementById('videoWebcamAlumno');
    const canvas = document.getElementById('canvasWebcamAlumno');
    if (!video || !canvas) return;

    const ctx = canvas.getContext('2d');
    const size = Math.min(video.videoWidth || 640, video.videoHeight || 480);
    const startX = ((video.videoWidth || 640) - size) / 2;
    const startY = ((video.videoHeight || 480) - size) / 2;

    canvas.width = 400;
    canvas.height = 400;
    
    // Espejo para coincidir con la vista previa
    ctx.translate(400, 0);
    ctx.scale(-1, 1);
    ctx.drawImage(video, startX, startY, size, size, 0, 0, 400, 400);

    fotoPerfilGlobal = canvas.toDataURL('image/jpeg', 0.90);
    mostrarFotoPreview(fotoPerfilGlobal);
    cerrarCamaraWebcamAlumno();

    Swal.fire({
        icon: 'success',
        title: 'Foto Capturada',
        text: 'La fotografía del estudiante se ha capturado exitosamente para FaceID y Credenciales.',
        timer: 1800,
        showConfirmButton: false
    });
}

function toggleSpinnerFotoAlumno(mostrar, mensaje = 'Cargando y optimizando fotografía...', exito = false) {
    const spinnerOverlay = document.getElementById('spinnerFotoAlumno');
    const estadoBox = document.getElementById('estadoCargaFotoAlumno');
    const inputArchivo = document.getElementById('inputFotoArchivo');

    if (mostrar) {
        if (spinnerOverlay) {
            spinnerOverlay.classList.remove('d-none');
            spinnerOverlay.classList.add('d-flex');
        }
        if (estadoBox) {
            estadoBox.classList.remove('d-none');
            estadoBox.style.color = '#7b1b37';
            estadoBox.innerHTML = `<span class="spinner-border spinner-border-sm me-1" role="status" aria-hidden="true"></span><span>${mensaje}</span>`;
        }
        if (inputArchivo) inputArchivo.disabled = true;
    } else {
        if (spinnerOverlay) {
            spinnerOverlay.classList.add('d-none');
            spinnerOverlay.classList.remove('d-flex');
        }
        if (inputArchivo) inputArchivo.disabled = false;
        if (estadoBox) {
            if (exito) {
                estadoBox.classList.remove('d-none');
                estadoBox.style.color = '#198754';
                estadoBox.innerHTML = `<i class="bi bi-check-circle-fill me-1"></i><span>Fotografía lista en alta resolución</span>`;
                setTimeout(() => {
                    if (estadoBox) estadoBox.classList.add('d-none');
                }, 2500);
            } else {
                estadoBox.classList.add('d-none');
            }
        }
    }
}

async function cargarFotoDesdeArchivo(event) {
    const file = event.target.files[0];
    if (!file) return;

    // 1. Mostrar spinner de inmediato y ceder un frame al navegador para que se dibuje sin congelarse
    toggleSpinnerFotoAlumno(true, 'Cargando y optimizando fotografía...');
    await new Promise(r => requestAnimationFrame(() => setTimeout(r, 25)));

    const objectUrl = URL.createObjectURL(file);
    const img = new Image();

    img.onload = async () => {
        try {
            if (typeof img.decode === 'function') {
                try { await img.decode(); } catch (e) {}
            }

            const maxDim = 1000;
            const w = img.width || 400;
            const h = img.height || 400;
            const scale = Math.min(1.0, maxDim / Math.max(w, h));
            const nw = Math.max(1, Math.round(w * scale));
            const nh = Math.max(1, Math.round(h * scale));

            const canvasSnap = document.createElement('canvas');
            canvasSnap.width = nw;
            canvasSnap.height = nh;
            const ctxSnap = canvasSnap.getContext('2d');
            ctxSnap.fillStyle = '#ffffff';
            ctxSnap.fillRect(0, 0, nw, nh);
            ctxSnap.drawImage(img, 0, 0, nw, nh);

            // Codificar JPEG de manera asíncrona (toBlob) para no bloquear el hilo principal
            const dataUrl = await new Promise((resolve) => {
                if (typeof canvasSnap.toBlob === 'function') {
                    canvasSnap.toBlob((blob) => {
                        if (!blob) {
                            resolve(canvasSnap.toDataURL('image/jpeg', 0.92));
                            return;
                        }
                        const fr = new FileReader();
                        fr.onloadend = () => resolve(fr.result);
                        fr.onerror = () => resolve(canvasSnap.toDataURL('image/jpeg', 0.92));
                        fr.readAsDataURL(blob);
                    }, 'image/jpeg', 0.92);
                } else {
                    resolve(canvasSnap.toDataURL('image/jpeg', 0.92));
                }
            });

            fotoPerfilGlobal = dataUrl;
            mostrarFotoPreview(fotoPerfilGlobal);
            toggleSpinnerFotoAlumno(false, '', true);
        } catch (err) {
            console.error("Error procesando foto:", err);
            toggleSpinnerFotoAlumno(false);
        } finally {
            URL.revokeObjectURL(objectUrl);
        }
    };

    img.onerror = () => {
        URL.revokeObjectURL(objectUrl);
        toggleSpinnerFotoAlumno(false);
        Swal.fire("Aviso", "No se pudo leer el archivo de imagen seleccionado.", "warning");
    };

    img.src = objectUrl;
}

function mostrarFotoPreview(srcFoto) {
    const imgPrev = document.getElementById('imgFotoPerfilPreview');
    const btnDel = document.getElementById('btnEliminarFoto');

    if (imgPrev) {
        imgPrev.src = srcFoto;
        imgPrev.style.display = 'block';
    }
    if (btnDel) btnDel.style.display = 'inline-block';
}

function eliminarFotoEstudiante() {
    fotoPerfilGlobal = "__DELETE__";
    descriptorFacialGlobal = [];

    const imgPrev = document.getElementById('imgFotoPerfilPreview');
    const inputArchivo = document.getElementById('inputFotoArchivo');
    const btnDel = document.getElementById('btnEliminarFoto');

    if (imgPrev) imgPrev.src = '/img/default_avatar.png';
    if (inputArchivo) inputArchivo.value = '';
    if (btnDel) btnDel.style.display = 'none';

    Swal.fire({
        icon: 'info',
        title: 'Fotografía removida',
        text: 'Se eliminará la fotografía al guardar los cambios.',
        timer: 1500,
        showConfirmButton: false
    });
}

window.abrirCamaraWebcamAlumno = abrirCamaraWebcamAlumno;
window.cerrarCamaraWebcamAlumno = cerrarCamaraWebcamAlumno;
window.capturarFotoWebcamAlumno = capturarFotoWebcamAlumno;
window.cargarFotoDesdeArchivo = cargarFotoDesdeArchivo;
window.eliminarFotoEstudiante = eliminarFotoEstudiante;

const formAlumno = document.getElementById('formAlumno');
if (formAlumno) {
    formAlumno.addEventListener('submit', async (e) => {
        e.preventDefault();
        
        if (!e.target.checkValidity()) {
            e.target.classList.add('was-validated');
            return Swal.fire("Aviso", "Completa los campos obligatorios correctamente.", "warning");
        }

        const matricula = limpiarTextoSinAcentos(document.getElementById('matricula').value).replace(/[^A-Z0-9]/g, '');
        const curp = limpiarTextoSinAcentos(document.getElementById('curp').value).replace(/[^A-Z0-9]/g, '');

        Swal.fire({ title: 'Guardando estudiante...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });

        try {
            const nombre = limpiarTextoSinAcentos(document.getElementById('nombre').value);
            const apepat = limpiarTextoSinAcentos(document.getElementById('apepat').value);
            const apemat = limpiarTextoSinAcentos(document.getElementById('apemat').value);
            
            const nombreCompleto = `${nombre} ${apepat} ${apemat}`.replace(/\s+/g, " ").trim();
            const textoUnicoQR = `${matricula}|${nombreCompleto}`.substring(0, 48).trim();

            const teltutor = String(document.getElementById('teltutor').value || '').replace(/[^0-9]/g, '');
            const alumnoObj = {
                id: alumnoEdicionId || null,
                ncontrol: matricula,
                matricula: matricula,
                curp: curp,
                genero: limpiarTextoSinAcentos(document.getElementById('genero').value),
                nombre: nombre,
                apepat: apepat,
                apemat: apemat,
                primerApellido: apepat,
                segundoApellido: apemat,
                descriptor_facial: descriptorFacialGlobal || [],
                fotoUrl: fotoPerfilGlobal || null,
                foto_url: fotoPerfilGlobal || null,
                foto: fotoPerfilGlobal || null,
                email: String(document.getElementById('email').value || '').normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/\s+/g, "").toLowerCase(),
                celular: String(document.getElementById('celular').value || '').replace(/[^0-9]/g, ''),
                direccion: limpiarTextoSinAcentos(document.getElementById('direccion').value),
                especialidad: limpiarTextoSinAcentos(document.getElementById('especialidad').value),
                grado: String(document.getElementById('grado').value || '').trim(),
                grupo: limpiarTextoSinAcentos(document.getElementById('grupo').value).replace(/[^A-Z0-9]/g, ''),
                turno: document.getElementById('turno').value,
                estatus: document.getElementById('estatus_escolar').value,
                estatus_escolar: document.getElementById('estatus_escolar').value,
                color_semaforo: document.getElementById('color_semaforo').value,
                aula_especifica: document.getElementById('aula_especifica') ? (limpiarTextoSinAcentos(document.getElementById('aula_especifica').value) || "N/A") : "N/A",
                nombretutor: limpiarTextoSinAcentos(document.getElementById('nombretutor').value),
                teltutor: teltutor,
                ocupaciontutor: limpiarTextoSinAcentos(document.getElementById('ocupaciontutor').value),
                qrCode: textoUnicoQR,
                qr_texto: textoUnicoQR, 
                perfil_completo: !!teltutor,
                registradoPor: adminUID
            };

            const res = await fetch('/api/alumnos', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(alumnoObj)
            });

            if (!res.ok) {
                let errMsg = "Error al guardar alumno en servidor.";
                try {
                    const errBody = await res.json();
                    if (errBody && (errBody.error || errBody.mensaje)) {
                        errMsg = errBody.error || errBody.mensaje;
                    }
                } catch (_) {}
                throw new Error(errMsg);
            }

            Swal.fire("Éxito", "Estudiante guardado correctamente con su foto de perfil.", "success")
                .then(() => window.location.href = "/admin/alumnos");

        } catch (error) {
            console.error("Error al guardar alumno:", error);
            Swal.fire("Error Crítico", error.message, "error");
        }
    });
}

function toggleAula(valor) {
    const div = document.getElementById('divAula');
    if (div) div.style.display = (valor === 'Rojo') ? 'block' : 'none';
}