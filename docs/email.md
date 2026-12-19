# External Email Delivery (`ART-107`)

ArtCenter isolates email delivery behind `EmailSenderPort` (`com.artcenter.common.ports`), supporting **ART-1** account verification/password-reset flows and **ART-11** event notification alerts without coupling business modules to a specific provider.

## 1. Providers & Environment Variables

Select the delivery adapter with `MAIL_PROVIDER` (`artcenter.mail.provider`):

| Variable | Local Docker (Mailpit) | Offline / Test (`console`) | External SMTP (Brevo Demo/Prod) |
| --- | --- | --- | --- |
| `MAIL_PROVIDER` | `smtp` | `console` | `smtp` |
| `MAIL_HOST` | `mailpit` (or `localhost`) | — | `smtp-relay.brevo.com` |
| `MAIL_PORT` | `1025` | — | `587` |
| `MAIL_SMTP_AUTH` | `false` | — | `true` |
| `MAIL_SMTP_STARTTLS` | `false` | — | `true` |
| `MAIL_USERNAME` | *(empty)* | — | Provider SMTP login |
| `MAIL_PASSWORD` | *(empty)* | — | Provider SMTP key/password |
| `MAIL_FROM` | `no-reply@artcenter.local` | `no-reply@artcenter.test` | Verified sender domain address |
| `MAIL_FROM_NAME` | `ArtCenter` | `ArtCenter` | `ArtCenter` |
| `MAIL_REPLY_TO` | *(optional)* | — | Support/reply-to address |

SMTP socket timeouts (`connectiontimeout`, `timeout`, `writetimeout`) default to `5000ms` so an unreachable email relay never stalls backend API requests.

## 2. Failure & Secret Handling Guarantees

- `EmailSenderPort.deliver(EmailMessage)` returns an explicit `EmailDeliveryResult` (`delivered`, `provider`, `failureCode`, `safeErrorMessage`) instead of throwing raw mail transport exceptions across callers:
  - **ART-1 Verification (`ART-14`)**: callers inspect `delivered == false` and keep the email unverified with a safe retry path.
  - **ART-11 Notifications (`ART-93`)**: email provider outages leave persistent in-app notifications intact.
- Adapter logs mask recipient addresses (`s***@domain.com`) and never print SMTP usernames, passwords, verification tokens, reset URLs, or credentials.

## 3. Standardized Templates (`EmailTemplateService`)

All templates generate both plain-text and HTML-escaped multipart bodies:

1. `buildEmailVerification(recipientEmail, recipientName, verificationUrl, expiresMinutes)` — `VERIFICATION` (`ART-14`)
2. `buildPasswordReset(recipientEmail, recipientName, resetUrl, expiresMinutes)` — `PASSWORD_RESET` (`ART-19`)
3. `buildNotificationAlert(recipientEmail, categoryLabel, title, summary, actionUrl)` — `NOTIFICATION` (`ART-93`)
