package com.nodeshare.presentation;

import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.service.RentalService;
import com.nodeshare.presentation.dto.CreateRentalRequest;
import com.nodeshare.presentation.dto.RentalResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rentals")
public class RentalController {

    private final RentalService rentals;

    public RentalController(RentalService rentals) {
        this.rentals = rentals;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RentalResponse reserve(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateRentalRequest request) {
        return RentalResponse.from(rentals.reserve(user.userId(), request.toRequest()));
    }

    @GetMapping
    public List<RentalResponse> history(@AuthenticationPrincipal AuthenticatedUser user) {
        return rentals.history(user.userId()).stream().map(RentalResponse::from).toList();
    }

    @PostMapping("/{id}/terminate")
    public RentalResponse terminate(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable @Positive Long id) {
        return RentalResponse.from(rentals.terminate(user.userId(), id));
    }
}
