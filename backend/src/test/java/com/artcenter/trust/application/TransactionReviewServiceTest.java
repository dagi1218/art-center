package com.artcenter.trust.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.UserDisplayNameLookupPort;
import com.artcenter.sales.application.CommercialTransactionLookupPort;
import com.artcenter.sales.domain.CommercialTransaction;
import com.artcenter.trust.api.CreateReviewRequest;
import com.artcenter.trust.api.ReviewResponse;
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
    @Mock CommercialTransactionLookupPort transactions;
    @Mock CurrentUserPort users;
    @Mock UserDisplayNameLookupPort accounts;
    @Mock AuditTrailPort auditTrail;
    @InjectMocks TransactionReviewService service;
    UUID buyer=UUID.randomUUID(), artist=UUID.randomUUID(), outsider=UUID.randomUUID(), transactionId=UUID.randomUUID();
    CommercialTransaction transaction;
    @BeforeEach void setUp() {
        transaction=CommercialTransaction.create(transactionId,CommercialTransaction.SourceType.DIRECT_SALE,UUID.randomUUID(),
                buyer,artist,UUID.randomUUID(),null,"terms",null,null,null);
    }
    @Test void completedParticipantCanReviewOtherParticipantOnceWithOptionalComment() {
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        Instant done=Instant.parse("2026-12-27T10:00:00Z"); transaction.confirm(buyer,done); transaction.confirm(artist,done);
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        when(reviews.existsByTransactionIdAndReviewerId(transactionId,buyer)).thenReturn(false);
        when(reviews.save(any())).thenAnswer(invocation->invocation.getArgument(0));
        var response=service.submit(new CreateReviewRequest(transactionId,5,null));
        assertThat(response.transactionId()).isEqualTo(transactionId);
        assertThat(response.commissionId()).isNull();
        assertThat(response.reviewerId()).isEqualTo(buyer);
        assertThat(response.revieweeId()).isEqualTo(artist);
        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.comment()).isNull();
        assertThat(response.visibilityStatus()).isEqualTo("PUBLISHED");
        assertThat(response.publishedAt()).isNotNull();
        verify(auditTrail).record(buyer,"REVIEW_PUBLISHED","REVIEW",response.id().toString(),null,"PUBLISHED",
                "Eligible transaction review published immediately.");
    }
    @Test void commissionReviewKeepsTheCommissionContext() {
        UUID commissionId=UUID.randomUUID();
        transaction=CommercialTransaction.create(transactionId,CommercialTransaction.SourceType.COMMISSION,
                commissionId,buyer,artist,null,commissionId,"Custom portrait",null,null,null);
        transaction.confirm(buyer,Instant.parse("2026-12-27T10:00:00Z"));
        transaction.confirm(artist,Instant.parse("2026-12-27T10:00:00Z"));
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        when(reviews.existsByTransactionIdAndReviewerId(transactionId,buyer)).thenReturn(false);
        when(reviews.save(any())).thenAnswer(invocation->invocation.getArgument(0));

        ReviewResponse response=service.submit(new CreateReviewRequest(transactionId,5,"Great collaboration"));

        assertThat(response.transactionId()).isEqualTo(transactionId);
        assertThat(response.commissionId()).isEqualTo(commissionId);
        verify(reviews).save(argThat(review -> commissionId.equals(review.getCommissionId())));
    }
    @Test void incompleteTransactionCannotBeReviewed() {
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("both participants confirm");
        verifyNoInteractions(reviews);
    }
    @Test void nonParticipantCannotReviewCompletedTransaction() {
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        transaction.confirm(buyer,Instant.now()); transaction.confirm(artist,Instant.now());
        when(users.requireCurrentUser()).thenReturn(user(outsider));
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("Only transaction participants");
    }
    @Test void duplicateReviewIsRejected() {
        when(transactions.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        transaction.confirm(buyer,Instant.now()); transaction.confirm(artist,Instant.now());
        when(users.requireCurrentUser()).thenReturn(user(buyer));
        when(reviews.existsByTransactionIdAndReviewerId(transactionId,buyer)).thenReturn(true);
        assertThatThrownBy(()->service.submit(new CreateReviewRequest(transactionId,4,"Good")))
                .hasMessageContaining("already reviewed");
        verify(reviews,never()).save(any(TransactionReview.class));
    }
    @Test void moderatorHideChangesVisibilityAndRecordsHiddenTimestamp() {
        TransactionReview review=TransactionReview.create(UUID.randomUUID(),transactionId,buyer,artist,4,"Useful feedback");
        UUID moderator=UUID.randomUUID();
        when(reviews.findByIdForUpdate(review.getId())).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        TransactionReview hidden=service.hide(review.getId(),moderator,"Policy violation");
        assertThat(hidden.getVisibilityStatus()).isEqualTo(TransactionReview.VisibilityStatus.HIDDEN);
        assertThat(hidden.getHiddenAt()).isNotNull();
        verify(reviews).save(review);
    }
    private AuthenticatedUserSummary user(UUID id) { return new AuthenticatedUserSummary(id,"user@example.com",true,true,"ACTIVE",Set.of()); }
}
