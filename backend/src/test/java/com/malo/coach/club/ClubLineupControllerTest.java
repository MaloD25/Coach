
package com.malo.coach.club;

import com.malo.coach.auth.UserRepository;

import com.malo.coach.auth.SecurityConfig;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ClubLineupController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ClubLineupControllerTest {

    private static final String URL = "/api/clubs/me/lineup";
    private static final String EMAIL = "coach@test.fr";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClubLineupService lineupService;

    private static List<LineupSlot> validLineup() {
        return IntStream.range(0, 11)
                .mapToObj(index ->
                        new LineupSlot(index, 100L + index))
                .toList();
    }

    private static String validLineupJson() {
        return IntStream.range(0, 11)
                .mapToObj(index -> """
                        {"slotIndex":%d,"playerId":%d}
                        """.formatted(index, 100L + index).trim())
                .collect(Collectors.joining(",", "[", "]"));
    }

    // --------------------------------------------------
    // GET : RECUPERER LA COMPOSITION
    // --------------------------------------------------

    @Test
    @WithMockUser(username = EMAIL)
    void shouldReturnClubLineup() throws Exception {

        when(lineupService.getOrInitializeMyLineup(EMAIL))
                .thenReturn(validLineup());

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$[0].slotIndex").value(0))
                .andExpect(jsonPath("$[0].playerId").value(100))
                .andExpect(jsonPath("$[10].slotIndex").value(10))
                .andExpect(jsonPath("$[10].playerId").value(110));

        verify(lineupService)
                .getOrInitializeMyLineup(EMAIL);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldReturn404WhenClubIsMissing() throws Exception {

        when(lineupService.getOrInitializeMyLineup(EMAIL))
                .thenThrow(new ClubLineupNotFoundException());

        mockMvc.perform(get(URL))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldReturn409ForIncompleteSavedLineup() throws Exception {

        when(lineupService.getOrInitializeMyLineup(EMAIL))
                .thenThrow(new IllegalStateException(
                        "La composition enregistrée est incomplète."));

        mockMvc.perform(get(URL))
                .andExpect(status().isConflict());
    }

    // --------------------------------------------------
    // PUT : SAUVEGARDER LA COMPOSITION
    // --------------------------------------------------

    @Test
    @WithMockUser(username = EMAIL)
    void shouldSaveValidLineup() throws Exception {

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validLineupJson()))
                .andExpect(status().isNoContent());

        verify(lineupService)
                .saveMyLineup(EMAIL, validLineup());
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldRejectInvalidLineup() throws Exception {

        doThrow(new IllegalArgumentException(
                "Composition invalide."))
                .when(lineupService)
                .saveMyLineup(eq(EMAIL), anyList());

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validLineupJson()))
                .andExpect(status().isBadRequest());
    }

    // --------------------------------------------------
    // SECURITE
    // --------------------------------------------------

    @Test
    void shouldRejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get(URL))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validLineupJson()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(lineupService);
    }

    @Test
    @WithMockUser(username = EMAIL)
    void shouldRejectPutWithoutCsrf() throws Exception {

        mockMvc.perform(put(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validLineupJson()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(lineupService);
    }
}
