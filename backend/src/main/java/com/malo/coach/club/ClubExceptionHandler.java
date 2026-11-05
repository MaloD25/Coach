
package com.malo.coach.club;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ClubController.class)
public class ClubExceptionHandler {

    @ExceptionHandler(ClubAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleClubAlreadyExists(
            ClubAlreadyExistsException exception) {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(Map.of("error", exception.getMessage()));
    }
}
