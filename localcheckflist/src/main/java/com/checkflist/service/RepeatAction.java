package com.checkflist.service;

/**
 * Acción que se aplica al añadir un nuevo registro en una obra que ya tiene
 * alguna valoración o reseña previa.
 */
public enum RepeatAction {
    /** Guarda la valoración y reseña nuevas conservando las anteriores. */
    ADD,
    /** Limpia valoración y reseña en registros anteriores sin borrarlos. */
    OVERWRITE,
    /** Guarda el nuevo registro sin valoración ni reseña. */
    NONE
}
