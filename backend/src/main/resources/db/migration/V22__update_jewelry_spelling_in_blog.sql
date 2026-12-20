-- Standardize US "jewelry" spelling to British/Indian "jewellery" in seeded blog posts.
UPDATE blog_posts
SET excerpt = replace(replace(excerpt, 'jewelry', 'jewellery'), 'Jewelry', 'Jewellery'),
    body    = replace(replace(body, 'jewelry', 'jewellery'), 'Jewelry', 'Jewellery')
WHERE excerpt ILIKE '%jewelry%' OR body ILIKE '%jewelry%';
