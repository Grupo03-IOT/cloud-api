package com.pe.cloudapi.iam.application.internal.ports.in;

import com.pe.cloudapi.iam.domain.model.aggregates.User;

import java.util.UUID;

/** La cuenta que inició sesión consulta y cambia sus propios datos. */
public interface ManageProfileUseCase {

    User get(UUID userId);

    User rename(UUID userId, String displayName);

    /** Exige la contraseña actual. */
    void changePassword(UUID userId, String currentPassword, String newPassword);
}
