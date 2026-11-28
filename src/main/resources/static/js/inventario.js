// Escapa texto de la BD antes de insertarlo con innerHTML (evita XSS almacenado)
const escapar = (s) => String(s ?? '').replace(/[&<>"']/g, c =>
    ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c]));

// Generador de código sugerido e.g. MED010
function generarCodigoSugerido() {
    const aleatorio = Math.floor(100 + Math.random() * 900);
    document.getElementById('nuevoCodigo').value = 'MED' + aleatorio;
}

document.addEventListener('DOMContentLoaded', function () {
    // Asignar eventos a los botones de la tabla usando data-attributes
    document.querySelectorAll('.btn-ver-lotes').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            const nombre = this.getAttribute('data-nombre');
            abrirModalLotes(id, nombre);
        });
    });

    document.querySelectorAll('.btn-nuevo-lote').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            const nombre = this.getAttribute('data-nombre');
            const precio = this.getAttribute('data-precio');
            abrirModalNuevoLote(id, nombre, precio);
        });
    });

    document.querySelectorAll('.btn-editar-prod').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const id = this.getAttribute('data-id');
            abrirModalEditar(id);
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

// Modal Editar Producto
function abrirModalEditar(idProducto) {
    fetch('/inventario/api/producto/' + idProducto)
        .then(res => res.json())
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

            const modal = new bootstrap.Modal(document.getElementById('modalEditarProducto'));
            modal.show();
        })
        .catch(err => {
            console.error("Error al cargar producto:", err);
            alert("No se pudieron cargar los datos del producto.");
        });
}

// Modal Agregar Lote
function abrirModalNuevoLote(idProducto, nombreProducto, precioCompra) {
    document.getElementById('loteIdProducto').value = idProducto;
    document.getElementById('loteProductoNombre').innerText = nombreProducto;
    document.getElementById('lotePrecioCompra').value = precioCompra || '0.00';
    document.getElementById('loteNumero').value = '';
    document.getElementById('loteCantidad').value = '';
    document.getElementById('loteFechaFabricacion').value = new Date().toISOString().split('T')[0];

    // Sugerir fecha de vencimiento a 2 años por defecto
    const hoy = new Date();
    hoy.setFullYear(hoy.getFullYear() + 2);
    document.getElementById('loteFechaVencimiento').value = hoy.toISOString().split('T')[0];

    const modal = new bootstrap.Modal(document.getElementById('modalAgregarLote'));
    modal.show();
}

// Modal Ver Lotes
// Los lotes agotados (stock 0) se ocultan por defecto: ya no cuentan en ninguna parte y solo estorban.
// Un lote vencido CON stock sí se muestra, con el botón "Dar de baja".
let lotesDelModal = [];

function abrirModalLotes(idProducto, nombreProducto) {
    document.getElementById('verLotesProductoNombre').innerText = nombreProducto;
    document.getElementById('chkMostrarAgotados').checked = false;
    document.getElementById('lotesOcultosInfo').textContent = '';
    const tbody = document.getElementById('tablaLotesBody');
    tbody.innerHTML = '<tr><td colspan="7" class="text-center py-3 text-muted"><i class="bi bi-hourglass-split me-1"></i> Cargando lotes...</td></tr>';

    const modal = new bootstrap.Modal(document.getElementById('modalVerLotes'));
    modal.show();

    fetch('/inventario/api/producto/' + idProducto + '/lotes')
        .then(res => res.json())
        .then(lotes => {
            lotesDelModal = lotes || [];
            renderLotes();
        })
        .catch(err => {
            console.error("Error al cargar lotes:", err);
            tbody.innerHTML = '<tr><td colspan="7" class="text-center py-3 text-danger">Error al cargar lotes.</td></tr>';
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

    // Cada lote con stock lleva debajo un panel de baja, oculto hasta pulsar "Dar de baja"
    tbody.innerHTML = visibles.map(l => filaLote(l) + (l.stockActual > 0 ? filaBaja(l) : '')).join('');
}

function filaLote(l) {
    const accion = l.stockActual > 0
        ? '<button type="button" class="btn btn-sm btn-outline-danger" onclick="toggleBaja(' + l.idLote + ')">' +
        '<i class="bi bi-box-arrow-down"></i> Dar de baja</button>'
        : '';
    const bajaInfo = l.unidadesBaja > 0
        ? '<div class="small text-muted fw-normal">' + l.unidadesBaja + ' dadas de baja</div>'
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

// Panel de confirmación de la baja: cantidad (parcial o total) y motivo
function filaBaja(l) {
    // "Vencido" solo se ofrece en lotes vencidos (el servidor también lo valida)
    const opcionVencido = l.vencido ? '<option value="VENCIDO" selected>Vencido</option>' : '';
    const opcionDanado = '<option value="DANADO"' + (l.vencido ? '' : ' selected') + '>Dañado</option>';
    return `
        <tr id="filaBaja-${l.idLote}" class="d-none bg-light">
            <td colspan="7">
                <div class="d-flex flex-wrap align-items-end gap-3">
                    <div>
                        <label class="form-label small fw-semibold mb-1" for="bajaCant-${l.idLote}">Unidades a retirar</label>
                        <input type="number" id="bajaCant-${l.idLote}" class="form-control form-control-sm" style="width: 110px;"
                               min="1" max="${l.stockActual}" value="${l.stockActual}">
                        <div class="form-text">Máximo ${l.stockActual}</div>
                    </div>
                    <div>
                        <label class="form-label small fw-semibold mb-1" for="bajaMotivo-${l.idLote}">Motivo</label>
                        <select id="bajaMotivo-${l.idLote}" class="form-select form-select-sm" style="width: 150px;">
                            ${opcionVencido}${opcionDanado}<option value="OTRO">Otro</option>
                        </select>
                    </div>
                    <div class="ms-auto d-flex gap-2">
                        <button type="button" class="btn btn-sm btn-light border" onclick="toggleBaja(${l.idLote})">Cancelar</button>
                        <button type="button" class="btn btn-sm btn-danger" onclick="confirmarBaja(${l.idLote}, ${l.stockActual})">
                            <i class="bi bi-check2-circle"></i> Confirmar baja
                        </button>
                    </div>
                </div>
                <div class="small text-danger mt-2 d-none" id="bajaError-${l.idLote}"></div>
            </td>
        </tr>`;
}

function toggleBaja(idLote) {
    document.getElementById('filaBaja-' + idLote).classList.toggle('d-none');
}

function confirmarBaja(idLote, stock) {
    const cantidad = parseInt(document.getElementById('bajaCant-' + idLote).value, 10);
    const error = document.getElementById('bajaError-' + idLote);
    if (!Number.isInteger(cantidad) || cantidad < 1 || cantidad > stock) {
        error.textContent = 'Ingresa una cantidad entre 1 y ' + stock + '.';
        error.classList.remove('d-none');
        return;
    }
    document.getElementById('bajaCantidad').value = cantidad;
    document.getElementById('bajaMotivo').value = document.getElementById('bajaMotivo-' + idLote).value;
    const form = document.getElementById('formBajaLote');
    form.action = '/inventario/lote/baja/' + idLote;
    form.submit();
}

// Modal Eliminar Producto
function confirmarEliminar(idProducto, nombreProducto) {
    document.getElementById('eliminarProductoNombre').innerText = nombreProducto;
    document.getElementById('formEliminar').action = '/inventario/eliminar/' + idProducto;
    const modal = new bootstrap.Modal(document.getElementById('modalEliminarProducto'));
    modal.show();
}