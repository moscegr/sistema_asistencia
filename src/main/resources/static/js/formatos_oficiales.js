/**
 * Formatos Oficiales Compartidos — CBTis 134
 * Genera, previsualiza responsivamente, exporta a PDF e imprime exactamente
 * los formatos oficiales de Pase de Salida, Justificante e Incidencia.
 */
(function (global) {
    'use strict';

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

    const MESES_ES = [
        "ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO",
        "JULIO", "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"
    ];

    function esc(val) {
        return String(val == null ? '' : val)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function normalizarTexto(texto) {
        return String(texto || '')
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .replace(/\s+/g, " ")
            .trim()
            .toUpperCase();
    }

    function construirNombreAlumno(doc, alumno) {
        const al = alumno || {};
        if (al.nombreCompleto) return String(al.nombreCompleto).trim().toUpperCase();
        const nom = al.nombre || '';
        const pat = al.apepat || al.primerApellido || '';
        const mat = al.apemat || al.segundoApellido || '';
        const armado = `${nom} ${pat} ${mat}`.replace(/\s+/g, ' ').trim();
        if (armado) return armado.toUpperCase();
        return String(doc?.nombreFull || doc?.nombre || al.matricula || al.ncontrol || doc?.matricula || doc?.id_alumno || '').trim().toUpperCase();
    }

    function parsearFechaPartes(fechaStr) {
        if (!fechaStr) {
            const h = new Date();
            return { y: h.getFullYear(), m: h.getMonth() + 1, d: h.getDate() };
        }
        const s = String(fechaStr).trim();
        const isoMatch = s.match(/^(\d{4})-(\d{1,2})-(\d{1,2})/);
        if (isoMatch) {
            return { y: parseInt(isoMatch[1], 10), m: parseInt(isoMatch[2], 10), d: parseInt(isoMatch[3], 10) };
        }
        const dmyMatch = s.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})/);
        if (dmyMatch) {
            return { y: parseInt(dmyMatch[3], 10), m: parseInt(dmyMatch[2], 10), d: parseInt(dmyMatch[1], 10) };
        }
        const parsed = new Date(s);
        if (!isNaN(parsed.getTime())) {
            return { y: parsed.getFullYear(), m: parsed.getMonth() + 1, d: parsed.getDate() };
        }
        const h = new Date();
        return { y: h.getFullYear(), m: h.getMonth() + 1, d: h.getDate() };
    }

    function formatearFechaLargaLower(fechaStr) {
        const p = parsearFechaPartes(fechaStr);
        const mes = (MESES_ES[p.m - 1] || '').toLowerCase();
        return `${p.d} de ${mes} de ${p.y}`;
    }

    function formatearFechaFalta(fechaStr) {
        if (!fechaStr) return "";
        const s = String(fechaStr).trim();
        const isoMatch = s.match(/^(\d{4})-(\d{1,2})-(\d{1,2})/);
        if (isoMatch) {
            const dia = String(parseInt(isoMatch[3], 10)).padStart(2, '0');
            const mes = MESES_ES[parseInt(isoMatch[2], 10) - 1] || isoMatch[2];
            return `${dia} DE ${mes}`;
        }
        return s.toUpperCase();
    }

    function formatearRangoFechas(fechaInicioStr, fechaFinStr) {
        if (!fechaInicioStr && !fechaFinStr) return { prefijo: "el día", texto: "" };
        const fIni = String(fechaInicioStr || fechaFinStr).trim();
        const fFin = String(fechaFinStr || fechaInicioStr).trim();

        if (fIni === fFin) {
            return { prefijo: "el día", texto: formatearFechaFalta(fIni).toUpperCase() };
        }

        const pIni = fIni.match(/^(\d{4})-(\d{1,2})-(\d{1,2})/);
        const pFin = fFin.match(/^(\d{4})-(\d{1,2})-(\d{1,2})/);
        if (!pIni || !pFin) {
            return { prefijo: "los días", texto: `${fIni} AL ${fFin}`.toUpperCase() };
        }

        const diaIni = parseInt(pIni[3], 10);
        const mesIni = parseInt(pIni[2], 10) - 1;
        const anioIni = pIni[1];

        const diaFin = parseInt(pFin[3], 10);
        const mesFin = parseInt(pFin[2], 10) - 1;
        const anioFin = pFin[1];

        if (mesIni === mesFin && anioIni === anioFin) {
            return { prefijo: "los días", texto: `${diaIni} AL ${diaFin} DE ${MESES_ES[mesIni]}` };
        }
        if (anioIni === anioFin) {
            return { prefijo: "los días", texto: `${diaIni} DE ${MESES_ES[mesIni]} AL ${diaFin} DE ${MESES_ES[mesFin]}` };
        }
        return {
            prefijo: "los días",
            texto: `${diaIni} DE ${MESES_ES[mesIni]} ${anioIni} AL ${diaFin} DE ${MESES_ES[mesFin]} ${anioFin}`
        };
    }

    function resolverDatosPlantel(cfg) {
        const c = cfg || {};
        const nombreOficial = c.nombre_oficial_plantel || c.nombre_plantel || 'Centro de Bachillerato Tecnológico Industrial y de Servicios';
        const nombreCorto = c.nombre_plantel || c.nombre_oficial_plantel || 'CBTIS 134';
        const cct = c.cct_escuela || c.cct_plantel || '12DCT0001L';
        const ciudad = c.ciudad_plantel || 'Chilpancingo de los Bravo, Guerrero';
        const responsableOrientacion = c.responsable_orientacion || 'ORIENTACIÓN EDUCATIVA';
        let slogan = (c.slogan_plantel || '"PORQUE EL PRESTIGIO SE GANA CON ESFUERZO, SOMOS CBTIS 134"').trim();
        if (slogan && !slogan.startsWith('"') && !slogan.startsWith('“')) {
            slogan = `"${slogan}"`;
        }
        const direccion = c.direccion_plantel || 'Carretera Nacional México-Acapulco, km. 275.5, Col. Salubridad, Chilpancingo, Gro.';
        const telefono = c.telefono_escuela || '7474723464';
        return { nombreOficial, nombreCorto, cct, ciudad, responsableOrientacion, slogan, direccion, telefono };
    }

    /**
     * 1. Formato oficial de Pase de Salida Individual (hoja amarilla)
     */
    function construirHtmlPase(pase, alumno, cfg) {
        const p = pase || {};
        const al = alumno || {};
        const plantel = resolverDatosPlantel(cfg);

        const nombreCompleto = construirNombreAlumno(p, al);
        const grado = al.grado || p.grado || '';
        const grupo = al.grupo || p.grupo || '';
        const especialidad = String(al.especialidad || p.especialidad || '').toUpperCase();
        const folio = p.folio_pase || (String(p._id || '').split('-').pop()) || '0001';
        const fecha = p.fecha || (() => {
            const d = new Date();
            return `${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`;
        })();
        const hora = p.hora_salida || p.hora || '--:--';
        const motivo = String(p.motivo || 'ASUNTOS PERSONALES / MÉDICOS').toUpperCase();
        const orientacionResp = (cfg && cfg.responsable_orientacion) ? cfg.responsable_orientacion : 'Sello y Firma';

        return `
            <div class="hoja-pase" data-doc-type="pase" data-doc-width-px="720">
                <div class="cabecera">
                    <div class="logo-izq">
                        <img src="/img/logoMujerGob.png" crossorigin="anonymous" alt="Gobierno">
                    </div>
                    <div class="texto-inst">
                        Dirección General de Educación Tecnológica y de Servicios<br>
                        <span class="nombre-oficial-plantel">${esc(plantel.nombreOficial)}</span><br>
                        Departamento de Servicios Escolares<br>
                        Oficina de Orientación Educativa<br>
                        <div class="titulo-doc">PASE DE SALIDA INDIVIDUAL.</div>
                    </div>
                    <div class="logo-der">
                        <img src="/img/logoSep.png" crossorigin="anonymous" alt="SEP">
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
                        <span class="linea-dato" style="text-align: center;">${esc(fecha)}</span>
                    </div>
                </div>

                <div class="cuerpo">
                    <div class="linea-cuerpo">
                        <span>Por medio del presente se les solicita permitan la salida del alumno (a):</span>
                        <span class="dato dato-xl text-center fw-bold">${esc(nombreCompleto)}</span>
                    </div>
                    <div class="linea-cuerpo">
                        <span>del</span>
                        <span class="dato dato-sm text-center fw-bold">${esc(grado)}</span>
                        <span>SEMESTRE, GRUPO: “</span>
                        <span class="dato dato-sm text-center fw-bold">${esc(grupo)}</span>
                        <span>” ESPECIALIDAD</span>
                        <span class="dato dato-lg text-center fw-bold">${esc(especialidad)}</span>
                        <span style="margin-left:6px;">Hora de Salida:</span>
                        <span class="dato dato-med text-center fw-bold">${esc(hora)}</span>
                    </div>
                    <div class="linea-motivo">
                        <span>horas por motivo de</span>
                        <span class="dato-mot text-center fw-bold">${esc(motivo)}</span>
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
            </div>
        `.trim();
    }

    /**
     * 2. Formato oficial de Justificante de Inasistencias
     * opts.dobleCopia = true (Expediente Admin: 2 tantos + línea de corte en hoja carta)
     * opts.dobleCopia = false (Portal Padres: 1 solo tanto de media hoja carta)
     */
    function construirHtmlJustificante(justificante, alumno, cfg, opts) {
        const j = justificante || {};
        const al = alumno || {};
        const dobleCopia = !opts || opts.dobleCopia !== false;
        const plantel = resolverDatosPlantel(cfg);

        const nombreCompleto = construirNombreAlumno(j, al);
        const grado = al.grado || j.grado || '';
        const grupo = al.grupo || j.grupo || '';
        const especialidad = String(al.especialidad || j.especialidad || '').toUpperCase();
        const folio = j.folio_justificante || j.id || j._id || '0001';
        const fechaEmi = formatearFechaLargaLower(j.fecha_expedicion || j.fecha || j.inasistencia_dia);
        const motivo = String(j.motivo_detalle || j.motivo || 'ASUNTOS DE SALUD / PERSONALES').toUpperCase();

        let prefijo = j.prefijo_fecha || "el día";
        let textoFecha = j.inasistencia_texto ? String(j.inasistencia_texto).toUpperCase() : "";

        if (!textoFecha) {
            if (j.tipo_inasistencia === 'RANGO'
                || (j.fecha_inicio && j.fecha_fin && j.fecha_inicio !== j.fecha_fin)
                || (j.inasistencia_dia && String(j.inasistencia_dia).includes(' al '))) {
                let fIni = j.fecha_inicio;
                let fFin = j.fecha_fin;
                if (!fIni && j.inasistencia_dia && String(j.inasistencia_dia).includes(' al ')) {
                    const partes = String(j.inasistencia_dia).split(' al ');
                    fIni = partes[0].trim();
                    fFin = (partes[1] || '').trim();
                }
                const rango = formatearRangoFechas(fIni, fFin);
                prefijo = rango.prefijo;
                textoFecha = rango.texto;
            } else {
                const fechaUnica = j.inasistencia_dia || j.fecha_inicio || '';
                prefijo = "el día";
                textoFecha = formatearFechaFalta(fechaUnica).toUpperCase();
            }
        }

        const tantoHtml = `
            <div class="diseno-justificante-estilo bg-white">
                <div>
                    <div class="d-flex align-items-center justify-content-between" style="gap: 8px;">
                        <div class="d-flex align-items-center" style="gap: 10px; flex-shrink: 0;">
                            <img src="/img/logo_sep_educacion.png" alt="Educación SEP" crossorigin="anonymous" style="height: 13.5mm; width: auto; object-fit: contain;">
                            <img src="/img/logo_dgeti_oficial.png" alt="DGETI" crossorigin="anonymous" style="height: 14mm; width: auto; object-fit: contain;">
                        </div>
                        <div class="text-end flex-grow-1 px-1" style="line-height: 1.18;">
                            <div style="font-size: 10.5pt; font-weight: 700; color: #1f1f1f;">SEMS</div>
                            <div style="font-size: 8.5pt; font-weight: 700; color: #111; text-transform: uppercase;">${esc(plantel.nombreCorto.toUpperCase())}</div>
                            <div style="font-size: 7.8pt; font-weight: 700; color: #111; margin-top: 1px;">${esc(plantel.cct.toUpperCase())}</div>
                        </div>
                        <div style="flex-shrink: 0;">
                            <img src="/img/logo_joven_patria.png" alt="Emblema Nacional" crossorigin="anonymous" style="height: 21mm; width: auto; object-fit: contain;">
                        </div>
                    </div>

                    <div class="text-end fw-bold" style="margin-top: 1mm; padding-right: 20mm; font-size: 10.5pt;">
                        <span>FOLIO: ${esc(folio)}</span>
                    </div>

                    <div class="text-center fw-bold" style="margin-top: 1mm; font-size: 10.5pt;">
                        <span>${esc(plantel.ciudad)}</span>; a <span>${esc(fechaEmi)}</span>
                    </div>

                    <div class="fw-bold" style="margin-top: 2mm; font-size: 10.5pt; line-height: 1.2;">
                        CC. CATEDRÁTICOS DE ESTA INSTITUCIÓN<br>
                        PRESENTE.
                    </div>
                </div>

                <div style="margin-top: 1.5mm;">
                    <div class="fw-bold" style="font-size: 10.5pt; text-align: justify; line-height: 1.55;">
                        De la manera más atenta se les pide JUSTIFICAR la inasistencia del alumno:
                        <span class="text-uppercase border-bottom-dark" style="min-width: 65mm;">${esc(nombreCompleto || '\u00A0')}</span>
                        <span style="white-space: nowrap;">del <span class="border-bottom-dark" style="min-width: 8mm;">${esc(grado || '\u00A0')}</span>° semestre</span>,
                        <span style="white-space: nowrap;">grupo: "<span class="border-bottom-dark" style="min-width: 8mm;">${esc(grupo || '\u00A0')}</span>"</span> de la
                        especialidad de <span class="text-uppercase border-bottom-dark" style="min-width: 48mm;">${esc(especialidad || '\u00A0')}</span>
                        <span>${esc(prefijo)}</span> <span class="text-uppercase border-bottom-dark" style="min-width: 35mm;">${esc(textoFecha || '\u00A0')}</span> del año en curso,
                        por motivos <span class="text-uppercase border-bottom-dark" style="min-width: 55mm;">${esc(motivo)}</span>.
                    </div>

                    <div class="fw-bold" style="margin-top: 2mm; font-size: 10pt; color: #2b2b2b;">
                        Sin más por el momento, les envío un cordial saludo.
                    </div>
                </div>

                <div class="text-center" style="margin-top: 1mm;">
                    <div class="fw-bold" style="font-size: 10pt; color: #2b2b2b; margin-bottom: 7mm;">Atentamente</div>
                    <div style="border-top: 1.5px solid #000; display: inline-block; min-width: 72mm; padding-top: 1mm; line-height: 1.15;">
                        <div class="fw-bold text-uppercase" style="font-size: 10pt; color: #000;">${esc(plantel.responsableOrientacion.toUpperCase())}</div>
                        <div class="fw-bold" style="font-size: 9.5pt; color: #2b2b2b;">Orientación Educativa</div>
                    </div>
                </div>

                <div class="text-center" style="margin-top: 1mm; line-height: 1.15;">
                    <div class="just-barra-institucional"></div>
                    <div class="fw-bold" style="font-size: 8.2pt; color: #2b2b2b;">${esc(plantel.slogan.toUpperCase())}</div>
                    <div style="font-size: 7.2pt; font-weight: 600; color: #444;">${esc(plantel.direccion)}</div>
                    <div style="font-size: 7.2pt; font-weight: 600; color: #444;">Tel. <span>${esc(plantel.telefono)}</span></div>
                </div>
            </div>
        `.trim();

        if (!dobleCopia) {
            return `<div class="diseno-justificante-estilo bg-white" data-doc-type="justificante-simple" data-doc-width-px="816" style="box-shadow: 0 3px 12px rgba(0,0,0,0.12);">${tantoHtml.replace(/^<div class="diseno-justificante-estilo bg-white">/, '').replace(/<\/div>$/, '')}</div>`;
        }

        return `
            <div class="hoja-carta-doble-justificante" data-doc-type="justificante-doble" data-doc-width-px="816">
                ${tantoHtml}
                <div class="just-linea-corte">
                    <span style="font-size: 8pt; color: #666; line-height: 1; padding-right: 4px;">&#9986;</span>
                    <div style="flex-grow: 1; border-top: 1.5px dashed #666666; height: 0;"></div>
                    <span style="font-size: 8pt; color: #666; line-height: 1; padding-left: 4px;">&#9986;</span>
                </div>
                ${tantoHtml}
            </div>
        `.trim();
    }

    /**
     * 3. Formato oficial de Reporte de Incidencia (17 puntos del reglamento con óvalos)
     */
    function construirHtmlIncidencia(incidencia, alumno, cfg) {
        const inc = incidencia || {};
        const al = alumno || {};
        const plantel = resolverDatosPlantel(cfg);

        const nombreCompleto = construirNombreAlumno(inc, al);
        const grado = al.grado || inc.grado || '';
        const grupo = al.grupo || inc.grupo || '';
        const especialidad = String(al.especialidad || inc.especialidad || '').toUpperCase();
        const folio = inc.folio_incidencia || inc.id || inc._id || 'INC-0001';
        const tutor = String(al.nombretutor || al.nombreTutor || inc.tutor || inc.nombretutor || 'PADRE DE FAMILIA O TUTOR').toUpperCase();

        const fechaSrc = inc.fecha || inc.fecha_registro || inc.fecharegistro || '';
        const fp = parsearFechaPartes(fechaSrc);
        const dia = String(fp.d).padStart(2, '0');
        const mes = MESES_ES[fp.m - 1] || '';
        const anio = String(fp.y);

        const faltasRaw = Array.isArray(inc.faltas_checklist)
            ? inc.faltas_checklist
            : (inc.faltas_checklist ? [String(inc.faltas_checklist)] : []);
        const faltasNorm = faltasRaw.map(normalizarTexto);
        const textoOtro = String(inc.descripcion_detallada || inc.descripcion || '').trim().toUpperCase();

        const filasFaltasHtml = PUNTOS_OFICIALES_INCIDENCIA.map((punto, idx) => {
            const pNorm = normalizarTexto(punto);
            const esOtro = idx === PUNTOS_OFICIALES_INCIDENCIA.length - 1;
            const estaMarcada = faltasNorm.some(fn => fn === pNorm || fn.includes(pNorm) || (esOtro && fn.includes('OTRO')))
                || (esOtro && textoOtro.length > 0);
            const clsOvalo = estaMarcada ? 'ovalo-falta marcado' : 'ovalo-falta';

            if (esOtro) {
                return `
                    <div class="fila-falta-item py-1">
                        <div style="flex-grow: 1; max-width: 88%;">
                            <span class="fw-bold text-muted me-1">&gt;</span>
                            <span class="fw-bold text-uppercase">OTRO (ESPECIFIQUE):</span>
                            <span class="border-bottom-dark fw-bold text-uppercase" style="min-width: 190px; display: inline-block; padding-left: 6px; text-align: left;">${esc(textoOtro || '\u00A0')}</span>
                        </div>
                        <div class="${clsOvalo}">X</div>
                    </div>
                `;
            }

            return `
                <div class="fila-falta-item">
                    <div style="max-width: 88%;">
                        <span class="fw-bold text-muted me-1">&gt;</span>
                        <span>${esc(punto)}</span>
                    </div>
                    <div class="${clsOvalo}">X</div>
                </div>
            `;
        }).join('');

        return `
            <div class="formato-incidencia-oficial" data-doc-type="incidencia" data-doc-width-px="816">
                <div>
                    <div class="d-flex align-items-center justify-content-between mb-2" style="gap: 10px;">
                        <div class="d-flex align-items-center" style="gap: 8px; flex-shrink: 0;">
                            <img src="/img/logo_sep_educacion.png" crossorigin="anonymous" alt="Secretaría de Educación Pública" style="height: 14mm; width: auto; object-fit: contain;">
                            <div style="height: 12mm; border-left: 1.5px solid #a0a0a0; margin: 0 4px;"></div>
                            <img src="/img/logo_dgeti_oficial.png" crossorigin="anonymous" alt="DGETI" style="height: 13.5mm; width: auto; object-fit: contain;">
                        </div>
                        <div class="text-end" style="line-height: 1.18; flex-grow: 1; padding: 0 8px;">
                            <div style="font-size: 10pt; font-weight: 700; color: #1f1f1f;">SEMS</div>
                            <div class="fw-bold text-uppercase" style="font-size: 8.8pt; color: #7b1b37;">${esc(plantel.nombreCorto)}</div>
                            <div class="fw-bold" style="font-size: 7.8pt; color: #444; margin-top: 1px;">${esc(plantel.cct)}</div>
                        </div>
                        <div style="flex-shrink: 0;">
                            <img src="/img/logo_joven_patria.png" crossorigin="anonymous" alt="Joven Patria con Bandera" style="height: 15mm; width: auto; object-fit: contain;">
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
                        <span>${esc(plantel.ciudad.toUpperCase())}</span>;
                        A <span class="border-bottom-dark" style="min-width: 25px;">${esc(dia)}</span>
                        DE <span class="border-bottom-dark" style="min-width: 80px;">${esc(mes)}</span>
                        DEL <span class="border-bottom-dark" style="min-width: 45px;">${esc(anio)}</span>.
                    </div>

                    <div class="mb-2 p-2 rounded" style="background-color: #fafafa; border: 1px solid #e2e8f0; font-size: 9pt; line-height: 1.6;">
                        <div>
                            <span class="fw-bold">NOMBRE DEL ALUMNO (A):</span>
                            <span class="border-bottom-dark fw-bold text-uppercase" style="width: 68%; text-align: left; padding-left: 8px;">${esc(nombreCompleto || '\u00A0')}</span>
                        </div>
                        <div class="d-flex justify-content-between align-items-center mt-1 flex-wrap gap-2">
                            <div>
                                <span class="fw-bold">SEMESTRE:</span>
                                <span class="border-bottom-dark fw-bold" style="min-width: 30px;">${esc(grado || '\u00A0')}</span>
                            </div>
                            <div>
                                <span class="fw-bold">GRUPO:</span>
                                <span class="border-bottom-dark fw-bold" style="min-width: 30px;">${esc(grupo || '\u00A0')}</span>
                            </div>
                            <div style="flex-grow: 1; margin-left: 10px;">
                                <span class="fw-bold">ESPECIALIDAD:</span>
                                <span class="border-bottom-dark fw-bold text-uppercase" style="min-width: 140px; text-align: left; padding-left: 6px;">${esc(especialidad || '\u00A0')}</span>
                            </div>
                        </div>
                    </div>

                    <div class="mb-2">
                        <div class="fw-bold text-uppercase mb-1" style="font-size: 8.8pt; letter-spacing: 0.5px; color: #111;">
                            FALTA EN LAS QUE INCURRE:
                        </div>
                        <div>${filasFaltasHtml}</div>
                    </div>
                </div>

                <div>
                    <div class="d-flex justify-content-around text-center mt-2 mb-1" style="page-break-inside: avoid;">
                        <div style="width: 44%;">
                            <div style="height: 36px;"></div>
                            <div style="border-top: 1.5px solid #000; width: 100%; margin-bottom: 4px;"></div>
                            <div class="fw-bold text-uppercase" style="font-size: 7.8pt; color: #000;">
                                Nombre y Firma de Orientación Educativa
                            </div>
                            <div class="fw-bold text-uppercase" style="font-size: 7.5pt; color: #555;">
                                ${esc(plantel.responsableOrientacion)}
                            </div>
                        </div>
                        <div style="width: 44%;">
                            <div style="height: 36px;"></div>
                            <div style="border-top: 1.5px solid #000; width: 100%; margin-bottom: 4px;"></div>
                            <div class="fw-bold text-uppercase" style="font-size: 7.8pt; color: #000;">
                                Nombre y Firma de Enterado del Padre de Familia o Tutor
                            </div>
                            <div class="fw-bold text-uppercase" style="font-size: 7.5pt; color: #555; min-height: 12px;">
                                ${esc(tutor)}
                            </div>
                        </div>
                    </div>

                    <div class="p-1 px-2 my-1 rounded text-center fw-bold" style="background: #f8f9fa; border: 1px solid #dee2e6; font-size: 7pt; line-height: 1.25; color: #222;">
                        AL RECIBIR ESTE REPORTE, DISPONE DE 24 HORAS PARA ENTREGARLO A LA OFICINA DE ORIENTACIÓN EDUCATIVA EL PADRE DE FAMILIA O TUTOR CON COPIA DE LA CREDENCIAL DE ELECTOR VIGENTE.
                    </div>

                    <div class="text-center mt-1" style="line-height: 1.15;">
                        <div class="just-barra-institucional mb-1"></div>
                        <div class="fw-bold" style="font-size: 7.5pt; color: #2b2b2b;">${esc(plantel.slogan.toUpperCase())}</div>
                        <div style="font-size: 6.8pt; font-weight: 600; color: #444;">${esc(plantel.direccion)}</div>
                        <div style="font-size: 6.8pt; font-weight: 600; color: #444;">Tel. <span>${esc(plantel.telefono)}</span></div>
                    </div>
                </div>
            </div>
        `.trim();
    }

    function ajustarEscalaVistaPrevia(cuerpoEl) {
        if (!cuerpoEl) return;
        const outer = cuerpoEl.querySelector('.doc-preview-scale-outer');
        const inner = cuerpoEl.querySelector('.doc-preview-scale-inner');
        const docNode = inner ? inner.firstElementChild : null;
        if (!outer || !inner || !docNode) return;

        inner.style.transform = 'none';
        inner.style.marginBottom = '0px';

        const anchoDisponible = Math.max((cuerpoEl.clientWidth || window.innerWidth) - 16, 260);
        const anchoDocAttr = parseFloat(docNode.getAttribute('data-doc-width-px') || '0');
        const anchoDoc = Math.max(docNode.offsetWidth || anchoDocAttr || 780, 320);
        const altoDoc = docNode.offsetHeight || docNode.scrollHeight || 500;

        const escala = Math.min(0.92, anchoDisponible / anchoDoc);
        inner.style.transform = `scale(${escala})`;
        const espacioVerticalRecortado = Math.max(0, altoDoc * (1 - escala));
        inner.style.marginBottom = `-${Math.round(espacioVerticalRecortado)}px`;
    }

    function mostrarEnModal({ modalId, tituloId, cuerpoId, titulo, html, nombreArchivo, docType }) {
        const tituloEl = document.getElementById(tituloId);
        const cuerpoEl = document.getElementById(cuerpoId);
        if (tituloEl) {
            tituloEl.innerHTML = `<i class="bi bi-file-earmark-text me-2"></i>${esc(titulo || 'Vista Previa de Documento')}`;
        }
        if (cuerpoEl) {
            cuerpoEl.innerHTML = `
                <div class="doc-preview-scale-outer">
                    <div class="doc-preview-scale-inner">
                        ${html}
                    </div>
                </div>
            `;
        }

        global.__formatoOficialActivo = {
            html,
            nombreArchivo: nombreArchivo || 'Documento_Escolar',
            docType: docType || 'pase',
            titulo: titulo || 'Documento'
        };

        const modalEl = document.getElementById(modalId);
        if (modalEl && typeof bootstrap !== 'undefined') {
            if (!modalEl.dataset.scaleListenerAttached) {
                modalEl.addEventListener('shown.bs.modal', () => {
                    const c = document.getElementById(cuerpoId);
                    ajustarEscalaVistaPrevia(c);
                });
                window.addEventListener('resize', () => {
                    if (modalEl.classList.contains('show')) {
                        ajustarEscalaVistaPrevia(document.getElementById(cuerpoId));
                    }
                });
                modalEl.dataset.scaleListenerAttached = '1';
            }
            const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
            modal.show();
            setTimeout(() => ajustarEscalaVistaPrevia(cuerpoEl), 80);
        }
    }

    async function esperarImagenes(container) {
        const imgs = Array.from(container.querySelectorAll('img'));
        await Promise.all(imgs.map(img => {
            if (img.complete) return Promise.resolve();
            return new Promise(res => {
                img.onload = res;
                img.onerror = res;
            });
        }));
    }

    async function descargarPdf() {
        const activo = global.__formatoOficialActivo;
        if (!activo || !activo.html) {
            if (typeof Swal !== 'undefined') Swal.fire("Atención", "No hay documento para exportar.", "warning");
            return;
        }
        if (typeof html2pdf === 'undefined') {
            if (typeof Swal !== 'undefined') Swal.fire("Error", "Librería PDF no disponible.", "error");
            return;
        }

        const esDobleODocCarta = activo.docType === 'justificante-doble' || activo.docType === 'incidencia' || activo.docType === 'justificante-simple';
        const tituloArchivo = `${activo.nombreArchivo || 'Documento_Escolar'}.pdf`;

        if (typeof Swal !== 'undefined') {
            Swal.fire({ title: 'Generando PDF...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
        }

        const staging = document.createElement('div');
        staging.style.position = 'fixed';
        staging.style.left = '0';
        staging.style.top = '0';
        staging.style.width = activo.docType === 'pase' ? '740px' : '216mm';
        staging.style.background = '#ffffff';
        staging.style.zIndex = '-1';
        staging.style.pointerEvents = 'none';
        staging.innerHTML = activo.html;
        document.body.appendChild(staging);

        try {
            await esperarImagenes(staging);
            if (document.fonts && document.fonts.ready) {
                await document.fonts.ready;
            }
            const targetEl = staging.firstElementChild || staging;
            const opt = esDobleODocCarta
                ? {
                    margin: 0,
                    filename: tituloArchivo,
                    image: { type: 'jpeg', quality: 0.98 },
                    html2canvas: { scale: 2, useCORS: true, scrollY: 0, scrollX: 0 },
                    jsPDF: { unit: 'mm', format: [216, 279], orientation: 'portrait' }
                }
                : {
                    margin: [10, 10, 10, 10],
                    filename: tituloArchivo,
                    image: { type: 'jpeg', quality: 0.98 },
                    html2canvas: { scale: 2, useCORS: true, scrollY: 0, scrollX: 0 },
                    jsPDF: { unit: 'mm', format: 'letter', orientation: 'portrait' }
                };

            await html2pdf().set(opt).from(targetEl).save();
            if (typeof Swal !== 'undefined') Swal.close();
        } catch (e) {
            console.error("Error generando PDF oficial:", e);
            if (typeof Swal !== 'undefined') Swal.fire("Error", "No se pudo generar el archivo PDF.", "error");
        } finally {
            staging.remove();
        }
    }

    function imprimir() {
        const activo = global.__formatoOficialActivo;
        if (!activo || !activo.html) return;

        const win = window.open('', '_blank');
        if (!win) {
            if (typeof Swal !== 'undefined') Swal.fire("Atención", "Permite las ventanas emergentes para imprimir.", "info");
            return;
        }
        win.document.write(`
            <!DOCTYPE html>
            <html lang="es">
            <head>
                <meta charset="UTF-8">
                <title>${esc(activo.titulo || activo.nombreArchivo || 'Documento')}</title>
                <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css" rel="stylesheet">
                <link href="/css/formatos_oficiales.css" rel="stylesheet">
                <style>
                    body { margin: 0; padding: 0; background: #fff; display: flex; justify-content: center; }
                    @media screen { body { padding: 12px; background: #f3f4f6; } }
                </style>
            </head>
            <body>
                ${activo.html}
                <script>
                    window.addEventListener('load', function () {
                        setTimeout(function () {
                            window.focus();
                            window.print();
                            window.close();
                        }, 300);
                    });
                <\/script>
            </body>
            </html>
        `);
        win.document.close();
    }

    global.FormatosOficiales = {
        PUNTOS_OFICIALES_INCIDENCIA,
        esc,
        construirHtmlPase,
        construirHtmlJustificante,
        construirHtmlIncidencia,
        mostrarEnModal,
        descargarPdf,
        imprimir
    };
})(window);
