package com.checkflist.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.ReviewState;

/**
 * Servicio provisional en memoria para gestionar múltiples registros de consumo
 * por obra y cálculos derivados.
 */
public class ReviewService {

    private final InMemoryStore store;

    /**
     * Crea el servicio apoyado en un almacén en memoria.
     *
     * @param store almacén compartido con {@link ArtworkService}
     */
    public ReviewService(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "El almacén es obligatorio");
    }

    /**
     * Lista todos los registros de una obra ordenados del más reciente al más
     * antiguo según orden de creación.
     */
    public List<ReviewRecord> listByArtwork(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .sorted(Comparator.comparingLong(ReviewRecord::creationOrder).reversed())
                .toList();
    }

    /**
     * Crea un nuevo registro para la obra indicada.
     */
    public ReviewRecord create(
            int artworkId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review) {
        ensureArtworkExists(artworkId);
        if (isCurrentlyPending(artworkId)) {
            throw new IllegalStateException("Esta obra ya tiene un registro pendiente o en curso.");
        }
        int id = store.nextRecordId();
        ReviewRecord created = new ReviewRecord(
                id,
                artworkId,
                state,
                beginDate,
                endDate,
                rating,
                review == null ? "" : review,
                store.nextCreationOrder());
        store.records().put(id, created);
        return created;
    }

    /**
     * Actualiza un registro existente preservando su orden de creación.
     */
    public ReviewRecord update(
            int recordId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review) {
        ReviewRecord existing = store.records().get(recordId);
        if (existing == null) {
            throw new IllegalArgumentException("No existe el registro con id " + recordId);
        }
        ReviewRecord updated = existing.withDetails(state, beginDate, endDate, rating, review);
        store.records().put(recordId, updated);
        return updated;
    }

    /** Elimina un registro concreto. */
    public void delete(int recordId) {
        store.records().remove(recordId);
    }

    /** Devuelve el último registro creado para la obra, si existe. */
    public Optional<ReviewRecord> getLatestRecord(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .max(Comparator.comparingLong(ReviewRecord::creationOrder));
    }

    /**
     * Devuelve el último registro de la obra únicamente si su estado actual es
     * {@code PENDING} o {@code WATCHING}.
     */
    public Optional<ReviewRecord> getActivePendingRecord(int artworkId) {
        return getLatestRecord(artworkId)
                .filter(r -> r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING);
    }

    /** Indica si la obra tiene actualmente un registro pendiente o en curso. */
    public boolean isCurrentlyPending(int artworkId) {
        return getActivePendingRecord(artworkId).isPresent();
    }

    /** Cuenta cuántas veces se ha terminado la obra (registros {@code DONE}). */
    public int countTimes(int artworkId) {
        return (int) store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId && r.state() == ReviewState.DONE)
                .count();
    }

    private void ensureArtworkExists(int artworkId) {
        if (!store.artworks().containsKey(artworkId)) {
            throw new IllegalArgumentException("No existe la obra con id " + artworkId);
        }
    }
}
