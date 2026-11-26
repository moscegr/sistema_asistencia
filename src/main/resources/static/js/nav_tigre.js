// static/js/nav_tigre.js

// 1. Lógica de Redirección
function redirigirAlInicio() {
    const rol = localStorage.getItem('userRole'); 
    const rutas = {
        'admin': '/admin/dashboard',
        'prefecto': '/admin/dashboard',
        'orientacion': '/admin/dashboard',
        'guardia': '/admin/escaneo'
    };

    if (rol && rutas[rol.toLowerCase()]) {
        window.location.href = rutas[rol.toLowerCase()];
    } else {
        window.location.href = '/login';
    }
}

// 2. Cerrar Sesión (Spring Security /logout)
function confirmarCerrarSesion() {
    const nomPlantel = (window.cfgSistemaGlobal && window.cfgSistemaGlobal.nombre_plantel) 
        ? window.cfgSistemaGlobal.nombre_plantel 
        : 'el sistema';
    Swal.fire({
        title: '¿Cerrar Sesión?',
        text: `¿Estás seguro de que deseas salir de ${nomPlantel}?`,
        icon: 'question',
        showCancelButton: true,
        confirmButtonColor: '#7b1b37',
        cancelButtonColor: '#6c757d',
        confirmButtonText: 'Sí, salir',
        cancelButtonText: 'Cancelar'
    }).then((result) => {
        if (result.isConfirmed) {
            localStorage.clear();
            sessionStorage.clear();
            document.cookie = "AuthToken=; path=/; max-age=0; SameSite=Lax";
            window.location.href = "/logout";
        }
    });
}

// 3. EL TOGGLE MAESTRO CON BACKDROP MÓVIL
function asegurarBackdrop() {
    let backdrop = document.getElementById("sidebar-backdrop");
    if (!backdrop) {
        backdrop = document.createElement("div");
        backdrop.id = "sidebar-backdrop";
        document.body.appendChild(backdrop);
        backdrop.addEventListener("click", function() {
            cerrarSidebarMovil();
        });
    }
    return backdrop;
}

function abrirSidebarMovil() {
    const wrapper = document.getElementById("wrapper");
    const backdrop = asegurarBackdrop();
    if (wrapper) wrapper.classList.add("toggled");
    if (backdrop && window.innerWidth <= 991) backdrop.classList.add("show");
}

function cerrarSidebarMovil() {
    const wrapper = document.getElementById("wrapper");
    const backdrop = document.getElementById("sidebar-backdrop");
    if (wrapper) wrapper.classList.remove("toggled");
    if (backdrop) backdrop.classList.remove("show");
}

document.addEventListener("click", function(e) {
    const toggleBtn = e.target.closest("#menu-toggle");
    if (toggleBtn) {
        e.preventDefault();
        const wrapper = document.getElementById("wrapper");
        const backdrop = asegurarBackdrop();
        if (wrapper) {
            const isToggled = wrapper.classList.toggle("toggled");
            if (window.innerWidth <= 991) {
                if (isToggled) backdrop.classList.add("show");
                else backdrop.classList.remove("show");
            }
        }
        return;
    }
    
    // Si hace click en un enlace del sidebar en móvil, cerrar sidebar
    const sbLink = e.target.closest("#sidebar-wrapper a.sb-item, #sidebar-wrapper a.sb-sub");
    if (sbLink && window.innerWidth <= 991) {
        cerrarSidebarMovil();
        return;
    }

    if (window.innerWidth <= 991 && !e.target.closest("#sidebar-wrapper") && !toggleBtn) {
        cerrarSidebarMovil();
    }
});

window.addEventListener("resize", function() {
    if (window.innerWidth > 991) {
        const backdrop = document.getElementById("sidebar-backdrop");
        if (backdrop) backdrop.classList.remove("show");
    }
});

// 4. NAVEGACIÓN INTELIGENTE (Marcar enlace activo automáticamente)
document.addEventListener("DOMContentLoaded", function() {
    asegurarBackdrop();
    const currentPath = window.location.pathname;

    document.querySelectorAll('.sb-item, .sb-sub').forEach(el => {
        el.classList.remove('active');
    });

    const activeLink = document.querySelector(`.sb-body a[href="${currentPath}"]`);

    if (activeLink) {
        activeLink.classList.add('active');
        const parentCollapse = activeLink.closest('.collapse');
        
        if (parentCollapse) {
            parentCollapse.classList.add('show');
            const toggleBtn = document.querySelector(`[aria-controls="${parentCollapse.id}"]`);
            if (toggleBtn) {
                toggleBtn.setAttribute('aria-expanded', 'true');
                toggleBtn.classList.add('active');
            }
        }
    }
});

// 5. EDITAR MI PERFIL (ADMINISTRATIVOS)
async function abrirModalMiPerfil() {
    let modalEl = document.getElementById('modalMiPerfilGenerico');
    if (!modalEl) {
        const div = document.createElement('div');
        div.innerHTML = `
        <div class="modal fade" id="modalMiPerfilGenerico" tabindex="-1" aria-hidden="true" style="z-index: 1080 !important;">
            <div class="modal-dialog modal-dialog-centered">
                <div class="modal-content border-0 shadow-lg" style="border-radius: 15px;">
                    <div class="modal-header bg-guinda text-white">
                        <h5 class="modal-title fw-bold">
                            <i class="bi bi-person-gear me-2"></i>Mi Perfil - Editar Mis Datos
                        </h5>
                        <button type="button" class="btn-close btn-close-white" data-bs-dismiss="modal"></button>
                    </div>
                    <div class="modal-body p-4">
                        <div class="text-center mb-3">
                            <img id="miPerfilAvatarPreview" src="/img/default_avatar.png" alt="Mi Foto" class="rounded-circle border shadow-sm" style="width: 76px; height: 76px; object-fit: cover;" onerror="this.src='/img/default_avatar.png'">
                        </div>
                        <form id="formMiPerfil">
                            <div class="mb-3">
                                <label class="form-label small fw-bold text-dark">Nombre Completo</label>
                                <input type="text" id="miPerfilNombre" class="form-control" required>
                            </div>
                            <div class="mb-3">
                                <label class="form-label small fw-bold text-dark">Correo Institucional</label>
                                <input type="email" id="miPerfilCorreo" class="form-control no-uppercase" style="text-transform: none !important;" required>
                            </div>
                            <div class="mb-3">
                                <label class="form-label small fw-bold text-dark">Nueva Contraseña (Opcional)</label>
                                <div class="input-group">
                                    <input type="password" id="miPerfilPassword" class="form-control no-uppercase" placeholder="Dejar en blanco para conservar actual" style="text-transform: none !important;" autocomplete="new-password">
                                    <button class="btn btn-outline-secondary" type="button" onclick="const p=document.getElementById('miPerfilPassword'); p.type=p.type==='password'?'text':'password';">
                                        <i class="bi bi-eye"></i>
                                    </button>
                                </div>
                            </div>
                        </form>
                    </div>
                    <div class="modal-footer border-0">
                        <button type="button" class="btn btn-light" data-bs-dismiss="modal">Cancelar</button>
                        <button type="button" class="btn btn-guinda px-4" onclick="guardarDatosMiPerfil()">
                            <i class="bi bi-check-circle me-2"></i>Guardar Cambios
                        </button>
                    </div>
                </div>
            </div>
        </div>`;
        document.body.appendChild(div.firstElementChild);
        modalEl = document.getElementById('modalMiPerfilGenerico');
    }

    const currentEmail = localStorage.getItem('userEmail') || localStorage.getItem('userEmailAuth') || '';
    const currentName = localStorage.getItem('userName') || 'Administrador';
    const currentFoto = localStorage.getItem('userFotoUrl') || '/img/default_avatar.png';

    const prevAvatar = document.getElementById('miPerfilAvatarPreview');
    if (prevAvatar) prevAvatar.src = currentFoto || '/img/default_avatar.png';

    document.getElementById('miPerfilNombre').value = currentName;
    document.getElementById('miPerfilCorreo').value = currentEmail;
    document.getElementById('miPerfilPassword').value = '';

    const bsModal = new bootstrap.Modal(modalEl);
    bsModal.show();
}

async function guardarDatosMiPerfil() {
    const nombre = sanitizarTextoSinAcentos(document.getElementById('miPerfilNombre').value).replace(/\s+/g, " ").trim().toUpperCase();
    const correo = sanitizarTextoSinAcentos(document.getElementById('miPerfilCorreo').value).replace(/\s+/g, "").toLowerCase();
    const password = document.getElementById('miPerfilPassword').value;

    if (!nombre || !correo) {
        return Swal.fire("Campos incompletos", "El nombre y el correo son obligatorios.", "warning");
    }

    const currentEmail = localStorage.getItem('userEmail') || localStorage.getItem('userEmailAuth') || correo;

    try {
        Swal.fire({ title: 'Actualizando perfil...', didOpen: () => Swal.showLoading() });

        const payload = { nombre, correo };
        if (password && password.trim() !== '') {
            payload.password = password;
        }

        const res = await fetch(`/api/usuarios/${encodeURIComponent(currentEmail)}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });

        if (!res.ok) throw new Error("No se pudieron guardar los cambios de perfil.");

        localStorage.setItem('userName', nombre);
        localStorage.setItem('userEmail', correo);

        const elUserName = document.getElementById('userName');
        const elBannerName = document.getElementById('userBannerName');
        if (elUserName) elUserName.innerText = nombre;
        if (elBannerName) elBannerName.innerText = nombre;

        const modalEl = document.getElementById('modalMiPerfilGenerico');
        const bsModal = bootstrap.Modal.getInstance(modalEl);
        if (bsModal) bsModal.hide();

        Swal.fire({
            icon: 'success',
            title: '¡Perfil Actualizado!',
            text: 'Tus datos administrativos se actualizaron correctamente.',
            toast: true,
            position: 'bottom-end',
            timer: 3500,
            showConfirmButton: false
        });

    } catch (e) {
        Swal.fire("Error", e.message, "error");
    }
}
window.abrirModalMiPerfil = abrirModalMiPerfil;
window.guardarDatosMiPerfil = guardarDatosMiPerfil;

// 6. SANITIZACIÓN GLOBAL EN TIEMPO REAL (SIN ACENTOS NI CARACTERES ESPECIALES)
function sanitizarTextoSinAcentos(val) {
    return String(val || '')
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .replace(/[^\x20-\x7E]/g, "");
}
window.sanitizarTextoSinAcentos = sanitizarTextoSinAcentos;

document.addEventListener("input", function(e) {
    const el = e.target;
    if (!el || (el.tagName !== "INPUT" && el.tagName !== "TEXTAREA")) return;

    const type = (el.getAttribute("type") || "text").toLowerCase();
    if (["password", "file", "color", "date", "time", "datetime-local", "month", "week", "number", "range", "checkbox", "radio", "hidden"].includes(type)) {
        return;
    }

    // No alterar campos de configuración técnica como URLs, tokens de API o plantillas de WhatsApp
    if (el.classList.contains("no-sanitize") || el.classList.contains("no-uppercase") || (el.id && /^(ws|swalWs|api|url|token|instance)/i.test(el.id))) {
        if (type === "email") {
            const limpioMail = sanitizarTextoSinAcentos(el.value).replace(/\s+/g, "").toLowerCase();
            if (el.value !== limpioMail) el.value = limpioMail;
        }
        return;
    }

    if (type === "email") {
        const start = el.selectionStart;
        const end = el.selectionEnd;
        const limpioMail = sanitizarTextoSinAcentos(el.value).replace(/\s+/g, "").toLowerCase();
        if (el.value !== limpioMail) {
            el.value = limpioMail;
            try { el.setSelectionRange(start, end); } catch (_) {}
        }
        return;
    }

    if (type === "text" || type === "search" || type === "tel" || el.tagName === "TEXTAREA") {
        const limpio = sanitizarTextoSinAcentos(el.value).toUpperCase();
        if (el.value !== limpio) {
            const start = el.selectionStart;
            const end = el.selectionEnd;
            el.value = limpio;
            try { el.setSelectionRange(start, end); } catch (_) {}
        }
    }
}, true);

// 7. CONTROL GLOBAL DE PANTALLA COMPLETA (FULLSCREEN API + FALLBACK iOS)
function esPantallaCompletaActiva() {
    return Boolean(
        document.fullscreenElement ||
        document.webkitFullscreenElement ||
        document.mozFullScreenElement ||
        document.msFullscreenElement ||
        document.body.classList.contains('modo-inmersivo-fullscreen')
    );
}

function actualizarIconosPantallaCompleta() {
    const activo = esPantallaCompletaActiva();
    const iconHeader = document.getElementById('iconHeaderFullscreen');
    const txtHeader = document.getElementById('txtHeaderFullscreen');
    const subHeader = document.getElementById('subHeaderFullscreen');

    if (iconHeader) {
        iconHeader.className = activo ? 'bi bi-fullscreen-exit' : 'bi bi-arrows-fullscreen';
    }
    if (txtHeader) {
        txtHeader.innerText = activo ? 'Salir de pantalla' : 'Pantalla completa';
    }
    if (subHeader) {
        subHeader.innerText = activo ? 'Restaurar vista' : 'Ampliar vista';
    }

    document.querySelectorAll('.btn-toggle-fullscreen').forEach(btn => {
        const icon = btn.querySelector('i');
        const span = btn.querySelector('.lbl-fullscreen-btn');
        if (icon) {
            icon.className = activo ? 'bi bi-fullscreen-exit me-1' : 'bi bi-arrows-fullscreen me-1';
        }
        if (span) {
            span.innerText = activo ? 'Salir Pantalla Completa' : 'Pantalla Completa';
        }
    });
}

async function togglePantallaCompleta() {
    const docEl = document.documentElement;
    const isNativeFS = Boolean(
        document.fullscreenElement ||
        document.webkitFullscreenElement ||
        document.mozFullScreenElement ||
        document.msFullscreenElement
    );

    if (isNativeFS) {
        try {
            if (document.exitFullscreen) await document.exitFullscreen();
            else if (document.webkitExitFullscreen) await document.webkitExitFullscreen();
            else if (document.mozCancelFullScreen) await document.mozCancelFullScreen();
            else if (document.msExitFullscreen) await document.msExitFullscreen();
        } catch (e) {
            console.warn("Error al salir de pantalla completa:", e);
        }
        document.body.classList.remove('modo-inmersivo-fullscreen');
        actualizarIconosPantallaCompleta();
        return;
    }

    if (document.body.classList.contains('modo-inmersivo-fullscreen')) {
        document.body.classList.remove('modo-inmersivo-fullscreen');
        actualizarIconosPantallaCompleta();
        return;
    }

    const reqFS = docEl.requestFullscreen || docEl.webkitRequestFullscreen || docEl.mozRequestFullScreen || docEl.msRequestFullscreen;
    if (reqFS) {
        try {
            await reqFS.call(docEl);
            actualizarIconosPantallaCompleta();
            return;
        } catch (err) {
            console.warn("Fullscreen API nativo no permitido o en iOS Safari, activando modo inmersivo:", err);
        }
    }

    // Fallback para iOS Safari (iPhone) donde requestFullscreen en documentElement no está soportado por Apple
    document.body.classList.add('modo-inmersivo-fullscreen');
    cerrarSidebarMovil();
    window.scrollTo({ top: 0, behavior: 'smooth' });
    actualizarIconosPantallaCompleta();

    const isIOS = /iPad|iPhone|iPod/.test(navigator.userAgent) && !window.MSStream;
    const isStandalone = window.navigator.standalone === true || window.matchMedia('(display-mode: standalone)').matches;
    if (isIOS && !isStandalone && typeof Swal !== 'undefined') {
        Swal.fire({
            icon: 'info',
            title: 'Modo Inmersivo Activado',
            html: '<small>Se ocultó el menú lateral para maximizar el área de trabajo.<br><b>Tip en iPhone/iPad:</b> Toca el botón <b>Compartir</b> <i class="bi bi-box-arrow-up"></i> en Safari y selecciona <b>"Agregar a pantalla de inicio"</b> para abrir el sistema a pantalla completa real sin barras del navegador.</small>',
            toast: true,
            position: 'bottom-end',
            timer: 5000,
            showConfirmButton: false
        });
    }
}

['fullscreenchange', 'webkitfullscreenchange', 'mozfullscreenchange', 'MSFullscreenChange'].forEach(evt => {
    document.addEventListener(evt, actualizarIconosPantallaCompleta);
});

window.togglePantallaCompleta = togglePantallaCompleta;
