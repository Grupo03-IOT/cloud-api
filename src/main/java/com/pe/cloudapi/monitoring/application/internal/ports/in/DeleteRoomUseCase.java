package com.pe.cloudapi.monitoring.application.internal.ports.in;

import java.util.UUID;

/** Quita una sala del coworking. */
public interface DeleteRoomUseCase {

    void execute(UUID roomId);
}
