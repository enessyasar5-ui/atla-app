package com.startup.social.profile;

import com.startup.social.account.Accounts;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.MeResponseDTO;
import com.startup.social.dto.UpdateContextRequestDTO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
class ProfileController {

    private final Profiles profiles;
    private final Accounts accounts;

    ProfileController(Profiles profiles, Accounts accounts) {
        this.profiles = profiles;
        this.accounts = accounts;
    }

    @GetMapping
    public MeResponseDTO me() {
        return profiles.of(accounts.current());
    }

    @PatchMapping("/context")
    public MeResponseDTO changeContext(@RequestBody @Valid UpdateContextRequestDTO request) {
        return profiles.changeContext(accounts.current(), request.getActiveContext());
    }

    @PatchMapping("/commute-locations")
    public MeResponseDTO saveCommute(@RequestBody @Valid DriverCommuteLocationRequestDTO request) {
        return profiles.saveCommute(accounts.current(), request);
    }
}
