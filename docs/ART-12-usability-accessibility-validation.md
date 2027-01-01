# ART-12 Usability, Accessibility, and Device Validation

This checklist supports release validation for the public site and authenticated workspace. Source changes can improve keyboard and responsive behavior, but participant success rates and cross-browser conformance require hands-on sessions against a running application.

## Representative usability study

Recruit at least 10 representative users, including keyboard-only and mobile users. Give each person the same tasks without coaching. Record completion, time, errors, and requests for help. Count a task as successful only when it is completed without assistance.

| Core task | Success condition |
| --- | --- |
| Find an artwork and contact its artist | User locates the artwork and submits an inquiry |
| Request custom work | User submits a commission request and can identify its current status and next action |
| Complete a transaction and review | Buyer and artist understand mutual confirmation; after completion, each can find the transaction and submit one review |
| Participate in an auction | User finds the current auction state and can place an eligible bid or understand why bidding is unavailable |
| Apply as an artist or curator | User completes required fields, understands validation feedback, and can identify the application status afterward |
| Use messages on a phone-sized viewport | User finds a conversation, reads messages, and sends a reply without horizontal scrolling |

Release target: at least 90% of task attempts completed without assistance. Report results by task and device type; do not combine participant results with automated checks.

## Accessibility checks

- Navigate every task using keyboard only. Confirm visible focus, logical focus order, Escape behavior for overlays, and no keyboard traps outside modal navigation.
- Check page landmarks, headings, control names, image alternatives, status announcements, and form error associations with a screen reader.
- Check text and control contrast in each available theme, including disabled, selected, error, and focus states.
- Check at 200% zoom and 320 CSS-pixel viewport width for clipped content, obscured controls, and two-dimensional scrolling outside content that needs it.
- Confirm reduced-motion preferences suppress nonessential movement.
- Record WCAG 2.2 AA failures with route, steps, expected behavior, actual behavior, and severity.

## Browser and viewport matrix

Run each core task on the latest two stable releases available at test time for Chrome, Firefox, Edge, and Safari. Record browser version and operating system because Safari availability depends on macOS/iOS. Check at minimum 320px mobile, 768px tablet, and 1280px desktop widths, including portrait and landscape on mobile.

## Release checks

- Confirm JPEG, PNG, and WebP artwork uploads are accepted and invalid types produce a corrective message.
- Deploy the same build to development, testing, and production with environment-specific URLs supplied only through configuration.
- Run the backend and frontend automated suites and attach their results to the release record.

## Current implementation notes

- Artwork media validation already accepts JPEG, PNG, and WebP.
- The frontend API proxy reads its backend URL from `BACKEND_INTERNAL_URL`.
- Shared keyboard focus styling and mobile navigation keyboard behavior are implemented in the frontend.
- Participant sessions, screen-reader review, contrast measurements, and the browser/version matrix remain manual release checks; this repository change does not claim those checks have passed.
