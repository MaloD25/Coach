
package com.malo.coach.club;

import com.malo.coach.auth.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;

import com.malo.coach.auth.SecurityConfig;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.malo.coach.catalog.player.CardTier;
import java.util.List;
import java.util.Optional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@WebMvcTest(ClubController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ClubControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ClubService clubService;

        private static final String VALID_JSON = """
                        {
                            "name": "Coach FC",
                            "stadiumName": "Coach Arena",
                            "city": "Montpellier",
                            "country": "France",
                            "supportersName": "Les Coachois",
                            "logoId": "lion",
                            "homeKitId": "classique",
                            "primaryColor": "#006341",
                            "secondaryColor": "#F6F0DC",
                            "detailColor": "#F4BB36"
                        }
                        """;

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldCreateClub() throws Exception {

                Club club = mock(Club.class);

                when(club.getId()).thenReturn(1L);
                when(club.getName()).thenReturn("Coach FC");
                when(club.getStadiumName()).thenReturn("Coach Arena");
                when(club.getCity()).thenReturn("Montpellier");
                when(club.getCountry()).thenReturn("France");

                when(clubService.createClub(
                                eq("coach@test.fr"),
                                any(CreateClubRequest.class)))
                                .thenReturn(club);

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(VALID_JSON))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.id").value(1))
                                .andExpect(jsonPath("$.name").value("Coach FC"))
                                .andExpect(jsonPath("$.stadiumName").value("Coach Arena"))
                                .andExpect(jsonPath("$.city").value("Montpellier"));

                verify(clubService).createClub(
                                eq("coach@test.fr"),
                                any(CreateClubRequest.class));
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectDuplicateClub() throws Exception {

                when(clubService.createClub(
                                eq("coach@test.fr"),
                                any(CreateClubRequest.class)))
                                .thenThrow(new ClubAlreadyExistsException());

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(VALID_JSON))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.error")
                                                .value("Un club existe déjà pour cet utilisateur."));
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectInvalidClubName() throws Exception {

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "name": "",
                                                    "stadiumName": "Coach Arena",
                                                    "city": "Montpellier",
                                                    "country": "France"
                                                }
                                                """))
                                .andExpect(status().isBadRequest());

                verifyNoInteractions(clubService);
        }

        @Test
        void shouldRejectUnauthenticatedUser() throws Exception {

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(VALID_JSON))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectRequestWithoutCsrf() throws Exception {

                mockMvc.perform(post("/api/clubs")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(VALID_JSON))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldReturnCurrentUserClub() throws Exception {

                Club club = mock(Club.class);

                when(club.getId()).thenReturn(1L);
                when(club.getName()).thenReturn("Coach FC");
                when(club.getStadiumName()).thenReturn("Coach Arena");
                when(club.getCity()).thenReturn("Montpellier");
                when(club.getCountry()).thenReturn("France");

                when(club.getSupportersName()).thenReturn("Les Coachois");
                when(club.getBalance()).thenReturn(515L);
                when(club.getLogoId()).thenReturn("lion");
                when(club.getHomeKitId()).thenReturn("classique");
                when(club.getPrimaryColor()).thenReturn("#006341");
                when(club.getSecondaryColor()).thenReturn("#F6F0DC");
                when(club.getDetailColor()).thenReturn("#F4BB36");

                when(clubService.getMyClub("coach@test.fr"))
                                .thenReturn(Optional.of(club));

                mockMvc.perform(get("/api/clubs/me"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(1))
                                .andExpect(jsonPath("$.name").value("Coach FC"))
                                .andExpect(jsonPath("$.supportersName").value("Les Coachois"))
                                .andExpect(jsonPath("$.supportersCount").value(0))
                                .andExpect(jsonPath("$.balance").value(515))
                                .andExpect(jsonPath("$.logoId").value("lion"))
                                .andExpect(jsonPath("$.homeKitId").value("classique"))
                                .andExpect(jsonPath("$.primaryColor").value("#006341"))
                                .andExpect(jsonPath("$.secondaryColor").value("#F6F0DC"))
                                .andExpect(jsonPath("$.detailColor").value("#F4BB36"));

        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldReturn204WhenUserHasNoClub() throws Exception {

                when(clubService.getMyClub("coach@test.fr"))
                                .thenReturn(Optional.empty());

                mockMvc.perform(get("/api/clubs/me"))
                                .andExpect(status().isNoContent())
                                .andExpect(content().string(""));
        }

        @Test
        void shouldRejectUnauthenticatedUserOnGetMyClub() throws Exception {

                mockMvc.perform(get("/api/clubs/me"))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectUnknownLogo() throws Exception {

                String invalidJson = VALID_JSON.replace(
                                "\"logoId\": \"lion\"",
                                "\"logoId\": \"inconnu\"");

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidJson))
                                .andExpect(status().isBadRequest());

                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectInvalidColor() throws Exception {

                String invalidJson = VALID_JSON.replace(
                                "\"primaryColor\": \"#006341\"",
                                "\"primaryColor\": \"vert\"");

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidJson))
                                .andExpect(status().isBadRequest());

                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldRejectUnsupportedKit() throws Exception {

                String invalidJson = VALID_JSON.replace(
                                "\"homeKitId\": \"classique\"",
                                "\"homeKitId\": \"stripes\"");

                mockMvc.perform(post("/api/clubs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidJson))
                                .andExpect(status().isBadRequest());

                verifyNoInteractions(clubService);
        }

        private static final String LOGO_PALETTE_JSON = """
                        {"primaryColor":"#123456","secondaryColor":"#ABCDEF","detailColor":"#F1F2F3"}
                        """;

        private static String withLogoPalette(String request, String palette) {
                return request.replace("\"logoId\":", "\"logoPalette\": " + palette + ", \"logoId\":");
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void acceptsAStarterKitAndReturnsTheIndependentLogoPalette() throws Exception {
                var club = new Club(null, "Coach FC", "Coach Arena", "Montpellier", "France");
                var palette = new LogoPalette("#123456", "#ABCDEF", "#F1F2F3");
                club.customize("Les Coachois", "wolf", "rayures", "#006341", "#F6F0DC", "#F4BB36", palette);
                when(clubService.createClub(eq("coach@test.fr"), any(CreateClubRequest.class))).thenReturn(club);
                when(clubService.getMyClub("coach@test.fr")).thenReturn(Optional.of(club));
                var json = withLogoPalette(VALID_JSON.replace("\"lion\"", "\"wolf\"")
                        .replace("\"classique\"", "\"rayures\""), LOGO_PALETTE_JSON);

                mockMvc.perform(post("/api/clubs").with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(json))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.homeKitId").value("rayures"))
                        .andExpect(jsonPath("$.primaryColor").value("#006341"))
                        .andExpect(jsonPath("$.logoId").value("wolf"))
                        .andExpect(jsonPath("$.logoPalette.primaryColor").value("#123456"));
                verify(clubService).createClub(eq("coach@test.fr"), argThat(request ->
                        "rayures".equals(request.homeKitId()) && palette.equals(request.logoPalette())));

                mockMvc.perform(get("/api/clubs/me"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.logoPalette.secondaryColor").value("#ABCDEF"))
                        .andExpect(jsonPath("$.logoPalette.detailColor").value("#F1F2F3"));
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void rejectsPaidStarterAndInvalidLogoPalettes() throws Exception {
                var vector = VALID_JSON.replace("\"lion\"", "\"wolf\"");
                for (String invalid : List.of(
                        VALID_JSON.replace("\"classique\"", "\"damier\""),
                        vector,
                        withLogoPalette(VALID_JSON, LOGO_PALETTE_JSON),
                        withLogoPalette(vector, "{}"),
                        withLogoPalette(vector, LOGO_PALETTE_JSON.replace("#123456", "#123")),
                        withLogoPalette(vector, LOGO_PALETTE_JSON.replace("#123456", "#123456\\n")))) {
                        mockMvc.perform(post("/api/clubs").with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                                .andExpect(status().isBadRequest());
                }
                verifyNoInteractions(clubService);
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldReturnSquadOfAuthenticatedUser() throws Exception {
                var player = new SquadPlayerResponse(
                                42L, "Michael Olise", "AD", (short) 89, CardTier.STAR);

                when(clubService.getMySquad("coach@test.fr"))
                                .thenReturn(Optional.of(List.of(player)));

                mockMvc.perform(get("/api/clubs/me/squad"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].id").value(42))
                                .andExpect(jsonPath("$[0].name").value("Michael Olise"))
                                .andExpect(jsonPath("$[0].position").value("AD"))
                                .andExpect(jsonPath("$[0].overallRating").value(89))
                                .andExpect(jsonPath("$[0].cardTier").value("STAR"));

                verify(clubService).getMySquad("coach@test.fr");
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldReturnEmptyListForClubWithoutSquad() throws Exception {
                when(clubService.getMySquad("coach@test.fr"))
                                .thenReturn(Optional.of(List.of()));

                mockMvc.perform(get("/api/clubs/me/squad"))
                                .andExpect(status().isOk())
                                .andExpect(content().json("[]"));
        }

        @Test
        @WithMockUser(username = "coach@test.fr")
        void shouldReturnNoContentWhenUserHasNoClub() throws Exception {
                when(clubService.getMySquad("coach@test.fr"))
                                .thenReturn(Optional.empty());

                mockMvc.perform(get("/api/clubs/me/squad"))
                                .andExpect(status().isNoContent())
                                .andExpect(content().string(""));
        }
}
