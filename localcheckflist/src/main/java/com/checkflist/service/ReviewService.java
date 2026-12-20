package com.checkflist.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.ReviewState;

/**
 * Servicio provisional en memoria para gestionar múltiples registros de consumo
 * por obra, cambios rápidos de estado, repeticiones y cálculos derivados.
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
     *
     * @param artworkId identificador de la obra
     * @return lista ordenada de registros
     */
    public List<ReviewRecord> listByArtwork(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .sorted(Comparator.comparingLong(ReviewRecord::creationOrder).reversed())
                .toList();
    }

    /**
     * Crea un nuevo registro aplicando la política de repetición indicada.
     *
     * @param artworkId identificador de la obra
     * @param state estado del registro
     * @param beginDate fecha de inicio parcial o vacía
     * @param endDate fecha de fin parcial o vacía
     * @param rating valoración de 1 a 10, o {@code null}
     * @param review reseña privada opcional
     * @param repeatAction política ante valoraciones o reseñas previas
     * @return el registro creado
     */
    public ReviewRecord create(
            int artworkId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            RepeatAction repeatAction) {
        ensureArtworkExists(artworkId);
        if (isCurrentlyPending(artworkId)) {
            throw new IllegalStateException("Esta obra ya tiene un registro pendiente o en curso.");
        }
        RepeatAction action = repeatAction == null ? RepeatAction.ADD : repeatAction;

        Integer effectiveRating = rating;
        String effectiveReview = review == null ? "" : review;

        if (action == RepeatAction.OVERWRITE) {
            clearPreviousRatingsAndReviews(artworkId);
        } else if (action == RepeatAction.NONE) {
            effectiveRating = null;
            effectiveReview = "";
        }

        int id = store.nextRecordId();
        ReviewRecord created = new ReviewRecord(
                id,
                artworkId,
                state,
                beginDate,
                endDate,
                effectiveRating,
                effectiveReview,
                store.nextCreationOrder());
        store.records().put(id, created);
        return created;
    }

    /**
     * Actualiza un registro existente preservando su orden de creación.
     *
     * @param recordId identificador del registro
     * @param state nuevo estado
     * @param beginDate nueva fecha de inicio parcial o vacía
     * @param endDate nueva fecha de fin parcial o vacía
     * @param rating nueva valoración de 1 a 10, o {@code null}
     * @param review nueva reseña privada opcional
     * @return el registro actualizado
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

    /**
     * Elimina un registro concreto.
     *
     * @param recordId identificador del registro
     */
    public void delete(int recordId) {
        store.records().remove(recordId);
    }

    /**
     * Marca la obra como pendiente si no tiene ya un registro en ese estado.
     *
     * @param artworkId identificador de la obra
     * @return el registro pendiente existente o el recién creado
     */
    public ReviewRecord markPending(int artworkId) {
        return findLatestByState(artworkId, ReviewState.PENDING)
                .orElseGet(() -> create(artworkId, ReviewState.PENDING, "", "", null, "", RepeatAction.ADD));
    }

    /**
     * Marca la obra como en curso reutilizando un registro pendiente si existe,
     * o devolviendo el registro en curso actual si ya lo hay.
     *
     * @param artworkId identificador de la obra
     * @return el registro en curso resultante
     */
    public ReviewRecord markWatching(int artworkId) {
        Optional<ReviewRecord> watching = findLatestByState(artworkId, ReviewState.WATCHING);
        if (watching.isPresent()) {
            return watching.get();
        }
        String today = LocalDate.now().toString();
        Optional<ReviewRecord> pending = findLatestByState(artworkId, ReviewState.PENDING);
        if (pending.isPresent()) {
            ReviewRecord record = pending.get();
            String begin = record.beginDate().isEmpty() ? today : record.beginDate();
            return update(record.id(), ReviewState.WATCHING, begin, record.endDate(), record.rating(), record.review());
        }
        return create(artworkId, ReviewState.WATCHING, today, "", null, "", RepeatAction.ADD);
    }

    /**
     * Marca la obra como terminada reutilizando un registro en curso o
     * pendiente si existe; de lo contrario crea un nuevo registro terminado.
     *
     * @param artworkId identificador de la obra
     * @return el registro terminado resultante
     */
    public ReviewRecord markDone(int artworkId) {
        String today = LocalDate.now().toString();
        Optional<ReviewRecord> watching = findLatestByState(artworkId, ReviewState.WATCHING);
        if (watching.isPresent()) {
            ReviewRecord record = watching.get();
            String end = record.endDate().isEmpty() ? today : record.endDate();
            return update(record.id(), ReviewState.DONE, record.beginDate(), end, record.rating(), record.review());
        }
        Optional<ReviewRecord> pending = findLatestByState(artworkId, ReviewState.PENDING);
        if (pending.isPresent()) {
            ReviewRecord record = pending.get();
            String end = record.endDate().isEmpty() ? today : record.endDate();
            return update(record.id(), ReviewState.DONE, record.beginDate(), end, record.rating(), record.review());
        }
        return create(artworkId, ReviewState.DONE, "", today, null, "", RepeatAction.ADD);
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

    /** Indica si la obra tiene algún registro con el estado indicado. */
    public boolean hasState(int artworkId, ReviewState state) {
        return findLatestByState(artworkId, state).isPresent();
    }

    /** Indica si la obra ya tiene algún registro con valoración o reseña. */
    public boolean hasRatingOrReview(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .anyMatch(r -> r.rating() != null || !r.review().isBlank());
    }

    /** Cuenta cuántas veces se ha terminado la obra (registros {@code DONE}). */
    public int countTimes(int artworkId) {
        return (int) store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId && r.state() == ReviewState.DONE)
                .count();
    }

    /**
     * Calcula la valoración mostrada para la obra: la del último registro por
     * orden de creación que tenga una valoración asignada.
     */
    public Optional<Integer> getDisplayedRating(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId && r.rating() != null)
                .max(Comparator.comparingLong(ReviewRecord::creationOrder))
                .map(ReviewRecord::rating);
    }

    /**
     * Obtiene el registro más representativo para mostrar fecha/estado en la
     * tarjeta según la vista activa ({@code Pendientes} o {@code Historial}).
     */
    public Optional<ReviewRecord> getLatestRecordForCard(int artworkId, boolean pendingOnly) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .filter(r -> pendingOnly
                        ? (r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING)
                        : r.state() == ReviewState.DONE)
                .max(Comparator.comparingLong(ReviewRecord::creationOrder));
    }

    private Optional<ReviewRecord> findLatestByState(int artworkId, ReviewState state) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId && r.state() == state)
                .max(Comparator.comparingLong(ReviewRecord::creationOrder));
    }

    private void clearPreviousRatingsAndReviews(int artworkId) {
        List<ReviewRecord> previous = store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .toList();
        for (ReviewRecord record : previous) {
            if (record.rating() != null || !record.review().isEmpty()) {
                store.records().put(record.id(), record.withClearedRatingAndReview());
            }
        }
    }

    private void ensureArtworkExists(int artworkId) {
        if (!store.artworks().containsKey(artworkId)) {
            throw new IllegalArgumentException("No existe la obra con id " + artworkId);
        }
    }
}
