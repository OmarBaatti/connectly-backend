package com.connectly.account;

import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class AccountController {

    public record DeleteRequest(@NotBlank String password) {
    }

    private final AccountService accountService;

    /** Everything held about the caller, as a download. */
    @GetMapping("/export")
    public ResponseEntity<AccountExport> export(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("connectly-data.json").build().toString())
                .body(accountService.export(principal.id()));
    }

    /** Deletes the caller's account for good; the password is asked again so a stolen session cannot do it. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser principal, @Valid @RequestBody DeleteRequest request) {
        accountService.delete(principal.id(), request.password());
    }
}
