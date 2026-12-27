package com.artcenter.sales.api;
import com.artcenter.sales.application.CommercialTransactionService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@RestController @RequestMapping("/api/v1/transactions")
public class CommercialTransactionController {
    private final CommercialTransactionService service;
    public CommercialTransactionController(CommercialTransactionService service){this.service=service;}
    @PostMapping public ResponseEntity<CommercialTransactionResponse> create(@Valid @RequestBody CreateCommercialTransactionRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));}
    @GetMapping("/{transactionId}") public CommercialTransactionResponse get(@PathVariable UUID transactionId){return service.get(transactionId);}
    @PostMapping("/{transactionId}/confirm-completion") public CommercialTransactionResponse confirm(@PathVariable UUID transactionId){return service.confirm(transactionId);}
}
