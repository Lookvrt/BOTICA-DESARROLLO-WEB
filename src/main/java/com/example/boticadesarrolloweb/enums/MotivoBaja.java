package com.example.boticadesarrolloweb.enums;

import lombok.Getter;

/** Motivo por el que se retiran unidades de un lote del inventario. */
@Getter
public enum MotivoBaja {
    VENCIDO("Vencido"),
    DANADO("Dañado"),
    OTRO("Otro");

    private final String descripcion;

    MotivoBaja(String descripcion) {
        this.descripcion = descripcion;
    }
}