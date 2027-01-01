# Exhibition workflow test matrix

| Workflow rule | Coverage |
| --- | --- |
| Artist proposals do not create exhibitions; curator creation persists format and draft state | `ExhibitionProposalServiceTest` |
| Institution representative creation, assigned curator requirement, and curator-only selection decisions | `ExhibitionSelectionServiceTest` |
| Invitation eligibility, open-call submissions, and ART-3 artwork ownership/eligibility boundary | `ExhibitionServiceWorkflowTest` |
| Every allowed lifecycle transition and a blocked transition | `ExhibitionServiceWorkflowTest` |
| Public, unlisted, and private direct access; public discovery excludes non-public shows | `ExhibitionServiceWorkflowTest` |
| Visitor favorites are idempotent; purchase interest requires an accepted artwork and creates no reservation or transaction | `ExhibitionEngagementServiceTest` |
| Visitor purchase interest is restricted to selected artworks and exhibition visibility | `ExhibitionEngagementServiceTest` |
| Audit records for lifecycle changes and visibility operations | `ExhibitionServiceWorkflowTest` |
| ART-7 institutional authorization integration | `ExhibitionSelectionServiceTest` |
| ART-8 public exhibition discovery contract | `ExhibitionServiceWorkflowTest` |
| ART-11 shared audit trail contract | `ExhibitionServiceWorkflowTest` audit assertions; notification delivery is covered independently by `NotificationDeliveryIntegrationTest` |

The service tests use the exhibition application service with mocked persistence and module ports. The ART-3, ART-7, ART-8, and ART-11 references identify the module boundaries exercised by the test suite; they do not replace the separate module integration suites.
