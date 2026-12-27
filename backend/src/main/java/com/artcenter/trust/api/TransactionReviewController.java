package com.artcenter.trust.api;
import com.artcenter.trust.application.TransactionReviewService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@RestController @RequestMapping("/api/v1")
public class TransactionReviewController {
    private final TransactionReviewService service;
    public TransactionReviewController(TransactionReviewService service){this.service=service;}
    @PostMapping("/reviews") public ResponseEntity<ReviewResponse> submit(@Valid @RequestBody CreateReviewRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.submit(request));}
    @GetMapping("/artists/{artistId}/reviews") public ReviewPageResponse listForArtist(@PathVariable UUID artistId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.listForArtist(artistId,page,size);}
}
