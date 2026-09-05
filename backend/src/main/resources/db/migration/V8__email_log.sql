-- =============================================================================
-- V8 — Email log (cédula arbitral, Fase D-5)
-- =============================================================================
-- Cada vez que la cédula se cierra (CLOSED/DEFAULT) o un admin la modifica
-- después del cierre, intentamos mandar el PDF por mail a los DTs de ambos
-- equipos. Acá queda audit de cada intento (incluso si el provider es "log"
-- y no se manda nada real).
-- =============================================================================

CREATE TABLE email_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),

    -- Context: which match / sheet triggered this email
    match_id UUID REFERENCES matches(id),
    sheet_id UUID REFERENCES match_referee_sheets(id),

    recipient_email VARCHAR(255) NOT NULL,
    recipient_user_id UUID REFERENCES users(id),

    subject TEXT NOT NULL,
    body_summary TEXT,  -- versión recortada del body, no HTML completo

    -- Trigger info
    trigger_event VARCHAR(40) NOT NULL,  -- 'SHEET_CLOSED' | 'SHEET_DEFAULT' | 'SHEET_ADMIN_MODIFIED'
    has_attachment BOOLEAN NOT NULL DEFAULT false,
    attachment_size_bytes INT,

    -- Result
    status VARCHAR(20) NOT NULL,  -- 'SENT' | 'FAILED' | 'MOCKED'
    error_message TEXT,
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at TIMESTAMPTZ,  -- null si FAILED/MOCKED

    -- Audit
    created_by UUID REFERENCES users(id),  -- el actor que disparó el cierre/modif

    CONSTRAINT chk_email_log_trigger CHECK (trigger_event IN ('SHEET_CLOSED','SHEET_DEFAULT','SHEET_ADMIN_MODIFIED')),
    CONSTRAINT chk_email_log_status CHECK (status IN ('SENT','FAILED','MOCKED'))
);

CREATE INDEX idx_email_log_owner_l1 ON email_log(owner_l1_id);
CREATE INDEX idx_email_log_match ON email_log(match_id);
CREATE INDEX idx_email_log_attempted ON email_log(attempted_at DESC);
