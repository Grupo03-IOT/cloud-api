package com.pe.cloudapi.monitoring.domain.model.commands;

import java.util.UUID;

/**
 * Edita una sala: le asigna un tipo, fija cuánta gente representa estar
 * ocupada, o ambas cosas. Hasta que tiene tipo, la sala no tiene umbrales
 * aplicables porque los umbrales cuelgan del tipo.
 *
 * @param roomId     sala a editar
 * @param roomTypeId tipo a asignar; nulo para no tocarlo
 * @param capacity   personas cuando la sala está ocupada; nulo para no tocarla
 */
public record ClassifyRoomCommand(UUID roomId, UUID roomTypeId, Integer capacity) {

    /** Solo clasifica, como hacía el contrato original. */
    public ClassifyRoomCommand(UUID roomId, UUID roomTypeId) {
        this(roomId, roomTypeId, null);
    }
}
