package com.pe.cloudapi.iam.interfaces.rest;

import com.pe.cloudapi.iam.application.internal.ports.in.AuthenticateUserUseCase;
import com.pe.cloudapi.iam.application.internal.ports.in.RegisterUserUseCase;
import com.pe.cloudapi.iam.domain.model.aggregates.User;
import com.pe.cloudapi.iam.domain.model.commands.RegisterUserCommand;
import com.pe.cloudapi.iam.domain.model.errors.IamError;
import com.pe.cloudapi.iam.domain.model.valueobjects.Role;
import com.pe.cloudapi.iam.interfaces.rest.transform.UserResourceAssembler;
import com.pe.cloudapi.support.WebLayerTestConfiguration;
import com.pe.cloudapi.support.WebLayerTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@ContextConfiguration(classes = WebLayerTestConfiguration.class)
@Import({AuthController.class, UserResourceAssembler.class})
@DisplayName("US08 - POST /api/v1/auth/sign-up/admin")
class AdminSignUpControllerTest extends WebLayerTestSupport {

    private static final String URL = "/api/v1/auth/sign-up/admin";
    private static final String BODY =
            "{\"display_name\":\"Ana Admin\",\"email\":\"ana@sensework.test\",\"password\":\"secret-123\"}";

    @MockitoBean private AuthenticateUserUseCase authenticateUser;
    @MockitoBean private RegisterUserUseCase registerUser;

    @Test
    @DisplayName("201: public sign-up creates an ADMIN account without a token")
    void createsAdminWithoutAuthentication() throws Exception {
        when(registerUser.execute(any())).thenReturn(User.builder()
                .id(UUID.randomUUID()).email("ana@sensework.test").passwordHash("hash")
                .displayName("Ana Admin").active(true).roles(Set.of(Role.ADMIN)).build());

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ana@sensework.test"))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.password_hash").doesNotExist());

        ArgumentCaptor<RegisterUserCommand> command = ArgumentCaptor.forClass(RegisterUserCommand.class);
        verify(registerUser).execute(command.capture());
        assertEquals(Set.of(Role.ADMIN), command.getValue().roles());
    }

    @Test
    @DisplayName("400: an invalid email is rejected")
    void rejectsInvalidEmail() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"secret-123\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registerUser);
    }

    @Test
    @DisplayName("409: the email is already registered")
    void rejectsDuplicatedEmail() throws Exception {
        when(registerUser.execute(any())).thenThrow(IamError.EMAIL_ALREADY_USED.with("ana@sensework.test"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IAM_EMAIL_ALREADY_USED"));
    }
}
