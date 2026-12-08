
package com.malo.coach.club;

import com.malo.coach.auth.UserRepository;

import com.malo.coach.auth.SecurityConfig;
import com.malo.coach.club.ClubMatchConfigurationService.MatchConfiguration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ClubMatchConfigurationController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ClubMatchConfigurationControllerTest {

    private static final String URL = "/api/clubs/me/match-configuration";

    private static final String EMAIL = "coach@test.fr";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClubMatchConfigurationService service;

    @Test
    @WithMockUser(username = EMAIL)
    void shouldReturnSavedConfiguration() throws Exception {

        when(service.getConfiguration(EMAIL))
                .thenReturn(new MatchConfiguration(
                        FormationCode.F433,
                        TacticCode.BALANCED));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formationCode")
                        .value("F433"))
                .andExpect(jsonPath("$.tacticCode")
                        .value("BALANCED"));

        verify(service).getConfiguration(EMAIL);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldSaveTacticWithCsrf() throws Exception {

        var configuration = new MatchConfiguration(
                FormationCode.F433,
                TacticCode.HIGH_PRESS);

        when(service.updateConfiguration(EMAIL, configuration))
                .thenReturn(configuration);

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "formationCode": "F433",
                            "tacticCode": "HIGH_PRESS"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formationCode")
                        .value("F433"))
                .andExpect(jsonPath("$.tacticCode")
                        .value("HIGH_PRESS"));

        verify(service).updateConfiguration(
                EMAIL, configuration);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldRejectFormationChangeForNow() throws Exception {

        var configuration = new MatchConfiguration(
                FormationCode.F352,
                TacticCode.FAST_COUNTER);

        when(service.updateConfiguration(EMAIL, configuration))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Le changement de formation n'est pas encore disponible."));

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "formationCode": "F352",
                            "tacticCode": "FAST_COUNTER"
                        }
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldRejectUnknownTactic() throws Exception {

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "formationCode": "F433",
                            "tacticCode": "UNKNOWN_TACTIC"
                        }
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldRejectPutWithoutCsrf() throws Exception {

        mockMvc.perform(put(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "formationCode": "F433",
                            "tacticCode": "HIGH_PRESS"
                        }
                        """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get(URL))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "formationCode": "F433",
                            "tacticCode": "BALANCED"
                        }
                        """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }
}
