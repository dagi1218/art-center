CREATE TABLE IF NOT EXISTS reports (
    id              UUID PRIMARY KEY,
    reporter_id     UUID NOT NULL
                    REFERENCES users(id) ON DELETE RESTRICT,

    target_type     VARCHAR(40) NOT NULL,
    target_id       UUID NOT NULL,

    category        VARCHAR(50) NOT NULL,
    explanation     TEXT NOT NULL,

    status          VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_report_target_type
        CHECK (target_type IN (
            'PROFILE',
            'ARTWORK',
            'REVIEW',
            'MESSAGE',
            'EXHIBITION',
            'AUCTION',
            'COMMERCIAL_BEHAVIOR'
        )),

    CONSTRAINT chk_report_category
        CHECK (category IN (
            'HARASSMENT',
            'HATE_SPEECH',
            'SPAM',
            'FRAUD_OR_SCAM',
            'IMPERSONATION',
            'INAPPROPRIATE_CONTENT',
            'INTELLECTUAL_PROPERTY_VIOLATION',
            'MISLEADING_INFORMATION',
            'SUSPICIOUS_COMMERCIAL_ACTIVITY',
            'OTHER'
        )),

    CONSTRAINT chk_report_status
        CHECK (status IN (
            'PENDING',
            'UNDER_REVIEW',
            'RESOLVED',
            'DISMISSED'
        )),

    CONSTRAINT chk_report_explanation_length
        CHECK (
            LENGTH(TRIM(explanation)) BETWEEN 1 AND 2000
        )
);

CREATE INDEX IF NOT EXISTS idx_reports_reporter_created
    ON reports (reporter_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_reports_status_created
    ON reports (status, created_at ASC);

CREATE INDEX IF NOT EXISTS idx_reports_target
    ON reports (target_type, target_id, created_at DESC);