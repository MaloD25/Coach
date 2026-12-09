
package com.malo.coach.club;

import com.malo.coach.auth.UserRepository;

import com.malo.coach.auth.SecurityConfig;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ClubPlayerRemovalController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ClubPlayerRemovalControllerTest {

    private static final String URL =
            "/api/clubs/me/squad/42";

    private static final String EMAIL =
            "manager@test.fr";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClubPlayerRemovalService removalService;

    @Test
    @WithMockUser(username = EMAIL)
    void removesPlayerSuccessfully() throws Exception {

        mockMvc.perform(delete(URL).with(csrf()))
                .andExpect(status().isNoContent());

        verify(removalService)
                .removePlayer(EMAIL, 42L);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void rejectsRemovalWithoutCsrf() throws Exception {

        mockMvc.perform(delete(URL))
                .andExpect(status().isForbidden());

        verifyNoInteractions(removalService);
    }

    @Test
    void rejectsUnauthenticatedRemoval() throws Exception {

        mockMvc.perform(delete(URL).with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(removalService);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void returns404ForMissingPlayer() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Joueur introuvable dans l'effectif."))
                .when(removalService)
                .removePlayer(EMAIL, 42L);

        mockMvc.perform(delete(URL).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = EMAIL)
    void returns409WhenRemovalIsForbidden() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Le club doit conserver au moins 11 joueurs."))
                .when(removalService)
                .removePlayer(EMAIL, 42L);

        mockMvc.perform(delete(URL).with(csrf()))
                .andExpect(status().isConflict());
    }
}
