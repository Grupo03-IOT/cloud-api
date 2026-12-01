package com.pe.cloudapi.iam.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Profile changes")
public record UpdateProfileResource(
        @NotBlank @Size(max = 128)
        String displayName
) {}
