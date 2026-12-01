package com.pe.cloudapi.iam.interfaces.rest;

import com.pe.cloudapi.iam.application.internal.ports.in.ManageProfileUseCase;
import com.pe.cloudapi.iam.domain.model.errors.IamError;
import com.pe.cloudapi.iam.interfaces.rest.resources.ChangePasswordResource;
import com.pe.cloudapi.iam.interfaces.rest.resources.UpdateProfileResource;
import com.pe.cloudapi.monitoring.interfaces.acl.MonitoringContextFacade;
import com.pe.cloudapi.shared.interfaces.rest.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import com.pe.cloudapi.iam.application.internal.ports.in.ListUsersUseCase;
import com.pe.cloudapi.iam.application.internal.ports.in.RegisterUserUseCase;
import com.pe.cloudapi.iam.application.internal.ports.in.SetUserActiveUseCase;
import com.pe.cloudapi.iam.interfaces.rest.resources.UpdateUserStatusResource;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import java.util.UUID;
import com.pe.cloudapi.iam.interfaces.rest.resources.RegisterUserResource;
import com.pe.cloudapi.iam.interfaces.rest.resources.UserResource;
import com.pe.cloudapi.iam.interfaces.rest.transform.UserResourceAssembler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(value = "/api/v1/users", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Users", description = "Accounts")
public class UsersController {

    private final RegisterUserUseCase registerUser;
    private final ListUsersUseCase listUsers;
    private final SetUserActiveUseCase setUserActive;
    private final UserResourceAssembler assembler;
    private final ManageProfileUseCase manageProfile;
    private final MonitoringContextFacade monitoring;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register an account",
            description = "Always created as MEMBER. Granting ADMIN is an administration task.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created"),
            @ApiResponse(responseCode = "409", description = "The email is already used")
    })
    public UserResource register(@Valid @RequestBody RegisterUserResource resource) {
        return assembler.toResource(registerUser.execute(assembler.toCommand(resource)));
    }

    @GetMapping
    @Operation(summary = "List the accounts with their roles", description = "Sorted by email.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Accounts returned"),
            @ApiResponse(responseCode = "403", description = "Only an administrator can list accounts")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResource> list() {
        // Administrador de coworking: solo las personas de sus coworkings.
        var visible = monitoring.visibleUserIds();
        return listUsers.execute().stream()
                .filter(user -> visible.map(ids -> ids.contains(user.getId())).orElse(true))
                .map(assembler::toResource).toList();
    }

    @PatchMapping(value = "/{userId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Disable or re-enable an account",
            description = "A disabled account cannot sign in. Administrator accounts cannot be disabled.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account updated"),
            @ApiResponse(responseCode = "403", description = "Only an administrator can change an account"),
            @ApiResponse(responseCode = "404", description = "The account does not exist"),
            @ApiResponse(responseCode = "409", description = "Administrator accounts cannot be disabled")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public UserResource updateStatus(@PathVariable UUID userId, @Valid @RequestBody UpdateUserStatusResource resource) {
        if (!monitoring.canManageMember(userId)) {
            throw IamError.NOT_ALLOWED.with(userId);
        }
        return assembler.toResource(setUserActive.execute(userId, resource.active()));
    }

    @GetMapping("/me")
    @Operation(summary = "The signed-in account")
    @PreAuthorize("isAuthenticated()")
    public UserResource me(@AuthenticationPrincipal Jwt jwt) {
        return assembler.toResource(manageProfile.get(AuthenticatedUser.idOf(jwt)));
    }

    @PatchMapping(value = "/me", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Change the name of the signed-in account",
            description = "The name inside the current token changes on the next sign-in.")
    @PreAuthorize("isAuthenticated()")
    public UserResource updateMe(@AuthenticationPrincipal Jwt jwt,
                                 @Valid @RequestBody UpdateProfileResource resource) {
        return assembler.toResource(manageProfile.rename(AuthenticatedUser.idOf(jwt), resource.displayName()));
    }

    @PostMapping(value = "/me/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change the password of the signed-in account",
            description = "Requires the current password: 400 IAM_CURRENT_PASSWORD_INCORRECT otherwise.")
    @PreAuthorize("isAuthenticated()")
    public void changePassword(@AuthenticationPrincipal Jwt jwt,
                               @Valid @RequestBody ChangePasswordResource resource) {
        manageProfile.changePassword(AuthenticatedUser.idOf(jwt),
                resource.currentPassword(), resource.newPassword());
    }
}
