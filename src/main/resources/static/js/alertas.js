// Alertas: personalización de la exportación (nivel + columnas) y descarga de PDF/Excel.
// La configuración aplicada se guarda en el navegador y es la que usan los botones PDF y Excel.
(function () {
    'use strict';

    const CLAVE_ALMACEN = 'alertas.exportacion';
    const ETIQUETAS_NIVEL = {TODAS: 'Todas', AGOTADOS: 'Agotados', CRITICOS: 'Stock bajo'};
    const COLUMNAS = ['codigo', 'nombre', 'principioActivo', 'stock', 'minimo', 'faltante'];
    const ESENCIALES = ['codigo', 'nombre', 'faltante'];

    const selNivel = document.getElementById('exportNivelAlerta');
    const checks = Array.from(document.querySelectorAll('.export-col-check'));
    const btnToggle = document.getElementById('btnToggleCols');
    const btnReset = document.getElementById('btnResetExportConfig');
    const btnAplicar = document.getElementById('btnAplicarExportConfig');
    const badge = document.getElementById('badgeResumenExport');
    const btnPdf = document.getElementById('btn-exportar-pdf');
    const btnExcel = document.getElementById('btn-exportar-excel');
    const modal = document.getElementById('modalConfigExport');
    if (!selNivel || !btnAplicar) return;

    const porDefecto = () => ({nivel: 'TODAS', cols: COLUMNAS.slice()});

    function leer() {
        try {
            const guardada = JSON.parse(localStorage.getItem(CLAVE_ALMACEN));
            const cols = Array.isArray(guardada && guardada.cols) ? guardada.cols.filter(c => COLUMNAS.includes(c)) : [];
            if (guardada && ETIQUETAS_NIVEL[guardada.nivel] && cols.length > 0) {
                return {nivel: guardada.nivel, cols};
            }
        } catch (e) { /* almacenamiento no disponible o dañado: se usa la configuración por defecto */ }
        return porDefecto();
    }

    function guardar(config) {
        try { localStorage.setItem(CLAVE_ALMACEN, JSON.stringify(config)); } catch (e) { /* sin almacenamiento: vale solo esta visita */ }
    }

    let aplicada = leer();

    function pintarModal(config) {
        selNivel.value = config.nivel;
        checks.forEach(c => { c.checked = config.cols.includes(c.value); });
        actualizarControles();
    }

    function colsMarcadas() {
        return checks.filter(c => c.checked).map(c => c.value);
    }

    function pintarBadge() {
        badge.textContent = ETIQUETAS_NIVEL[aplicada.nivel] + ' · ' + aplicada.cols.length +
            (aplicada.cols.length === 1 ? ' col' : ' cols');
    }

    // «Solo esenciales» (Código, Producto y Faltante) cuando están todas marcadas; «Marcar todas» en otro caso.
    // Aplicar se bloquea sin columnas: la exportación necesita al menos una.
    function actualizarControles() {
        const marcadas = colsMarcadas();
        btnToggle.textContent = marcadas.length === COLUMNAS.length ? 'Solo esenciales' : 'Marcar todas';
        btnAplicar.disabled = marcadas.length === 0;
    }

    function exportar(formato) {
        const params = new URLSearchParams();
        params.set('nivel', aplicada.nivel);
        aplicada.cols.forEach(c => params.append('cols', c));
        window.location.href = '/alertas/exportar/' + formato + '?' + params.toString();
    }

    checks.forEach(c => c.addEventListener('change', actualizarControles));

    btnToggle.addEventListener('click', function () {
        const todas = colsMarcadas().length === COLUMNAS.length;
        checks.forEach(c => { c.checked = todas ? ESENCIALES.includes(c.value) : true; });
        actualizarControles();
    });

    btnAplicar.addEventListener('click', function () {
        const cols = colsMarcadas();
        if (cols.length === 0) return;
        aplicada = {nivel: selNivel.value, cols};
        guardar(aplicada);
        pintarBadge();
    });

    btnReset.addEventListener('click', function () {
        aplicada = porDefecto();
        guardar(aplicada);
        pintarModal(aplicada);
        pintarBadge();
    });

    // Cerrar sin aplicar descarta lo que se tocó en el modal
    if (modal) {
        modal.addEventListener('hidden.bs.modal', () => pintarModal(aplicada));
    }

    if (btnPdf) btnPdf.addEventListener('click', () => exportar('pdf'));
    if (btnExcel) btnExcel.addEventListener('click', () => exportar('excel'));

    pintarModal(aplicada);
    pintarBadge();
})();
