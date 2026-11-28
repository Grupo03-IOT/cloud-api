package com.pe.cloudapi.monitoring.domain.model.commands;

import java.util.UUID;

/**
 * Alta manual de una sala por un administrador, antes de que ningún
 * dispositivo reporte por ella.
 *
 * @param siteId      local al que pertenece
 * @param displayName nombre visible; no puede repetirse en el local
 * @param code        código del firmware; nulo para derivarlo del nombre
 * @param roomTypeId  tipo, o nulo para dejarla sin clasificar
 * @param capacity    personas cuando está ocupada, o nulo
 */
public record RegisterRoomCommand(UUID siteId, String displayName, String code,
                                  UUID roomTypeId, Integer capacity) {
}
