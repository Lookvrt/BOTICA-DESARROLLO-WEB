// Escapa texto de la BD antes de insertarlo con innerHTML (evita XSS almacenado)
const escapar = (s) => String(s ?? '').replace(/[&<>"']/g, c =>
    ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c]));

document.addEventListener('DOMContentLoaded', function () {
    // Asignar eventos a los botones de la tabla usando data-attributes
    document.querySelectorAll('.btn-ver-lotes').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            const nombre = this.getAttribute('data-nombre');
            abrirModalLotes(id, nombre);
        });
    });

    document.querySelectorAll('.btn-editar-prod').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            abrirModalEditar(id, this);
        });
    });

    document.querySelectorAll('.btn-eliminar-prod').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            const nombre = this.getAttribute('data-nombre');
            confirmarEliminar(id, nombre);
        });
    });
});

// Indicadores de carga: mismo patrón visual que el gráfico de reportes (spinner + "Cargando datos..." / aviso de error)
function cargandoHtml(texto) {
    return '<span class="spinner-border spinner-border-sm text-success" role="status" aria-hidden="true"></span>' +
           '<span>' + (texto || 'Cargando datos...') + '</span>';
}

function errorHtml(texto) {
    return '<i class="bi bi-exclamation-triangle text-warning"></i><span>' + texto + '</span>';
}

function filaEstadoLotes(contenidoHtml) {
    return '<tr><td colspan="7" class="py-4">' +
           '<div class="d-flex align-items-center justify-content-center gap-2 text-muted small">' +
           contenidoHtml + '</div></td></tr>';
}

// Modal Editar Producto: barra superior de carga (igual que Editar en las demás secciones) y botón bloqueado mientras llegan los datos
function abrirModalEditar(idProducto, btn) {
    if (btn && btn.dataset.loading === 'true') return;
    if (btn) {
        btn.dataset.loading = 'true';
        btn.disabled = true;
    }
    if (window.BoticaSkeleton) window.BoticaSkeleton.showTopbar();

    fetch('/inventario/api/producto/' + idProducto)
        .then(res => {
            if (!res.ok) throw new Error('Error en la respuesta de la API');
            return res.json();
        })
        .then(p => {
            document.getElementById('editIdProducto').value = p.idProducto;
            document.getElementById('editNombre').value = p.nombre || '';
            document.getElementById('editPrincipio').value = p.principioActivo || '';
            document.getElementById('editConcentracion').value = p.concentracion || '';
            document.getElementById('editPresentacion').value = p.presentacion || '';
            document.getElementById('editCategoria').value = p.idCategoria || '';
            document.getElementById('editPrecioCompra').value = p.precioCompra || '0.00';
            document.getElementById('editPrecioVenta').value = p.precioVenta || '0.00';
            document.getElementById('editStockMinimo').value = p.stockMinimo || '5';
            document.getElementById('editReceta').checked = (p.requiereReceta === 1);

            const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('modalEditarProducto'));
            modal.show();
        })
        .catch(err => {
            console.error("Error al cargar producto:", err);
            alert("No se pudieron cargar los datos del producto.");
        })
        .finally(() => {
            if (window.BoticaSkeleton) window.BoticaSkeleton.hideTopbar();
            if (btn) {
                delete btn.dataset.loading;
                btn.disabled = false;
            }
        });
}

// Modal Ver Lotes
// Los lotes agotados (stock 0) se ocultan por defecto: ya no cuentan en ninguna parte y solo estorban.
// Un lote vencido CON stock sí se muestra, con el botón "Dar de baja".
let lotesDelModal = [];
let lotesRequestId = 0;

function abrirModalLotes(idProducto, nombreProducto) {
    document.getElementById('verLotesProductoNombre').innerText = nombreProducto;
    document.getElementById('chkMostrarAgotados').checked = false;
    document.getElementById('lotesOcultosInfo').textContent = '';
    const tbody = document.getElementById('tablaLotesBody');
    lotesDelModal = [];
    tbody.innerHTML = filaEstadoLotes(cargandoHtml());

    const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('modalVerLotes'));
    modal.show();

    // Si se abre otro producto antes de que responda este, se ignora la respuesta anterior
    const requestId = ++lotesRequestId;

    fetch('/inventario/api/producto/' + idProducto + '/lotes')
        .then(res => {
            if (!res.ok) throw new Error('Error en la respuesta de la API');
            return res.json();
        })
        .then(lotes => {
            if (requestId !== lotesRequestId) return;
            lotesDelModal = lotes || [];
            renderLotes();
        })
        .catch(err => {
            console.error("Error al cargar lotes:", err);
            if (requestId !== lotesRequestId) return;
            tbody.innerHTML = filaEstadoLotes(errorHtml('No se pudieron cargar los lotes. Intenta nuevamente.'));
        });
}

function estadoLote(l) {
    if (l.stockActual <= 0) {
        return '<span class="badge bg-secondary bg-opacity-10 text-secondary">Agotado</span>';
    }
    if (l.vencido) {
        return '<span class="badge bg-danger text-white">Vencido</span>';
    }
    if (l.diasParaVencer <= 45) {
        return '<span class="badge bg-warning text-dark">Próx. a vencer (' + l.diasParaVencer + ' d)</span>';
    }
    return '<span class="badge bg-success bg-opacity-10 text-success">Vigente</span>';
}

function renderLotes() {
    const tbody = document.getElementById('tablaLotesBody');
    const mostrarAgotados = document.getElementById('chkMostrarAgotados').checked;
    const visibles = lotesDelModal.filter(l => mostrarAgotados || l.stockActual > 0);
    const ocultos = lotesDelModal.length - visibles.length;

    document.getElementById('lotesOcultosInfo').textContent =
        ocultos > 0 ? ocultos + (ocultos === 1 ? ' lote agotado oculto' : ' lotes agotados ocultos') : '';

    if (lotesDelModal.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" class="text-center py-4 text-muted"><i class="bi bi-inbox fs-4 d-block mb-1"></i> Este producto aún no tiene lotes registrados.</td></tr>';
        return;
    }
    if (visibles.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" class="text-center py-4 text-muted"><i class="bi bi-inbox fs-4 d-block mb-1"></i> No hay lotes con stock. Activa "Mostrar lotes agotados" para ver el historial.</td></tr>';
        return;
    }

    tbody.innerHTML = visibles.map(l => filaLote(l)).join('');
}

function filaLote(l) {
    const accion = l.stockActual > 0
        ? `<button type="button" class="btn btn-sm btn-outline-danger text-nowrap" onclick="abrirModalBaja(${l.idLote})">
               <i class="bi bi-box-arrow-down"></i> Dar de baja
           </button>`
        : '';
    const bajaInfo = l.unidadesBaja > 0
        ? `<div class="small text-muted fw-normal">${l.unidadesBaja} dadas de baja</div>`
        : '';
    return `
        <tr class="${l.stockActual <= 0 ? 'text-muted' : ''}">
            <td class="fw-bold">${escapar(l.numeroLote) || '-'}</td>
            <td class="text-muted small">${l.fechaFabricacion || '-'}</td>
            <td class="fw-semibold">${l.fechaVencimiento || '-'}</td>
            <td class="text-center fw-bold fs-6">${l.stockActual}${bajaInfo}</td>
            <td class="text-end">S/. ${(l.precioCompra || 0).toFixed(2)}</td>
            <td class="text-center">${estadoLote(l)}</td>
            <td class="text-center">${accion}</td>
        </tr>`;
}

// Transición de Modal Lotes -> Modal Dar de Baja
function abrirModalBaja(idLote) {
    const lote = lotesDelModal.find(l => l.idLote === idLote);
    if (!lote) return;

    document.getElementById('bajaNumeroLote').textContent = lote.numeroLote || ('#' + lote.idLote);
    document.getElementById('bajaProductoNombre').textContent =
        document.getElementById('verLotesProductoNombre').innerText;
    document.getElementById('bajaMaxStock').textContent = lote.stockActual;

    const inputCant = document.getElementById('bajaCantidad');
    inputCant.max = lote.stockActual;
    inputCant.value = lote.stockActual;

    const selectMotivo = document.getElementById('bajaMotivo');
    selectMotivo.innerHTML =
        (lote.vencido ? '<option value="VENCIDO" selected>Vencido</option>' : '') +
        `<option value="DANADO" ${lote.vencido ? '' : 'selected'}>Dañado</option>` +
        '<option value="OTRO">Otro</option>';

    document.getElementById('formBajaLote').action = '/inventario/lote/baja/' + lote.idLote;

    const modalLotesEl = document.getElementById('modalVerLotes');
    modalLotesEl.addEventListener('hidden.bs.modal', function () {
        bootstrap.Modal.getOrCreateInstance(document.getElementById('modalBajaLote')).show();
    }, { once: true });

    bootstrap.Modal.getOrCreateInstance(modalLotesEl).hide();
}

// Regresar al modal de lotes si cancela la baja
function volverAModalLotes() {
    const modalBajaEl = document.getElementById('modalBajaLote');
    modalBajaEl.addEventListener('hidden.bs.modal', function () {
        bootstrap.Modal.getOrCreateInstance(document.getElementById('modalVerLotes')).show();
    }, { once: true });

    bootstrap.Modal.getOrCreateInstance(modalBajaEl).hide();
}

// Modal Eliminar Producto
function confirmarEliminar(idProducto, nombreProducto) {
    document.getElementById('eliminarProductoNombre').innerText = nombreProducto;
    document.getElementById('eliminarIdProducto').value = idProducto;
    const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('modalEliminarProducto'));
    modal.show();
}