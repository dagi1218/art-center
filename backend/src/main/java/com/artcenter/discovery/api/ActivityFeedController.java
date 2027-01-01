package com.artcenter.discovery.api;

import com.artcenter.discovery.application.ActivityFeedPageResponse;
import com.artcenter.discovery.application.FollowingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feed")
@Tag(name = "Discovery", description = "Following and activity feeds")
public class ActivityFeedController {

    private final FollowingService followingService;

    public ActivityFeedController(FollowingService followingService) {
        this.followingService = followingService;
    }

    @GetMapping
    @Operation(summary = "Get eligible public activity from followed artists")
    public ActivityFeedPageResponse getFeed(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return followingService.getFeed(page, size);
    }
}
