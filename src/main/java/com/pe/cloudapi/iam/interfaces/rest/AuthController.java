package com.pe.cloudapi.iam.interfaces.rest;

import com.pe.cloudapi.iam.application.internal.ports.in.AuthenticateUserUseCase;
import com.pe.cloudapi.iam.application.internal.ports.in.RegisterUserUseCase;
import com.pe.cloudapi.iam.domain.model.valueobjects.IssuedToken;
import com.pe.cloudapi.iam.interfaces.rest.resources.RegisterUserResource;
import com.pe.cloudapi.iam.interfaces.rest.resources.SignInResource;
import com.pe.cloudapi.iam.interfaces.rest.resources.TokenResource;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Sign in and tokens")
public class AuthController {

    private final AuthenticateUserUseCase authenticateUser;
    private final RegisterUserUseCase registerUser;
    private final UserResourceAssembler assembler;

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Sign in with email and password",
            description = """
                    Returns a token to send as 'Authorization: Bearer <token>'. \
                    A wrong password and an unknown email give the same error on \
                    purpose: telling them apart would turn this into a way to \
                    find out which accounts exist.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Signed in"),
            @ApiResponse(responseCode = "400", description = "Malformed body: missing or invalid email or password"),
            @ApiResponse(responseCode = "401", description = "IAM_INVALID_CREDENTIALS for an unknown email "
                    + "or a wrong password (same answer for both), or IAM_ACCOUNT_DISABLED")
    })
    public TokenResource login(@Valid @RequestBody SignInResource resource) {
        IssuedToken token = authenticateUser.execute(resource.email(), resource.password());
        return new TokenResource(token.value(), "Bearer", token.expiresInSeconds());
    }

    /**
     * Registro público de un administrador. No crea ningún local: el
     * administrador lo registra después con {@code POST /api/v1/sites}.
     */
    @PostMapping(value = "/sign-up/admin", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register an administrator account",
            description = "Public, like the member sign-up. The account is created with the "
                    + "ADMIN role and no site: the administrator registers the site afterwards.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created"),
            @ApiResponse(responseCode = "400", description = "Invalid email, password or name"),
            @ApiResponse(responseCode = "409", description = "IAM_EMAIL_ALREADY_USED")
    })
    public UserResource signUpAdmin(@Valid @RequestBody RegisterUserResource resource) {
        return assembler.toResource(registerUser.execute(assembler.toAdminCommand(resource)));
    }
}
