package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.malo.coach.news.ClubNewsRepository;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClubServiceTest {

        @Mock
        private ClubRepository clubRepository;

        @Mock
        private UserRepository userRepository;

        @Mock
        private PlayerRepository playerRepository;
        @Mock
        private ClubNewsRepository news;

        @InjectMocks
        private ClubService clubService;

        private CreateClubRequest validRequest() {
                return new CreateClubRequest(
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France",
                                "Les Coachois",
                                "lion",
                                "classique",
                                "#006341",
                                "#F6F0DC",
                                "#F4BB36");
        }

        @Test
        void shouldCreateClubForAuthenticatedUser() {

                User owner = mock(User.class);

                when(owner.getId()).thenReturn(10L);

                when(userRepository.findByEmail("coach@test.fr"))
                                .thenReturn(Optional.of(owner));

                when(clubRepository.save(any(Club.class)))
                                .thenAnswer(invocation -> {
                                        Club saved = spy(invocation.<Club>getArgument(0));
                                        when(saved.getId()).thenReturn(42L);
                                        return saved;
                                });

                List<Player> candidates = new ArrayList<>();
                long id = 1L;

                for (String position : List.of("G", "DG", "DC", "DD", "MDC",
                                "MC", "MOC", "AG", "BU", "AD")) {
                        int count = position.equals("DC") ? 4 : 2;
                        for (int i = 0; i < count; i++) {
                                Player player = mock(Player.class);
                                when(player.getId()).thenReturn(id++);
                                when(player.getPosition()).thenReturn(position);
                                candidates.add(player);
                        }
                }

                when(playerRepository.findAllByRealClub_League_DivisionLevel((short) 1))
                                .thenReturn(candidates);

                Club club = clubService.createClub(
                                "coach@test.fr",
                                validRequest());

                verify(news).insert(eq(42L), argThat(article ->
                                article.eventKey().equals("club:created")
                                                && article.title().contains("Coach FC")));
                assertEquals("Coach FC", club.getName());
                assertEquals("Coach Arena", club.getStadiumName());
                assertSame(owner, club.getOwner());

                assertEquals("Les Coachois", club.getSupportersName());
                assertEquals("lion", club.getLogoId());
                assertEquals("classique", club.getHomeKitId());
                assertEquals("#006341", club.getPrimaryColor());
                assertEquals("#F6F0DC", club.getSecondaryColor());
                assertEquals("#F4BB36", club.getDetailColor());
                assertEquals(Set.copyOf(candidates), club.getSquadPlayers());
                verify(clubRepository).existsByOwner_Id(10L);
                verify(clubRepository).save(any(Club.class));
        }

        @Test
        void shouldRejectSecondClubForSameUser() {

                User owner = mock(User.class);

                when(owner.getId()).thenReturn(10L);

                when(userRepository.findByEmail("coach@test.fr"))
                                .thenReturn(Optional.of(owner));

                when(clubRepository.existsByOwner_Id(10L))
                                .thenReturn(true);

                assertThrows(
                                ClubAlreadyExistsException.class,
                                () -> clubService.createClub(
                                                "coach@test.fr",
                                                validRequest()));

                verify(clubRepository, never()).save(any());
        }

        @Test
        void shouldRejectUnknownUser() {

                when(userRepository.findByEmail("unknown@test.fr"))
                                .thenReturn(Optional.empty());

                assertThrows(
                                IllegalStateException.class,
                                () -> clubService.createClub(
                                                "unknown@test.fr",
                                                validRequest()));

                verifyNoInteractions(clubRepository);
        }

        @Test
        void shouldFindClubByAuthenticatedEmail() {

                Club club = mock(Club.class);

                when(clubRepository.findWithKitsByOwner_Email("coach@test.fr"))
                                .thenReturn(Optional.of(club));

                Optional<Club> result = clubService.getMyClub("coach@test.fr");

                assertTrue(result.isPresent());
                assertSame(club, result.get());

                verify(clubRepository).findWithKitsByOwner_Email("coach@test.fr");
        }

        @Test
        void shouldReturnEmptyWhenUserHasNoClub() {

                when(clubRepository.findWithKitsByOwner_Email("coach@test.fr"))
                                .thenReturn(Optional.empty());

                Optional<Club> result = clubService.getMyClub("coach@test.fr");

                assertTrue(result.isEmpty());
        }

        @Test
        void shouldNotSaveClubWhenStarterSquadCannotBeDrawn() {
                User owner = mock(User.class);
                when(owner.getId()).thenReturn(10L);
                when(userRepository.findByEmail("coach@test.fr")).thenReturn(Optional.of(owner));
                when(playerRepository.findAllByRealClub_League_DivisionLevel((short) 1))
                                .thenReturn(List.of());

                assertThrows(IllegalStateException.class,
                                () -> clubService.createClub("coach@test.fr", validRequest()));

                verify(clubRepository, never()).save(any(Club.class));
        }
}
