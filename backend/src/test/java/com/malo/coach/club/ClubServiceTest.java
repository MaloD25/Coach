package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class ClubServiceTest {

    @Mock
    private ClubRepository clubRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ClubService clubService;

    private CreateClubRequest validRequest() {
        return new CreateClubRequest(
                "Coach FC",
                "Coach Arena",
                "Montpellier",
                "France");
    }

    @Test
    void shouldCreateClubForAuthenticatedUser() {

        User owner = mock(User.class);

        when(owner.getId()).thenReturn(10L);

        when(userRepository.findByEmail("coach@test.fr"))
                .thenReturn(Optional.of(owner));

        when(clubRepository.save(any(Club.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Club club = clubService.createClub(
                "coach@test.fr",
                validRequest());

        assertEquals("Coach FC", club.getName());
        assertEquals("Coach Arena", club.getStadiumName());
        assertSame(owner, club.getOwner());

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

        when(clubRepository.findByOwner_Email("coach@test.fr"))
                .thenReturn(Optional.of(club));

        Optional<Club> result = clubService.getMyClub("coach@test.fr");

        assertTrue(result.isPresent());
        assertSame(club, result.get());

        verify(clubRepository).findByOwner_Email("coach@test.fr");
    }

    @Test
    void shouldReturnEmptyWhenUserHasNoClub() {

        when(clubRepository.findByOwner_Email("coach@test.fr"))
                .thenReturn(Optional.empty());

        Optional<Club> result = clubService.getMyClub("coach@test.fr");

        assertTrue(result.isEmpty());
    }

}