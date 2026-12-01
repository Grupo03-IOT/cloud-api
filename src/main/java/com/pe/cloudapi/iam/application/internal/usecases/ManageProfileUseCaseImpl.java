package com.pe.cloudapi.iam.application.internal.usecases;

import com.pe.cloudapi.iam.application.internal.ports.in.ManageProfileUseCase;
import com.pe.cloudapi.iam.domain.model.aggregates.User;
import com.pe.cloudapi.iam.domain.model.errors.IamError;
import com.pe.cloudapi.iam.domain.ports.out.PasswordHasher;
import com.pe.cloudapi.iam.domain.ports.out.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ManageProfileUseCaseImpl implements ManageProfileUseCase {

    private final UserRepository users;
    private final PasswordHasher hasher;

    @Override
    @Transactional(readOnly = true)
    public User get(UUID userId) {
        return users.findById(userId).orElseThrow(() -> IamError.USER_NOT_FOUND.with(userId));
    }

    @Override
    public User rename(UUID userId, String displayName) {
        User user = get(userId);
        user.setDisplayName(displayName.trim());
        return users.save(user);
    }

    @Override
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = get(userId);
        if (!hasher.matches(currentPassword, user.getPasswordHash())) {
            throw IamError.CURRENT_PASSWORD_INCORRECT.with();
        }
        user.setPasswordHash(hasher.hash(newPassword));
        users.save(user);
    }
}
