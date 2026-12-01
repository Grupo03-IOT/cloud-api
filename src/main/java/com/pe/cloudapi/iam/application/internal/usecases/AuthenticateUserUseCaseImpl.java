package com.pe.cloudapi.iam.application.internal.usecases;

import com.pe.cloudapi.iam.domain.model.valueobjects.Role;
import org.springframework.beans.factory.annotation.Value;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.pe.cloudapi.iam.application.internal.ports.in.AuthenticateUserUseCase;
import com.pe.cloudapi.iam.domain.model.aggregates.User;
import com.pe.cloudapi.iam.domain.model.errors.IamError;
import com.pe.cloudapi.iam.domain.ports.out.PasswordHasher;
import com.pe.cloudapi.iam.domain.ports.out.TokenIssuer;
import com.pe.cloudapi.iam.domain.model.valueobjects.IssuedToken;
import com.pe.cloudapi.iam.domain.ports.out.UserRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthenticateUserUseCaseImpl implements AuthenticateUserUseCase {

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final TokenIssuer tokens;

    @Value("${app.iam.platform-admin-emails:adminadmin@sensework.test}")
    private List<String> platformAdminEmails;

    @Override
    public IssuedToken execute(String email, String plainPassword) {
        User user = users.findByEmail(email)
                .orElseThrow(IamError.INVALID_CREDENTIALS::with);

        if (!hasher.matches(plainPassword, user.getPasswordHash())) {
            throw IamError.INVALID_CREDENTIALS.with();
        }
        user.ensureCanSignIn();
        if (isPlatformAdmin(user)
                && !(user.hasRole(Role.PLATFORM_ADMIN) && user.hasRole(Role.ADMIN))) {
            Set<Role> roles = new HashSet<>(user.getRoles() == null ? Set.of() : user.getRoles());
            roles.add(Role.ADMIN);
            roles.add(Role.PLATFORM_ADMIN);
            user.setRoles(roles);
            user = users.save(user);
        }
        return tokens.issueFor(user);
    }

    /**
     * Las cuentas de administrador de la plataforma se fijan por configuración
     * (PLATFORM_ADMIN_EMAILS). Reciben el rol al iniciar sesión, aunque se hayan
     * registrado después del despliegue.
     */
    private boolean isPlatformAdmin(User user) {
        return platformAdminEmails != null && user.getEmail() != null
                && platformAdminEmails.stream().map(String::trim)
                .anyMatch(email -> email.equalsIgnoreCase(user.getEmail()));
    }
}
