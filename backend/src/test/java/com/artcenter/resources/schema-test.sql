CREATE TABLE IF NOT EXISTS exhibitions (
    id UUID PRIMARY KEY,
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    format VARCHAR(40) NOT NULL,
    organizer_type VARCHAR(24) NOT NULL,
    organizer_id UUID NOT NULL,
    created_by_id UUID NOT NULL,
    assigned_curator_id UUID,
    visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    starts_at TIMESTAMP WITH TIME ZONE,
    ends_at TIMESTAMP WITH TIME ZONE,
    open_call BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS exhibition_proposals (
    id UUID PRIMARY KEY,
    proposer_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    format VARCHAR(40) NOT NULL,
    proposed_details TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS exhibition_invitations (
    id UUID PRIMARY KEY,
    exhibition_id UUID NOT NULL,
    artist_id UUID NOT NULL,
    invited_by_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    invited_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (exhibition_id, artist_id)
);

CREATE TABLE IF NOT EXISTS exhibition_submissions (
    id UUID PRIMARY KEY,
    exhibition_id UUID NOT NULL,
    artwork_id UUID NOT NULL,
    artist_id UUID NOT NULL,
    invitation_id UUID,
    curator_note VARCHAR(500),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    wall_slot INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (exhibition_id, artwork_id)
);

CREATE TABLE IF NOT EXISTS exhibition_history (
    id UUID PRIMARY KEY,
    exhibition_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(48) NOT NULL,
    previous_state VARCHAR(100),
    new_state VARCHAR(100),
    reason TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS exhibition_selection_history (
    id UUID PRIMARY KEY,
    submission_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    decision VARCHAR(16) NOT NULL,
    note TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);