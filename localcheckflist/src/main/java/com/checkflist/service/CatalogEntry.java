package com.checkflist.service;

import com.checkflist.model.Artwork;

/**
 * Elemento mostrado en las listas principales: vincula una obra con un registro
 * concreto ({@code PENDING}/{@code WATCHING} en pendientes, o cada registro
 * {@code DONE} en historial).
 */
public record CatalogEntry(Artwork artwork, ReviewRecord record) {
}
