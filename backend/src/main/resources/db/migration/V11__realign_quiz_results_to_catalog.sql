-- Re-align the seeded quiz results to stones this store actually sells and point
-- each result's CTA at its real STONE collection (/collections/<slug>). V10 seeded
-- generic archetypes (amethyst / citrine / black tourmaline) that are not in the
-- catalog; this re-themes three of the four onto the store's signature stones.
-- Safe & forward-only: it only UPDATEs rows seeded by V10 (never edits V10).

-- Re-key the option votes first (quiz_options reference results by result_key).
UPDATE quiz_options SET result_key = 'CLEAR_QUARTZ' WHERE result_key = 'AMETHYST';
UPDATE quiz_options SET result_key = 'PYRITE'       WHERE result_key = 'CITRINE';
UPDATE quiz_options SET result_key = 'TIGER_EYE'    WHERE result_key = 'BLACK_TOURMALINE';

-- Seeker -> Clear Quartz
UPDATE quiz_results SET
    result_key  = 'CLEAR_QUARTZ',
    title       = 'Clear Quartz — The Seeker',
    description = 'You are drawn inward, toward clarity, focus and intention. Clear Quartz is the master crystal for manifestation — it raises your vibration and turns what you seek into reality.',
    cta_label   = 'Shop Clear Quartz',
    cta_href    = '/collections/clear-quartz',
    updated_at  = now()
WHERE result_key = 'AMETHYST';

-- Heart -> Rose Quartz (key unchanged; copy + link refreshed)
UPDATE quiz_results SET
    title       = 'Rose Quartz — The Heart',
    description = 'You lead with warmth and connection. Rose Quartz opens the Heart Chakra — for love, emotional healing, gentle stress relief and better sleep.',
    cta_label   = 'Shop Rose Quartz',
    cta_href    = '/collections/rose-quartz',
    updated_at  = now()
WHERE result_key = 'ROSE_QUARTZ';

-- Radiant -> Pyrite
UPDATE quiz_results SET
    result_key  = 'PYRITE',
    title       = 'Pyrite — The Radiant',
    description = 'You are ambitious and driven. Pyrite, the money magnet, activates the Solar Plexus for confidence, wealth and business growth — fuel for your momentum.',
    cta_label   = 'Shop Pyrite',
    cta_href    = '/collections/pyrite',
    updated_at  = now()
WHERE result_key = 'CITRINE';

-- Guardian -> Tiger's Eye
UPDATE quiz_results SET
    result_key  = 'TIGER_EYE',
    title       = 'Tiger''s Eye — The Guardian',
    description = 'You value grounding and protection. Tiger''s Eye shields against negativity and the evil eye, sharpens focus and steadies your confidence.',
    cta_label   = 'Shop Tiger''s Eye',
    cta_href    = '/collections/tiger-eye',
    updated_at  = now()
WHERE result_key = 'BLACK_TOURMALINE';

-- Refresh the two colour-question (question 5) option labels that no longer match the stone.
UPDATE quiz_options SET label = 'Clear / crystalline'
    WHERE question_id = 5 AND result_key = 'CLEAR_QUARTZ';
UPDATE quiz_options SET label = 'Warm golden brown'
    WHERE question_id = 5 AND result_key = 'TIGER_EYE';
