-- The quiz result CTA previously linked to the stone's collection listing
-- (/collections/<slug>), which made the shopper pick a product before they
-- could buy anything. Point it straight at a specific, active product page
-- instead (/products/<slug>), where "Buy Now" is one click away.
-- Safe & forward-only: only UPDATEs rows seeded by V10/re-themed by V11.

UPDATE quiz_results SET
    cta_label  = 'Shop the Clear Quartz Apple',
    cta_href   = '/products/clear-quartz-apple',
    updated_at = now()
WHERE result_key = 'CLEAR_QUARTZ';

UPDATE quiz_results SET
    cta_label  = 'Shop the Rose Quartz Bracelet',
    cta_href   = '/products/rose-quartz-bracelet',
    updated_at = now()
WHERE result_key = 'ROSE_QUARTZ';

UPDATE quiz_results SET
    cta_label  = 'Shop the Pyrite Money Bracelet',
    cta_href   = '/products/pyrite-money-bracelet',
    updated_at = now()
WHERE result_key = 'PYRITE';

UPDATE quiz_results SET
    cta_label  = 'Shop the Tiger''s Eye Bracelet',
    cta_href   = '/products/tiger-eye-bracelet',
    updated_at = now()
WHERE result_key = 'TIGER_EYE';
