-- Quiz module: an admin-editable, tag-scored recommendation quiz.
-- A quiz "result" is one archetype (e.g. a gemstone); each option on a
-- question points at one result_key; on submit the winning result is the
-- highest-tallied key (ties broken by result sort_order). Seeded below with a
-- ready-to-run 5-question "Find your gemstone" quiz so the feature is live
-- without any admin setup.

CREATE TABLE quiz_results (
    id           BIGSERIAL PRIMARY KEY,
    result_key   VARCHAR(64)  NOT NULL UNIQUE,     -- stable key options point at
    title        VARCHAR(160) NOT NULL,
    description  TEXT         NOT NULL,
    cta_label    VARCHAR(80),                      -- optional primary CTA (e.g. "Shop Amethyst")
    cta_href     VARCHAR(300),                     -- optional CTA target (internal path or URL)
    image_url    VARCHAR(300),
    sort_order   INT          NOT NULL DEFAULT 0,  -- also the tie-break order
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_quiz_results_active_sort ON quiz_results(active, sort_order);

CREATE TABLE quiz_questions (
    id           BIGSERIAL PRIMARY KEY,
    prompt       VARCHAR(300) NOT NULL,
    sort_order   INT          NOT NULL DEFAULT 0,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_quiz_questions_active_sort ON quiz_questions(active, sort_order);

CREATE TABLE quiz_options (
    id           BIGSERIAL PRIMARY KEY,
    question_id  BIGINT       NOT NULL REFERENCES quiz_questions(id) ON DELETE CASCADE,
    label        VARCHAR(200) NOT NULL,
    result_key   VARCHAR(64)  NOT NULL,            -- the result this answer votes for
    sort_order   INT          NOT NULL DEFAULT 0
);
CREATE INDEX idx_quiz_options_question ON quiz_options(question_id, sort_order);

CREATE TABLE quiz_submissions (
    id           BIGSERIAL PRIMARY KEY,
    result_key   VARCHAR(64)  NOT NULL,
    email        VARCHAR(254),                     -- optional lead capture
    answers      JSONB        NOT NULL,            -- [{questionId, optionId}] as submitted
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_quiz_submissions_created ON quiz_submissions(created_at DESC);

-- ---------------------------------------------------------------------------
-- Seed: "Find your gemstone" — 4 archetypes, 5 questions, 4 options each.
-- ---------------------------------------------------------------------------
INSERT INTO quiz_results (result_key, title, description, cta_label, cta_href, sort_order) VALUES
  ('AMETHYST',          'Amethyst — The Seeker',
   'You are drawn inward, toward calm, clarity and intuition. Amethyst steadies a busy mind and deepens your spiritual practice.',
   'Shop Amethyst', '/shop?stone=amethyst', 1),
  ('ROSE_QUARTZ',       'Rose Quartz — The Heart',
   'You lead with warmth and connection. Rose Quartz opens the heart, softens self-criticism and invites gentle, loving energy.',
   'Shop Rose Quartz', '/shop?stone=rose-quartz', 2),
  ('CITRINE',           'Citrine — The Radiant',
   'You are ambitious and bright. Citrine amplifies confidence, creativity and abundance, fuelling momentum toward your goals.',
   'Shop Citrine', '/shop?stone=citrine', 3),
  ('BLACK_TOURMALINE',  'Black Tourmaline — The Guardian',
   'You value grounding and protection. Black Tourmaline shields your energy, dissolves stress and keeps you rooted and secure.',
   'Shop Black Tourmaline', '/shop?stone=black-tourmaline', 4);

INSERT INTO quiz_questions (id, prompt, sort_order) VALUES
  (1, 'What are you seeking most right now?', 1),
  (2, 'Which word feels most like you?', 2),
  (3, 'Pick the setting that calls to you.', 3),
  (4, 'What drains you the most?', 4),
  (5, 'Choose a colour that pulls your eye.', 5);
-- keep the BIGSERIAL sequence ahead of the explicit ids above
SELECT setval('quiz_questions_id_seq', (SELECT MAX(id) FROM quiz_questions));

INSERT INTO quiz_options (question_id, label, result_key, sort_order) VALUES
  (1, 'Inner peace and clarity',            'AMETHYST',         1),
  (1, 'Deeper love and connection',         'ROSE_QUARTZ',      2),
  (1, 'Confidence and abundance',           'CITRINE',          3),
  (1, 'Protection and grounding',           'BLACK_TOURMALINE', 4),
  (2, 'Intuitive',                          'AMETHYST',         1),
  (2, 'Warm',                               'ROSE_QUARTZ',      2),
  (2, 'Driven',                             'CITRINE',          3),
  (2, 'Steady',                             'BLACK_TOURMALINE', 4),
  (3, 'A quiet moonlit temple',             'AMETHYST',         1),
  (3, 'A garden full of blossom',           'ROSE_QUARTZ',      2),
  (3, 'A sunlit mountain summit',           'CITRINE',          3),
  (3, 'A deep, sheltering forest',          'BLACK_TOURMALINE', 4),
  (4, 'An overactive, restless mind',       'AMETHYST',         1),
  (4, 'Feeling disconnected from others',   'ROSE_QUARTZ',      2),
  (4, 'Self-doubt and low motivation',      'CITRINE',          3),
  (4, 'Absorbing everyone else''s stress',  'BLACK_TOURMALINE', 4),
  (5, 'Violet',                             'AMETHYST',         1),
  (5, 'Soft pink',                          'ROSE_QUARTZ',      2),
  (5, 'Golden yellow',                      'CITRINE',          3),
  (5, 'Deep black',                         'BLACK_TOURMALINE', 4);
