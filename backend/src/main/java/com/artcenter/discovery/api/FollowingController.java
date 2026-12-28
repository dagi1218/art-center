package com.artcenter.discovery.api;

import com.artcenter.discovery.application.FollowingItem;
import com.artcenter.discovery.application.FollowingPageResponse;
import com.artcenter.discovery.application.FollowingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Discovery", description = "Following and activity feeds")
public class FollowingController {

    private final FollowingService followingService;

    public FollowingController(FollowingService followingService) {
        this.followingService = followingService;
    }

    @PostMapping("/accounts/{accountType}/{accountId}/follow")
    @Operation(summary = "Follow an eligible artist, curator, or institution")
    public FollowingItem follow(
            @PathVariable String accountType,
            @PathVariable UUID accountId
    ) {
        return followingService.follow(accountType, accountId);
    }

    @DeleteMapping("/accounts/{accountType}/{accountId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Unfollow an artist, curator, or institution")
    public void unfollow(
            @PathVariable String accountType,
            @PathVariable UUID accountId
    ) {
        followingService.unfollow(accountType, accountId);
    }

    @GetMapping("/following")
    @Operation(summary = "List the authenticated user's followed professional accounts")
    public FollowingPageResponse listFollowing(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return followingService.listFollowing(page, size);
    }

    @PostMapping("/artists/{artistId}/follow")
    @Operation(summary = "Follow an artist using the legacy artist-specific route")
    public FollowingItem followArtist(@PathVariable UUID artistId) {
        return followingService.follow("ARTIST", artistId);
    }

    @DeleteMapping("/artists/{artistId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Unfollow an artist using the legacy artist-specific route")
    public void unfollowArtist(@PathVariable UUID artistId) {
        followingService.unfollow("ARTIST", artistId);
    }
}
