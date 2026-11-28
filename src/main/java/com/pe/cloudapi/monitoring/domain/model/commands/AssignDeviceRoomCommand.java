package com.pe.cloudapi.monitoring.domain.model.commands;

import java.util.UUID;

/**
 * Vincula un dispositivo a una sala.
 *
 * @param deviceId        dispositivo a mover
 * @param roomId          sala destino
 * @param confirmReassign el administrador acepta mover un dispositivo que ya
 *                        está en otra sala
 */
public record AssignDeviceRoomCommand(UUID deviceId, UUID roomId, boolean confirmReassign) {
}
