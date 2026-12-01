package com.pe.cloudapi.iam.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Password change")
public record ChangePasswordResource(
        @NotBlank
        String currentPassword,

        @NotBlank @Size(min = 8, max = 72)
        @Schema(description = "At least 8 characters")
        String newPassword
) {}
