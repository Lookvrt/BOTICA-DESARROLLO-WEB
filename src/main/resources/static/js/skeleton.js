// ==========================================================================
// Controlador Global de Skeleton Loading para Navegación y Carga Dinámica
// ==========================================================================
(function () {
    'use strict';

    const SECONDARY_MOBILE_TABS = new Set([
        'ventas', 'clientes', 'compras', 'proveedores', 'reporte', 'usuarios'
    ]);

    function resolveRouteKey(pathname) {
        const clean = (pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
        if (clean === '/' || clean === '/dashboard') return 'dashboard';
        if (clean.startsWith('/punto-de-venta')) return 'venta';
        if (clean.startsWith('/ventas')) return 'ventas';
        if (clean.startsWith('/clientes')) return 'clientes';
        if (clean.startsWith('/compras')) return 'compras';
        if (clean.startsWith('/inventario')) return 'inventario';
        if (clean.startsWith('/proveedores')) return 'proveedores';
        if (clean.startsWith('/usuarios')) return 'usuarios';
        if (clean.startsWith('/reporte')) return 'reporte';
        if (clean.startsWith('/alertas')) return 'alertas';
        return 'default';
    }

    // Rutas de edición (/compras/editar/{id}, /ventas/editar/{id}, ...): el servidor solo reabre el modal
    // con los datos ya cargados, por lo que no se muestra el skeleton de página completa.
    const EDIT_PATH_RE = /\/editar\/[^/]+\/?$/i;

    function isEditPath(pathname) {
        return EDIT_PATH_RE.test(pathname || '');
    }

    // Retardo antes de pintar el skeleton: si la página responde más rápido no hay parpadeo
    const SKELETON_DELAY_MS = 90;
    let pendingSkeletonTimer = null;

    function cancelPendingSkeleton() {
        if (pendingSkeletonTimer) {
            clearTimeout(pendingSkeletonTimer);
            pendingSkeletonTimer = null;
        }
    }

    // --- Generadores de bloques Skeleton reutilizables ---
    const CHART_SHAPES = {
        line: [
            [0.42, 0.58, 0.46, 0.7, 0.55, 0.78, 0.62],
            [0.3, 0.46, 0.38, 0.62, 0.52, 0.7, 0.58, 0.45]
        ],
        bar: [
            [0.45, 0.7, 0.55, 0.85, 0.62, 0.5],
            [0.25, 0.4, 0.32, 0.55, 0.48, 0.72, 0.6, 0.38, 0.65, 0.88, 0.78, 0.52]
        ]
    };

    function chartPoints(values) {
        const n = values.length;
        return values.map(function (v, i) {
            return {
                x: n === 1 ? 50 : 4 + (i / (n - 1)) * 92,
                y: (1 - v) * 100
            };
        });
    }

    function smoothPath(points) {
        let d = 'M ' + points[0].x.toFixed(2) + ' ' + points[0].y.toFixed(2);
        for (let i = 1; i < points.length; i++) {
            const p0 = points[i - 1];
            const p1 = points[i];
            const mx = ((p0.x + p1.x) / 2).toFixed(2);
            d += ' C ' + mx + ' ' + p0.y.toFixed(2) + ', ' + mx + ' ' + p1.y.toFixed(2) +
                ', ' + p1.x.toFixed(2) + ' ' + p1.y.toFixed(2);
        }
        return d;
    }

    // type: 'line' | 'bar'. height: número (px) o cadena CSS ('100%'). variant: elige la silueta.
    function chartBox(type, height, variant) {
        const isBar = type === 'bar';
        const shapes = CHART_SHAPES[isBar ? 'bar' : 'line'];
        const values = shapes[(variant || 0) % shapes.length];
        const h = typeof height === 'number' ? height + 'px' : (height || '200px');

        const yLabels = Array.from({ length: 5 }).map(function () {
            return '<span class="sk-block"></span>';
        }).join('');
        const grid = Array.from({ length: 5 }).map(function () {
            return '<span></span>';
        }).join('');
        const xLabelCount = values.length > 8 ? 6 : values.length;
        const xLabels = Array.from({ length: xLabelCount }).map(function () {
            return '<span class="sk-block"></span>';
        }).join('');

        let plot;
        if (isBar) {
            plot = '<div class="sk-chart-bars">' + values.map(function (v) {
                return '<span class="sk-block sk-bar" style="height: ' + Math.round(v * 100) + '%;"></span>';
            }).join('') + '</div>';
        } else {
            const pts = chartPoints(values);
            const line = smoothPath(pts);
            const last = pts[pts.length - 1];
            const first = pts[0];
            const area = line + ' L ' + last.x.toFixed(2) + ' 100 L ' + first.x.toFixed(2) + ' 100 Z';
            const dots = pts.map(function (p) {
                return '<span class="sk-chart-dot" style="left: ' + p.x.toFixed(2) + '%; top: ' + p.y.toFixed(2) + '%;"></span>';
            }).join('');
            plot = '<svg class="sk-chart-svg" viewBox="0 0 100 100" preserveAspectRatio="none" focusable="false">' +
                '<path class="sk-chart-area" d="' + area + '"></path>' +
                '<path class="sk-chart-stroke" d="' + line + '"></path>' +
                '</svg>' + dots;
        }

        return '<div class="sk-chart" style="height: ' + h + ';" aria-hidden="true">' +
            '<div class="sk-chart-y">' + yLabels + '</div>' +
            '<div class="sk-chart-plot"><div class="sk-chart-grid">' + grid + '</div>' + plot + '</div>' +
            '<div class="sk-chart-x">' + xLabels + '</div>' +
            '</div>';
    }

    // --- Plantillas específicas por vista ---
    function renderDashboardKpiRow() {
        const specs = [
            { titleW: '105px', valueW: '88px', subW: '96px' },
            { titleW: '84px',  valueW: '42px', subW: '108px' },
            { titleW: '96px',  valueW: '28px', subW: '158px' },
            { titleW: '122px', valueW: '88px', subW: '132px' }
        ];

        const cards = specs.map(s => `
            <div class="col-12 col-sm-6 col-xl-3">
                <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 h-100">
                    <div class="d-flex align-items-center gap-2 mb-3">
                        <span class="sk-block sk-icon-box"></span>
                        <span class="sk-block sk-line" style="width: ${s.titleW};"></span>
                    </div>
                    <div class="mb-2">
                        <span class="sk-block sk-h3" style="width: ${s.valueW};"></span>
                    </div>
                    <span class="sk-block sk-line-sm" style="width: ${s.subW};"></span>
                </div>
            </div>
        `).join('');

        return `<div class="row g-3 mb-4">${cards}</div>`;
    }

    function buildDashboardSkeleton() {
        const quickCards = Array.from({ length: 6 }).map((_, idx) => `
            <div class="col-12 col-sm-6 col-md-4 col-xl-2">
                <div class="border rounded-3 p-3 bg-white h-100">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <span class="sk-block sk-icon-box"></span>
                        <span class="sk-block sk-line-sm" style="width: 14px; height: 0.65rem;"></span>
                    </div>
                    <span class="sk-block sk-line d-block mb-1" style="width: ${idx % 2 === 0 ? '68%' : '78%'};"></span>
                    <span class="sk-block sk-line-sm d-block" style="width: ${idx % 2 === 0 ? '76%' : '64%'};"></span>
                </div>
            </div>
        `).join('');

        const criticalStockRows = ['78%', '64%', '82%', '70%'].map(w => `
            <tr class="border-bottom">
                <td class="py-3"><span class="sk-block sk-line" style="width: ${w};"></span></td>
                <td class="py-3 text-center"><span class="sk-block sk-line" style="width: 22px;"></span></td>
                <td class="py-3 text-center"><span class="sk-block sk-line" style="width: 24px;"></span></td>
            </tr>
        `).join('');

        return `
            <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 mb-4">
                <div class="d-flex align-items-center gap-2 mb-3">
                    <span class="sk-block sk-icon-box"></span>
                    <span class="sk-block sk-line" style="width: 225px;"></span>
                </div>
                <div class="row g-3">${quickCards}</div>
            </div>

            ${renderDashboardKpiRow()}

            <div class="row g-3 mb-4">
                <div class="col-12 col-lg-7">
                    <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex align-items-center gap-2 mb-3">
                            <span class="sk-block sk-icon-box"></span>
                            <div>
                                <span class="sk-block sk-line d-block mb-1" style="width: 165px;"></span>
                                <span class="sk-block sk-line-sm d-block" style="width: 185px;"></span>
                            </div>
                        </div>
                        ${chartBox('line', 250, 0)}
                    </div>
                </div>
                <div class="col-12 col-lg-5">
                    <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex justify-content-between align-items-center mb-3">
                            <div class="d-flex align-items-center gap-2">
                                <span class="sk-block sk-icon-box"></span>
                                <span class="sk-block sk-line" style="width: 112px;"></span>
                            </div>
                            <span class="sk-block sk-line-sm" style="width: 54px;"></span>
                        </div>
                        <div class="table-responsive">
                            <table class="table align-middle mb-0">
                                <thead class="table-light border-bottom">
                                    <tr>
                                        <th class="py-2"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                                        <th class="py-2 text-center" style="width: 72px;"><span class="sk-block sk-line-sm" style="width: 40px;"></span></th>
                                        <th class="py-2 text-center" style="width: 72px;"><span class="sk-block sk-line-sm" style="width: 32px;"></span></th>
                                    </tr>
                                </thead>
                                <tbody>${criticalStockRows}</tbody>
                            </table>
                        </div>
                    </div>
                </div>
            </div>

            <div class="row g-3">
                <div class="col-12 col-lg-6">
                    <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex align-items-center gap-2 mb-3">
                            <span class="sk-block sk-icon-box"></span>
                            <div>
                                <span class="sk-block sk-line d-block mb-1" style="width: 195px;"></span>
                                <span class="sk-block sk-line-sm d-block" style="width: 165px;"></span>
                            </div>
                        </div>
                        ${chartBox('line', 220, 1)}
                    </div>
                </div>
                <div class="col-12 col-lg-6">
                    <div class="card border-0 p-3 p-md-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex align-items-center gap-2 mb-3">
                            <span class="sk-block sk-icon-box"></span>
                            <div>
                                <span class="sk-block sk-line d-block mb-1" style="width: 230px;"></span>
                                <span class="sk-block sk-line-sm d-block" style="width: 180px;"></span>
                            </div>
                        </div>
                        ${chartBox('bar', 220, 1)}
                    </div>
                </div>
            </div>
        `;
    }

    function buildPosSkeleton() {
        const productCards = Array.from({ length: 10 }).map((_, idx) => {
            const hasReceta = idx % 4 === 1;
            return `
            <div class="col-12 col-md-6">
                <div class="border rounded-3 p-3 h-100 d-flex flex-column justify-content-between bg-white">
                    <div>
                        <div class="d-flex justify-content-between align-items-start gap-2 mb-1">
                            <span class="sk-block sk-line" style="width: ${idx % 2 === 0 ? '68%' : '62%'};"></span>
                            <span class="sk-block sk-line flex-shrink-0" style="width: 62px;"></span>
                        </div>
                        <span class="sk-block sk-line-sm d-block mb-3" style="width: ${idx % 2 === 0 ? '56%' : '48%'};"></span>
                    </div>
                    <div class="d-flex justify-content-between align-items-center pt-2 border-top mt-2">
                        <div class="d-flex gap-1 align-items-center">
                            <span class="sk-block sk-badge" style="width: 68px;"></span>
                            ${hasReceta ? '<span class="sk-block sk-badge" style="width: 62px;"></span>' : ''}
                        </div>
                        <span class="sk-block sk-btn-sm" style="width: 88px;"></span>
                    </div>
                </div>
            </div>
        `;
        }).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 215px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 500px; max-width: 78vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 185px;"></div>
            </div>

            <div class="row g-3 align-items-stretch">
                <div class="col-12 col-lg-7">
                    <div class="card border-0 p-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex justify-content-between align-items-center mb-3">
                            <div class="d-flex align-items-center gap-2">
                                <span class="sk-block" style="width: 22px; height: 22px; border-radius: 0.35rem;"></span>
                                <span class="sk-block sk-h5" style="width: 205px;"></span>
                            </div>
                            <span class="sk-block sk-badge" style="width: 165px; height: 1.85rem;"></span>
                        </div>
                        <div class="sk-block sk-input w-100 mb-3"></div>
                        <div class="row g-3 overflow-hidden pe-3" style="max-height: 575px;">
                            ${productCards}
                        </div>
                    </div>
                </div>

                <div class="col-12 col-lg-5">
                    <div class="card border-0 p-4 shadow-sm bg-white rounded-3 h-100 d-flex flex-column justify-content-between">
                        <div>
                            <div class="d-flex align-items-center gap-2 mb-3 pb-2 border-bottom">
                                <span class="sk-block" style="width: 22px; height: 22px; border-radius: 0.35rem;"></span>
                                <span class="sk-block sk-h5" style="width: 155px;"></span>
                            </div>

                            <div class="mb-3">
                                <div class="bg-light px-3 py-2 border-bottom d-flex justify-content-between align-items-center">
                                    <span class="sk-block sk-line-sm" style="width: 76px;"></span>
                                    <span class="sk-block sk-line-sm" style="width: 44px;"></span>
                                    <span class="sk-block sk-line-sm" style="width: 72px;"></span>
                                </div>
                                <div class="py-5 border-bottom d-flex flex-column align-items-center justify-content-center">
                                    <span class="sk-block sk-icon-box-md mb-3"></span>
                                    <span class="sk-block sk-line mb-2" style="width: 145px;"></span>
                                    <span class="sk-block sk-line-sm" style="width: 290px; max-width: 85%;"></span>
                                </div>
                            </div>
                        </div>

                        <div class="border-top pt-3">
                            <div class="row g-2 mb-3">
                                <div class="col-md-6">
                                    <span class="sk-block sk-line-sm d-block mb-1" style="width: 108px;"></span>
                                    <div class="sk-block sk-input w-100"></div>
                                </div>
                                <div class="col-md-6">
                                    <span class="sk-block sk-line-sm d-block mb-1" style="width: 132px;"></span>
                                    <div class="sk-block sk-input w-100"></div>
                                </div>
                            </div>

                            <div class="bg-light rounded-3 p-3 mb-3">
                                <div class="d-flex justify-content-between mb-2">
                                    <span class="sk-block sk-line-sm" style="width: 112px;"></span>
                                    <span class="sk-block sk-line-sm" style="width: 18px;"></span>
                                </div>
                                <div class="d-flex justify-content-between mb-2">
                                    <span class="sk-block sk-line-sm" style="width: 108px;"></span>
                                    <span class="sk-block sk-line-sm" style="width: 52px;"></span>
                                </div>
                                <div class="d-flex justify-content-between align-items-center pt-2 mt-2 border-top">
                                    <span class="sk-block sk-line" style="width: 122px;"></span>
                                    <span class="sk-block sk-h4" style="width: 96px;"></span>
                                </div>
                            </div>

                            <div class="sk-block sk-btn-lg w-100"></div>
                        </div>
                    </div>
                </div>
            </div>
        `;
    }

    function buildReporteSkeleton() {
        const kpiSpecs = [
            { labelW: '86px',  valueW: '115px' },
            { labelW: '82px',  valueW: '36px'  },
            { labelW: '112px', valueW: '105px' },
            { labelW: '94px',  valueW: '185px' }
        ];

        const kpiCards = kpiSpecs.map(k => `
            <div class="col-12 col-sm-6 col-xl-3">
                <div class="card border-0 p-3 shadow-sm bg-white rounded-3">
                    <div class="d-flex align-items-center mb-2">
                        <span class="sk-block sk-icon-box me-2"></span>
                        <span class="sk-block sk-line" style="width: ${k.labelW};"></span>
                    </div>
                    <div class="text-center mt-2" style="height: 30px;">
                        <span class="sk-block sk-h4" style="width: ${k.valueW};"></span>
                    </div>
                </div>
            </div>
        `).join('');

        const txRows = Array.from({ length: 7 }).map(() => `
            <tr>
                <td class="py-2 text-center"><span class="sk-block sk-line" style="width: 96px;"></span></td>
                <td class="py-2 text-center"><span class="sk-block sk-line-sm" style="width: 74px;"></span></td>
                <td class="py-2 text-center"><span class="sk-block sk-line" style="width: 68px;"></span></td>
            </tr>
        `).join('');

        return `
            <div class="mb-4">
                <div class="sk-block sk-h3" style="width: 285px;"></div>
            </div>

            <div class="row g-3 mb-4">${kpiCards}</div>

            <div class="row g-3 mb-4">
                <div class="col-12 col-lg-8">
                    <div class="card border-0 p-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex align-items-center justify-content-between mb-4">
                            <div class="d-flex align-items-center">
                                <span class="sk-block sk-icon-box me-2"></span>
                                <span class="sk-block sk-line" style="width: 155px;"></span>
                            </div>
                            <span class="sk-block sk-btn-sm" style="width: 156px;"></span>
                        </div>
                        ${chartBox('line', 280, 0)}
                    </div>
                </div>

                <div class="col-12 col-lg-4">
                    <div class="card border-0 p-4 shadow-sm bg-white rounded-3 h-100">
                        <div class="d-flex align-items-center mb-3">
                            <span class="sk-block sk-icon-box me-2"></span>
                            <span class="sk-block sk-line" style="width: 165px;"></span>
                        </div>
                        <div class="table-responsive">
                            <table class="table align-middle mb-0">
                                <thead class="table-light">
                                    <tr class="text-center">
                                        <th><span class="sk-block sk-line-sm" style="width: 82px;"></span></th>
                                        <th><span class="sk-block sk-line-sm" style="width: 68px;"></span></th>
                                        <th><span class="sk-block sk-line-sm" style="width: 38px;"></span></th>
                                    </tr>
                                </thead>
                                <tbody>${txRows}</tbody>
                            </table>
                        </div>
                    </div>
                </div>
            </div>

            <div class="card border-0 p-3 shadow-sm bg-white rounded-3 mb-4">
                <div class="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-3">
                    <div class="d-flex align-items-center">
                        <span class="sk-block sk-icon-box me-2"></span>
                        <div>
                            <span class="sk-block sk-line d-block mb-1" style="width: 215px;"></span>
                            <span class="sk-block sk-line-sm d-block" style="width: 270px;"></span>
                        </div>
                    </div>
                    <div class="d-flex align-items-center gap-2">
                        <span class="sk-block sk-badge" style="width: 215px; height: 1.95rem;"></span>
                        <span class="sk-block sk-btn-sm" style="width: 112px;"></span>
                    </div>
                </div>
                <div class="row g-3">
                    <div class="col-12 col-md-4"><div class="sk-block sk-btn w-100" style="height: 58px;"></div></div>
                    <div class="col-12 col-md-4"><div class="sk-block sk-btn w-100" style="height: 58px;"></div></div>
                    <div class="col-12 col-md-4"><div class="sk-block sk-btn w-100" style="height: 58px;"></div></div>
                </div>
            </div>
        `;
    }

    function buildVentasSkeleton() {
        const rowsSpec = [
            { codeW: '112px', clientW: '112px', subW: null,    vendorW: '52px',  payW: '165px', totalW: '58px', hasActions: false },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '86px',  payW: '64px',  totalW: '62px', hasActions: true  },
            { codeW: '92px',  clientW: '185px', subW: '118px', vendorW: '102px', payW: '158px', totalW: '68px', hasActions: true  },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '86px',  payW: '44px',  totalW: '62px', hasActions: true  },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '102px', payW: '64px',  totalW: '66px', hasActions: true  },
            { codeW: '92px',  clientW: '245px', subW: '118px', vendorW: '86px',  payW: '165px', totalW: '68px', hasActions: true  },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '102px', payW: '40px',  totalW: '62px', hasActions: true  },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '86px',  payW: '44px',  totalW: '62px', hasActions: true  },
            { codeW: '92px',  clientW: '215px', subW: '118px', vendorW: '86px',  payW: '158px', totalW: '62px', hasActions: true  },
            { codeW: '92px',  clientW: '112px', subW: null,    vendorW: '102px', payW: '64px',  totalW: '64px', hasActions: true  }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <div class="d-inline-flex align-items-center gap-2">
                        <span class="sk-block sk-badge" style="width: 54px;"></span>
                        <span class="sk-block sk-line" style="width: ${r.codeW};"></span>
                    </div>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 118px;"></span>
                </td>
                <td class="py-3">
                    <span class="sk-block sk-line d-block${r.subW ? ' mb-1' : ''}" style="width: ${r.clientW};"></span>
                    ${r.subW ? `<span class="sk-block sk-line-sm d-block" style="width: ${r.subW};"></span>` : ''}
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.vendorW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.payW};"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.totalW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 84px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    ${r.hasActions
                        ? '<span class="sk-block sk-btn-sm me-1" style="width: 32px;"></span><span class="sk-block sk-btn-sm" style="width: 32px;"></span>'
                        : '<span class="d-inline-block" style="height: 1.9375rem;"></span>'
                    }
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 225px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 540px; max-width: 80vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 145px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 165px;"></span>
                </div>

                <div class="row g-2 mb-3 pb-3 border-bottom align-items-end">
                    <div class="col-12 col-md-4 col-lg-3">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 48px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-6 col-md-2">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 44px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-6 col-md-2">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 42px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 142px;"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 96px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 15%;"><span class="sk-block sk-line-sm" style="width: 98px;"></span></th>
                                <th class="py-3" style="width: 12%;"><span class="sk-block sk-line-sm" style="width: 46px;"></span></th>
                                <th class="py-3" style="width: 25%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3" style="width: 11%;"><span class="sk-block sk-line-sm" style="width: 72px;"></span></th>
                                <th class="py-3" style="width: 15%;"><span class="sk-block sk-line-sm" style="width: 42px;"></span></th>
                                <th class="py-3 text-end" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 44px;"></span></th>
                                <th class="py-3 text-center" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3 text-end" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>

            </div>
        `;
    }

    function buildClientesSkeleton() {
        const rowsSpec = [
            { nameW: '245px', emailW: '198px', addrW: '205px' },
            { nameW: '185px', emailW: '182px', addrW: '212px' },
            { nameW: '220px', emailW: '165px', addrW: '196px' },
            { nameW: '262px', emailW: '190px', addrW: '208px' },
            { nameW: '205px', emailW: '168px', addrW: '194px' },
            { nameW: '235px', emailW: '186px', addrW: '206px' },
            { nameW: '195px', emailW: '174px', addrW: '202px' },
            { nameW: '250px', emailW: '194px', addrW: '210px' },
            { nameW: '215px', emailW: '178px', addrW: '198px' },
            { nameW: '230px', emailW: '184px', addrW: '204px' }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 54px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: 88px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.nameW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.emailW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 76px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.addrW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 68px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm me-1" style="width: 32px;"></span>
                    <span class="sk-block sk-btn-sm" style="width: 32px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 235px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 475px; max-width: 78vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 152px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 152px;"></span>
                </div>

                <div class="row g-2 mb-3 pb-3 border-bottom align-items-center">
                    <div class="col-12 col-md-5 col-lg-4">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 148px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 18px;"></span></th>
                                <th class="py-3" style="width: 11%;"><span class="sk-block sk-line-sm" style="width: 32px;"></span></th>
                                <th class="py-3" style="width: 24%;"><span class="sk-block sk-line-sm" style="width: 96px;"></span></th>
                                <th class="py-3" style="width: 19%;"><span class="sk-block sk-line-sm" style="width: 56px;"></span></th>
                                <th class="py-3" style="width: 10%;"><span class="sk-block sk-line-sm" style="width: 68px;"></span></th>
                                <th class="py-3" style="width: 16%;"><span class="sk-block sk-line-sm" style="width: 74px;"></span></th>
                                <th class="py-3 text-center" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3 text-end" style="width: 6%;"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>

            </div>
        `;
    }

    function buildComprasSkeleton() {
        const rowsSpec = [
            { providerW: '268px', totalW: '74px' },
            { providerW: '228px', totalW: '74px' },
            { providerW: '212px', totalW: '74px' },
            { providerW: '248px', totalW: '68px' },
            { providerW: '268px', totalW: '74px' },
            { providerW: '235px', totalW: '72px' },
            { providerW: '254px', totalW: '74px' },
            { providerW: '218px', totalW: '68px' },
            { providerW: '242px', totalW: '74px' },
            { providerW: '260px', totalW: '72px' }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 62px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 78px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.providerW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: 106px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.totalW};"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm me-1" style="width: 32px;"></span>
                    <span class="sk-block sk-btn-sm" style="width: 32px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 245px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 525px; max-width: 80vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 152px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 158px;"></span>
                </div>

                <div class="row g-2 mb-3 pb-3 border-bottom align-items-end">
                    <div class="col-12 col-md-4 col-lg-3">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 48px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-6 col-md-2">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 44px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-6 col-md-2">
                        <span class="sk-block sk-line-sm d-block mb-1" style="width: 42px;"></span>
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 142px;"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 96px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 34px;"></span></th>
                                <th class="py-3" style="width: 12%;"><span class="sk-block sk-line-sm" style="width: 46px;"></span></th>
                                <th class="py-3" style="width: 38%;"><span class="sk-block sk-line-sm" style="width: 84px;"></span></th>
                                <th class="py-3" style="width: 17%;"><span class="sk-block sk-line-sm" style="width: 98px;"></span></th>
                                <th class="py-3 text-end" style="width: 14%;"><span class="sk-block sk-line-sm" style="width: 44px;"></span></th>
                                <th class="py-3 text-end" style="width: 10%;"><span class="sk-block sk-line-sm" style="width: 68px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>

            </div>
        `;
    }

    function buildInventarioSkeleton() {
        const kpiSpecs = [
            { labelW: '96px',  valueW: '34px' },
            { labelW: '104px', valueW: '34px' },
            { labelW: '116px', valueW: '22px' },
            { labelW: '114px', valueW: '22px' }
        ];

        const kpiCards = kpiSpecs.map(k => `
            <div class="col-12 col-sm-6 col-xl-3">
                <div class="card border-0 p-3 shadow-sm bg-white rounded-3 h-100">
                    <div class="d-flex align-items-center gap-3">
                        <span class="sk-block sk-icon-box"></span>
                        <div class="flex-grow-1">
                            <span class="sk-block sk-line-sm d-block mb-2" style="width: ${k.labelW};"></span>
                            <span class="sk-block sk-h3 d-block" style="width: ${k.valueW};"></span>
                        </div>
                    </div>
                </div>
            </div>
        `).join('');

        const rowsSpec = [
            { hasReceta: false, nameW: '225px', subW: '238px', catW: '175px', expiryAlertW: null   },
            { hasReceta: true,  nameW: '175px', subW: '165px', catW: '84px',  expiryAlertW: '74px' },
            { hasReceta: false, nameW: '215px', subW: '192px', catW: '98px',  expiryAlertW: '82px' },
            { hasReceta: false, nameW: '198px', subW: '185px', catW: '175px', expiryAlertW: null   },
            { hasReceta: false, nameW: '228px', subW: '215px', catW: '106px', expiryAlertW: null   },
            { hasReceta: false, nameW: '168px', subW: '158px', catW: '104px', expiryAlertW: '76px' },
            { hasReceta: true,  nameW: '205px', subW: '178px', catW: '148px', expiryAlertW: null   },
            { hasReceta: false, nameW: '192px', subW: '172px', catW: '84px',  expiryAlertW: null   },
            { hasReceta: false, nameW: '218px', subW: '204px', catW: '106px', expiryAlertW: '78px' },
            { hasReceta: true,  nameW: '184px', subW: '168px', catW: '148px', expiryAlertW: null   }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <div class="d-inline-flex align-items-center gap-1">
                        <span class="sk-block sk-badge" style="width: 58px;"></span>
                        ${r.hasReceta ? '<span class="sk-block" style="width: 24px; height: 24px; border-radius: 0.375rem;"></span>' : ''}
                    </div>
                </td>
                <td class="py-3">
                    <span class="sk-block sk-line d-block mb-1" style="width: ${r.nameW};"></span>
                    <span class="sk-block sk-line-sm d-block" style="width: ${r.subW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: ${r.catW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-line d-block mx-auto mb-1" style="width: 24px;"></span>
                    <span class="sk-block sk-line-sm d-block mx-auto" style="width: 44px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-line" style="width: 56px;"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 74px;"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-line d-block mx-auto${r.expiryAlertW ? ' mb-1' : ''}" style="width: 72px;"></span>
                    ${r.expiryAlertW ? `<span class="sk-block sk-pill d-block mx-auto" style="width: ${r.expiryAlertW}; height: 1.1rem;"></span>` : ''}
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm" style="width: 92px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 245px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 525px; max-width: 80vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 162px; height: 2.6rem;"></div>
            </div>

            <div class="row g-3 mb-4">${kpiCards}</div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="row g-2 mb-3 align-items-center">
                    <div class="col-12 col-md-4">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-12 col-md-3">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-12 col-md-2">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 88px;"></div>
                    </div>
                </div>

                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 162px;"></span>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 48px;"></span></th>
                                <th class="py-3" style="width: 28%;"><span class="sk-block sk-line-sm" style="width: 145px;"></span></th>
                                <th class="py-3" style="width: 17%;"><span class="sk-block sk-line-sm" style="width: 66px;"></span></th>
                                <th class="py-3 text-center" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 42px;"></span></th>
                                <th class="py-3 text-end" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3 text-center" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 48px;"></span></th>
                                <th class="py-3 text-center" style="width: 11%;"><span class="sk-block sk-line-sm" style="width: 78px;"></span></th>
                                <th class="py-3 text-end" style="width: 10%;"><span class="sk-block sk-line-sm" style="width: 62px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>

            </div>
        `;
    }

    function buildProveedoresSkeleton() {
        const rowsSpec = [
            { nameW: '245px', emailW: '185px', addrW: '205px' },
            { nameW: '235px', emailW: '202px', addrW: '212px' },
            { nameW: '258px', emailW: '198px', addrW: '206px' },
            { nameW: '215px', emailW: '188px', addrW: '202px' },
            { nameW: '210px', emailW: '178px', addrW: '198px' },
            { nameW: '248px', emailW: '192px', addrW: '208px' },
            { nameW: '225px', emailW: '184px', addrW: '204px' },
            { nameW: '252px', emailW: '196px', addrW: '210px' },
            { nameW: '220px', emailW: '182px', addrW: '196px' },
            { nameW: '240px', emailW: '190px', addrW: '206px' }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 58px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.nameW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: 92px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.emailW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 76px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.addrW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 68px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm me-1" style="width: 32px;"></span>
                    <span class="sk-block sk-btn-sm" style="width: 32px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 245px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 495px; max-width: 78vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 162px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 168px;"></span>
                </div>

                <div class="row g-2 mb-3 pb-3 border-bottom align-items-center">
                    <div class="col-12 col-md-5 col-lg-4">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 148px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 18px;"></span></th>
                                <th class="py-3" style="width: 24%;"><span class="sk-block sk-line-sm" style="width: 92px;"></span></th>
                                <th class="py-3" style="width: 11%;"><span class="sk-block sk-line-sm" style="width: 32px;"></span></th>
                                <th class="py-3" style="width: 19%;"><span class="sk-block sk-line-sm" style="width: 56px;"></span></th>
                                <th class="py-3" style="width: 10%;"><span class="sk-block sk-line-sm" style="width: 68px;"></span></th>
                                <th class="py-3" style="width: 16%;"><span class="sk-block sk-line-sm" style="width: 74px;"></span></th>
                                <th class="py-3 text-center" style="width: 7%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3 text-end" style="width: 6%;"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>
            </div>
        `;
    }

    function buildUsuariosSkeleton() {
        const rowsSpec = [
            { userW: '92px', nameW: '225px', emailW: '198px', roleW: '96px'  },
            { userW: '86px', nameW: '205px', emailW: '186px', roleW: '106px' },
            { userW: '78px', nameW: '155px', emailW: '176px', roleW: '114px' },
            { userW: '82px', nameW: '215px', emailW: '188px', roleW: '106px' },
            { userW: '86px', nameW: '202px', emailW: '184px', roleW: '96px'  },
            { userW: '90px', nameW: '218px', emailW: '194px', roleW: '96px'  },
            { userW: '84px', nameW: '192px', emailW: '182px', roleW: '106px' },
            { userW: '88px', nameW: '210px', emailW: '190px', roleW: '96px'  },
            { userW: '80px', nameW: '185px', emailW: '178px', roleW: '114px' },
            { userW: '86px', nameW: '208px', emailW: '186px', roleW: '96px'  }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: 58px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: ${r.userW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.nameW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.emailW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: ${r.roleW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 68px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm me-1" style="width: 32px;"></span>
                    <span class="sk-block sk-btn-sm" style="width: 32px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 225px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 435px; max-width: 78vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 148px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 152px;"></span>
                </div>

                <div class="row g-2 mb-3 pb-3 border-bottom align-items-center">
                    <div class="col-12 col-md-5 col-lg-4">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="col-auto">
                        <div class="sk-block sk-btn" style="width: 148px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 18px;"></span></th>
                                <th class="py-3" style="width: 11%;"><span class="sk-block sk-line-sm" style="width: 58px;"></span></th>
                                <th class="py-3" style="width: 24%;"><span class="sk-block sk-line-sm" style="width: 138px;"></span></th>
                                <th class="py-3" style="width: 22%;"><span class="sk-block sk-line-sm" style="width: 142px;"></span></th>
                                <th class="py-3 text-center" style="width: 17%;"><span class="sk-block sk-line-sm" style="width: 28px;"></span></th>
                                <th class="py-3 text-center" style="width: 10%;"><span class="sk-block sk-line-sm" style="width: 54px;"></span></th>
                                <th class="py-3 text-end" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>
            </div>
        `;
    }

    function buildAlertasSkeleton() {
        const rowsSpec = [
            { nameW: '192px', activeW: '104px' },
            { nameW: '225px', activeW: '165px' },
            { nameW: '238px', activeW: '215px' },
            { nameW: '178px', activeW: '142px' },
            { nameW: '212px', activeW: '128px' },
            { nameW: '198px', activeW: '185px' },
            { nameW: '230px', activeW: '154px' },
            { nameW: '185px', activeW: '118px' },
            { nameW: '218px', activeW: '174px' },
            { nameW: '204px', activeW: '136px' }
        ];

        const bodyRows = rowsSpec.map(r => `
            <tr class="border-bottom">
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-badge" style="width: 62px;"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.nameW};"></span>
                </td>
                <td class="py-3 text-nowrap">
                    <span class="sk-block sk-line" style="width: ${r.activeW};"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-pill" style="width: 34px;"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-line" style="width: 24px;"></span>
                </td>
                <td class="py-3 text-center text-nowrap">
                    <span class="sk-block sk-line" style="width: 28px;"></span>
                </td>
                <td class="py-3 text-end text-nowrap">
                    <span class="sk-block sk-btn-sm" style="width: 88px;"></span>
                </td>
            </tr>
        `).join('');

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
                <div>
                    <div class="sk-block sk-h3 mb-2" style="width: 195px;"></div>
                    <div class="sk-block sk-subtitle d-block" style="width: 565px; max-width: 82vw;"></div>
                </div>
                <div class="sk-block sk-btn" style="width: 156px; height: 2.6rem;"></div>
            </div>

            <div class="card border-0 p-4 shadow-sm bg-white rounded-3">
                <div class="mb-3">
                    <span class="sk-block sk-line" style="width: 158px;"></span>
                </div>

                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 pb-3 border-bottom">
                    <div class="col-12 col-md-5 col-lg-4">
                        <div class="sk-block sk-input w-100"></div>
                    </div>
                    <div class="d-flex flex-wrap align-items-center gap-2">
                        <div class="sk-block sk-btn" style="width: 98px;"></div>
                        <div class="sk-block sk-btn" style="width: 112px;"></div>
                        <div class="sk-block sk-btn" style="width: 64px;"></div>
                        <div class="sk-block sk-btn" style="width: 72px;"></div>
                    </div>
                </div>

                <div class="table-responsive">
                    <table class="table align-middle mb-0">
                        <thead class="table-light border-bottom">
                            <tr>
                                <th class="py-3" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 48px;"></span></th>
                                <th class="py-3" style="width: 27%;"><span class="sk-block sk-line-sm" style="width: 68px;"></span></th>
                                <th class="py-3" style="width: 26%;"><span class="sk-block sk-line-sm" style="width: 62px;"></span></th>
                                <th class="py-3 text-center" style="width: 8%;"><span class="sk-block sk-line-sm" style="width: 42px;"></span></th>
                                <th class="py-3 text-center" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 48px;"></span></th>
                                <th class="py-3 text-center" style="width: 9%;"><span class="sk-block sk-line-sm" style="width: 58px;"></span></th>
                                <th class="py-3 text-end" style="width: 12%;"><span class="sk-block sk-line-sm" style="width: 64px;"></span></th>
                            </tr>
                        </thead>
                        <tbody>${bodyRows}</tbody>
                    </table>
                </div>
            </div>
        `;
    }

    function buildSkeletonMarkup(routeKey) {
        switch (routeKey) {
            case 'dashboard':
                return buildDashboardSkeleton();
            case 'venta':
                return buildPosSkeleton();
            case 'reporte':
                return buildReporteSkeleton();
            case 'inventario':
                return buildInventarioSkeleton();
            case 'ventas':
                return buildVentasSkeleton();
            case 'compras':
                return buildComprasSkeleton();
            case 'clientes':
                return buildClientesSkeleton();
            case 'proveedores':
                return buildProveedoresSkeleton();
            case 'usuarios':
                return buildUsuariosSkeleton();
            case 'alertas':
                return buildAlertasSkeleton();
            default:
                return buildDashboardSkeleton();
        }
    }

    // --- Sincronización visual inmediata de Sidebar y Navbar Móvil ---
    function syncNavbarActiveState(routeKey) {
        document.querySelectorAll('.sidebar-desktop .nav-link[data-nav-tab]').forEach(link => {
            const isTarget = link.dataset.navTab === routeKey;
            link.classList.toggle('active', isTarget);
            link.classList.toggle('bg-light', isTarget);
            link.classList.toggle('text-primary', isTarget);
            link.classList.toggle('fw-bold', isTarget);
            link.classList.toggle('text-white', !isTarget);
        });

        document.querySelectorAll('.mobile-bottom-nav .mobile-nav-item[data-nav-tab]').forEach(item => {
            const tab = item.dataset.navTab;
            if (tab === 'more') {
                item.classList.toggle('active', SECONDARY_MOBILE_TABS.has(routeKey));
            } else {
                item.classList.toggle('active', tab === routeKey);
            }
        });

        const sheetEl = document.getElementById('mobileMenuSheet');
        if (sheetEl && sheetEl.classList.contains('show') && window.bootstrap && bootstrap.Offcanvas) {
            const instance = bootstrap.Offcanvas.getInstance(sheetEl);
            if (instance) instance.hide();
        }
    }

    function ensureTopbar() {
        let bar = document.getElementById('nav-skeleton-topbar');
        if (!bar && document.body) {
            bar = document.createElement('div');
            bar.id = 'nav-skeleton-topbar';
            bar.setAttribute('aria-hidden', 'true');
            document.body.appendChild(bar);
        }
        return bar;
    }

    // Barra superior de progreso para cargas por fetch que no navegan (p. ej. editar en inventario)
    function showTopbar() {
        const bar = ensureTopbar();
        if (bar) bar.classList.add('active');
    }

    function hideTopbar() {
        const bar = document.getElementById('nav-skeleton-topbar');
        if (bar) bar.classList.remove('active');
    }

    function showPageSkeleton(targetPath) {
        const mainEl = document.querySelector('main');
        if (!mainEl) return;

        const routeKey = resolveRouteKey(targetPath || window.location.pathname);
        syncNavbarActiveState(routeKey);

        const topbar = ensureTopbar();
        if (topbar) topbar.classList.add('active');

        cancelPendingSkeleton();
        pendingSkeletonTimer = setTimeout(function () {
            pendingSkeletonTimer = null;
            renderPageSkeleton(mainEl, routeKey);
        }, SKELETON_DELAY_MS);
    }

    function renderPageSkeleton(mainEl, routeKey) {
        let container = document.getElementById('page-skeleton-container');
        if (!container) {
            container = document.createElement('div');
            container.id = 'page-skeleton-container';
            container.setAttribute('aria-busy', 'true');
            container.setAttribute('aria-label', 'Cargando sección...');
            mainEl.appendChild(container);
        }

        container.innerHTML = buildSkeletonMarkup(routeKey);
        document.body.classList.add('is-navigating-skeleton');
        window.scrollTo({ top: 0, behavior: 'instant' });
    }

    function hidePageSkeleton() {
        cancelPendingSkeleton();
        document.body.classList.remove('is-navigating-skeleton');
        const container = document.getElementById('page-skeleton-container');
        if (container) container.remove();
        const topbar = document.getElementById('nav-skeleton-topbar');
        if (topbar) topbar.classList.remove('active');
    }

    function shouldInterceptLink(link, event) {
        if (!link || event.defaultPrevented) return false;
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return false;
        if (link.hasAttribute('download') || (link.target && link.target !== '_self')) return false;
        if (link.classList.contains('disabled') || link.getAttribute('aria-disabled') === 'true') return false;

        const rawHref = link.getAttribute('href');
        if (!rawHref || rawHref.startsWith('#') || rawHref.startsWith('javascript:') ||
            rawHref.startsWith('mailto:') || rawHref.startsWith('tel:')) {
            return false;
        }

        let url;
        try {
            url = new URL(link.href, window.location.origin);
        } catch (e) {
            return false;
        }

        if (url.origin !== window.location.origin) return false;
        if (url.pathname.includes('/exportar/') || url.pathname.startsWith('/oauth2/')) return false;
        if (url.hash && url.pathname === window.location.pathname && url.search === window.location.search) {
            return false;
        }

        return url;
    }

    function appendFormCsrf(form, params) {
        const csrfInput = form.querySelector('input[name="_csrf"]');
        if (csrfInput && csrfInput.value) {
            params.set(csrfInput.name, csrfInput.value);
            return;
        }
        const globalToken = document.getElementById('csrfToken')?.value;
        const globalParam = document.getElementById('csrfParam')?.value || '_csrf';
        if (globalToken) {
            params.set(globalParam, globalToken);
        }
    }

    // --- Helpers de estado de carga en contexto para pantallas públicas de acceso ---
    function setControlLoading(el, label) {
        if (!el) return;
        if (!el.dataset.originalHtml) {
            el.dataset.originalHtml = el.innerHTML;
        }
        el.dataset.isLoadingControl = 'true';
        if ('disabled' in el) {
            el.disabled = true;
        } else {
            el.classList.add('disabled', 'pe-none');
            el.setAttribute('aria-disabled', 'true');
        }
        el.innerHTML = `<span class="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true"></span>${label}`;
    }

    function lockFormInputsReadOnly(form) {
        form.querySelectorAll('input:not([type="hidden"]):not([type="checkbox"]):not([type="radio"])').forEach(inp => {
            inp.readOnly = true;
            inp.dataset.lockedReadonly = 'true';
        });
    }

    function restorePublicAuthControls() {
        document.querySelectorAll('[data-is-loading-control="true"]').forEach(el => {
            if (el.dataset.originalHtml) {
                el.innerHTML = el.dataset.originalHtml;
            }
            if ('disabled' in el) {
                el.disabled = false;
            } else {
                el.classList.remove('disabled', 'pe-none');
                el.removeAttribute('aria-disabled');
            }
            delete el.dataset.isLoadingControl;
        });

        document.querySelectorAll('input[data-locked-readonly="true"]').forEach(inp => {
            inp.readOnly = false;
            delete inp.dataset.lockedReadonly;
        });

        document.querySelectorAll('form[data-validated="true"]').forEach(form => {
            delete form.dataset.validated;
        });
    }
    function resolvePublicFormLoadingText(actionPath) {
        if (actionPath.endsWith('/verificar-otp') || actionPath.endsWith('/recuperar-clave/verificar')) {
            return 'Verificando código...';
        }
        if (actionPath.includes('reenviar')) {
            return 'Reenviando código...';
        }
        if (actionPath.endsWith('/recuperar-clave/solicitar')) {
            return 'Enviando código...';
        }
        if (actionPath.endsWith('/recuperar-clave/cambiar')) {
            return 'Guardando contraseña...';
        }
        return 'Procesando...';
    }

    // Texto del botón según la acción del formulario POST dentro de los módulos
    function resolveModuleFormLoadingText(actionPath) {
        const p = (actionPath || '').toLowerCase();
        if (p.includes('/eliminar')) return 'Eliminando...';
        if (p.includes('/anular')) return 'Anulando...';
        if (p.includes('/baja')) return 'Dando de baja...';
        if (p.includes('/desbloquear')) return 'Desbloqueando...';
        return 'Guardando...';
    }

    // Evita que 'beforeunload' pinte el skeleton en navegaciones iniciadas por la propia página
    let skipNextBeforeUnload = false;
    let skipTimer = null;

    function markSkipBeforeUnload() {
        skipNextBeforeUnload = true;
        if (skipTimer) clearTimeout(skipTimer);
        skipTimer = setTimeout(function () {
            skipNextBeforeUnload = false;
        }, 4000);
    }

    // Regla de carga: el skeleton de pantalla completa es solo para recargar la página o cambiar
    // de módulo. Cualquier navegación dentro del mismo módulo usa únicamente la barra superior.
    function isSameModule(targetPath) {
        return resolveRouteKey(targetPath) === resolveRouteKey(window.location.pathname);
    }

    function startTopbarOnlyNavigation() {
        markSkipBeforeUnload();
        showTopbar();
    }

    // Envía un formulario GET (p. ej. el botón de orden); requestSubmit() dispara el evento 'submit'
    function submitWithTopbar(form) {
        if (!form) return;
        if (typeof form.requestSubmit === 'function') {
            form.requestSubmit();
        } else {
            startTopbarOnlyNavigation();
            form.submit();
        }
    }

    // Recarga programática de la página actual mostrando solo la barra superior
    function reloadWithTopbar() {
        startTopbarOnlyNavigation();
        window.location.reload();
    }

    document.addEventListener('DOMContentLoaded', function () {
        const hasSidebar = !!document.querySelector('.sidebar-desktop');
        const hasMain = !!document.querySelector('main');

        // Caso A: Pantallas públicas (/login, /verificar-otp, /recuperar-clave)
        // Solo se muestra carga en contexto (spinner en botón + bloqueo de doble envío + barra superior),
        // nunca el esqueleto de la pantalla siguiente antes de que el servidor valide.
        if (!hasSidebar) {
            document.addEventListener('click', function (event) {
                const oauthLink = event.target.closest('a[href*="/oauth2/authorization/"]');
                if (!oauthLink || event.defaultPrevented) return;
                if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;

                const topbar = ensureTopbar();
                if (topbar) topbar.classList.add('active');
                setControlLoading(oauthLink, 'Conectando con Google...');
            });

            document.addEventListener('submit', function (event) {
                if (event.defaultPrevented) return;
                const form = event.target;
                if (!(form instanceof HTMLFormElement)) return;
                if (typeof form.checkValidity === 'function' && !form.checkValidity()) return;

                let actionPath = '';
                try {
                    actionPath = new URL(form.action || window.location.href, window.location.origin).pathname;
                } catch (e) { /* ignorar */ }

                const topbar = ensureTopbar();
                if (topbar) topbar.classList.add('active');

                const submitBtn = form.querySelector('button[type="submit"], input[type="submit"]');

                // En /login: mantener "Verificando..." en el botón durante pre-check y el POST real
                if (actionPath.endsWith('/login') && form.dataset.validated !== 'true') {
                    event.preventDefault();
                    setControlLoading(submitBtn, 'Verificando...');
                    lockFormInputsReadOnly(form);

                    const usuarioVal = (form.querySelector('[name="usuario"]')?.value || '').trim();
                    const params = new URLSearchParams();
                    params.set('usuario', usuarioVal);
                    appendFormCsrf(form, params);

                    fetch('/login/pre-check', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
                        body: params.toString()
                    })
                        .then(res => res.ok ? res.json() : { action: 'LOGIN' })
                        .catch(() => ({ action: 'LOGIN' }))
                        .then(data => {
                            if (data && data.action === 'RECUPERAR_CLAVE') {
                                const targetUrl = data.redirectUrl || ('/recuperar-clave?identificador=' + encodeURIComponent(usuarioVal));
                                window.location.href = targetUrl;
                                return;
                            }

                            form.dataset.validated = 'true';
                            form.submit();
                        });
                    return;
                }

                // Resto de formularios públicos (/verificar-otp, /reenviar-otp, /recuperar-clave/*)
                setControlLoading(submitBtn, resolvePublicFormLoadingText(actionPath));
                lockFormInputsReadOnly(form);

                // Si verifica OTP, deshabilitar también el botón secundario "Reenviar" para evitar envíos paralelos
                if (actionPath.endsWith('/verificar-otp')) {
                    document.querySelectorAll('form[action*="/reenviar-otp"] button[type="submit"]').forEach(btn => {
                        btn.disabled = true;
                    });
                }
            });
            return;
        }

        if (!hasMain) return;

        function isSkeletonVisible() {
            return pendingSkeletonTimer !== null ||
                document.body.classList.contains('is-navigating-skeleton');
        }

        function triggerCurrentPageRefreshSkeleton() {
            if (skipNextBeforeUnload || isSkeletonVisible()) return;
            if (isEditPath(window.location.pathname)) {
                const bar = ensureTopbar();
                if (bar) bar.classList.add('active');
                return;
            }
            showPageSkeleton(window.location.pathname);
        }

        // Caso B: Vistas autenticadas con sidebar y <main>
        document.addEventListener('click', function (event) {
            const link = event.target.closest('a[href]');
            if (link) {
                const rawHref = link.getAttribute('href') || '';
                if (rawHref.includes('/exportar/') || link.hasAttribute('download')) {
                    markSkipBeforeUnload();
                    return;
                }
            }
            const url = shouldInterceptLink(link, event);
            if (!url) return;
            if (link.hasAttribute('data-no-skeleton') || isEditPath(url.pathname) || isSameModule(url.pathname)) {
                startTopbarOnlyNavigation();
                return;
            }
            showPageSkeleton(url.pathname);
        });

        document.addEventListener('submit', function (event) {
            if (event.defaultPrevented) return;
            const form = event.target;
            if (!(form instanceof HTMLFormElement)) return;

            let actionPath = window.location.pathname;
            try {
                const actionUrl = new URL(form.action || window.location.href, window.location.origin);
                if (actionUrl.pathname.includes('/exportar/')) {
                    markSkipBeforeUnload();
                    return;
                }
                actionPath = actionUrl.pathname;
            } catch (e) { /* usar ruta actual */ }

            const method = (form.getAttribute('method') || 'get').toLowerCase();

            // Para acciones POST dentro del módulo (guardar, editar, eliminar, anular, etc.)
            // solo muestra la barra superior y omite el skeleton de pantalla completa
            if (method === 'post' && !actionPath.endsWith('/logout')) {
                markSkipBeforeUnload();
                const bar = ensureTopbar();
                if (bar) bar.classList.add('active');

                const submitBtn = form.querySelector('button[type="submit"], input[type="submit"]');
                if (submitBtn && !submitBtn.disabled) {
                    const label = resolveModuleFormLoadingText(actionPath);
                    submitBtn.disabled = true;
                    submitBtn.innerHTML = `<span class="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true"></span>${label}`;
                }
                return;
            }

            if (method !== 'get') return;

            // Búsquedas, filtros y orden dentro del mismo módulo: solo barra superior
            if (isSameModule(actionPath)) {
                startTopbarOnlyNavigation();
                return;
            }

            showPageSkeleton(actionPath);
        });

        document.addEventListener('keydown', function (event) {
            if (event.defaultPrevented) return;
            const isF5 = event.key === 'F5';
            const isReloadShortcut = (event.ctrlKey || event.metaKey) && !event.altKey &&
                typeof event.key === 'string' && event.key.toLowerCase() === 'r';
            if (isF5 || isReloadShortcut) {
                triggerCurrentPageRefreshSkeleton();
            }
        });

        window.addEventListener('beforeunload', function () {
            triggerCurrentPageRefreshSkeleton();
        });
    });

    // Restaurar vista real y controles si el usuario vuelve con el botón "Atrás" (bfcache)
    window.addEventListener('pageshow', function (event) {
        if (event.persisted || document.body.classList.contains('is-navigating-skeleton')) {
            hidePageSkeleton();
        }
        restorePublicAuthControls();
        const topbar = document.getElementById('nav-skeleton-topbar');
        if (topbar) topbar.classList.remove('active');
    });

    // API pública para componentes dinámicos
    window.BoticaSkeleton = {
        showPageSkeleton: showPageSkeleton,
        hidePageSkeleton: hidePageSkeleton,
        showTopbar: showTopbar,
        hideTopbar: hideTopbar,
        submitWithTopbar: submitWithTopbar,
        reloadWithTopbar: reloadWithTopbar
    };
})();