package com.artcenter.trust.application;

import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.sales.domain.CommercialTransaction;
import com.artcenter.sales.infrastructure.CommercialTransactionRepository;
import com.artcenter.trust.api.CreateReviewRequest;
import com.artcenter.trust.domain.TransactionReview;
import com.artcenter.trust.infrastructure.TransactionReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionReviewServiceTest {
    @Mock TransactionReviewRepository reviews;
    @Mock CommercialTransactionRepository transactions;
    @Mock CurrentUserPort users;
    @Mock UserAccountRepository accounts;
    @InjectMocks TransactionReviewService service;
    UUID buyer=UUID.randomUUID(), artist=UUID.randomUUID(), outsider=UUID.randomUUID(), transactionId=UUID.randomUUID();
    CommercialTransaction transaction;
    @BeforeEach void setUp() {
        transaction=CommercialTransaction.create(transactionId,CommercialTransaction.SourceType.DIRECT_SALE,UUID.randomUUID(),
                buyer,artist,UUID.randomUUID(),null,"terms",null,null,null);
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
    }
    @Test void completedParticipantCanReviewOtherParticipantOnceWithOptionalComment() {
        Instant done=Instant.parse("2026-12-27T10:00:00Z"); transaction.confirm(buyer,done); transaction.confirm(artist,done);
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        when(reviews.existsByTransactionIdAndReviewerId(transactionId,buyer)).thenReturn(false);
        when(reviews.save(any())).thenAnswer(invocation->invocation.getArgument(0));
        var response=service.submit(new CreateReviewRequest(transactionId,5,null));
        assertThat(response.transactionId()).isEqualTo(transactionId);
        assertThat(response.reviewerId()).isEqualTo(buyer);
        assertThat(response.revieweeId()).isEqualTo(artist);
        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.comment()).isNull();
    }
    @Test void incompleteTransactionCannotBeReviewed() {
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("both participants confirm");
        verifyNoInteractions(reviews);
    }
    @Test void nonParticipantCannotReviewCompletedTransaction() {
        transaction.confirm(buyer,Instant.now()); transaction.confirm(artist,Instant.now());
        when(users.requireCurrentUser()).thenReturn(user(outsider));
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("Only transaction participants");
    }
    @Test void duplicateReviewIsRejected() {
        transaction.confirm(buyer,Instant.now()); transaction.confirm(artist,Instant.now());
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        when(reviews.existsByTransactionIdAndReviewerId(transactionId,buyer)).thenReturn(true);
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("already reviewed");
        verify(reviews,never()).save(any(TransactionReview.class));
    }
    private AuthenticatedUserSummary user(UUID id) { return new AuthenticatedUserSummary(id,"user@example.com",true,true,"ACTIVE",Set.of()); }
}
