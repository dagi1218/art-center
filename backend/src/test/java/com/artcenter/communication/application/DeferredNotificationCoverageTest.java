package com.artcenter.communication.application;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

class DeferredNotificationCoverageTest {

    @Test
    @Disabled("TODO ART-6: Add the exhibition-domain lifecycle publisher and enable this integration contract.")
    void exhibitionPublisherDispatchesLifecycleEventsToEligibleRecipients() {
        fail("Enable when the ART-6 exhibition lifecycle publisher is implemented.");
    }

    @Test
    @Disabled("TODO ART-11: Add the payment-deadline producer and enable this end-to-end notification contract.")
    void paymentDeadlineSourceDispatchesMandatoryWinnerNotification() {
        fail("Enable when a payment module produces deadline events.");
    }

    @Test
    @Disabled("TODO ART-11: Add bulk and mark-unread inbox actions and verify business records remain unchanged.")
    void bulkReadUnreadArchiveAndDismissActionsOnlyChangeInboxState() {
        fail("Enable when the missing bulk and mark-unread inbox actions are implemented.");
    }

    @Test
    @Disabled("TODO ART-11: Define retention durations and implement purge before testing aged-versus-retained records.")
    void retentionPurgeRemovesOnlyRecordsPastTheApplicableRetentionPeriod() {
        fail("Enable when retention policy and purge processing are implemented.");
    }

    @Test
    @Disabled("TODO ART-11: Add SMS and push dispatchers before enabling optional channel delivery coverage.")
    void smsAndPushPreferencesControlRenderedNotificationDelivery() {
        fail("Enable when SMS and push notification dispatchers are implemented.");
    }

    @Test
    @Disabled("TODO ART-11: Audit denied privileged-operation attempts in the security access-denied path.")
    void deniedPrivilegedOperationsAreAuditedWithoutGrantingAccess() {
        fail("Enable when denied privileged operations are recorded in the audit trail.");
    }
}
