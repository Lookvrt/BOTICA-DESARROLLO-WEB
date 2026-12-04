document.addEventListener("DOMContentLoaded", function () {
    let chartInstance = null;
    const canvas = document.getElementById('ventasChart');
    const periodButtons = document.querySelectorAll('#reportPeriodSelector button');

    const loader = document.getElementById('ventasChartLoading');
    const loaderHtml = loader ? loader.innerHTML : '';
    let lastRequestId = 0;

    if (canvas) canvas.style.transition = 'opacity 0.2s ease';

    function mostrarCarga() {
        if (loader) {
            loader.innerHTML = loaderHtml;
            loader.classList.remove('d-none');
        }
        if (canvas) canvas.style.opacity = '0';
    }

    function ocultarCarga() {
        if (loader) loader.classList.add('d-none');
        if (canvas) canvas.style.opacity = '1';
    }

    // Si la API o Chart.js fallan, el spinner se reemplaza por un aviso en vez de quedarse girando
    function mostrarErrorCarga() {
        if (!loader) return;
        loader.innerHTML = '<i class="bi bi-exclamation-triangle text-warning"></i>' +
                           '<span>No se pudo cargar el gráfico. Intenta nuevamente.</span>';
        loader.classList.remove('d-none');
    }

    function cargarGraficoReporte(periodo = 'semana') {
        if (!canvas) return;

        const requestId = ++lastRequestId;
        mostrarCarga();

        fetch(`/api/reportes/ventas-diarias?periodo=${periodo}`)
            .then(response => {
                if (!response.ok) throw new Error("Error en la respuesta de la API");
                return response.json();
            })
            .then(data => {
                // Ignora respuestas de un periodo anterior si el usuario cambió de botón rápidamente
                if (requestId !== lastRequestId) return;
                if (typeof Chart === 'undefined') throw new Error("Chart.js no está disponible");

                const labels = data.labels || [];
                const values = data.data || [];

                // Destruir instancia previa si existe
                if (chartInstance) {
                    chartInstance.destroy();
                }

                // Crear nueva gráfica
                chartInstance = new Chart(canvas, {
                    type: 'line',
                    data: {
                        labels: labels,
                        datasets: [{
                            label: 'Ventas (S/)',
                            data: values,
                            borderColor: '#198754',
                            backgroundColor: 'rgba(25, 135, 84, 0.15)',
                            fill: true,
                            tension: 0.3,
                            borderWidth: 2,
                            pointRadius: 4,
                            pointBackgroundColor: '#198754'
                        }]
                    },
                    options: {
                        responsive: true,
                        maintainAspectRatio: false,
                        plugins: {
                            legend: { display: false }
                        },
                        scales: {
                            y: {
                                beginAtZero: true,
                                ticks: {
                                    callback: function (value) {
                                        return 'S/ ' + value;
                                    }
                                }
                            }
                        }
                    }
                });
                ocultarCarga();
            })
            .catch(error => {
                console.error("Error al cargar gráfico de reportes:", error);
                if (requestId === lastRequestId) mostrarErrorCarga();
            });
    }

    // Evento de clic en los botones: Hoy, Semana, Mes
    periodButtons.forEach(btn => {
        btn.addEventListener('click', function () {
            periodButtons.forEach(b => {
                b.classList.remove('btn-success', 'text-white', 'active');
                b.classList.add('btn-outline-success');
            });

            this.classList.remove('btn-outline-success');
            this.classList.add('btn-success', 'text-white', 'active');

            const periodo = this.getAttribute('data-period');
            cargarGraficoReporte(periodo);
        });
    });

    // Carga inicial por defecto (Semana)
    cargarGraficoReporte('semana');
});

// --- Configuración personalizada de exportación (Excel, PDF, CSV) ---
(function initExportConfig() {
    const inputInicio = document.getElementById('exportFechaInicio');
    const inputFin = document.getElementById('exportFechaFin');
    const selectEstado = document.getElementById('exportEstado');
    const colChecks = document.querySelectorAll('.export-col-check');
    const badgeResumen = document.getElementById('badgeResumenExport');

    const linkExcel = document.getElementById('linkExportExcel');
    const linkPDF = document.getElementById('linkExportPDF');
    const linkCSV = document.getElementById('linkExportCSV');

    if (!linkExcel || !inputInicio) return;

    const formatearISO = (date) => date.toISOString().split('T')[0];

    // Atajos rápidos de fecha
    document.querySelectorAll('#presetsFechaExport button').forEach(btn => {
        btn.addEventListener('click', function () {
            document.querySelectorAll('#presetsFechaExport button').forEach(b => b.classList.remove('active'));
            this.classList.add('active');

            const hoy = new Date();
            const preset = this.dataset.preset;

            if (preset === 'todo') {
                inputInicio.value = '';
                inputFin.value = '';
            } else if (preset === 'hoy') {
                inputInicio.value = formatearISO(hoy);
                inputFin.value = formatearISO(hoy);
            } else if (preset === 'semana') {
                const hace7 = new Date();
                hace7.setDate(hoy.getDate() - 6);
                inputInicio.value = formatearISO(hace7);
                inputFin.value = formatearISO(hoy);
            } else if (preset === 'mes') {
                const inicioMes = new Date(hoy.getFullYear(), hoy.getMonth(), 1);
                inputInicio.value = formatearISO(inicioMes);
                inputFin.value = formatearISO(hoy);
            }
        });
    });

    const COLUMNAS_DEFECTO = ['id', 'fecha', 'comprobante', 'metodoPago', 'total', 'estado'];
    const ESENCIALES = ['fecha', 'comprobante', 'total'];
    const btnToggleCols = document.getElementById('btnToggleCols');
    const btnAplicar = document.getElementById('btnAplicarExportConfig');
    const modalEl = document.getElementById('modalConfigExport');

    let estadoAplicado = {
        inicio: '',
        fin: '',
        preset: 'todo',
        estado: 'REGISTRADA',
        cols: COLUMNAS_DEFECTO.slice()
    };

    function sincronizarControlesModal() {
        const marcadas = Array.from(colChecks).filter(c => c.checked).length;
        if (btnToggleCols) {
            btnToggleCols.textContent = marcadas === colChecks.length ? 'Solo esenciales' : 'Marcar todas';
        }
        if (btnAplicar) {
            btnAplicar.disabled = marcadas === 0;
        }
    }

    function pintarModal(config) {
        inputInicio.value = config.inicio;
        inputFin.value = config.fin;
        selectEstado.value = config.estado;
        colChecks.forEach(c => { c.checked = config.cols.includes(c.value); });
        document.querySelectorAll('#presetsFechaExport button').forEach(b => {
            b.classList.toggle('active', b.dataset.preset === config.preset);
        });
        sincronizarControlesModal();
    }

    [inputInicio, inputFin].forEach(inp => {
        inp.addEventListener('input', () => {
            document.querySelectorAll('#presetsFechaExport button').forEach(b => b.classList.remove('active'));
        });
    });

    colChecks.forEach(c => c.addEventListener('change', sincronizarControlesModal));

    // Alternar entre «Solo esenciales» (Fecha y Hora, Comprobante, Total) y «Marcar todas»
    if (btnToggleCols) {
        btnToggleCols.addEventListener('click', () => {
            const todasMarcadas = Array.from(colChecks).every(c => c.checked);
            colChecks.forEach(c => {
                c.checked = todasMarcadas ? ESENCIALES.includes(c.value) : true;
            });
            sincronizarControlesModal();
        });
    }

    function actualizarEnlacesExportacion() {
        const params = new URLSearchParams();
        if (estadoAplicado.inicio) params.set('inicio', estadoAplicado.inicio);
        if (estadoAplicado.fin) params.set('fin', estadoAplicado.fin);
        params.set('estado', estadoAplicado.estado);

        estadoAplicado.cols.forEach(col => params.append('cols', col));

        const query = '?' + params.toString();
        linkExcel.href = '/reporte/exportar/excel' + query;
        linkPDF.href = '/reporte/exportar/pdf' + query;
        linkCSV.href = '/reporte/exportar/csv' + query;

        // Actualizar etiqueta visual
        const textoEstado = estadoAplicado.estado === 'REGISTRADA' ? 'Registradas'
            : (estadoAplicado.estado === 'ANULADA' ? 'Anuladas' : 'Todas');
        const textoFecha = (estadoAplicado.inicio || estadoAplicado.fin)
            ? `${estadoAplicado.inicio || '...'} a ${estadoAplicado.fin || '...'}`
            : 'Todo el historial';
        badgeResumen.textContent = `${textoEstado} · ${textoFecha} · ${estadoAplicado.cols.length} cols`;
    }

    btnAplicar?.addEventListener('click', () => {
        const seleccionadas = Array.from(colChecks).filter(c => c.checked).map(c => c.value);
        if (seleccionadas.length === 0) return;

        const btnPresetActivo = document.querySelector('#presetsFechaExport button.active');
        estadoAplicado = {
            inicio: inputInicio.value,
            fin: inputFin.value,
            preset: btnPresetActivo ? btnPresetActivo.dataset.preset : null,
            estado: selectEstado.value,
            cols: seleccionadas
        };
        actualizarEnlacesExportacion();
        bootstrap.Modal.getInstance(modalEl)?.hide();
    });

    document.getElementById('btnResetExportConfig')?.addEventListener('click', () => {
        estadoAplicado = {
            inicio: '',
            fin: '',
            preset: 'todo',
            estado: 'REGISTRADA',
            cols: COLUMNAS_DEFECTO.slice()
        };
        pintarModal(estadoAplicado);
        actualizarEnlacesExportacion();
    });

    // Cerrar sin aplicar descarta cambios pendientes en el modal
    modalEl?.addEventListener('hidden.bs.modal', () => {
        pintarModal(estadoAplicado);
    });

    // Inicializar modal y URLs con los valores por defecto al cargar
    pintarModal(estadoAplicado);
    actualizarEnlacesExportacion();
})();