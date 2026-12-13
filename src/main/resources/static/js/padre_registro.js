document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.toggle-pwd').forEach(btn => {
        btn.addEventListener('click', () => {
            const targetId = btn.getAttribute('data-target');
            const input = document.getElementById(targetId);
            const icon = btn.querySelector('i');
            if (!input) return;
            const isPwd = input.type === 'password';
            input.type = isPwd ? 'text' : 'password';
            if (icon) {
                icon.classList.toggle('bi-eye', !isPwd);
                icon.classList.toggle('bi-eye-slash', isPwd);
            }
        });
    });

    const form = document.getElementById('registroPadreForm');
    if (!form) return;

    form.addEventListener('submit', async (e) => {
        e.preventDefault();

        const telefono = (document.getElementById('regTelefono')?.value || '').trim();
        const nombre = (document.getElementById('regNombre')?.value || '').trim();
        const ncontrol = (document.getElementById('regNcontrol')?.value || '').trim().toUpperCase();
        const curp = (document.getElementById('regCurp')?.value || '').trim().toUpperCase();
        const password = document.getElementById('regPassword')?.value || '';
        const confirm = document.getElementById('regPasswordConfirm')?.value || '';

        const digitos = telefono.replace(/\D/g, '');
        if (digitos.length < 10) {
            return Swal.fire('Teléfono inválido', 'Ingresa tu número celular a 10 dígitos.', 'warning');
        }
        if (password.length < 8) {
            return Swal.fire('Contraseña corta', 'La contraseña debe tener al menos 8 caracteres.', 'warning');
        }
        if (password !== confirm) {
            return Swal.fire('No coinciden', 'Las contraseñas ingresadas no coinciden.', 'warning');
        }

        const btn = document.getElementById('btnRegistrarPadre');
        if (btn) btn.disabled = true;

        try {
            const res = await fetch('/api/padre/registro', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ telefono, nombre, ncontrol, curp, password })
            });
            const data = await res.json().catch(() => ({}));
            if (!res.ok) {
                throw new Error(data.error || 'No se pudo completar el registro.');
            }

            await Swal.fire({
                title: 'Cuenta Creada',
                text: `Bienvenido(a) ${data.nombre || ''}. Ya puedes iniciar sesión con tu teléfono ${data.telefono} y tu contraseña.`,
                icon: 'success',
                confirmButtonColor: '#7b1b37'
            });
            window.location.href = '/login';
        } catch (err) {
            Swal.fire({
                title: 'No se pudo registrar',
                text: err.message,
                icon: 'error',
                confirmButtonColor: '#7b1b37'
            });
        } finally {
            if (btn) btn.disabled = false;
        }
    });
});
